package com.swordfish.lemuroid.app.shared.input

import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Side
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchLayoutTest {
    @Test
    fun oldLayoutSettingsStillApplyToBothHands() {
        val old = """{"scale":0.2,"rotation":0.3,"marginX":0.4,"marginY":0.5}"""
        val settings = Json.decodeFromString(Settings.serializer(), old)
        assertEquals(settings.pad(Side.LEFT), settings.pad(Side.RIGHT))
        assertEquals(0.2f, settings.forRightHand().scale)
        assertTrue(settings.allowDiagonals)
    }

    @Test
    fun editingEitherHandPreservesTheOtherHand() {
        val original = Settings()
        val left = original.edit(Side.LEFT) { it.copy(marginX = 0.45f, scale = 0.75f) }
        assertEquals(original.pad(Side.RIGHT), left.pad(Side.RIGHT))
        val both = left.edit(Side.RIGHT) { it.copy(scale = 1f, rotation = 0.7f) }
        assertEquals(left.pad(Side.LEFT), both.pad(Side.LEFT))
        assertEquals(1f, both.forRightHand().scale)
        assertEquals(0.7f, both.forRightHand().rotation)
        assertEquals(0.75f, both.scale)
    }

    @Test
    fun changingBothSidesTogetherOnlyChangesTheSelectedProperty() {
        val initial = Settings().edit(Side.RIGHT) { it.copy(scale = 1f) }
        val moved = initial.edit(Side.BOTH) { it.copy(marginY = 0.9f) }
        assertEquals(0.9f, moved.marginY)
        assertEquals(0.9f, moved.forRightHand().marginY)
        assertEquals(1f, moved.forRightHand().scale)
        assertNull(moved.edit(Side.BOTH) { it.copy(scale = 0.4f) }.right)
    }

    @Test
    fun independentPadsAndFourWayDpadSurviveRestart() {
        val layout = Settings(allowDiagonals = false).edit(Side.RIGHT) { it.copy(marginX = 0.9f) }
        val restored = Json.decodeFromString(Settings.serializer(), Json.encodeToString(Settings.serializer(), layout))
        assertEquals(layout, restored)
        assertFalse(restored.forRightHand().allowDiagonals)
    }
}
