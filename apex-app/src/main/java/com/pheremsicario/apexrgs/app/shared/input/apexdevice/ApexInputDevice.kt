package com.pheremsicario.apexrgs.app.shared.input.apexdevice

import android.content.Context
import android.view.InputDevice
import com.pheremsicario.apexrgs.app.shared.input.InputKey
import com.pheremsicario.apexrgs.app.shared.input.RetroKey
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcutType

interface ApexInputDevice {
    fun getCustomizableKeys(): List<RetroKey>

    fun getDefaultBindings(): Map<InputKey, RetroKey>

    fun isSupported(): Boolean

    fun isEnabledByDefault(appContext: Context): Boolean

    fun getSupportedShortcuts(): List<GameShortcutType>
}

fun InputDevice?.getApexInputDevice(): ApexInputDevice {
    return when {
        this == null -> ApexInputDeviceUnknown
        (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD -> ApexInputDeviceGamePad(this)
        (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD -> ApexInputDeviceKeyboard(this)
        else -> ApexInputDeviceUnknown
    }
}
