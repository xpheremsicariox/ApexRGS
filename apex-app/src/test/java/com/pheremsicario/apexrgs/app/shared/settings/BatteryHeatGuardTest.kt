package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryHeatGuardTest {
    @Test fun coolDeviceKeepsChoice() {
        assertEquals(PerformanceProfile.QUALITY, BatteryHeatGuard.cap(PerformanceProfile.QUALITY, 0, false))
    }

    @Test fun severeHeatForcesSpeed() {
        assertEquals(PerformanceProfile.SPEED, BatteryHeatGuard.cap(PerformanceProfile.QUALITY, 3, false))
        assertEquals(PerformanceProfile.SPEED, BatteryHeatGuard.cap(PerformanceProfile.BALANCED, 4, false))
    }

    @Test fun moderateHeatAndBatterySaverCapAtBalanced() {
        assertEquals(PerformanceProfile.BALANCED, BatteryHeatGuard.cap(PerformanceProfile.QUALITY, 2, false))
        assertEquals(PerformanceProfile.BALANCED, BatteryHeatGuard.cap(PerformanceProfile.INHERIT, 0, true))
        assertEquals(PerformanceProfile.SPEED, BatteryHeatGuard.cap(PerformanceProfile.SPEED, 2, true))
    }
}
