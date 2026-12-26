package com.pheremsicario.apexrgs.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.input.inputclass.getInputClass
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcutType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class ShortcutBindingUpdater(private val inputDeviceManager: InputDeviceManager, intent: Intent) {
    val extras = parseExtras(intent)

    private var firstKeyCodeInCombo: Int? = null

    fun getTitle(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_title, extras.shortcutType.displayName())
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_description, extras.device.name)
    }

    private var saving = false

    fun handleKeyEvent(
        event: KeyEvent,
        scope: CoroutineScope,
        onSaved: () -> Unit,
    ): Boolean {
        val device = event.device ?: return false
        if (device.id != extras.device.id) return false
        if (InputKey(event.keyCode) !in device.getInputClass().getInputKeys()) return false
        if (saving || event.action != KeyEvent.ACTION_UP || event.isCanceled) return true
        val key = InputKey(event.keyCode)
        val first = firstKeyCodeInCombo
        if (first == null) {
            firstKeyCodeInCombo = key.keyCode
            return true
        }
        if (first == key.keyCode) return true
        saving = true
        scope.launch {
            inputDeviceManager.updateShortcutBinding(device, extras.shortcutType, InputKey(first) to key)
            onSaved()
        }
        return true
    }

    private fun parseExtras(intent: Intent): IntentExtras {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        val shortcutType =
            intent.extras?.getString(REQUEST_SHORTCUT_TYPE)
                ?: throw IllegalArgumentException("REQUEST_SHORTCUT_TYPE has not been passed")

        return IntentExtras(device, GameShortcutType.valueOf(shortcutType))
    }

    data class IntentExtras(val device: InputDevice, val shortcutType: GameShortcutType)

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_SHORTCUT_TYPE = "REQUEST_SHORTCUT_TYPE"
    }
}
