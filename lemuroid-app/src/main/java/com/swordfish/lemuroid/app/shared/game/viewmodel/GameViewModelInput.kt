package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.GamePadButtons
import com.swordfish.lemuroid.app.shared.input.GamePadMotion
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.inputclass.getInputClass
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.kotlin.toIndexedMap
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.PcsxRearmedOptions
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.libretrodroid.Controller
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext
import timber.log.Timber

class GameViewModelInput(
    private val appContext: Context,
    private val system: GameSystem,
    private val systemCoreConfig: SystemCoreConfig,
    private val inputDeviceManager: InputDeviceManager,
    private val controllerConfigsManager: ControllerConfigsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val gameKey: String? = null,
) : DefaultLifecycleObserver {
    private val controllerConfigsState = MutableStateFlow<Map<Int, ControllerConfig>>(mapOf())

    /**
     * Libretro controller type id matched per port (diagnostics).
     * Recorded from the descriptor match before the native call,
     * so it proves a match existed, not that the core honored it
     * -- PCSX ReARMed additionally needs its pad-type option
     * synced (see setPadType). [controllerMatchNote] carries the
     * advertised list / no-match reason.
     */
    val acceptedControllerIds = MutableStateFlow<Map<Int, Int>>(emptyMap())

    /** Advertised controllers / no-match reason for port 1. */
    val controllerMatchNote = MutableStateFlow<String?>(null)

    /** Physical-pad analog motion events sent this session (diagnostics). */
    val physicalAnalogEvents = MutableStateFlow(0L)

    /** Pad types offered on port 1 (DualShock/Standard for PSX). */
    fun availablePadOptions(): List<ControllerConfig> = systemCoreConfig.controllerConfigs[0].orEmpty()

    /**
     * Per-game saved pad selection. On PCSX this is only a
     * selection while a game runs: if it differs from
     * [activePad] it is pending until restart/relaunch and must
     * not reach the core or overlay (see setPadType).
     * [controllerConfigsState] always holds the ACTIVE configs
     * driving overlay, physical mapping and setControllerType.
     */
    val selectedPadState = MutableStateFlow<ControllerConfig?>(null)

    fun selectedPad(): ControllerConfig? = selectedPadState.value ?: controllerConfigsState.value[0]

    /**
     * Pad that was active when the core booted (or last restarted).
     * A live switch away from it is pending until restart on PCSX:
     * the game/core latch the pad at boot and a mid-game switch
     * can leave the new pad wholly dead (MK4 video 2026-12-25).
     */
    val activePad = MutableStateFlow<ControllerConfig?>(null)

    /**
     * After a core reset/relaunch the selected pad is the boot
     * pad again. Called only after the restart actually ran;
     * [applyPendingPadBeforeRestart] does the core-facing work
     * immediately before that reset so the reboot polls the
     * pending pad, exactly like a fresh load.
     */
    fun markPadActiveAfterRestart() {
        activePad.value = selectedPad() ?: activePad.value
    }

    /**
     * Apply a pending PCSX pad as part of restarting: pad
     * variables first, then device type, then the caller resets
     * the core so the game boots polling the new pad. Never
     * called mid-game. No pending pad = no-op, so a plain
     * restart keeps the active pad and pushes nothing.
     * Returns true when a pending pad was applied.
     */
    suspend fun applyPendingPadBeforeRestart(): Boolean {
        val selected = selectedPad() ?: return false
        if (!PcsxRearmedOptions.padSwitchPending(activePad.value?.name, selected.name)) {
            return false
        }
        if (systemCoreConfig.coreID == CoreID.PCSX_REARMED) {
            retroGameView.pushCoreVariables(
                PcsxRearmedOptions.padVariables(selected.name),
            )
        }
        val updated = controllerConfigsState.value + (0 to selected)
        controllerConfigsState.value = updated
        withContext(Dispatchers.IO) { updateControllers(updated) }
        return true
    }

    /**
     * Reset failed after [applyPendingPadBeforeRestart]: put the
     * still-active pad back on the core/overlay so the running
     * game is not stranded with the pending pad unplugged.
     * Selection stays pending for the next restart/relaunch.
     */
    suspend fun revertPendingPadAfterFailedRestart() {
        val active = activePad.value ?: return
        if (systemCoreConfig.coreID == CoreID.PCSX_REARMED) {
            retroGameView.pushCoreVariables(
                PcsxRearmedOptions.padVariables(active.name),
            )
        }
        val updated = controllerConfigsState.value + (0 to active)
        controllerConfigsState.value = updated
        withContext(Dispatchers.IO) { updateControllers(updated) }
    }

    /**
     * Record the per-game pad selection.
     *
     * PCSX pending-only: PCSX ReARMed decides the emulated pad
     * from pad1type/pad2type, and pushing those variables plus
     * setControllerType mid-game unplugged the pad entirely in
     * Mortal Kombat 4 ("PLEASE INSERT CONTROLLER IN CONTROLLER
     * PORT 1", all buttons dead, Mike's video 2026-12-25) even
     * though diagnostics showed dualshock/517. So a different
     * pad tap while running only saves the selection as
     * pending: no variables, no device type, no overlay/input
     * switch. The active pad keeps working; the menu dialog
     * offers Restart game now / Keep playing, and restart (or
     * relaunch, where load injection sends pad1type before core
     * creation) is what activates it. Selecting the active pad
     * clears pending and pushes nothing. Non-PCSX cores keep
     * the previous live-apply behavior. Variables are never
     * persisted as system-scoped cv_ prefs.
     */
    suspend fun setPadType(controllerName: String) {
        val option = availablePadOptions().firstOrNull { it.name == controllerName } ?: return
        controllerConfigsManager.setControllerConfig(
            system.id,
            systemCoreConfig.coreID,
            0,
            controllerName,
            gameKey,
        )
        selectedPadState.value = option
        when (
            PcsxRearmedOptions.padSwitchDecision(
                isPcsx = systemCoreConfig.coreID == CoreID.PCSX_REARMED,
                activePadName = activePad.value?.name,
                selectedPadName = controllerName,
            )
        ) {
            PcsxRearmedOptions.PadSwitchDecision.PENDING_ONLY,
            PcsxRearmedOptions.PadSwitchDecision.CLEAR_PENDING,
            -> return
            PcsxRearmedOptions.PadSwitchDecision.APPLY_LIVE -> Unit
        }
        val updated = controllerConfigsState.value + (0 to option)
        controllerConfigsState.value = updated
        if (systemCoreConfig.coreID == CoreID.PCSX_REARMED) {
            retroGameView.pushCoreVariables(
                PcsxRearmedOptions.padVariables(controllerName),
            )
        }
        withContext(Dispatchers.IO) { updateControllers(updated) }
        activePad.value = option
    }

    private var buttonsByDevice = emptyMap<Int, GamePadButtons>()
    private var motionByDevice = emptyMap<Int, GamePadMotion>()

    // Joysticks only (Mike's rule): tilt/gyro control is removed, so
    // no tilt configuration is ever offered in any menu.
    fun getAllTiltConfigurations(): List<TiltConfiguration> = emptyList()

    fun getControllerConfigState(): Flow<Map<Int, ControllerConfig>> = controllerConfigsState

    fun sendKeyEvent(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val buttons = buttonsByDevice[event.deviceId] ?: return false
        if (InputKey(keyCode) !in buttons.supportedKeys) return false
        if (event.repeatCount != 0 && event.action == KeyEvent.ACTION_DOWN) return true
        buttons.update(
            keyCode,
            event.action == KeyEvent.ACTION_DOWN,
            send = { key, down ->
                retroGameView.retroGameView?.sendKeyEvent(
                    if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
                    key,
                    buttons.port,
                )
            },
            shortcut = {
                when (it) {
                    GameShortcutType.MENU -> sideEffects.showMenu(tilt, this)
                    GameShortcutType.QUICK_LOAD -> sideEffects.loadQuickSave()
                    GameShortcutType.QUICK_SAVE -> sideEffects.saveQuickSave()
                    GameShortcutType.TOGGLE_FAST_FORWARD -> sideEffects.toggleFastForward()
                }
            },
        )
        return true
    }

    fun sendMotionEvent(event: MotionEvent): Boolean {
        val joystick = event.isFromSource(InputDevice.SOURCE_JOYSTICK)
        if (!joystick && !event.isFromSource(InputDevice.SOURCE_GAMEPAD)) return false
        val motion = motionByDevice[event.deviceId] ?: return false
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            releaseMotion(motion)
            return true
        }

        val view = retroGameView.retroGameView ?: return false
        val port = motion.port

        // Read the event before returning to Android, which can immediately recycle it.
        motion.updateTriggers({ event.getAxisValue(it) }) { key, pressed ->
            view.sendKeyEvent(if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, key, port)
        }

        if (!joystick) return true
        var hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        var hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        var leftX = event.getAxisValue(MotionEvent.AXIS_X)
        var leftY = event.getAxisValue(MotionEvent.AXIS_Y)
        if (controllerConfigsState.value[port]?.mergeDPADAndLeftStickEvents == true) {
            hatX = GamePadMotion.strongestAxis(hatX, leftX)
            hatY = GamePadMotion.strongestAxis(hatY, leftY)
            leftX = hatX
            leftY = hatY
        }
        if (motion.dpad.update(hatX, hatY)) {
            view.sendMotionEvent(MOTION_SOURCE_DPAD, hatX, hatY, port)
        }
        if (motion.left.update(leftX, leftY)) {
            physicalAnalogEvents.value += 1
            view.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, leftX, leftY, port)
        }

        val rightX = event.getAxisValue(MotionEvent.AXIS_Z)
        val rightY = event.getAxisValue(MotionEvent.AXIS_RZ)
        if (motion.right.update(rightX, rightY)) {
            physicalAnalogEvents.value += 1
            view.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, rightX, rightY, port)
        }
        return true
    }

    fun getEnabledInputDevices(): Flow<List<InputDevice>> = inputDeviceManager.getEnabledInputsObservable()

    private fun updateControllers(controllers: Map<Int, ControllerConfig>) {
        val view = retroGameView.retroGameView ?: return
        val supportedByPort = view.getControllers()?.toIndexedMap().orEmpty()
        val accepted = mutableMapOf<Int, Int>()
        controllers.forEach { (port, config) ->
            val supported = supportedByPort[port] ?: emptyArray()
            val controllerId = findControllerId(supported, config)
            if (controllerId != null) {
                Timber.i("Controls setting $port to $controllerId")
                view.setControllerType(port, controllerId)
                accepted[port] = controllerId
            }
            if (port == 0) {
                // Honest diagnostics: what the core advertised and,
                // on no match, why the pad cannot work -- instead
                // of silently filtering the port out.
                val advertised =
                    supported
                        .joinToString(", ") { "${it.description} (${it.id})" }
                        .ifBlank { "none reported" }
                controllerMatchNote.value =
                    if (controllerId != null) {
                        "Core advertised: $advertised"
                    } else {
                        "No core controller matched descriptor " +
                            "'${config.libretroDescriptor ?: config.name}'. " +
                            "Core advertised: $advertised"
                    }
            }
        }
        acceptedControllerIds.value = accepted
    }

    private fun findControllerId(
        supported: Array<Controller>,
        controllerConfig: ControllerConfig,
    ): Int? =
        supported
            .firstOrNull { controller ->
                sequenceOf(
                    controller.id == controllerConfig.libretroId,
                    controller.description == controllerConfig.libretroDescriptor,
                ).any { it }
            }?.id

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeControllerConfigsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadShortcutsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeGamePadKeysFlow()
        }

        // LibretroDroid recreates its input state on resume.
        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeControllersConfigFlow()
        }

        // Resume insurance: LibretroDroid recreates input state on
        // resume, but reassigning an equal config map does not
        // re-emit the StateFlow, so updateControllers might never
        // re-run after rotate/background/menu return. Force it
        // when configs are already known; first resume loads them
        // through initializeControllersConfigFlow instead.
        owner.launchOnState(Lifecycle.State.RESUMED) {
            val controllers = controllerConfigsState.value
            if (controllers.isNotEmpty()) {
                withContext(Dispatchers.IO) { updateControllers(controllers) }
            }
        }
    }

    private suspend fun initializeControllerConfigsFlow() {
        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        controllerConfigsState.safeCollect {
            // getControllers/setControllerType take the native core lock;
            // a busy Play! core must not block the main thread into an ANR.
            withContext(Dispatchers.IO) { updateControllers(it) }
        }
    }

    private suspend fun initializeGamePadShortcutsFlow() {
        inputDeviceManager
            .getGameShortcutsObservable()
            .distinctUntilChanged()
            .safeCollect { allShortcuts ->
                allShortcuts.values
                    .firstNotNullOfOrNull { shortcuts ->
                        shortcuts.firstOrNull { it.type == GameShortcutType.MENU }
                    }?.let {
                        val message =
                            appContext.resources.getString(
                                R.string.game_toast_settings_button_using_gamepad,
                                it.name,
                            )
                        sideEffects.showToast(message)
                    }
            }
    }

    private suspend fun initializeGamePadKeysFlow() {
        // Only changes to the configuration flow here. Never replay the last key on a hotplug.
        combine(
            getEnabledInputDevices(),
            inputDeviceManager.getGameShortcutsObservable(),
            inputDeviceManager.getInputBindingsObservable(system.id),
            ::Triple,
        ).onCompletion { buttonsByDevice = emptyMap() }
            .safeCollect { (devices, shortcuts, bindings) ->
                val next =
                    devices
                        .mapIndexed { port, device ->
                            val mapping = bindings(device)
                            val combos = shortcuts[device].orEmpty()
                            val supportedKeys = device.getInputClass().getInputKeys()
                            val previous = buttonsByDevice[device.id]
                            val buttons =
                                previous?.takeIf {
                                    it.port == port &&
                                        it.bindings == mapping &&
                                        it.shortcuts == combos &&
                                        it.supportedKeys == supportedKeys
                                } ?: GamePadButtons(port, mapping, combos, supportedKeys)
                            device.id to buttons
                        }.toMap()
                buttonsByDevice.forEach { (id, buttons) ->
                    if (next[id] !== buttons) {
                        buttons.release {
                            retroGameView.retroGameView?.sendKeyEvent(
                                KeyEvent.ACTION_UP,
                                it,
                                buttons.port,
                            )
                        }
                    }
                }
                buttonsByDevice = next
            }
    }

    private suspend fun initializeGamePadMotionsFlow() {
        getEnabledInputDevices()
            .onCompletion { motionByDevice = emptyMap() }
            .safeCollect { devices ->
                val next =
                    devices
                        .mapIndexed { port, device ->
                            val previous = motionByDevice[device.id]
                            val motion =
                                previous?.takeIf { it.port == port }
                                    ?: GamePadMotion(port, device.getInputClass().getAxesMap())
                            device.id to motion
                        }.toMap()

                // Release held controls on the old port when a pad disconnects or moves.
                motionByDevice.forEach { (id, motion) ->
                    if (next[id] !== motion) releaseMotion(motion)
                }
                motionByDevice = next
            }
    }

    private fun releaseMotion(motion: GamePadMotion) {
        val view = retroGameView.retroGameView ?: return
        val port = motion.port
        motion.updateTriggers({ 0f }) { key, _ -> view.sendKeyEvent(KeyEvent.ACTION_UP, key, port) }
        if (motion.dpad.update(0f, 0f)) view.sendMotionEvent(MOTION_SOURCE_DPAD, 0f, 0f, port)
        if (motion.left.update(0f, 0f)) view.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, port)
        if (motion.right.update(0f, 0f)) view.sendMotionEvent(MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f, port)
    }

    private suspend fun initializeControllersConfigFlow() {
        try {
            retroGameView.waitRetroGameViewInitialized()
            val controllers =
                controllerConfigsManager.getControllerConfigs(system.id, systemCoreConfig, gameKey)
            // First config resolution is the boot pad: the saved
            // selection loads as active, nothing pending. Later
            // resume/rotate re-resolution reads the saved
            // selection, which may be a pending pad -- it must
            // not overwrite the active configs/overlay or apply
            // pending live. selectedPadState already tracks it.
            if (activePad.value == null) {
                controllerConfigsState.value = controllers
                activePad.value = controllers[0]
                selectedPadState.value = controllers[0]
            }
        } catch (e: Exception) {
            Timber.e(e)
        }
    }
}
