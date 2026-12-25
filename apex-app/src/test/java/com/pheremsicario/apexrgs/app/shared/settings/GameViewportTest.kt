package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class GameViewportTest {
    private val area = GameViewport(0.1f, 0.2f, 0.9f, 0.8f)

    @Test
    fun defaultsAndUnknownSettingsKeepTheAvailableArea() {
        assertSame(area, area.scaled("100", "bottom"))
        assertSame(area, area.scaled("0", "top"))
    }

    @Test
    fun centersInsideTheAvailableAreaAndMaintainsProportions() {
        val bounds = area.scaled("80", "center")
        assertEquals(0.18f, bounds.left, 0.0001f)
        assertEquals(0.82f, bounds.right, 0.0001f)
        assertEquals(0.26f, bounds.top, 0.0001f)
        assertEquals(0.74f, bounds.bottom, 0.0001f)
    }

    @Test
    fun alignsAgainstTheSelectedEdge() {
        assertEquals(area.top, area.scaled("70", "top").top, 0.0001f)
        assertEquals(area.bottom, area.scaled("90", "bottom").bottom, 0.0001f)
    }
}
