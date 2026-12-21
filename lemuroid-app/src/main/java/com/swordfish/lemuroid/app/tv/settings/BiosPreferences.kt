package com.swordfish.lemuroid.app.tv.settings

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.bios.Ps3FirmwareStatus

class BiosPreferences(private val biosManager: BiosManager) {
    fun addBiosPreferences(preferenceScreen: PreferenceScreen) {
        val context = preferenceScreen.context
        val (installedBios, notInstalledBios, ps3Status) = biosManager.getBiosInfo()
        val firmware = Preference(context)
        firmware.title = context.getString(R.string.firmware_ps3)
        firmware.isIconSpaceReserved = false
        firmware.isSelectable = false
        firmware.summary =
            context.getString(
                when (ps3Status) {
                    Ps3FirmwareStatus.MISSING -> R.string.firmware_tv_missing
                    Ps3FirmwareStatus.STAGED -> R.string.firmware_staged
                    Ps3FirmwareStatus.INSTALLED -> R.string.firmware_installed
                },
            )
        preferenceScreen.addPreference(firmware)

        val detectedBios = createCategory(context, context.getString(R.string.settings_bios_category_detected))
        preferenceScreen.addPreference(detectedBios)
        detectedBios.isVisible = installedBios.isNotEmpty()

        val notDetectedBios = createCategory(context, context.getString(R.string.settings_bios_category_not_detected))
        preferenceScreen.addPreference(notDetectedBios)
        notDetectedBios.isVisible = notInstalledBios.isNotEmpty()

        installedBios.forEach {
            val preference = createBiosPreference(preferenceScreen.context, it)
            preference.isEnabled = true
            detectedBios.addPreference(preference)
        }

        notInstalledBios.forEach {
            val preference = createBiosPreference(preferenceScreen.context, it)
            preference.isEnabled = false
            notDetectedBios.addPreference(preference)
        }
    }

    private fun createBiosPreference(
        context: Context,
        bios: Bios,
    ): Preference {
        val preference = Preference(context)
        preference.title = bios.description
        preference.summary = bios.displayName()
        preference.isIconSpaceReserved = false
        return preference
    }

    private fun createCategory(
        context: Context,
        title: String,
    ): PreferenceCategory {
        val category = PreferenceCategory(context)
        category.title = title
        category.isIconSpaceReserved = false
        return category
    }
}
