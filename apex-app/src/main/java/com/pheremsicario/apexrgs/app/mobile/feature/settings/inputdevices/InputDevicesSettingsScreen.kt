package com.pheremsicario.apexrgs.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.input.GamePadBindingActivity
import com.pheremsicario.apexrgs.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.pheremsicario.apexrgs.app.shared.input.InputBindingUpdater
import com.pheremsicario.apexrgs.app.shared.input.InputKey
import com.pheremsicario.apexrgs.app.shared.input.ShortcutBindingUpdater
import com.pheremsicario.apexrgs.app.shared.input.apexdevice.getApexInputDevice
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcut
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsList
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsPage
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsSwitch
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem

@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value

    ApexSettingsPage(modifier = modifier.fillMaxSize()) {
        EnabledDeviceCategory(state)
        val systems = GameSystem.all()
        val consoleTitles = systems.map { stringResource(it.titleResId) }
        ApexCardSettingsGroup {
            ApexSettingsList(
                title = { Text(stringResource(R.string.binding_system)) },
                subtitle = { Text(stringResource(R.string.binding_description)) },
                items = listOf(stringResource(R.string.binding_all_systems)) + consoleTitles,
                state =
                    indexPreferenceState(
                        R.string.pref_key_binding_system,
                        "all",
                        listOf("all") + systems.map { it.id.dbname },
                    ),
            )
        }
        state.bindings.forEach { (device, bindings) ->
            DeviceBindingCategory(device, bindings, viewModel)
        }
        if (state.bindings.values.none { it.system != null }) GeneralOptionsCategory(viewModel)
    }
}

@Composable
private fun DeviceBindingCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
    viewModel: InputDevicesSettingsViewModel,
) {
    val context = LocalContext.current
    val customizableKeys = device.getApexInputDevice().getCustomizableKeys()

    ApexCardSettingsGroup(title = { Text(text = device.name) }) {
        bindings.system?.let { system ->
            val title = stringResource(GameSystem.findById(system.dbname).titleResId)
            ApexSettingsMenuLink(
                title = { Text(stringResource(R.string.binding_reset_system, title)) },
                onClick = { viewModel.resetConsoleBindings(device, system) },
            )
        }
        customizableKeys.forEach { retroKey ->
            val inputKey = bindings.keys[retroKey] ?: InputKey(KeyEvent.KEYCODE_UNKNOWN)

            ApexSettingsMenuLink(
                title = { Text(text = retroKey.displayName(LocalContext.current)) },
                subtitle = { Text(text = inputKey.displayName()) },
                onClick = {
                    val intent =
                        Intent(context, GamePadBindingActivity::class.java).apply {
                            putExtra(InputBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(InputBindingUpdater.REQUEST_SYSTEM, bindings.system?.name)
                            putExtra(InputBindingUpdater.REQUEST_RETRO_KEY, retroKey.keyCode)
                        }
                    context.startActivity(intent)
                },
            )
        }

        if (bindings.system == null) {
            bindings.shortcuts.forEach {
                DeviceShortcutBinding(context, device, it)
            }
        }
    }
}

@Composable
private fun DeviceShortcutBinding(
    context: Context,
    device: InputDevice,
    shortcut: GameShortcut,
) {
    ApexSettingsMenuLink(
        title = { Text(text = shortcut.type.displayName()) },
        subtitle = {
            Text(
                text = if (shortcut.keys.isEmpty()) stringResource(R.string.binding_unassigned) else shortcut.name,
            )
        },
        onClick = {
            val intent =
                Intent(context, GamePadShortcutBindingActivity::class.java).apply {
                    putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
                    putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, shortcut.type.name)
                }
            context.startActivity(intent)
        },
    )
}

@Composable
private fun EnabledDeviceCategory(state: InputDevicesSettingsViewModel.State) {
    ApexCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_enabled)) }) {
        state.devices.forEach { device ->
            ApexSettingsSwitch(
                state = booleanPreferenceState(key = device.key, default = device.enabledByDefault),
                title = { Text(text = device.name) },
            )
        }
    }
}

@Composable
private fun GeneralOptionsCategory(viewModel: InputDevicesSettingsViewModel) {
    ApexCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_general)) }) {
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_bindings)) },
            onClick = { viewModel.resetAllBindings() },
        )
    }
}
