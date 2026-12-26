package com.pheremsicario.apexrgs.app.shared.input

import android.view.KeyEvent
import com.pheremsicario.apexrgs.app.shared.input.inputclass.InputClassGamePad
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcut
import com.pheremsicario.apexrgs.app.shared.settings.GameShortcutType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePadButtonsTest {
    private val left = KeyEvent.KEYCODE_BUTTON_THUMBL
    private val right = KeyEvent.KEYCODE_BUTTON_THUMBR
    private val combo = GameShortcut(GameShortcutType.QUICK_SAVE, setOf(left, right))
    private val bindings =
        mapOf(InputKey(left) to RetroKey(1), InputKey(right) to RetroKey(2), InputKey(3) to RetroKey(3))
    private val actions = mutableListOf<GameShortcutType>()
    private val events = mutableListOf<Pair<Int, Boolean>>()

    private fun GamePadButtons.press(
        key: Int,
        down: Boolean = true,
    ) = update(key, down, { button, pressed -> events.add(button to pressed) }, { actions.add(it) })

    @Test
    fun shortcutFiresOnceAndDoesNotSwallowOtherButtonsOrReleases() {
        val pad = GamePadButtons(0, bindings, listOf(combo))
        pad.press(left)
        pad.press(right)
        pad.press(right)
        pad.press(3)
        pad.press(3, false)
        pad.press(left, false)
        pad.press(right, false)
        assertEquals(listOf(GameShortcutType.QUICK_SAVE), actions)
        assertEquals(listOf(1 to true, 3 to true, 3 to false, 1 to false), events)
    }

    @Test
    fun playerTwoCannotActivatePlayerOneShortcuts() {
        val pad = GamePadButtons(1, bindings, listOf(combo))
        pad.press(left)
        pad.press(right)
        assertTrue(actions.isEmpty())
        assertEquals(listOf(1 to true, 2 to true), events)
    }

    @Test
    fun disconnectReleasesOnlyPressedButtonsAndClearsHeldCombo() {
        val pad = GamePadButtons(0, bindings, listOf(combo))
        pad.press(left)
        pad.release { events.add(it to false) }
        pad.press(right)
        assertTrue(actions.isEmpty())
        assertEquals(listOf(1 to true, 1 to false, 2 to true), events)
    }

    @Test
    fun twoKeyboardKeysBoundToOneDirectionRemainHeldUntilBothAreReleased() {
        val pad = GamePadButtons(0, bindings + (InputKey(4) to RetroKey(3)), emptyList())
        pad.press(3)
        pad.press(4)
        pad.press(3, false)
        assertEquals(listOf(3 to true), events)
        pad.press(4, false)
        assertEquals(listOf(3 to true, 3 to false), events)
    }

    @Test
    fun digitalDpadCanHoldTwoDirectionsAndReleaseThemSeparately() {
        val directions = listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
        val mapping = directions.associate { InputKey(it) to RetroKey(it) }
        assertTrue(InputClassGamePad.getInputKeys().containsAll(mapping.keys))
        val pad = GamePadButtons(0, mapping, emptyList())
        directions.forEach { pad.press(it) }
        directions.forEach { pad.press(it, false) }
        assertEquals(directions.map { it to true } + directions.map { it to false }, events)
    }

    @Test
    fun unboundKeyCannotLeakThroughAsAnUnmappedButton() {
        val pad = GamePadButtons(0, emptyMap(), emptyList())
        pad.press(left)
        pad.press(left, false)
        assertTrue(events.isEmpty())
    }
}
