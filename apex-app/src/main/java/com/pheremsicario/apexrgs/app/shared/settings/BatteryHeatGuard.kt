package com.pheremsicario.apexrgs.app.shared.settings

/**
 * Heat protection for long sessions. Thermal values mirror
 * PowerManager.THERMAL_STATUS_* (API 29+).
 *
 * The player's preset choice always wins: battery saver and heat
 * never silently force Speed or any other profile. Saving battery
 * is the explicit Battery preset / global battery-saver switch,
 * labelled as such. Only the in-session surface may shrink when
 * the phone is genuinely hot, which cannot crash a game.
 */
object BatteryHeatGuard {
    const val THERMAL_MODERATE = 2
    const val THERMAL_SEVERE = 3

    // Keep the lighter surface through LIGHT to avoid bouncing at the MODERATE boundary.
    fun reduceSurface(
        status: Int,
        wasReduced: Boolean,
    ): Boolean = status >= THERMAL_MODERATE || (wasReduced && status > 0)

    fun cap(
        profile: PerformanceProfile,
        thermalStatus: Int,
        powerSaveMode: Boolean,
    ): PerformanceProfile = profile
}
