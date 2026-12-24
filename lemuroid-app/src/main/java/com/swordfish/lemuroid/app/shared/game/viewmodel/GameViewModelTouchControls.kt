package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.view.KeyEvent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.apex.ApexEvent
import com.swordfish.touchinput.apex.ApexMotionSource
import com.swordfish.touchinput.apex.ApexSpecs
import com.swordfish.touchinput.apex.apexHidden
import com.swordfish.touchinput.radial.sensors.ApexTiltState
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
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

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTouchControls(
    private val settingsManager: SettingsManager,
    private val touchControllerSettingsManager: TouchControllerSettingsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val inputs: GameViewModelInput,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val scope: CoroutineScope,
    /** Identity of the current game; layouts save per game, never shared. */
    private val gameKey: String? = null,
    val gameTitle: String = "",
) : DefaultLifecycleObserver {
    private val touchControlId = MutableStateFlow(TouchControllerID.GB)
    private val screenOrientation = MutableStateFlow(TouchControllerSettingsManager.Orientation.PORTRAIT)
    private val menuPressed = MutableStateFlow(false)
    private val showEditControls = MutableStateFlow(false)
    private val hapticFeedbackMode = MutableStateFlow(HapticFeedbackMode.NONE)

    private var loadingMenuJob: Job? = null

    @Volatile
    private var currentSettings: TouchControllerSettingsManager.Settings? = null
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
        loadingMenuJob?.cancel()
        menuPressed.value = false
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

    fun updateTouchControllerSettings(touchControllerSettings: TouchControllerSettingsManager.Settings) {
        scope.launch {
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

    private fun onMenuPressed(pressed: Boolean) {
        menuPressed.value = pressed

        if (pressed) {
            loadingMenuJob?.cancel()
            loadingMenuJob =
                scope.launch {
                    delay(MENU_LOADING_ANIMATION_MILLIS.toLong())
                    sideEffects.showMenu(tilt, inputs)
                }
        } else {
            loadingMenuJob?.cancel()
            loadingMenuJob = null
        }
    }

    fun isMenuPressed(): Flow<Boolean> = menuPressed

    fun isEditControlsShown(): Flow<Boolean> = showEditControls

    fun showEditControls(show: Boolean) {
        if (show) releaseAllTouchInput()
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

    private fun handleVirtualInputDirection(
        id: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        when (id) {
            ApexMotionSource.DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ApexMotionSource.LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
            }

            ApexMotionSource.RIGHT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }

            ApexMotionSource.DPAD_AND_LEFT_STICK -> {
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

    companion object {
        const val MENU_LOADING_ANIMATION_MILLIS = 500
    }
}
