package com.swordfish.lemuroid.app.shared.input

import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.settings.TouchControlOffset
import com.swordfish.touchinput.radial.settings.TouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Orientation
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

    @Test
    fun freeMoveOffsetsClampAndSnap() {
        val moved =
            Settings().edit(Side.LEFT) { it.copy(offsetX = 9f, offsetY = -9f) }
        assertEquals(TouchControllerSettingsManager.MAX_OFFSET_X, moved.pad(Side.LEFT).offsetX)
        assertEquals(TouchControllerSettingsManager.MIN_OFFSET_Y, moved.pad(Side.LEFT).offsetY)
        // Moving left does not move right.
        assertEquals(0f, moved.pad(Side.RIGHT).offsetX)
        assertEquals(0.05f, TouchControllerSettingsManager.snapOffset(0.043f), 0.0001f)
        assertEquals(0f, TouchControllerSettingsManager.clampOffsetX(Float.NaN))
    }

    @Test
    fun hiddenControlsAndClustersSurviveRestart() {
        val layout =
            Settings(hideAll = false)
                .withControlHidden(TouchControlIds.key(96), true)
                .withControlHidden(TouchControlIds.LEFT_STICK, true)
                .edit(Side.RIGHT) { it.copy(hidden = true, offsetX = -0.2f, offsetY = 0.3f) }
        val restored =
            Json.decodeFromString(
                Settings.serializer(),
                Json.encodeToString(Settings.serializer(), layout),
            )
        assertEquals(layout, restored)
        assertTrue(restored.isControlHidden(TouchControlIds.key(96)))
        assertFalse(restored.isControlHidden(TouchControlIds.key(97)))
        assertTrue(restored.pad(Side.RIGHT).hidden)
        assertFalse(restored.pad(Side.LEFT).hidden)
        val shown = restored.withControlHidden(TouchControlIds.key(96), false)
        assertFalse(shown.isControlHidden(TouchControlIds.key(96)))
    }

    @Test
    fun hiddenIsGoneInPlayAndGhostedInEdit() {
        val play = TouchControlVisibility(hiddenControls = setOf(TouchControlIds.DPAD))
        assertTrue(play.isGone(TouchControlIds.DPAD))
        val edit = play.copy(editMode = true)
        assertFalse(edit.isGone(TouchControlIds.DPAD))
        assertTrue(edit.alphaFor(TouchControlIds.DPAD) < 1f)
        assertEquals(1f, edit.alphaFor(TouchControlIds.LEFT_STICK))
        assertTrue(TouchControlVisibility(hideAll = true).isGone(TouchControlIds.LEFT_STICK))
    }

    @Test
    fun perGameKeysAreIsolatedAndFallBackToSystem() {
        val godOfWar =
            TouchControllerSettingsManager.preferenceKey(
                TouchControllerID.PSP,
                Orientation.LANDSCAPE,
                "psp|content://games/god-of-war.iso",
            )
        val assassinsCreed =
            TouchControllerSettingsManager.preferenceKey(
                TouchControllerID.PSP,
                Orientation.LANDSCAPE,
                "psp|content://games/assassins-creed.iso",
            )
        val system =
            TouchControllerSettingsManager.preferenceKey(
                TouchControllerID.PSP,
                Orientation.LANDSCAPE,
                null,
            )
        assertTrue(godOfWar != assassinsCreed)
        assertTrue(godOfWar != system)
        assertEquals(
            godOfWar,
            TouchControllerSettingsManager.preferenceKey(
                TouchControllerID.PSP,
                Orientation.LANDSCAPE,
                "psp|content://games/god-of-war.iso",
            ),
        )
        val systemLayout = Settings(opacity = 0.5f)
        val gameLayout = Settings(opacity = 0.8f)
        val fallback = Settings()
        assertEquals(
            gameLayout,
            TouchControllerSettingsManager.resolveSettings(gameLayout, systemLayout, fallback),
        )
        // Resetting the game layout falls back to the system default.
        assertEquals(
            systemLayout,
            TouchControllerSettingsManager.resolveSettings(null, systemLayout, fallback),
        )
        assertEquals(
            fallback,
            TouchControllerSettingsManager.resolveSettings(null, null, fallback),
        )
    }

    @Test
    fun presetsSaveLoadDuplicateDeleteAndCorruptDataFallsBack() {
        val godOfWar = Settings().edit(Side.LEFT) { it.copy(offsetY = 0.25f) }
        val presets = mapOf("God of War" to godOfWar)
        val restored =
            TouchControllerSettingsManager.decodePresets(
                TouchControllerSettingsManager.encodePresets(presets),
            )
        assertEquals(presets, restored)
        val duplicated = TouchControllerSettingsManager.duplicatePresetMap(restored, "God of War")
        assertEquals(godOfWar, duplicated["God of War copy"])
        val duplicatedAgain =
            TouchControllerSettingsManager.duplicatePresetMap(duplicated, "God of War")
        assertEquals(godOfWar, duplicatedAgain["God of War copy 2"])
        assertEquals(presets, duplicated - "God of War copy")
        assertTrue(TouchControllerSettingsManager.decodePresets("{not json").isEmpty())
        assertNull(TouchControllerSettingsManager.decodeSettings("{not json"))
        assertEquals(
            presets,
            TouchControllerSettingsManager.duplicatePresetMap(presets, "missing"),
        )
    }

    @Test
    fun oldLayoutJsonGetsVisibleCenteredDefaults() {
        val old = """{"scale":0.2,"rotation":0.3,"marginX":0.4,"marginY":0.5}"""
        val settings = TouchControllerSettingsManager.decodeSettings(old)!!
        assertEquals(0f, settings.pad(Side.LEFT).offsetX)
        assertEquals(0f, settings.pad(Side.RIGHT).offsetY)
        assertFalse(settings.hideAll)
        assertTrue(settings.hiddenControls.isEmpty())
        assertFalse(settings.pad(Side.LEFT).hidden)
    }

    @Test
    fun singleButtonMoveClampsSnapsAndResets() {
        val buttonA = TouchControlIds.key(96)
        val buttonB = TouchControlIds.key(97)
        var layout = Settings().withControlMoved(buttonA, 0.2f, -0.1f)
        assertEquals(0.2f, layout.offsetFor(buttonA).x, 0.0001f)
        assertEquals(-0.1f, layout.offsetFor(buttonA).y, 0.0001f)
        // Moving A never moves B.
        assertTrue(layout.offsetFor(buttonB).isZero())
        // Dragging past the edge clamps on-screen.
        layout = layout.withControlMoved(buttonA, 9f, -9f)
        assertEquals(TouchControlOffset.MAX_CONTROL_OFFSET, layout.offsetFor(buttonA).x)
        assertEquals(-TouchControlOffset.MAX_CONTROL_OFFSET, layout.offsetFor(buttonA).y)
        // Snap rounds to the grid; NaN deltas are ignored.
        val snapped = Settings().withControlMoved(buttonA, 0.043f, Float.NaN, snap = true)
        assertEquals(0.05f, snapped.offsetFor(buttonA).x, 0.0001f)
        assertEquals(0f, snapped.offsetFor(buttonA).y, 0.0001f)
        // Resetting one button removes only its entry.
        val reset = layout.withControlOffset(buttonA, TouchControlOffset())
        assertTrue(reset.controlOffsets.isEmpty())
        assertTrue(Settings().withControlMoved(buttonA, 0f, 0f).controlOffsets.isEmpty())
    }

    @Test
    fun buttonOffsetsAndHiddenSurviveRestartPerGameLayout() {
        val layout =
            Settings()
                .withControlMoved(TouchControlIds.key(96), -0.3f, 0.25f)
                .withControlMoved(TouchControlIds.DPAD, 0.1f, 0.1f)
                .withControlHidden(TouchControlIds.key(97), true)
        val restored =
            Json.decodeFromString(
                Settings.serializer(),
                Json.encodeToString(Settings.serializer(), layout),
            )
        assertEquals(layout, restored)
        assertEquals(-0.3f, restored.offsetFor(TouchControlIds.key(96)).x, 0.0001f)
        // A different game's layout has no offsets or hidden buttons.
        assertTrue(Settings().controlOffsets.isEmpty())
        assertFalse(Settings().isControlHidden(TouchControlIds.key(97)))
        // Corrupt offsets normalize away instead of breaking the layout.
        val corrupt =
            Settings(
                controlOffsets =
                    mapOf(
                        "" to TouchControlOffset(0.5f, 0.5f),
                        TouchControlIds.key(96) to TouchControlOffset(Float.NaN, 9f),
                    ),
            ).normalized()
        assertEquals(1, corrupt.controlOffsets.size)
        assertEquals(0f, corrupt.offsetFor(TouchControlIds.key(96)).x, 0.0001f)
        assertEquals(
            TouchControlOffset.MAX_CONTROL_OFFSET,
            corrupt.offsetFor(TouchControlIds.key(96)).y,
        )
    }
}
