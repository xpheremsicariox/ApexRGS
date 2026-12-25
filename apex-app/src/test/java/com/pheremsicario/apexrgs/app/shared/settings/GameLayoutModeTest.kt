package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLayoutModeTest {
    @Test
    fun compactAndMiniForceSideMarginsInLandscapeOnly() {
        assertFalse(GameLayoutMode.FULL.forceSideMargins(true))
        assertTrue(GameLayoutMode.COMPACT.forceSideMargins(true))
        assertTrue(GameLayoutMode.MINI.forceSideMargins(true))
        assertFalse(GameLayoutMode.COMPACT.forceSideMargins(false))
        assertFalse(GameLayoutMode.MINI.forceSideMargins(false))
    }

    @Test
    fun parseDefaultsToFullAndMiniInsetsViewport() {
        assertEquals(GameLayoutMode.FULL, GameLayoutMode.parse(null))
        assertEquals(GameLayoutMode.FULL, GameLayoutMode.parse("bogus"))
        assertEquals(GameLayoutMode.COMPACT, GameLayoutMode.parse("compact"))
        assertEquals(GameLayoutMode.MINI, GameLayoutMode.parse("mini"))
        assertEquals(0f, GameLayoutMode.COMPACT.viewportInsetFraction(), 0.0001f)
        assertTrue(GameLayoutMode.MINI.viewportInsetFraction() > 0f)
    }

    @Test
    fun viewportSupportsSmallerPercentsCentered() {
        val area = GameViewport(0f, 0f, 1f, 1f)
        val half = area.scaled("50", "center")
        assertEquals(0.25f, half.left, 0.0001f)
        assertEquals(0.75f, half.right, 0.0001f)
        assertEquals(0.25f, half.top, 0.0001f)
        assertEquals(0.75f, half.bottom, 0.0001f)
        val eightyFive = area.scaled("85", "center")
        assertEquals(0.075f, eightyFive.left, 0.0001f)
        assertEquals(0.925f, eightyFive.right, 0.0001f)
    }
}
