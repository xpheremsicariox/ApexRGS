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
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.inputevents.InputEvent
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
    }

    override fun onPause(owner: LifecycleOwner) {
        val held = heldTouchButtons + heldComboButtons
        heldTouchButtons.clear()
        heldComboButtons.clear()
        held.forEach { retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, it) }
        loadingMenuJob?.cancel()
        menuPressed.value = false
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

    fun handleVirtualInputEvent(events: List<InputEvent>) {
        val settings = currentSettings
        events.forEach { event ->
            if (settings != null && showEditControls.value) return@forEach
            if (settings != null && isHiddenEvent(settings, event)) return@forEach
            when (event) {
                is InputEvent.Button -> {
                    if (event.id == KeyEvent.KEYCODE_BUTTON_MODE) {
                        onMenuPressed(event.pressed)
                    } else {
                        handleVirtualInputButton(event)
                    }
                }

                is InputEvent.DiscreteDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }

                is InputEvent.ContinuousDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }
            }
        }
    }

    private fun isHiddenEvent(
        settings: TouchControllerSettingsManager.Settings,
        event: InputEvent,
    ): Boolean {
        if (event is InputEvent.Button && event.id == KeyEvent.KEYCODE_BUTTON_MODE) return false
        // Hidden buttons are not rendered touchable in play, so their
        // events never arrive. Do not block by key here: a layout can
        // render the same key twice (N64 Z), and hiding one instance
        // must not kill the visible twin. The combo button checks
        // hidden keys itself before pressing.
        if (event is InputEvent.Button) return false
        val controlId =
            when (event) {
                is InputEvent.Button -> TouchControlIds.key(event.id)
                is InputEvent.DiscreteDirection -> TouchControlIds.cross(event.id)
                is InputEvent.ContinuousDirection -> TouchControlIds.stick(event.id)
            }
        if (settings.isControlHidden(controlId)) return true
        val leftHidden = settings.pad(TouchControllerSettingsManager.Side.LEFT).hidden
        val rightHidden = settings.pad(TouchControllerSettingsManager.Side.RIGHT).hidden
        return when (controlId) {
            TouchControlIds.DPAD, TouchControlIds.LEFT_STICK -> leftHidden
            TouchControlIds.C_BUTTONS, TouchControlIds.RIGHT_STICK -> rightHidden
            else -> false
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
        showEditControls.value = show
    }

    private fun handleVirtualInputButton(event: InputEvent.Button) {
        updateHeldButtons {
            if (event.pressed) heldTouchButtons.add(event.id) else heldTouchButtons.remove(event.id)
        }
    }

    fun setTouchCombo(
        keys: Set<Int>,
        pressed: Boolean,
    ) {
        val settings = currentSettings
        if (pressed && settings != null && keys.any { settings.isControlHidden(TouchControlIds.key(it)) }) {
            return
        }
        updateHeldButtons {
            if (pressed) heldComboButtons.addAll(keys) else heldComboButtons.removeAll(keys)
        }
    }

    private fun updateHeldButtons(change: () -> Unit) {
        val before = heldTouchButtons + heldComboButtons
        change()
        val after = heldTouchButtons + heldComboButtons
        (before - after).forEach { retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_UP, it) }
        (after - before).forEach { retroGameView.retroGameView?.sendKeyEvent(KeyEvent.ACTION_DOWN, it) }
    }

    private fun handleVirtualInputDirection(
        id: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        when (id) {
            ComposeTouchLayouts.MOTION_SOURCE_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
                retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD -> {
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
