package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps2SafeModeTest {
    private val fourGb = 3_800_000_000L
    private val eightGb = 7_600_000_000L

    @Test fun smallRamForcesSpeed() {
        assertTrue(Ps2SafeMode.shouldForceSpeed(fourGb, false, false))
        assertEquals(
            PerformanceProfile.SPEED,
            Ps2SafeMode.cap(PerformanceProfile.QUALITY, fourGb, false, false),
        )
    }

    @Test fun capableDeviceKeepsChoice() {
        assertFalse(Ps2SafeMode.shouldForceSpeed(eightGb, false, false))
        assertEquals(
            PerformanceProfile.QUALITY,
            Ps2SafeMode.cap(PerformanceProfile.QUALITY, eightGb, false, false),
        )
    }

    @Test fun previousCrashOrLowRamForcesSpeed() {
        assertTrue(Ps2SafeMode.shouldForceSpeed(eightGb, false, true))
        assertTrue(Ps2SafeMode.shouldForceSpeed(eightGb, true, false))
    }

    @Test fun unknownMemoryDoesNotForce() {
        assertFalse(Ps2SafeMode.shouldForceSpeed(0L, false, false))
    }
}
