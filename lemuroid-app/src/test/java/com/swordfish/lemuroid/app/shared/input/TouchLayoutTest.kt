package com.swordfish.lemuroid.app.shared.input

import com.swordfish.touchinput.radial.controls.FaceButtonGeometry
import com.swordfish.touchinput.radial.controls.OnScreenClamp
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

    @Test
    fun everyMotionSourceGetsItsOwnEditId() {
        // ComposeTouchLayouts sources: 0 D-pad, 1 left stick,
        // 2 right stick (discrete = N64 C-buttons), 3 D-pad+left,
        // 4 right D-pad (C-buttons). D-pad and C-buttons must never
        // share an id, or dragging one moves both.
        assertEquals(TouchControlIds.DPAD, TouchControlIds.cross(0))
        assertEquals(TouchControlIds.DPAD, TouchControlIds.cross(3))
        assertEquals(TouchControlIds.C_BUTTONS, TouchControlIds.cross(2))
        assertEquals(TouchControlIds.C_BUTTONS, TouchControlIds.cross(4))
        assertEquals(TouchControlIds.LEFT_STICK, TouchControlIds.stick(1))
        assertEquals(TouchControlIds.RIGHT_STICK, TouchControlIds.stick(2))
        // C-buttons (discrete source 2) vs right stick (continuous
        // source 2) are different controls.
        assertTrue(TouchControlIds.cross(2) != TouchControlIds.stick(2))
        // Unknown sources keep their own id instead of collapsing onto
        // the D-pad / left stick.
        assertTrue(TouchControlIds.cross(99) != TouchControlIds.DPAD)
        assertTrue(TouchControlIds.cross(99) != TouchControlIds.cross(98))
        assertTrue(TouchControlIds.stick(99) != TouchControlIds.LEFT_STICK)
        assertTrue(TouchControlIds.stick(99) != TouchControlIds.stick(98))
        // A key rendered twice (N64 Z) gets a distinct instance id.
        val faceZ = TouchControlIds.key(104)
        val leftZ = TouchControlIds.keyInstance(104, "left")
        assertTrue(faceZ != leftZ)
        assertTrue(leftZ != TouchControlIds.keyInstance(104, "right"))
    }

    @Test
    fun movingOrHidingDpadNeverTouchesCButtonsAndReverse() {
        val movedDpad = Settings().withControlMoved(TouchControlIds.DPAD, 0.2f, 0.1f)
        assertEquals(0.2f, movedDpad.offsetFor(TouchControlIds.DPAD).x, 0.0001f)
        assertTrue(movedDpad.offsetFor(TouchControlIds.C_BUTTONS).isZero())

        val movedC = Settings().withControlMoved(TouchControlIds.C_BUTTONS, -0.2f, 0.1f)
        assertEquals(-0.2f, movedC.offsetFor(TouchControlIds.C_BUTTONS).x, 0.0001f)
        assertTrue(movedC.offsetFor(TouchControlIds.DPAD).isZero())

        val hiddenDpad = Settings().withControlHidden(TouchControlIds.DPAD, true)
        assertTrue(hiddenDpad.isControlHidden(TouchControlIds.DPAD))
        assertFalse(hiddenDpad.isControlHidden(TouchControlIds.C_BUTTONS))

        val hiddenC = Settings().withControlHidden(TouchControlIds.C_BUTTONS, true)
        assertTrue(hiddenC.isControlHidden(TouchControlIds.C_BUTTONS))
        assertFalse(hiddenC.isControlHidden(TouchControlIds.DPAD))

        // C-buttons offset/hidden survive a restart on their own id.
        val layout =
            Settings()
                .withControlMoved(TouchControlIds.C_BUTTONS, 0.15f, -0.05f)
                .withControlHidden(TouchControlIds.DPAD, true)
        val restored =
            Json.decodeFromString(
                Settings.serializer(),
                Json.encodeToString(Settings.serializer(), layout),
            )
        assertEquals(layout, restored)
        assertTrue(restored.offsetFor(TouchControlIds.DPAD).isZero())
        assertFalse(restored.isControlHidden(TouchControlIds.C_BUTTONS))
    }

    @Test
    fun duplicateKeyInstancesMoveAndHideSeparately() {
        // N64 Z: face-cluster Z keeps the plain key id, left Z is an
        // instance id. Moving/hiding one never touches the other.
        val faceZ = TouchControlIds.key(104)
        val leftZ = TouchControlIds.keyInstance(104, "left")
        val movedLeft = Settings().withControlMoved(leftZ, 0.3f, 0f)
        assertEquals(0.3f, movedLeft.offsetFor(leftZ).x, 0.0001f)
        assertTrue(movedLeft.offsetFor(faceZ).isZero())
        val hiddenFace = Settings().withControlHidden(faceZ, true)
        assertTrue(hiddenFace.isControlHidden(faceZ))
        assertFalse(hiddenFace.isControlHidden(leftZ))
        val hiddenLeft = Settings().withControlHidden(leftZ, true)
        assertFalse(hiddenLeft.isControlHidden(faceZ))
    }

    @Test
    fun oldSharedDpadSaveStaysWithDpadAndCButtonsReset() {
        // Layout saved before the id split: the shared offset/hidden
        // was stored under cross:dpad. It keeps applying to the D-pad;
        // the C-buttons come back at their default spot, visible.
        val old =
            """{"hiddenControls":["cross:dpad"],""" +
                """"controlOffsets":{"cross:dpad":{"x":0.2,"y":0.1},""" +
                """"key:104":{"x":-0.1,"y":0.05}}}"""
        val settings = TouchControllerSettingsManager.decodeSettings(old)!!
        assertEquals(0.2f, settings.offsetFor(TouchControlIds.DPAD).x, 0.0001f)
        assertTrue(settings.offsetFor(TouchControlIds.C_BUTTONS).isZero())
        assertTrue(settings.isControlHidden(TouchControlIds.DPAD))
        assertFalse(settings.isControlHidden(TouchControlIds.C_BUTTONS))
        // Old shared Z offset stays with the face Z; left Z defaults.
        assertEquals(-0.1f, settings.offsetFor(TouchControlIds.key(104)).x, 0.0001f)
        assertTrue(
            settings.offsetFor(TouchControlIds.keyInstance(104, "left")).isZero(),
        )
    }

    @Test
    fun psFaceDiamondIsVisibleInsideClusterAndButtonsDoNotOverlap() {
        // PSX order: circle, cross, square, triangle. Same geometry
        // renders in edit and play (single individual-button path, no
        // composite), so these positions are the play positions too.
        val positions = FaceButtonGeometry.positions(4)
        assertEquals(4, positions.size)
        val (circle, cross, square, triangle) = positions
        // Triangle on top, circle right, cross bottom, square left:
        // all four visible by default, none stacked on another.
        assertTrue(triangle.second < -0.2f)
        assertTrue(kotlin.math.abs(triangle.first) < 0.01f)
        assertTrue(circle.first > 0.2f)
        assertTrue(cross.second > 0.2f)
        assertTrue(square.first < -0.2f)
        // Every button fully inside the cluster box, radius included.
        val halfButton = FaceButtonGeometry.BUTTON_FRACTION / 2f
        positions.forEach { (x, y) ->
            assertTrue(kotlin.math.abs(x) + halfButton <= 0.5f)
            assertTrue(kotlin.math.abs(y) + halfButton <= 0.5f)
        }
        // Adjacent buttons do not overlap each other.
        for (i in positions.indices) {
            for (j in i + 1 until positions.size) {
                val dx = positions[i].first - positions[j].first
                val dy = positions[i].second - positions[j].second
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                assertTrue(distance >= FaceButtonGeometry.BUTTON_FRACTION)
            }
        }
        // Other cluster sizes stay inside the box too; a single
        // button (Atari 2600) centers instead of sitting on the ring.
        listOf(1, 2, 3, 6).forEach { count ->
            FaceButtonGeometry.positions(count).forEach { (x, y) ->
                assertTrue(kotlin.math.abs(x) + halfButton <= 0.5f)
                assertTrue(kotlin.math.abs(y) + halfButton <= 0.5f)
            }
        }
        assertEquals(listOf(0f to 0f), FaceButtonGeometry.positions(1))
        assertTrue(FaceButtonGeometry.positions(0).isEmpty())
    }

    @Test
    fun onScreenClampPullsWholeButtonBackInside() {
        // Fully inside: no correction.
        assertEquals(
            0f to 0f,
            OnScreenClamp.correction(100f, 100f, 230f, 230f, 1600f, 720f),
        )
        // Saved offset pushed circle/square below the bottom edge:
        // correction is exactly the overflow, radius included.
        assertEquals(
            0f to -60f,
            OnScreenClamp.correction(1200f, 650f, 1330f, 780f, 1600f, 720f),
        )
        // Past right and top edges at once.
        assertEquals(
            -50f to 30f,
            OnScreenClamp.correction(1520f, -30f, 1650f, 100f, 1600f, 720f),
        )
        // Past left edge.
        assertEquals(
            40f to 0f,
            OnScreenClamp.correction(-40f, 100f, 90f, 230f, 1600f, 720f),
        )
        // Within epsilon: no correction loop from layout rounding.
        assertEquals(
            0f to 0f,
            OnScreenClamp.correction(-1f, 0f, 129f, 721f, 1600f, 720f),
        )
        // Bigger than the screen on an axis: leave that axis alone.
        assertEquals(
            0f to -10f,
            OnScreenClamp.correction(-100f, 700f, 1700f, 730f, 1600f, 720f),
        )
    }
}
