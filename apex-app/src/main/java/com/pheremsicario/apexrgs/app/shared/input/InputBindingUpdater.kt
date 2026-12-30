package com.pheremsicario.apexrgs.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.input.inputclass.getInputClass
import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class InputBindingUpdater(private val inputDeviceManager: InputDeviceManager, intent: Intent) {
    val extras = parseExtras(intent)
    private val requestedSystem = intent.getStringExtra(REQUEST_SYSTEM)
    private val system = SystemID.entries.firstOrNull { it.name == requestedSystem }

    fun getTitle(context: Context): String {
        val keyName = InputKey(extras.retroKey).displayName()
        return context.getString(R.string.gamepad_binding_update_title, keyName)
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.gamepad_binding_update_description, extras.device.name)
    }

    private var saving = false

    fun handleKeyEvent(
        event: KeyEvent,
        scope: CoroutineScope,
        onSaved: () -> Unit,
    ): Boolean {
        // Never turn an obsolete system binding into a global binding.
        if (requestedSystem != null && system == null) {
            onSaved()
            return true
        }
        val device = event.device ?: return false
        if (device.id != extras.device.id) return false
        if (InputKey(event.keyCode) !in device.getInputClass().getInputKeys()) return false
        if (saving || event.action != KeyEvent.ACTION_UP || event.isCanceled) return true
        val key = InputKey(event.keyCode)
        saving = true
        scope.launch {
            inputDeviceManager.updateBinding(device, RetroKey(extras.retroKey), key, system)
            onSaved()
        }
        return true
    }

    private fun parseExtras(intent: Intent): IntentExtras {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        val retroKey =
            intent.extras?.getInt(REQUEST_RETRO_KEY)
                ?: throw IllegalArgumentException("REQUEST_RETRO_KEY has not been passed")

        return IntentExtras(device, retroKey)
    }

    data class IntentExtras(val device: InputDevice, val retroKey: Int)

    companion object {
        const val REQUEST_SYSTEM = "REQUEST_SYSTEM"
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_RETRO_KEY = "REQUEST_RETRO_KEY"
    }
}
