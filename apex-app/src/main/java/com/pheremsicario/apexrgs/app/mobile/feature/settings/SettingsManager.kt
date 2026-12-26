package com.pheremsicario.apexrgs.app.mobile.feature.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.BatteryHeatGuard
import com.pheremsicario.apexrgs.app.shared.settings.GameVideoSettings
import com.pheremsicario.apexrgs.app.shared.settings.HDModeQuality
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.common.math.Fraction
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.storage.cache.CacheCleaner
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SettingsManager(
    private val context: Context,
    sharedPreferences: Lazy<SharedPreferences>,
) {
    private val sharedPreferences by lazy { sharedPreferences.get() }

    private fun getString(resId: Int) = context.getString(resId)

    suspend fun autoSave() = booleanPreference(R.string.pref_key_autosave, true)

    suspend fun hapticFeedbackMode() = stringPreference(R.string.pref_key_haptic_feedback_mode, "press")

    suspend fun lowLatencyAudio() = booleanPreference(R.string.pref_key_low_latency_audio, false)

    suspend fun gameVideoSettings(
        system: SystemID,
        gameId: String? = null,
    ) = withContext(Dispatchers.IO) {
        val prefs = sharedPreferences
        val hdEnabled = prefs.getBoolean(getString(R.string.pref_key_hd_mode), false)
        GameVideoSettings(
            batterySaver = prefs.getBoolean(getString(R.string.pref_key_battery_saver), false),
            profile =
                BatteryHeatGuard.cap(
                    PerformanceProfile.resolveForGame(
                        gameId?.let {
                            prefs.getString(PerformanceProfile.gamePreferenceKey(system, it), null)
                        },
                        prefs.getString(PerformanceProfile.preferenceKey(system), null),
                        prefs.getBoolean(getString(R.string.pref_key_performance_mode), false),
                    ),
                    thermalStatus(),
                    powerSaveMode(),
                ),
            screenFilter = prefs.getString(getString(R.string.pref_key_shader_filter), "auto") ?: "auto",
            hdQuality =
                if (hdEnabled) {
                    HDModeQuality.parse(prefs.getInt(getString(R.string.pref_key_hd_mode_quality), 1))
                } else {
                    null
                },
            immersiveMode = prefs.getBoolean(getString(R.string.pref_key_enable_immersive_mode), false),
        )
    }

    private fun powerManager() = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private fun thermalStatus(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) powerManager()?.currentThermalStatus ?: 0 else 0

    private fun powerSaveMode(): Boolean = powerManager()?.isPowerSaveMode ?: false

    suspend fun gameSize() = stringPreference(R.string.pref_key_game_size, "100")

    suspend fun viewportAlignment() = stringPreference(R.string.pref_key_viewport_alignment, "center")

    suspend fun tiltSensitivity() = floatPreference(R.string.pref_key_tilt_sensitivity_index, 10, 6)

    suspend fun autoSaveSync() = booleanPreference(R.string.pref_key_save_sync_auto, false)

    suspend fun syncSaves() = booleanPreference(R.string.pref_key_save_sync_enable, true)

    suspend fun syncStatesCores() = stringSetPreference(R.string.pref_key_save_sync_cores, setOf())

    suspend fun enableRumble() = booleanPreference(R.string.pref_key_enable_rumble, false)

    suspend fun enableDeviceRumble() = booleanPreference(R.string.pref_key_enable_device_rumble, false)

    /** 0-100, read synchronously by the rumble output on every event. */
    fun vibrationStrengthValue(): Int = sharedPreferences.getInt("apex_vibration_strength", 100).coerceIn(0, 100)

    suspend fun cacheSizeBytes() =
        stringPreference(
            R.string.pref_key_max_cache_size,
            CacheCleaner.getDefaultCacheLimit().toString(),
        )

    suspend fun allowDirectGameLoad() = booleanPreference(R.string.pref_key_allow_direct_game_load, true)

    private suspend fun booleanPreference(
        keyId: Int,
        default: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            sharedPreferences.getBoolean(getString(keyId), default)
        }

    private suspend fun stringPreference(
        keyId: Int,
        default: String,
    ): String =
        withContext(Dispatchers.IO) {
            sharedPreferences.getString(getString(keyId), default) ?: default
        }

    private suspend fun stringSetPreference(
        keyId: Int,
        default: Set<String>,
    ): Set<String> =
        withContext(Dispatchers.IO) {
            sharedPreferences.getStringSet(getString(keyId), default) ?: default
        }

    private suspend fun floatPreference(
        keyId: Int,
        denominator: Int,
        defaultNumerator: Int,
    ): Float =
        withContext(Dispatchers.IO) {
            val numerator = sharedPreferences.getInt(getString(keyId), defaultNumerator)
            Fraction(numerator, denominator).floatValue
        }
}
