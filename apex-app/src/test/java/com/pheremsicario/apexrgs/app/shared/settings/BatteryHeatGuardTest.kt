package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryHeatGuardTest {
    @Test fun userChoiceAlwaysWins() {
        for (profile in PerformanceProfile.entries) {
            assertEquals(profile, BatteryHeatGuard.cap(profile, 0, false))
            // Heat and Android power-save never silently force Speed.
            assertEquals(profile, BatteryHeatGuard.cap(profile, 3, false))
            assertEquals(profile, BatteryHeatGuard.cap(profile, 4, true))
            assertEquals(profile, BatteryHeatGuard.cap(profile, 2, true))
        }
    }
}
