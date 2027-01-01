package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcsxRearmedOptionsTest {
    @Test
    fun restartRequiredSetCoversReloadOnlyOptions() {
        for (
        key in
        listOf(
            "pcsx_rearmed_bios",
            "pcsx_rearmed_region",
            "pcsx_rearmed_drc",
            "pcsx_rearmed_memcard1",
            "pcsx_rearmed_memcard2",
            "pcsx_rearmed_async_cd",
            "pcsx_rearmed_show_bios_bootlogo",
            "pcsx_rearmed_neon_enhancement_enable",
            "pcsx_rearmed_multitap",
            "pcsx_rearmed_multitap1",
        )
        ) {
            assertTrue(key, PcsxRearmedOptions.isRestartRequired(key))
        }
        for (
        key in
        listOf(
            "pcsx_rearmed_frameskip",
            "pcsx_rearmed_frameskip_type",
            "pcsx_rearmed_dithering",
            "pcsx_rearmed_psxclock",
            "pcsx_rearmed_vibration",
        )
        ) {
            assertFalse(key, PcsxRearmedOptions.isRestartRequired(key))
        }
    }

    @Test
    fun bothFrameskipKeySpellingsAreCurated() {
        assertTrue(PcsxRearmedOptions.isFrameskipKey("pcsx_rearmed_frameskip"))
        assertTrue(PcsxRearmedOptions.isFrameskipKey("pcsx_rearmed_frameskip_type"))
        assertTrue(PcsxRearmedOptions.isFrameskipKey("pcsx_rearmed_frameskip_threshold"))
        assertEquals("Frameskip", PcsxRearmedOptions.curatedTitle("pcsx_rearmed_frameskip"))
        assertEquals("Frameskip", PcsxRearmedOptions.curatedTitle("pcsx_rearmed_frameskip_type"))
        assertTrue(PcsxRearmedOptions.helpText("pcsx_rearmed_frameskip_type") != null)
    }

    @Test
    fun sanitizeKeepsExplicitDrcDisabledAndDropsInvalidKnownValues() {
        // A saved explicit DRC=disabled is indistinguishable from a
        // default persisted by the old options screen, so it is
        // respected, never silently flipped.
        val clean =
            PcsxRearmedOptions.sanitize(
                mapOf(
                    "pcsx_rearmed_drc" to "disabled",
                    "pcsx_rearmed_bios" to "banana",
                    "pcsx_rearmed_region" to "PAL",
                    "pcsx_rearmed_psxclock" to "999",
                    "pcsx_rearmed_frameskip" to "2",
                    "pcsx_rearmed_spu_reverb" to "enabled",
                ),
                defaults = mapOf("pcsx_rearmed_bios" to "auto"),
            )
        assertEquals("disabled", clean["pcsx_rearmed_drc"])
        assertEquals("auto", clean["pcsx_rearmed_bios"])
        assertEquals("PAL", clean["pcsx_rearmed_region"])
        assertNull(clean["pcsx_rearmed_psxclock"])
        assertEquals("2", clean["pcsx_rearmed_frameskip"])
        // Unknown extra keys pass through so menu changes survive.
        assertEquals("enabled", clean["pcsx_rearmed_spu_reverb"])
    }

    @Test
    fun profileDefaultsFilterToAdvertisedVariables() {
        val advertised =
            mapOf(
                "pcsx_rearmed_drc" to listOf("enabled", "disabled"),
                "pcsx_rearmed_psxclock" to listOf("40", "57", "70"),
                "pcsx_rearmed_neon_enhancement_enable" to listOf("enabled", "disabled"),
            )
        val speed =
            PcsxRearmedOptions
                .profileDefaults(PcsxRearmedOptions.Profile.SPEED, advertised)
                .associate { it.key to it.value }
        assertEquals("enabled", speed["pcsx_rearmed_drc"])
        // Numeric-only core: stock 57, never an overclock.
        assertEquals("57", speed["pcsx_rearmed_psxclock"])
        assertEquals("disabled", speed["pcsx_rearmed_neon_enhancement_enable"])
        // Not advertised: not pushed.
        assertNull(speed["pcsx_rearmed_dithering"])
        assertNull(speed["pcsx_rearmed_frameskip_type"])
    }

    @Test
    fun psxClockAcceptedSetIsAutoPlus30To100AndProfilesNeverOverclock() {
        // docs.libretro.com/library/pcsx_rearmed: Auto | 30..100.
        for (value in listOf("auto", "30", "57", "100")) {
            assertTrue(value, PcsxRearmedOptions.isValidValue(PcsxRearmedOptions.PSXCLOCK, value))
        }
        for (value in listOf("Auto", "29", "101", "999", "")) {
            assertFalse(value, PcsxRearmedOptions.isValidValue(PcsxRearmedOptions.PSXCLOCK, value))
        }
        // Every profile seeds Auto (or stock 57 on a numeric-only
        // core): always inside the accepted set, never an overclock.
        for (profile in PcsxRearmedOptions.Profile.entries) {
            val clock =
                PcsxRearmedOptions
                    .profileDefaults(profile)
                    .single { it.key == PcsxRearmedOptions.PSXCLOCK }
            assertEquals("auto", clock.value)
            val numeric =
                PcsxRearmedOptions
                    .profileDefaults(
                        profile,
                        mapOf(PcsxRearmedOptions.PSXCLOCK to (30..100).map { it.toString() }),
                    ).single { it.key == PcsxRearmedOptions.PSXCLOCK }
            assertEquals("57", numeric.value)
        }
        assertTrue(PcsxRearmedOptions.helpText(PcsxRearmedOptions.PSXCLOCK) != null)
        assertEquals("PSX CPU clock", PcsxRearmedOptions.curatedTitle(PcsxRearmedOptions.PSXCLOCK))
    }

    @Test
    fun biosStatusHleDetectedAndRegionMismatch() {
        val hle = PcsxRearmedOptions.biosStatusText(emptyList(), "Game (USA)")
        assertTrue(hle.startsWith("HLE mode"))
        assertTrue("Settings > BIOS" in hle)

        val detected =
            PcsxRearmedOptions.biosStatusText(
                listOf("PS One 4.5 NTSC-U/C (scph101.bin)"),
                "Game (USA)",
            )
        assertTrue(detected.startsWith("Detected:"))
        assertFalse("Warning" in detected)

        val mismatch =
            PcsxRearmedOptions.biosStatusText(
                listOf("PS One 4.5 NTSC-U/C (scph101.bin)"),
                "Game (Europe)",
            )
        assertTrue("Warning" in mismatch)
        assertTrue("PAL" in mismatch)

        // Unknown game region: no guessed warning.
        val unknown =
            PcsxRearmedOptions.biosStatusText(
                listOf("PS One 4.5 NTSC-U/C (scph101.bin)"),
                "Some Game",
            )
        assertFalse("Warning" in unknown)
    }

    @Test
    fun padTypeMappingCoversFrontendPadsOnly() {
        assertEquals("standard", PcsxRearmedOptions.padTypeFor("standard"))
        assertEquals("dualshock", PcsxRearmedOptions.padTypeFor("dualshock"))
        assertEquals("analog", PcsxRearmedOptions.padTypeFor("analog"))
        assertNull(PcsxRearmedOptions.padTypeFor("default"))
        assertNull(PcsxRearmedOptions.padTypeFor(null))
        assertTrue(PcsxRearmedOptions.isPadTypeKey("pcsx_rearmed_pad1type"))
        assertTrue(PcsxRearmedOptions.isPadTypeKey("pcsx_rearmed_pad2type"))
        // Pad3-8 stay untouched (multitap honesty).
        assertFalse(PcsxRearmedOptions.isPadTypeKey("pcsx_rearmed_pad3type"))
        // Synced at load/restart only, never restart-classified as a
        // menu option row (the row itself is hidden).
        assertFalse(PcsxRearmedOptions.isRestartRequired("pcsx_rearmed_pad1type"))
    }

    @Test
    fun padTypeOverrideBeatsSavedValueAndMirrorsPort2() {
        // Saved system-scoped standard + DualShock selected for
        // this game: dualshock is what reaches the core. This is
        // the whole-pad-dead fix -- the core option wins over the
        // frontend device selection upstream.
        val overridden =
            PcsxRearmedOptions.withPadType(
                mapOf(
                    "pcsx_rearmed_pad1type" to "standard",
                    "pcsx_rearmed_pad2type" to "none",
                    "pcsx_rearmed_pad3type" to "none",
                    "pcsx_rearmed_drc" to "enabled",
                ),
                "dualshock",
            )
        assertEquals("dualshock", overridden["pcsx_rearmed_pad1type"])
        assertEquals("dualshock", overridden["pcsx_rearmed_pad2type"])
        // Pad3+ and unrelated options untouched.
        assertEquals("none", overridden["pcsx_rearmed_pad3type"])
        assertEquals("enabled", overridden["pcsx_rearmed_drc"])

        // Early game on Standard sends standard on both ports.
        val standard = PcsxRearmedOptions.withPadType(emptyMap(), "standard")
        assertEquals("standard", standard["pcsx_rearmed_pad1type"])
        assertEquals("standard", standard["pcsx_rearmed_pad2type"])

        // Unmapped pad: variables pass through unchanged.
        val untouched = mapOf("pcsx_rearmed_drc" to "enabled")
        assertEquals(untouched, PcsxRearmedOptions.withPadType(untouched, "default"))
        assertEquals(
            listOf("pcsx_rearmed_pad1type", "pcsx_rearmed_pad2type"),
            PcsxRearmedOptions.padVariables("dualshock").map { it.key },
        )
        assertTrue(PcsxRearmedOptions.padVariables("default").isEmpty())
    }

    @Test
    fun padTypeValidationRejectsDefaultWholePadDeadValue() {
        // "default" upstream makes the DualShock device subclass
        // fall through to no pad at all.
        val clean =
            PcsxRearmedOptions.sanitize(
                mapOf(
                    "pcsx_rearmed_pad1type" to "default",
                    "pcsx_rearmed_pad2type" to "dualshock",
                ),
            )
        assertNull(clean["pcsx_rearmed_pad1type"])
        assertEquals("dualshock", clean["pcsx_rearmed_pad2type"])
        assertTrue(PcsxRearmedOptions.helpText("pcsx_rearmed_pad1type")!!.contains("Controller tab"))
    }

    @Test
    fun multitapKeysAreHonestyDisabled() {
        assertTrue(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_multitap"))
        assertTrue(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_multitap2"))
        assertFalse(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_drc"))
        assertTrue(PcsxRearmedOptions.helpText("pcsx_rearmed_multitap")!!.contains("Leave disabled"))
    }

    @Test
    fun liveSwitchRecoveryOnlyWhenLiveDiffersFromBoot() {
        // PE2 proves live DualShock switch works on supporting
        // games; MK4 insert-controller needs visible recovery,
        // not a forced restart for every game.
        assertTrue(PcsxRearmedOptions.liveSwitchRecoveryNeeded("standard", "dualshock"))
        assertTrue(PcsxRearmedOptions.liveSwitchRecoveryNeeded("dualshock", "standard"))
        assertFalse(PcsxRearmedOptions.liveSwitchRecoveryNeeded("standard", "standard"))
        assertFalse(PcsxRearmedOptions.liveSwitchRecoveryNeeded("DualShock", "dualshock"))
        assertFalse(PcsxRearmedOptions.liveSwitchRecoveryNeeded(null, "dualshock"))
        assertFalse(PcsxRearmedOptions.liveSwitchRecoveryNeeded("standard", null))
    }

    @Test
    fun padSelectionTransitions() {
        val boot = PcsxRearmedOptions.PadSelection("standard", "standard")
        assertFalse(boot.recoveryNeeded)
        assertEquals("Live: standard (boot pad)", boot.diagnosticsLabel())

        // Live select: boot pad remembered for switch-back.
        val live = boot.select("dualshock")
        assertTrue(live.recoveryNeeded)
        assertEquals("standard", live.bootPadName)
        assertEquals("Boot: standard · Live: dualshock", live.diagnosticsLabel())

        // Switch back to boot pad clears recovery.
        assertFalse(live.select("standard").recoveryNeeded)

        // Restart/relaunch makes selected the boot pad.
        val restarted = live.applyOnRestart()
        assertFalse(restarted.recoveryNeeded)
        assertEquals("dualshock", restarted.bootPadName)
        assertEquals("Live: dualshock (boot pad)", restarted.diagnosticsLabel())
    }
}
