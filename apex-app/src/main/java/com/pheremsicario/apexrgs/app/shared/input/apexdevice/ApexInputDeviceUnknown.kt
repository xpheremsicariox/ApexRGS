package com.pheremsicario.apexrgs.app.shared.input.apexdevice

import android.content.Context
import com.pheremsicario.apexrgs.app.shared.input.InputKey
import com.pheremsicario.apexrgs.app.shared.input.RetroKey
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcutType

object ApexInputDeviceUnknown : ApexInputDevice {
    override fun getDefaultBindings(): Map<InputKey, RetroKey> = emptyMap()

    override fun isSupported(): Boolean = false

    override fun isEnabledByDefault(appContext: Context): Boolean = false

    override fun getSupportedShortcuts(): List<GameShortcutType> = emptyList()

    override fun getCustomizableKeys(): List<RetroKey> = emptyList()
}
