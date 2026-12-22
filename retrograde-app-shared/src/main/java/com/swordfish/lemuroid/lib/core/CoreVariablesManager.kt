package com.swordfish.lemuroid.lib.core

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.InvalidParameterException

class CoreVariablesManager(private val sharedPreferences: Lazy<SharedPreferences>) {
    suspend fun getOptionsForCore(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): List<CoreVariable> {
        val defaultMap = convertCoreVariablesToMap(systemCoreConfig.defaultSettings)
        val custom = convertCoreVariablesToMap(retrieveCustomCoreVariables(systemID, systemCoreConfig))
        // PPSSPP uses the same number for a fixed skip and the automatic limit. A saved
        // choice in either field must not accidentally enable fixed skipping from the preset.
        val defaults =
            if (systemCoreConfig.coreID == CoreID.PPSSPP &&
                PSP_AUTO in defaultMap && PSP_SKIP in defaultMap &&
                (PSP_AUTO in custom || PSP_SKIP in custom)
            ) {
                defaultMap + mapOf(PSP_AUTO to "disabled", PSP_SKIP to "disabled")
            } else {
                defaultMap
            }
        val options = defaults + custom
        if (systemCoreConfig.coreID == CoreID.DOLPHIN) {
            val raw = options[DOLPHIN_SCALE].orEmpty().trim()
            val scale = raw.removePrefix("x").takeWhile { it.isDigit() }.toIntOrNull()
            // Migrate old display-label values and reject invalid or excessively large render targets.
            return convertMapToCoreVariables(options + (DOLPHIN_SCALE to (scale?.coerceIn(1, 3) ?: 1).toString()))
        }
        return convertMapToCoreVariables(options)
    }

    private fun convertMapToCoreVariables(variablesMap: Map<String, String>): List<CoreVariable> {
        return variablesMap.entries.map { CoreVariable(it.key, it.value) }
    }

    private fun convertCoreVariablesToMap(coreVariables: List<CoreVariable>): Map<String, String> {
        return coreVariables.associate { it.key to it.value }
    }

    private suspend fun retrieveCustomCoreVariables(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): List<CoreVariable> =
        withContext(Dispatchers.IO) {
            val exposedKeys = systemCoreConfig.exposedSettings
            val exposedAdvancedKeys = systemCoreConfig.exposedAdvancedSettings

            val requestedKeys =
                (exposedKeys + exposedAdvancedKeys).map { it.key }
                    .map { computeSharedPreferenceKey(it, systemID.dbname) }

            sharedPreferences.get().all.filter { it.key in requestedKeys }
                .map { (key, value) ->
                    val result =
                        when (value!!) {
                            is Boolean -> if (value as Boolean) "enabled" else "disabled"
                            is String -> value as String
                            else -> throw InvalidParameterException("Invalid setting in SharedPreferences")
                        }
                    CoreVariable(computeOriginalKey(key, systemID.dbname), result)
                }
        }

    companion object {
        private const val DOLPHIN_SCALE = "dolphin_efb_scale"
        private const val PSP_AUTO = "ppsspp_auto_frameskip"
        private const val PSP_SKIP = "ppsspp_frameskip"
        private const val RETRO_OPTION_PREFIX = "cv"

        fun computeSharedPreferenceKey(
            retroVariableName: String,
            systemID: String,
        ): String {
            return "${computeSharedPreferencesPrefix(systemID)}$retroVariableName"
        }

        fun computeOriginalKey(
            sharedPreferencesKey: String,
            systemID: String,
        ): String {
            return sharedPreferencesKey.replace(computeSharedPreferencesPrefix(systemID), "")
        }

        private fun computeSharedPreferencesPrefix(systemID: String): String {
            return "${RETRO_OPTION_PREFIX}_${systemID}_"
        }
    }
}
