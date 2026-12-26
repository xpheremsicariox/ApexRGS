package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ControllerConfigsManagerTest {
    // PSX order after this change: DualShock first (default),
    // Standard selectable.
    private val dualShock =
        ControllerConfig("dualshock", 0, TouchControllerID.PSX_DUALSHOCK)
    private val standard =
        ControllerConfig("standard", 0, TouchControllerID.PSX)
    private val psxPads = listOf(dualShock, standard)

    @Test
    fun freshGameDefaultsToFirstConfigDualShock() {
        assertEquals(
            dualShock,
            ControllerConfigsManager.pickController(psxPads, null, null),
        )
    }

    @Test
    fun legacySystemChoiceIsFallbackForGamesWithoutPerGameValue() {
        assertEquals(
            standard,
            ControllerConfigsManager.pickController(psxPads, null, "standard"),
        )
    }

    @Test
    fun perGameChoiceWinsOverLegacy() {
        assertEquals(
            dualShock,
            ControllerConfigsManager.pickController(psxPads, "dualshock", "standard"),
        )
        assertEquals(
            standard,
            ControllerConfigsManager.pickController(psxPads, "standard", "dualshock"),
        )
    }

    @Test
    fun staleNamesFallBackToDefault() {
        assertEquals(
            dualShock,
            ControllerConfigsManager.pickController(psxPads, "gone", "also-gone"),
        )
    }

    @Test
    fun perGameKeyIsStableDistinctAndKeepsLegacyPrefix() {
        val legacy =
            ControllerConfigsManager.getSharedPreferencesId("psx", CoreID.PCSX_REARMED, 0)
        val gameA =
            ControllerConfigsManager.getGameSharedPreferencesId(
                "psx",
                CoreID.PCSX_REARMED,
                0,
                "psx|content://roms/a.cue",
            )
        val gameAAgain =
            ControllerConfigsManager.getGameSharedPreferencesId(
                "psx",
                CoreID.PCSX_REARMED,
                0,
                "psx|content://roms/a.cue",
            )
        val gameB =
            ControllerConfigsManager.getGameSharedPreferencesId(
                "psx",
                CoreID.PCSX_REARMED,
                0,
                "psx|content://roms/b.cue",
            )
        assertEquals(gameA, gameAAgain)
        assertNotEquals(gameA, gameB)
        assertNotEquals(legacy, gameA)
        // Long URIs stay out of the preference key.
        assertFalse(gameA.contains("content://"))
    }
}
