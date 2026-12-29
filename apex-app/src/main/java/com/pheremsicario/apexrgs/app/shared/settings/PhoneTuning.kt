package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.library.SystemID

/** Hardware hints only. These are starting profiles, not a benchmark of individual games. */
data class PhoneHardware(
    val ramMiB: Long,
    val cores: Int,
    val gles: Int,
    val lowRam: Boolean,
    val is64Bit: Boolean,
) {
    fun recommendation(): PhoneTuning =
        when {
            lowRam || ramMiB < 3072 || cores < 4 || gles < 0x30000 || !is64Bit -> PhoneTuning.LIGHT
            ramMiB >= 7168 && cores >= 8 && gles >= 0x30002 -> PhoneTuning.HIGH
            else -> PhoneTuning.STANDARD
        }
}

/** One reversible fallback, shared by the launcher and the separate game process. */
enum class PhoneTuning(val key: String) {
    LIGHT("light"),
    STANDARD("standard"),
    HIGH("high"),
    ;

    fun profile(system: SystemID): PerformanceProfile =
        when (system) {
            // CPU count and GLES support alone cannot establish sustained 2x performance.
            SystemID.PS2_DISC, SystemID.GAMECUBE, SystemID.NINTENDO_3DS ->
                if (this == HIGH) PerformanceProfile.BALANCED else PerformanceProfile.SPEED
            SystemID.PSP, SystemID.DREAMCAST, SystemID.N64, SystemID.PSX, SystemID.NDS ->
                when (this) {
                    LIGHT -> PerformanceProfile.SPEED
                    STANDARD -> PerformanceProfile.BALANCED
                    HIGH -> PerformanceProfile.QUALITY
                }
            SystemID.DOS, SystemID.FBNEO, SystemID.MAME2003PLUS ->
                if (this == LIGHT) PerformanceProfile.SPEED else PerformanceProfile.BALANCED
            else -> if (this == LIGHT) PerformanceProfile.BALANCED else PerformanceProfile.QUALITY
        }

    companion object {
        const val PREFERENCE = "phone_performance_recommendations"
        const val ASK = "ask"
        const val OFF = "off"
        val choices = listOf(ASK, OFF) + entries.map { it.key }

        fun fromKey(key: String?): PhoneTuning? = entries.find { it.key == key }
    }
}
