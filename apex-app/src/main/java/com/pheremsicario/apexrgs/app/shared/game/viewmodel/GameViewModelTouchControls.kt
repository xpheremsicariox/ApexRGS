package com.pheremsicario.apexrgs.app.shared.game.viewmodel

import android.view.KeyEvent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.app.shared.settings.HapticFeedbackMode
import com.pheremsicario.apexrgs.common.coroutines.launchOnState
import com.pheremsicario.apexrgs.common.coroutines.safeCollect
import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.pheremsicario.apexrgs.touchinput.apex.ApexEvent
import com.pheremsicario.apexrgs.touchinput.apex.ApexMotionSource
import com.pheremsicario.apexrgs.touchinput.apex.ApexSpecs
import com.pheremsicario.apexrgs.touchinput.apex.apexHidden
import com.pheremsicario.apexrgs.touchinput.radial.sensors.ApexTiltState
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tabs of the primary in-game rail menu (right-side icon rail + panel,
 * reference setup). The old game-menu dialog is only the core-options
 * surface now; touch opens this rail.
 */
enum class ApexRailTab {
    PLAY,
    DISPLAY,
    FIXES,
    PERFORMANCE,
    CONTROLLER,
}

/**
 * Quantizes analog/dpad direction updates before they cross into the
 * native core. Pointer-move floods during a stick drag otherwise call
 * sendMotionEvent per move event on the main thread; if the core's
 * input path contends with a busy emulation thread (Play! FMV), that
 * is input-dispatch ANR exposure. 1/64 steps are below thumb
 * precision. Release (0,0) always passes when anything was held.
 */
internal object ApexMotionGate {
    const val STEP = 1f / 64f

    fun quantize(value: Float): Float = (kotlin.math.round(value / STEP) * STEP).coerceIn(-1f, 1f)

    fun shouldSend(
        last: Pair<Float, Float>?,
        x: Float,
        y: Float,
    ): Boolean {
        if (last == null) return true
        return quantize(x) != last.first || quantize(y) != last.second
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTouchControls(
    private val settingsManager: SettingsManager,
    private val touchControllerSettingsManager: TouchControllerSettingsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val inputs: GameViewModelInput,
    private val tilt: GameViewModelTilt,
    private val scope: CoroutineScope,
    /** Identity of the current game; layouts save per game, never shared. */
    private val gameKey: String? = null,
    val gameTitle: String = "",
) : DefaultLifecycleObserver {
    private val touchControlId = MutableStateFlow(TouchControllerID.GB)
    private val screenOrientation = MutableStateFlow(TouchControllerSettingsManager.Orientation.PORTRAIT)

    // Rail menu open state. While open, game input is swallowed below
    // (releases always pass so nothing sticks). Named showEditControls
    // for continuity; it now means the whole rail menu, not just edit.
    private val showEditControls = MutableStateFlow(false)
    private val railInitialTab = MutableStateFlow(ApexRailTab.PLAY)
    private val railOpenCount = MutableStateFlow(0)
    private val hapticFeedbackMode = MutableStateFlow(HapticFeedbackMode.NONE)

    @Volatile
    private var currentSettings: TouchControllerSettingsManager.Settings? = null

    /**
     * Touch-stick diagnostics: non-zero analog sends to the core
     * and the last axis sent. The physical-pad counter never moves
     * for touch, so without this Mike cannot prove stick events
     * reach the core vs the game ignoring analog in menus.
     */
    val touchAnalogEvents = MutableStateFlow(0L)
    val lastTouchAnalog = MutableStateFlow<String?>(null)
    val touchButtonEvents = MutableStateFlow(0L)
    val lastTouchButton = MutableStateFlow<String?>(null)

    private fun recordTouchAnalog(
        side: String,
        xAxis: Float,
        yAxis: Float,
    ) {
        if (xAxis == 0f && yAxis == 0f) return
        touchAnalogEvents.value += 1
        lastTouchAnalog.value = "$side %.2f,%.2f".format(xAxis, yAxis)
    }

    private val heldTouchButtons = mutableSetOf<Int>()
    private val heldComboButtons = mutableSetOf<Int>()
    private val heldTiltButtons = mutableSetOf<Int>()
    private var lastTiltState = ApexTiltState()

    override fun onCreate(owner: LifecycleOwner) {
        owner.launchOnState(Lifecycle.State.CREATED) {
            getTouchControllerConfig().safeCollect {
                touchControlId.value = it.touchControllerID
            }
        }
        owner.launchOnState(Lifecycle.State.CREATED) {
            withContext(Dispatchers.IO) {
                hapticFeedbackMode.value = HapticFeedbackMode.parse(settingsManager.hapticFeedbackMode())
            }
        }
        owner.launchOnState(Lifecycle.State.CREATED) {
            tilt.getSimulatedTiltEvents().safeCollect { applyTiltState(it) }
        }
    }

    private fun applyTiltState(state: ApexTiltState) {
        val effective = if (showEditControls.value) ApexTiltState() else state
        updateHeldButtons {
            heldTiltButtons.clear()
            heldTiltButtons.addAll(effective.keys)
        }
        val sources = lastTiltState.directions.keys + effective.directions.keys
        for (source in sources) {
            val next = effective.directions[source] ?: (0f to 0f)
            if (next != lastTiltState.directions[source]) {
                handleVirtualInputDirection(source, next.first, next.second)
            }
        }
        lastTiltState = effective
    }

    /** Release every touch/tilt input so nothing sticks across pause/edit. */
    private fun releaseAllTouchInput() {
        updateHeldButtons {
            heldTouchButtons.clear()
            heldComboButtons.clear()
            heldTiltButtons.clear()
        }
        lastTiltState = ApexTiltState()
        listOf(
            ApexMotionSource.DPAD,
            ApexMotionSource.LEFT_STICK,
            ApexMotionSource.RIGHT_STICK,
            ApexMotionSource.RIGHT_DPAD,
        ).forEach { handleVirtualInputDirection(it, 0f, 0f) }
    }

    override fun onPause(owner: LifecycleOwner) {
        releaseAllTouchInput()
    }

    fun getTouchControlsSettings(
        density: Density,
        insets: WindowInsets,
    ): Flow<TouchControllerSettingsManager.Settings?> =
        combine(
            touchControlId,
            screenOrientation,
        ) { touchControlId, orientation -> touchControlId to orientation }
            .flatMapLatest { (touchControlId, orientation) ->
                touchControllerSettingsManager.observeSettings(
                    touchControlId,
                    orientation,
                    density,
                    insets,
                    gameKey,
                )
            }.map { settings ->
                currentSettings = settings
                settings
            }

    fun getTouchControlPresets(): Flow<Map<String, TouchControllerSettingsManager.Settings>> =
        combine(touchControlId, screenOrientation) { id, orientation -> id to orientation }
            .flatMapLatest { (id, orientation) ->
                touchControllerSettingsManager.observePresets(id, orientation)
            }

    fun saveTouchControlPreset(
        name: String,
        settings: TouchControllerSettingsManager.Settings,
    ) {
        scope.launch {
            touchControllerSettingsManager.savePreset(
                touchControlId.value,
                screenOrientation.value,
                name,
                settings,
            )
        }
    }

    fun deleteTouchControlPreset(name: String) {
        scope.launch {
            touchControllerSettingsManager.deletePreset(
                touchControlId.value,
                screenOrientation.value,
                name,
            )
        }
    }

    fun duplicateTouchControlPreset(name: String) {
        scope.launch {
            touchControllerSettingsManager.duplicatePreset(
                touchControlId.value,
                screenOrientation.value,
                name,
            )
        }
    }

    fun getTouchHapticFeedbackMode(): Flow<HapticFeedbackMode> = hapticFeedbackMode

    private var persistJob: Job? = null

    fun updateTouchControllerSettings(touchControllerSettings: TouchControllerSettingsManager.Settings) {
        // Slider/drag ticks call this per move event. The UI already
        // previews from pending settings, so persistence debounces:
        // only the settled value is JSON-encoded and written, instead
        // of a write per tick contending with input/rendering.
        persistJob?.cancel()
        persistJob =
            scope.launch {
                delay(250)
                touchControllerSettingsManager.storeSettings(
                    touchControlId.value,
                    screenOrientation.value,
                    touchControllerSettings,
                    gameKey,
                )
            }
    }

    /** Reset this game's layout; it falls back to the system default. */
    fun resetTouchControls() {
        scope.launch {
            touchControllerSettingsManager.resetSettings(
                touchControlId.value,
                screenOrientation.value,
                gameKey,
            )
        }
    }

    /** Reset the per-system default layout (game layouts still override it). */
    fun resetSystemTouchControls() {
        scope.launch {
            touchControllerSettingsManager.resetSettings(
                touchControlId.value,
                screenOrientation.value,
                null,
            )
        }
    }

    /** Save the current layout as the per-system default for new games. */
    fun saveTouchControlsAsSystemDefault(settings: TouchControllerSettingsManager.Settings) {
        scope.launch {
            touchControllerSettingsManager.storeSettings(
                touchControlId.value,
                screenOrientation.value,
                settings,
                null,
            )
        }
    }

    fun updateScreenOrientation(orientation: TouchControllerSettingsManager.Orientation) {
        screenOrientation.value = orientation
    }

    fun isTouchControllerVisible(): Flow<Boolean> =
        inputs
            .getEnabledInputDevices()
            .map { it.isEmpty() }

    fun getTouchControllerConfig(): Flow<ControllerConfig> =
        inputs
            .getControllerConfigState()
            .map { it[0] }
            .filterNotNull()
            .distinctUntilChanged()

    fun handleVirtualInputEvent(events: List<ApexEvent>) {
        events.forEach { event ->
            // Releases always go through so input can never stick, even
            // when edit mode opens mid-press.
            val isRelease =
                (event is ApexEvent.Button && !event.pressed) ||
                    (event is ApexEvent.Direction && event.x == 0f && event.y == 0f)
            if (showEditControls.value && !isRelease) return@forEach
            when (event) {
                is ApexEvent.Button -> {
                    if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
                        onMenuPressed(event.pressed)
                    } else {
                        if (event.pressed) {
                            touchButtonEvents.value += 1
                            lastTouchButton.value =
                                KeyEvent
                                    .keyCodeToString(event.keyCode)
                                    .removePrefix("KEYCODE_")
                        }
                        updateHeldButtons {
                            if (event.pressed) {
                                heldTouchButtons.add(event.keyCode)
                            } else {
                                heldTouchButtons.remove(event.keyCode)
                            }
                        }
                    }
                }

                // Apex y is screen space (down positive), matching
                // Android axis values the libretro layer expects.
                is ApexEvent.Direction -> {
                    handleVirtualInputDirection(event.source, event.x, event.y)
                }
            }
        }
    }

    /**
     * Touch ≡ opens the rail menu immediately on press, Game tab first,
     * like the reference hamburger. No hold delay, no old dialog.
     * Release does nothing, so letting go never closes it; Done closes.
     * While the rail is open the gate in handleVirtualInputEvent
     * swallows further presses, so ≡ cannot re-trigger or toggle it.
     */
    private fun onMenuPressed(pressed: Boolean) {
        if (pressed) openRailMenu(ApexRailTab.PLAY)
    }

    /** Open the primary rail menu on [initialTab]. */
    fun openRailMenu(initialTab: ApexRailTab = ApexRailTab.PLAY) {
        showEditControls(show = true, initialTab = initialTab)
    }

    fun isEditControlsShown(): Flow<Boolean> = showEditControls

    /** Tab the rail must start on for the current opening. */
    fun railMenuInitialTab(): Flow<ApexRailTab> = railInitialTab

    /** Increments per opening so tab state resets instead of going stale. */
    fun railMenuOpenCount(): Flow<Int> = railOpenCount

    fun showEditControls(
        show: Boolean,
        initialTab: ApexRailTab = ApexRailTab.PLAY,
    ) {
        // Release on open and close: no button/stick can stick across
        // the menu, and Done resumes play from a clean input state.
        releaseAllTouchInput()
        if (show) {
            railInitialTab.value = initialTab
            railOpenCount.value += 1
        }
        showEditControls.value = show
    }

    fun setTouchCombo(
        keys: Set<Int>,
        pressed: Boolean,
    ) {
        val settings = currentSettings
        if (pressed &&
            settings != null &&
            ApexSpecs.controls(touchControlId.value).any {
                it.keyCode?.let(keys::contains) == true && settings.apexHidden(it)
            }
        ) {
            return
        }
        updateHeldButtons {
            if (pressed) heldComboButtons.addAll(keys) else heldComboButtons.removeAll(keys)
        }
    }

    private fun updateHeldButtons(change: () -> Unit) {
        val before = heldTouchButtons + heldComboButtons + heldTiltButtons
        change()
        val after = heldTouchButtons + heldComboButtons + heldTiltButtons
        (before - after).forEach { retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, it) }
        (after - before).forEach { retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_DOWN, it) }
    }

    private val lastSentDirection = mutableMapOf<Int, Pair<Float, Float>>()

    private fun handleVirtualInputDirection(
        id: Int,
        rawXAxis: Float,
        rawYAxis: Float,
    ) {
        if (!ApexMotionGate.shouldSend(lastSentDirection[id], rawXAxis, rawYAxis)) return
        val xAxis = ApexMotionGate.quantize(rawXAxis)
        val yAxis = ApexMotionGate.quantize(rawYAxis)
        lastSentDirection[id] = xAxis to yAxis
        when (id) {
            ApexMotionSource.DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ApexMotionSource.LEFT_STICK -> {
                recordTouchAnalog("L", xAxis, yAxis)
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
            }

            ApexMotionSource.RIGHT_STICK -> {
                recordTouchAnalog("R", xAxis, yAxis)
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }

            ApexMotionSource.DPAD_AND_LEFT_STICK -> {
                recordTouchAnalog("L", xAxis, yAxis)
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
                retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ApexMotionSource.RIGHT_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }
        }
    }
}
