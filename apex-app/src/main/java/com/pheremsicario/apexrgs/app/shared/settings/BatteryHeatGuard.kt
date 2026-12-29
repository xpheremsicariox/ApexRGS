package com.pheremsicario.apexrgs.app.shared.settings

/**
 * Phase 12: keep long sessions cool. Caps the resolved profile when the
 * device reports heat or battery saver, so the core does less work instead
 * of throttling mid-game. Player choices below the cap are untouched.
 * Thermal values mirror PowerManager.THERMAL_STATUS_* (API 29+).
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
    ): PerformanceProfile =
        when {
            thermalStatus >= THERMAL_SEVERE -> PerformanceProfile.SPEED
            thermalStatus >= THERMAL_MODERATE || powerSaveMode ->
                if (profile == PerformanceProfile.QUALITY || profile == PerformanceProfile.INHERIT) {
                    PerformanceProfile.BALANCED
                } else {
                    profile
                }
            else -> profile
        }
}
