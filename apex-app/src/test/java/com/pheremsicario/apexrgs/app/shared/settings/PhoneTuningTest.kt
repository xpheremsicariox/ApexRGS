package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneTuningTest {
    private val phone = PhoneHardware(8192, 8, 0x30002, lowRam = false, is64Bit = true)

    @Test
    fun everySystemUsesItsOwnGameKeyAndPreservesExistingPs2Choices() {
        for (system in SystemID.entries) {
            val key = PerformanceProfile.forGameKey(system, "disc|file:///Game 1.iso")
            assertNotEquals(PerformanceProfile.preferenceKey(system), key)
            assertNotEquals(key, PerformanceProfile.forGameKey(system, "disc|file:///Game-1.iso"))
            assertNotEquals(key, PerformanceProfile.forGameKey(system, "disc|file:///game 1.iso"))
        }
        val disc = "ps2_disc|content://games/PS2/Disc.iso"
        assertEquals(Ps2Graphics.Keys(disc).profile, PerformanceProfile.forGameKey(SystemID.PS2_DISC, disc))
    }

    @Test
    fun speedWindowIgnoresShortStallsAndResetsOnFastForward() {
        val window = GameSpeedWindow()
        listOf(99, 100, 50, 100).forEach { window.record(it, false) }
        assertNull(window.median())
        window.record(100, false)
        assertEquals(100, window.median())
        assertEquals(PerformanceProfile.QUALITY, phone.forGame(SystemID.PSP, window.median()))
        repeat(3) { window.record(90, false) }
        assertEquals(PerformanceProfile.BALANCED, phone.forGame(SystemID.PSP, window.median()))
        window.record(100, true)
        assertNull(window.median())
        repeat(5) { window.record(75, false) }
        assertEquals(PerformanceProfile.SPEED, phone.forGame(SystemID.PSP, window.median()))
        window.record(null, false)
        assertNull(window.median())
    }

    @Test
    fun speedCanOnlyReduceTheHardwareRecommendation() {
        for (system in SystemID.entries) {
            assertEquals(PhoneTuning.HIGH.profile(system), phone.forGame(system, null))
            assertEquals(PhoneTuning.HIGH.profile(system), phone.forGame(system, 95))
            assertEquals(PerformanceProfile.SPEED, phone.forGame(system, 84))
        }
        assertEquals(PerformanceProfile.SPEED, phone.copy(lowRam = true).forGame(SystemID.PS2_DISC, 90))
    }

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
