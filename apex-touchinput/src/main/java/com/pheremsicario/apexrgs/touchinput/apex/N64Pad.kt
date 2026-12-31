package com.pheremsicario.apexrgs.touchinput.apex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import kotlin.math.hypot

/** The shared face plate is decoration. A, B and Z remain separately editable. */
internal data class N64FacePlate(val center: Offset, val radius: Float)

internal fun n64FacePlate(
    layout: List<ApexGeometry>,
    hidden: Set<String>,
): N64FacePlate? {
    fun key(id: String) = layout.firstOrNull { it.control.id == id && id !in hidden && it.control.compactN64 }
    val a = key("apex:btn:a") ?: return null
    val b = key("apex:btn:b") ?: return null
    val z = key("apex:btn:z-right") ?: return null
    val center = Offset((a.centerX + b.centerX + z.centerX) / 3f, (a.centerY + b.centerY + z.centerY) / 3f)
    val radius = (a.radiusPx + b.radiusPx + z.radiusPx) * 0.91f
    // Drop the plate if an edited key leaves the cluster, instead of stretching it over the game.
    for (key in listOf(a, b, z)) {
        val distance = hypot(key.centerX - center.x, key.centerY - center.y)
        if (distance + key.radiusPx > radius || distance < radius * 0.30f) return null
    }
    return N64FacePlate(center, radius)
}

/** Filled graphite wells, short red registration marks and raised, matte keys. */
internal class N64Pad(skin: String) {
    private val ghost = skin == TouchControllerSettingsManager.SKIN_GHOST
    private val apex = skin == TouchControllerSettingsManager.SKIN_APEX
    private val accent = if (ghost) Color(0xFFB6C2D1) else Color(0xFFF22C40)
    private val charcoal = if (ghost) Color(0xFF828690) else Color(0xFF35363F)
    private val well = if (ghost) Color(0xFF474B55) else Color(0xFF14151B)
    private val legend = Color(0xFFF6F6FB)
    private val pressed = if (ghost) Color(0xFF287DD8) else Color(0xFFFF4051)

    fun DrawScope.plate(
        center: Offset,
        radius: Float,
        alpha: Float,
    ) {
        drawCircle(well, radius, center, alpha * 0.88f)
        val y = center.y - radius * 0.95f
        drawLine(
            accent,
            Offset(center.x - radius * 0.08f, y),
            Offset(center.x + radius * 0.08f, y),
            radius * 0.034f,
            StrokeCap.Round,
            alpha = alpha,
        )
    }

    private fun DrawScope.key(
        center: Offset,
        radius: Float,
        color: Color,
        alpha: Float,
    ) {
        drawCircle(Color(0xFF07080D), radius, center, alpha * 0.74f)
        drawCircle(color, radius * 0.91f, center - Offset(0f, radius * 0.04f), alpha)
    }

    fun DrawScope.face(
        center: Offset,
        radius: Float,
        label: String,
        fill: Color,
        active: Boolean,
        alpha: Float,
    ) {
        val color =
            when {
                active || !apex -> fill
                label == "A" -> Color(0xFFD71932)
                else -> charcoal
            }
        key(center, radius, color, alpha)
        when (label) {
            "START" -> triangle(center, radius * 0.34f, 1f, 0f, legend, alpha)
            "Menu" -> {
                for (line in -1..1) {
                    val y = center.y + line * radius * 0.26f
                    drawLine(
                        if (active || ghost) legend else accent,
                        Offset(center.x - radius * 0.34f, y),
                        Offset(center.x + radius * 0.34f, y),
                        radius * 0.105f,
                        StrokeCap.Round,
                        alpha = alpha,
                    )
                }
            }
        }
    }

    private fun DrawScope.triangle(
        center: Offset,
        size: Float,
        dx: Float,
        dy: Float,
        color: Color,
        alpha: Float,
    ) {
        val tip = center + Offset(dx, dy) * size
        val base = center - Offset(dx, dy) * (size * 0.73f)
        val side = Offset(-dy, dx) * size
        val path = Path()
        path.moveTo(tip.x, tip.y)
        path.lineTo(base.x - side.x, base.y - side.y)
        path.lineTo(base.x + side.x, base.y + side.y)
        path.close()
        drawPath(path, color, alpha)
    }

    fun DrawScope.directions(
        center: Offset,
        radius: Float,
        cButtons: Boolean,
        engine: ApexInputEngine,
        selection: Color?,
        alpha: Float,
    ) {
        plate(center, radius, alpha)
        val direction = engine.dpadDirection("apex:dpad")
        val distance = radius * if (cButtons) N64CButton.DISTANCE else 0.59f
        val cap = radius * if (cButtons) N64CButton.RADIUS * 0.79f else 0.315f
        for (arrow in N64CButton.entries) {
            val dx = arrow.dx
            val dy = arrow.dy
            val active =
                if (cButtons) {
                    engine.isCButtonPressed(arrow)
                } else {
                    (dx != 0f && direction.first == dx) || (dy != 0f && direction.second == dy)
                }
            val at = center + Offset(dx, dy) * distance
            val yellow = cButtons && !apex && !ghost && !active && selection == null
            val color =
                when {
                    selection != null -> selection
                    active -> pressed
                    yellow -> Color(0xFFFFD447)
                    else -> charcoal
                }
            key(at, cap, color, alpha)
            if (cButtons) {
                triangle(at, cap * 0.34f, dx, dy, if (yellow) well else legend, alpha)
            } else {
                val tip = at + Offset(dx, dy) * (cap * 0.17f)
                val base = at - Offset(dx, dy) * (cap * 0.15f)
                val side = Offset(-dy, dx) * (cap * 0.31f)
                drawLine(legend, base - side, tip, cap * 0.14f, StrokeCap.Round, alpha = alpha)
                drawLine(legend, base + side, tip, cap * 0.14f, StrokeCap.Round, alpha = alpha)
            }
        }
    }

    fun DrawScope.stick(
        center: Offset,
        radius: Float,
        vector: Pair<Float, Float>,
        selection: Color?,
        alpha: Float,
    ) {
        plate(center, radius, alpha)
        val knob = center + Offset(vector.first, vector.second) * (radius * 0.48f)
        val active = vector.first != 0f || vector.second != 0f
        drawCircle(if (active) pressed else accent, radius * 0.55f, knob, alpha)
        drawCircle(selection ?: charcoal, radius * 0.49f, knob, alpha)
        for (i in -1..1) {
            val x = knob.x + i * radius * 0.13f
            val half = radius * if (i == 0) 0.17f else 0.11f
            drawLine(
                legend,
                Offset(x, knob.y - half),
                Offset(x, knob.y + half),
                radius * 0.035f,
                StrokeCap.Round,
                alpha = alpha * 0.45f,
            )
        }
    }
}
