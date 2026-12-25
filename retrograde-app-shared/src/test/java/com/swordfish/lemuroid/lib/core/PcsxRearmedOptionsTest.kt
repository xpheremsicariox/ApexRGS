package com.swordfish.lemuroid.lib.core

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
    fun livePadSwitchAwayFromBootPadIsPendingUntilRestart() {
        // MK4 video 2026-12-25: Standard at boot, live switch to
        // DualShock showed dualshock/517 diagnostics but the whole
        // pad was dead; switching back to Standard worked at once.
        assertTrue(PcsxRearmedOptions.padSwitchPending("standard", "dualshock"))
        assertTrue(PcsxRearmedOptions.padSwitchPending("dualshock", "standard"))
        assertFalse(PcsxRearmedOptions.padSwitchPending("standard", "standard"))
        assertFalse(PcsxRearmedOptions.padSwitchPending("DualShock", "dualshock"))
        // Unknown boot pad (not initialized yet) is not pending.
        assertFalse(PcsxRearmedOptions.padSwitchPending(null, "dualshock"))
        assertFalse(PcsxRearmedOptions.padSwitchPending("standard", null))
    }

    @Test
    fun multitapKeysAreHonestyDisabled() {
        assertTrue(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_multitap"))
        assertTrue(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_multitap2"))
        assertFalse(PcsxRearmedOptions.isMultitapKey("pcsx_rearmed_drc"))
        assertTrue(PcsxRearmedOptions.helpText("pcsx_rearmed_multitap")!!.contains("Leave disabled"))
    }

    @Test
    fun padSwitchIsPendingOnlyOnPcsx() {
        // The MK4 insert-controller fix: a different PCSX pad tap
        // must not touch the running core/overlay at all.
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.PENDING_ONLY,
            PcsxRearmedOptions.padSwitchDecision(true, "standard", "dualshock"),
        )
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.PENDING_ONLY,
            PcsxRearmedOptions.padSwitchDecision(true, "dualshock", "standard"),
        )
        // Re-selecting the active pad clears pending, pushes nothing.
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.CLEAR_PENDING,
            PcsxRearmedOptions.padSwitchDecision(true, "standard", "standard"),
        )
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.CLEAR_PENDING,
            PcsxRearmedOptions.padSwitchDecision(true, "DualShock", "dualshock"),
        )
        // Non-PCSX and not-yet-initialized keep the live path.
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.APPLY_LIVE,
            PcsxRearmedOptions.padSwitchDecision(false, "standard", "dualshock"),
        )
        assertEquals(
            PcsxRearmedOptions.PadSwitchDecision.APPLY_LIVE,
            PcsxRearmedOptions.padSwitchDecision(true, null, "dualshock"),
        )
    }

    @Test
    fun padSelectionTransitions() {
        val boot = PcsxRearmedOptions.PadSelection("standard", "standard")
        assertFalse(boot.pending)
        assertEquals("Active: standard", boot.diagnosticsLabel())

        val pending = boot.select("dualshock")
        assertTrue(pending.pending)
        // Selecting never changes the active pad.
        assertEquals("standard", pending.activePadName)
        assertEquals("Active: standard · Pending: dualshock", pending.diagnosticsLabel())

        // Selecting the active pad again clears pending.
        assertFalse(pending.select("standard").pending)

        // Restart is the only transition that activates pending.
        val restarted = pending.applyOnRestart()
        assertFalse(restarted.pending)
        assertEquals("dualshock", restarted.activePadName)
        assertEquals("Active: dualshock", restarted.diagnosticsLabel())
    }
}
