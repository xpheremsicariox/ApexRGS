package com.pheremsicario.apexrgs.app.shared.settings

/**
 * Play! (PS2) native crashes (SIGSEGV, no backtrace) were seen on a 4 GB
 * Moto G after output started. On small-RAM devices, or after a previous
 * native Play! crash, force the SPEED profile: 540p surface cap plus the
 * 1x internal-resolution / no-bilinear core defaults. Capable devices with
 * no crash history keep the player's chosen profile untouched.
 */
object Ps2SafeMode {
    // 4 GB phones report roughly 3.5-4.0 GiB usable; 6 GB phones report >5 GiB.
    const val SAFE_TOTAL_MEM_BYTES: Long = 4_831_838_208L

    fun shouldForceSpeed(
        totalMemBytes: Long,
        lowRamDevice: Boolean,
        previousNativeCrash: Boolean,
    ): Boolean {
        if (previousNativeCrash || lowRamDevice) return true
        return totalMemBytes in 1..SAFE_TOTAL_MEM_BYTES
    }

    fun cap(
        profile: PerformanceProfile,
        totalMemBytes: Long,
        lowRamDevice: Boolean,
        previousNativeCrash: Boolean,
    ): PerformanceProfile {
        return if (shouldForceSpeed(totalMemBytes, lowRamDevice, previousNativeCrash)) {
            PerformanceProfile.SPEED
        } else {
            profile
        }
    }
}
