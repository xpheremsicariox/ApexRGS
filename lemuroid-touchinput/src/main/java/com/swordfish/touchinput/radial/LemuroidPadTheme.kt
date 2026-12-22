package com.swordfish.touchinput.radial

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.settings.TouchControllerID

class LemuroidPadTheme(
    val allowDiagonals: Boolean = true,
    private val controller: TouchControllerID? = null,
) {
    private val accent =
        when (controller) {
            TouchControllerID.PSX, TouchControllerID.PSX_DUALSHOCK -> Color(0xFFADB9CD)
            TouchControllerID.PS2_DUALSHOCK, TouchControllerID.PSP -> Color(0xFF80A8FF)
            TouchControllerID.GAMECUBE -> Color(0xFFAE9BFF)
            TouchControllerID.N64 -> Color(0xFFA6B6C6)
            TouchControllerID.SNES, TouchControllerID.GBA -> Color(0xFFC8A7FF)
            TouchControllerID.NES, TouchControllerID.GB -> Color(0xFFF18D9C)
            TouchControllerID.GENESIS_3, TouchControllerID.GENESIS_6 -> Color(0xFF75BCFF)
            TouchControllerID.SMS, TouchControllerID.GG -> Color(0xFF75BCFF)
            TouchControllerID.ARCADE_4, TouchControllerID.ARCADE_6 -> Color(0xFFFFC06A)
            else -> Color(0xFFB6D4DE)
        }

    val foregroundPadding: Dp = 8.dp
    val padding: Dp = 4.dp
    val level3Shadow = Color.Black.copy(alpha = 0.30f)
    val level3ShadowWidth = 2.dp
    val level2Shadow = Color.Black.copy(alpha = 0.12f)
    val level2ShadowWidth = 2.dp
    val level1Fill = Color(0xFF171621).copy(alpha = 0.66f)
    val level1Shadow = Color.Black.copy(alpha = 0.20f)
    val level1ShadowWidth = 2.dp
    val level0CornerRadius = 16.dp
    val level0Fill = Color(0xFF100E16).copy(alpha = 0.56f)
    val level0Shadow = Color.Black.copy(alpha = 0.14f)
    val level0ShadowWidth = 2.dp

    fun compositeFill(pressed: Boolean): Color = accent.copy(alpha = if (pressed) 0.48f else 0.16f)

    fun foregroundFill(pressed: Boolean): Color = foregroundFill(pressed, null)

    fun foregroundFill(
        pressed: Boolean,
        color: Color?,
    ): Color = if (pressed) (color ?: accent).copy(alpha = 0.95f) else Color(0xFF353341).copy(alpha = 0.88f)

    fun icons(pressed: Boolean): Color = if (pressed) Color(0xFF100E16) else accent

    fun buttonColor(
        label: String?,
        icon: Int?,
    ): Color {
        when (icon) {
            R.drawable.psx_circle -> return Color(0xFFFF8290)
            R.drawable.psx_cross -> return Color(0xFF8CB9FF)
            R.drawable.psx_square -> return Color(0xFFFFA7D6)
            R.drawable.psx_triangle -> return Color(0xFF74E2BA)
        }
        return when (controller) {
            TouchControllerID.GAMECUBE ->
                when (label) {
                    "A" -> Color(0xFF70E2A5)
                    "B" -> Color(0xFFFF7784)
                    "X", "Y" -> Color(0xFFE3E4EE)
                    "Z" -> Color(0xFFB9A0FF)
                    else -> accent
                }
            TouchControllerID.SNES ->
                when (label) {
                    "A" -> Color(0xFFFF7784)
                    "B" -> Color(0xFFFFD16E)
                    "X" -> Color(0xFF8DB6FF)
                    "Y" -> Color(0xFF7BDF9E)
                    else -> accent
                }
            TouchControllerID.N64 ->
                when (label) {
                    "A" -> Color(0xFF83B2FF)
                    "B" -> Color(0xFF75DCA3)
                    else -> accent
                }
            else -> accent
        }
    }
}

val LocalLemuroidPadTheme =
    compositionLocalOf<LemuroidPadTheme> {
        error("LemuroidPadTheme is missing")
    }
