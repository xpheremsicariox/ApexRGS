package com.pheremsicario.apexrgs.app.mobile.feature.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.BatteryHeatGuard
import com.pheremsicario.apexrgs.app.shared.settings.GameVideoSettings
import com.pheremsicario.apexrgs.app.shared.settings.HDModeQuality
import com.pheremsicario.apexrgs.app.shared.settings.HardwareScanner
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.PhoneTuning
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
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
        lowRam: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val prefs = sharedPreferences
        val hdEnabled = prefs.getBoolean(getString(R.string.pref_key_hd_mode), false)
        val ps2 = system == SystemID.PS2_DISC
        val keys = if (ps2 && gameId != null) Ps2Graphics.Keys(gameId) else null
        val gameProfile =
            gameId?.let {
                prefs.getString(keys?.profile ?: PerformanceProfile.forGameKey(system, it), null)
            }
        val systemProfile = prefs.getString(PerformanceProfile.preferenceKey(system), null)
        val tuningPref = prefs.getString(PhoneTuning.PREFERENCE, null)
        val tuning = PhoneTuning.fromKey(tuningPref)
        val thermal = thermalStatus()
        val powerSave = powerSaveMode()
        // Custom keeps its base preset for surface derivation; the
        // materialized rows themselves launch exactly as saved.
        val presetBase = keys?.let { prefs.getString(it.presetBase, null) }
        val surfaceKey =
            if (ps2) Ps2Graphics.surfaceProfileKey(gameProfile, presetBase) else gameProfile
        // Auto follows the detected hardware tier unless the player
        // pinned a tuning tier or turned recommendations off. The
        // scan is cached; PS2 Auto is capped at Balanced.
        // One cached scan per launch: Auto recommendation and the
        // deterministic renderer resolution read the same facts, so
        // the same game and settings resolve the same way every day.
        val scan = runCatching { HardwareScanner.get(context, prefs) }.getOrNull()
        val recommendation =
            tuning?.profile(system)
                ?: if (tuningPref == PhoneTuning.OFF) {
                    null
                } else {
                    scan?.autoProfile(system)
                }
        val profile =
            PerformanceProfile.resolveForGame(
                if (surfaceKey == Ps2Graphics.BATTERY) "speed" else surfaceKey,
                systemProfile,
                prefs.getBoolean(getString(R.string.pref_key_performance_mode), false),
                // Never force Speed for low-RAM either: Auto's
                // internal recommendation already accounts for it.
                lowEndDefault = false,
                recommendation = recommendation,
            )
        // Only the player's own Battery preset (or Custom based
        // on it) is the saver overlay. Android power-save mode
        // and heat never silently change the chosen preset.
        val ps2Saver = ps2 && surfaceKey == Ps2Graphics.BATTERY
        val globalSaver = prefs.getBoolean(getString(R.string.pref_key_battery_saver), false)
        GameVideoSettings(
            batterySaver = ps2Saver || globalSaver,
            batterySaverSource =
                when {
                    ps2Saver && globalSaver -> "battery-preset+global-switch"
                    ps2Saver -> "battery-preset"
                    globalSaver -> "global-switch"
                    else -> null
                },
            profile = BatteryHeatGuard.cap(profile, thermal, powerSave),
            ps2Graphics =
                if (ps2) {
                    // Games from before presets materialized keep
                    // their exact old launch outcome in memory; the
                    // stored rows are not overwritten on upgrade.
                    val legacy = presetBase == null
                    Ps2Graphics(
                        keys?.let {
                            val saved = prefs.getString(it.scale, null)
                            if (legacy) Ps2Graphics.legacyScale(gameProfile, saved) else saved
                        },
                        adaptiveOutput = keys?.let { prefs.getBoolean(it.adaptiveOutput, true) } ?: true,
                        aspectRatio = keys?.let { prefs.getString(it.aspectRatio, null) },
                        deinterlacing = keys?.let { prefs.getString(it.deinterlacing, null) },
                        textureFiltering = keys?.let { prefs.getString(it.textureFiltering, null) },
                        trilinearFiltering = keys?.let { prefs.getString(it.trilinearFiltering, null) },
                        blendingAccuracy = keys?.let { prefs.getString(it.blendingAccuracy, null) },
                        anisotropicFiltering =
                            keys?.let {
                                val saved = prefs.getString(it.anisotropicFiltering, null)
                                if (legacy) {
                                    Ps2Graphics.legacyAnisotropic(gameProfile, saved)
                                } else {
                                    saved
                                }
                            },
                        fxaa = keys?.let { prefs.getBoolean(it.fxaa, false) } ?: false,
                        dithering = keys?.let { prefs.getString(it.dithering, null) },
                        mipmapping = keys?.let { prefs.getBoolean(it.mipmapping, true) } ?: true,
                        // Clock Speed (CPU): this game's saved row
                        // wins; with no per-game row the global PS2
                        // default applies. A preset tap writes the
                        // per-game row, so presets stay explicit.
                        eeCycleRate =
                            keys?.let {
                                prefs.getString(it.eeCycleRate, null)
                                    ?: prefs.getString(Ps2Graphics.GLOBAL_CLOCK_KEY, null)
                            },
                        eeCycleSkip = keys?.let { prefs.getString(it.eeCycleSkip, null) },
                        mtvu = keys?.let { prefs.getBoolean(it.mtvu, true) } ?: true,
                        instantVu1 = keys?.let { prefs.getBoolean(it.instantVu1, true) } ?: true,
                        hwDownloadMode = keys?.let { prefs.getString(it.hwDownloadMode, null) },
                        frameCap = keys?.let { prefs.getString(it.frameCap, null) },
                        audioBuffer = keys?.let { prefs.getString(it.audioBuffer, null) },
                        rendererChoice = keys?.let { prefs.getString(it.renderer, null) },
                        swThreads = keys?.let { prefs.getString(it.swThreads, null) },
                        showFps = keys?.let { prefs.getBoolean(it.showFps, false) } ?: false,
                        fastBoot = keys?.let { prefs.getBoolean(it.fastBoot, true) } ?: true,
                        gpuRenderer = scan?.gpuRenderer,
                        vulkanDevice = scan?.vulkanDevice ?: false,
                    )
                } else {
                    null
                },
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
