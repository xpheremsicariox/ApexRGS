package com.pheremsicario.apexrgs.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.view.InputDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.app.shared.input.InputDeviceManager
import com.pheremsicario.apexrgs.app.shared.input.InputKey
import com.pheremsicario.apexrgs.app.shared.input.RetroKey
import com.pheremsicario.apexrgs.app.shared.input.apexdevice.getApexInputDevice
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcut
import com.pheremsicario.apexrgs.common.kotlin.reverseLookup
import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class InputDevicesSettingsViewModel(
    appContext: Context,
    private val inputDeviceManager: InputDeviceManager,
) : ViewModel() {
    class Factory(
        val appContext: Context,
        val inputDeviceManager: InputDeviceManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InputDevicesSettingsViewModel(appContext, inputDeviceManager) as T
        }
    }

    data class DeviceView(
        val name: String,
        val key: String,
        val enabledByDefault: Boolean,
    )

    data class BindingsView(
        val system: SystemID?,
        val keys: Map<RetroKey, InputKey> = emptyMap(),
        val shortcuts: List<GameShortcut> = emptyList(),
    )

    data class State(
        val devices: List<DeviceView> = emptyList(),
        val bindings: Map<InputDevice, BindingsView> = emptyMap(),
    )

    val uiState =
        initializeState(appContext)
            .stateIn(viewModelScope, started = SharingStarted.Lazily, State())

    fun resetAllBindings() {
        viewModelScope.launch {
            inputDeviceManager.resetAllBindings()
        }
    }

    fun resetConsoleBindings(
        device: InputDevice,
        system: SystemID,
    ) {
        viewModelScope.launch { inputDeviceManager.resetConsoleBindings(device, system) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun initializeState(context: Context): Flow<State> {
        val devicesViews = getEnabledDevicesViews(context)
        val bindingsViews = inputDeviceManager.editingSystem().flatMapLatest { getDevicesBindingViews(it) }
        return combine(devicesViews, bindingsViews, ::State)
    }

    private fun getEnabledDevicesViews(context: Context): Flow<List<DeviceView>> {
        return inputDeviceManager.getDistinctGamePadsObservable()
            .map { devices -> devices.map { buildDeviceView(context, it) } }
    }

    private fun buildDeviceView(
        context: Context,
        device: InputDevice,
    ): DeviceView {
        return DeviceView(
            device.name,
            InputDeviceManager.computeEnabledGamePadPreference(device),
            device.getApexInputDevice().isEnabledByDefault(context),
        )
    }

    private fun getDevicesBindingViews(system: SystemID?): Flow<Map<InputDevice, BindingsView>> {
        val devicesFlow = inputDeviceManager.getEnabledInputsObservable()
        val bindingsFlow = inputDeviceManager.getInputBindingsObservable(system)
        val shortcutsFlow = inputDeviceManager.getGameShortcutsObservable()

        return combine(devicesFlow, bindingsFlow, shortcutsFlow) { devices, allBindings, allShortcuts ->
            devices.associateWith { device ->
                val shortcuts =
                    device.getApexInputDevice().getSupportedShortcuts().map { type ->
                        allShortcuts[device]?.firstOrNull { it.type == type } ?: GameShortcut(type, emptySet())
                    }
                val keys = allBindings(device).reverseLookup()

                BindingsView(system, keys, shortcuts)
            }
        }
    }
}
