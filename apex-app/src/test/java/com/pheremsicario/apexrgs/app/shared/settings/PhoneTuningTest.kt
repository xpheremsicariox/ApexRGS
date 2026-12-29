package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneTuningTest {
    private val phone = PhoneHardware(8192, 8, 0x30002, lowRam = false, is64Bit = true)

    @Test
    fun constrainedHardwareWinsOverHighRamOrCoreCounts() {
        assertEquals(PhoneTuning.HIGH, phone.recommendation())
        assertEquals(PhoneTuning.STANDARD, phone.copy(ramMiB = 6144).recommendation())
        assertEquals(PhoneTuning.STANDARD, phone.copy(gles = 0x30000).recommendation())
        assertEquals(PhoneTuning.LIGHT, phone.copy(cores = 2).recommendation())
        assertEquals(PhoneTuning.LIGHT, phone.copy(lowRam = true).recommendation())
        assertEquals(PhoneTuning.LIGHT, phone.copy(gles = 0x20000).recommendation())
        assertEquals(PhoneTuning.LIGHT, phone.copy(is64Bit = false).recommendation())
        assertEquals(PhoneTuning.LIGHT, phone.copy(ramMiB = 2500).recommendation())
    }

    @Test
    fun everySystemGetsAnApplicableProfileAndExplicitChoicesAlwaysWin() {
        for (tier in PhoneTuning.entries) {
            assertEquals(tier, PhoneTuning.fromKey(tier.key))
            for (id in SystemID.entries) {
                val suggested = tier.profile(id)
                assertNotEquals(PerformanceProfile.INHERIT, suggested)

                fun resolve(
                    game: String?,
                    console: String?,
                ) = PerformanceProfile.resolveForGame(game, console, false, recommendation = suggested)
                assertEquals(suggested, resolve(null, null))
                assertEquals(suggested, resolve("inherit", "inherit"))
                assertEquals(PerformanceProfile.BALANCED, resolve(null, "balanced"))
                assertEquals(PerformanceProfile.QUALITY, resolve("quality", "speed"))
            }
        }
    }

    @Test
    fun systemLoadAndPowerLimitsAffectTheResult() {
        assertEquals(PerformanceProfile.SPEED, PhoneTuning.STANDARD.profile(SystemID.PS2_DISC))
        assertEquals(PerformanceProfile.BALANCED, PhoneTuning.STANDARD.profile(SystemID.N64))
        assertEquals(PerformanceProfile.QUALITY, PhoneTuning.STANDARD.profile(SystemID.GBA))
        assertEquals(PerformanceProfile.BALANCED, PhoneTuning.HIGH.profile(SystemID.GAMECUBE))
        val quality = PhoneTuning.HIGH.profile(SystemID.PSP)
        assertEquals(
            PerformanceProfile.BALANCED,
            PerformanceProfile.resolveForGame(null, null, true, recommendation = quality),
        )
        assertEquals(PerformanceProfile.SPEED, PerformanceProfile.resolveForGame(null, null, false, true, quality))
        assertEquals(PerformanceProfile.SPEED, BatteryHeatGuard.cap(quality, BatteryHeatGuard.THERMAL_SEVERE, false))
    }

    @Test
    fun disabledOrInvalidChoiceRetainsPreviousBehavior() {
        for (key in listOf(null, PhoneTuning.ASK, PhoneTuning.OFF, "unknown")) {
            val tuning = PhoneTuning.fromKey(key)
            assertNull(tuning)
            assertEquals(
                PerformanceProfile.INHERIT,
                PerformanceProfile.resolveForGame(null, null, false, recommendation = tuning?.profile(SystemID.PSP)),
            )
        }
    }
}
