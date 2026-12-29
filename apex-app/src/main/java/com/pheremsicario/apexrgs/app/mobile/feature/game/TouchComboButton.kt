package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.view.KeyEvent
import com.pheremsicario.apexrgs.touchinput.apex.ApexControl
import com.pheremsicario.apexrgs.touchinput.apex.ApexControlKind
import com.pheremsicario.apexrgs.touchinput.apex.ApexSpecs
import com.pheremsicario.apexrgs.touchinput.apex.PortraitAnchor
import com.pheremsicario.apexrgs.touchinput.apex.apexHidden
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings

internal fun touchComboButtons(id: TouchControllerID): Map<Int, String> {
    val a = KeyEvent.KEYCODE_BUTTON_A
    val b = KeyEvent.KEYCODE_BUTTON_B
    val x = KeyEvent.KEYCODE_BUTTON_X
    val y = KeyEvent.KEYCODE_BUTTON_Y
    val l = KeyEvent.KEYCODE_BUTTON_L1
    val r = KeyEvent.KEYCODE_BUTTON_R1
    val l2 = KeyEvent.KEYCODE_BUTTON_L2
    val r2 = KeyEvent.KEYCODE_BUTTON_R2
    val start = KeyEvent.KEYCODE_BUTTON_START
    val select = KeyEvent.KEYCODE_BUTTON_SELECT
    val two = mapOf(a to "A", b to "B", start to "Start", select to "Select")
    val four = two + mapOf(x to "X", y to "Y", l to "L", r to "R")
    val playStation = mapOf(a to "○", b to "×", x to "△", y to "□", start to "Start", select to "Select")
    val dualShock = playStation + mapOf(l to "L1", r to "R1", l2 to "L2", r2 to "R2")
    val stickButtons = mapOf(KeyEvent.KEYCODE_BUTTON_THUMBL to "L3", KeyEvent.KEYCODE_BUTTON_THUMBR to "R3")
    val cubeTriggers = mapOf(l2 to "L", r2 to "R", r to "Z")
    val cubeAnalog = mapOf(KeyEvent.KEYCODE_BUTTON_THUMBL to "L half", KeyEvent.KEYCODE_BUTTON_THUMBR to "R half")
    val cube = mapOf(a to "A", b to "B", x to "X", y to "Y", start to "Start") + cubeTriggers + cubeAnalog
    // DC diamond: bottom A (key B), right B (key A), top Y (key X), left X (key Y).
    val dreamcast = mapOf(b to "A", a to "B", x to "Y", y to "X", l2 to "L", r2 to "R", start to "Start")
    val sega = mapOf(y to "A", b to "B", a to "C", start to "Start")
    return when (id) {
        TouchControllerID.GB, TouchControllerID.NES -> two
        TouchControllerID.GBA -> two + mapOf(l to "L", r to "R")
        TouchControllerID.SNES,
        TouchControllerID.MELONDS,
        TouchControllerID.DESMUME,
        -> four
        TouchControllerID.NINTENDO_3DS ->
            four + mapOf(l2 to "ZL", r2 to "ZR", KeyEvent.KEYCODE_BUTTON_THUMBL to "Home")
        TouchControllerID.WS_LANDSCAPE ->
            mapOf(
                a to "A",
                b to "B",
                start to "Start",
                select to "Rotate",
                l to "Y4",
                r to "Y2",
                l2 to "Y3",
                r2 to "Y1",
            )
        TouchControllerID.WS_PORTRAIT ->
            mapOf(
                l to "A",
                r to "B",
                start to "Start",
                select to "Rotate",
                x to "X2",
                y to "X1",
                a to "X3",
                b to "X4",
            )
        TouchControllerID.ARCADE_4 ->
            mapOf(b to "1", a to "2", y to "3", x to "4", start to "Start", select to "Coin")
        TouchControllerID.ARCADE_6 ->
            mapOf(
                y to "1",
                x to "2",
                l to "3",
                b to "4",
                a to "5",
                r to "6",
                start to "Start",
                select to "Coin",
            )
        TouchControllerID.GENESIS_3 -> sega
        TouchControllerID.GENESIS_6 -> sega + mapOf(l to "X", x to "Y", r to "Z", select to "Mode")
        TouchControllerID.GG, TouchControllerID.SMS -> mapOf(b to "1", a to "2", start to "Start")
        TouchControllerID.N64 -> mapOf(b to "A", y to "B", l2 to "Z", l to "L", r to "R", start to "Start")
        TouchControllerID.PSX -> dualShock
        TouchControllerID.PSX_DUALSHOCK, TouchControllerID.PS2_DISC -> dualShock + stickButtons
        TouchControllerID.GAMECUBE -> cube
        TouchControllerID.DREAMCAST -> dreamcast
        TouchControllerID.PSP -> playStation + mapOf(l to "L", r to "R")
        else -> emptyMap()
    }
}

internal const val COMBO_CONTROL_ID = "apex:combo"
internal const val EXTRA_COMBO_CONTROL_ID = "apex:combo2"

/** Play and Edit Controls must use the same buttons, ids and touch geometry. */
internal fun touchLayoutControls(
    id: TouchControllerID,
    settings: Settings,
): List<ApexControl> {
    val controls = ApexSpecs.controls(id)
    if (settings.comboFirst == null && settings.extraComboFirst == null) return controls
    val labels = touchComboButtons(id)
    val center = id == TouchControllerID.GAMECUBE || id == TouchControllerID.N64

    fun shortcut(
        first: Int?,
        second: Int?,
        extra: Boolean,
    ): ApexControl? {
        if (first == null || second == null || first == second) return null
        val firstLabel = labels[first] ?: return null
        val secondLabel = labels[second] ?: return null
        // A shortcut cannot activate a hidden button. Restoring it also restores the shortcut.
        if (controls.any { (it.keyCode == first || it.keyCode == second) && settings.apexHidden(it) }) return null
        val number = if (extra) "2" else "1"
        return ApexControl(
            id = if (extra) EXTRA_COMBO_CONTROL_ID else COMBO_CONTROL_ID,
            label = if (settings.numberedShortcuts) number else "$firstLabel + $secondLabel",
            kind = ApexControlKind.BUTTON,
            keyCode = first,
            comboKeyCode = second,
            anchorX =
                when {
                    extra -> 0.36f
                    center -> 0.48f
                    else -> 0.74f
                },
            anchorY = if (extra) 0.16f else 0.31f,
            portraitAnchor =
                when {
                    !extra -> null
                    id == TouchControllerID.N64 -> PortraitAnchor(0.50f, 0.73f)
                    id == TouchControllerID.NINTENDO_3DS -> PortraitAnchor(0.50f, 0.84f)
                    else -> PortraitAnchor(0.48f, 0.58f)
                },
            sizeDp = 72f,
        )
    }

    return controls +
        listOfNotNull(
            shortcut(settings.comboFirst, settings.comboSecond, false),
            shortcut(settings.extraComboFirst, settings.extraComboSecond, true),
        )
}
