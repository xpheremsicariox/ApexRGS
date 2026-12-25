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
import com.swordfish.lemuroid.common.kotlin.filterNotNullValues
import com.swordfish.lemuroid.common.kotlin.toIndexedMap
import com.swordfish.lemuroid.common.kotlin.zipOnKeys
import com.swordfish.lemuroid.lib.controller.ControllerConfig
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

    /** Core-accepted libretro controller type id per port (diagnostics). */
    val acceptedControllerIds = MutableStateFlow<Map<Int, Int>>(emptyMap())

    /** Physical-pad analog motion events sent this session (diagnostics). */
    val physicalAnalogEvents = MutableStateFlow(0L)

    /** Pad types offered on port 1 (DualShock/Standard for PSX). */
    fun availablePadOptions(): List<ControllerConfig> = systemCoreConfig.controllerConfigs[0].orEmpty()

    fun selectedPad(): ControllerConfig? = controllerConfigsState.value[0]

    /**
     * Switch port-1 pad type for this game only and apply it live.
     * The state flow collect re-runs setControllerType on IO.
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
        controllerConfigsState.value = controllerConfigsState.value + (0 to option)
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
        val accepted = mutableMapOf<Int, Int>()
        retroGameView.retroGameView
            ?.getControllers()
            ?.toIndexedMap()
            ?.zipOnKeys(controllers, this::findControllerId)
            ?.filterNotNullValues()
            ?.forEach { (port, controllerId) ->
                Timber.i("Controls setting $port to $controllerId")
                retroGameView.retroGameView?.setControllerType(port, controllerId)
                accepted[port] = controllerId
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
            controllerConfigsState.value = controllers
        } catch (e: Exception) {
            Timber.e(e)
        }
    }
}
