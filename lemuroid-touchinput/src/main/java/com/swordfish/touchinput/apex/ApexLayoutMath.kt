package com.swordfish.touchinput.apex

import kotlin.math.min

/**
 * Pure dp geometry for every touch control, shared by the renderer and
 * the bounds tests. Spec sizes are real dp at the default pad scale
 * (0.5): the old renderer multiplied them by 1.125 at default while
 * diamond spacing stayed unscaled, so face buttons overlapped and the
 * edge clamp squashed diamonds into the screen edge. Portrait anchors
 * are remapped through [portraitX] because landscape fractions plus
 * fixed-dp offsets cannot fit a 360dp-wide screen (the right face
 * button landed past the edge and was clamped on top of its neighbor).
 */
data class ApexControlBounds(
    val control: ApexControl,
    val centerXDp: Float,
    val centerYDp: Float,
    val radiusDp: Float,
    val halfWidthDp: Float,
    val halfHeightDp: Float,
) {
    val leftDp: Float get() = centerXDp - halfWidthDp
    val topDp: Float get() = centerYDp - halfHeightDp
    val rightDp: Float get() = centerXDp + halfWidthDp
    val bottomDp: Float get() = centerYDp + halfHeightDp
}

object ApexLayoutMath {
    /** Edge margin every default control keeps inside the safe area. */
    const val EDGE_MARGIN_DP = 6f

    /** Shoulder/system keys render as wide pills, like real pads. */
    private val pillLabels =
        setOf(
            "L",
            "R",
            "L1",
            "L2",
            "R1",
            "R2",
            "ZL",
            "ZR",
            "L soft",
            "R soft",
            "SELECT",
            "START",
            "L3",
            "R3",
            "MODE",
            "HOME",
            "PAUSE",
            "COIN",
            "RESET",
            "RUN",
            "OPTION",
            "MIC",
            "LID",
            "ROTATE",
            "DIFF A",
            "DIFF B",
            "OPT 1",
            "OPT 2",
            "⌨",
        )

    fun isPill(control: ApexControl): Boolean = control.label in pillLabels

    /**
     * Size multiplier for a pad-scale slider value. The slider reads
     * as a percent: stored 0.5 = 100% = exactly 1.0 so spec dp sizes
     * are the rendered dp sizes, stored 0 = 50%, stored 1 = 150%.
     * The old mapping (0.7 + 0.6x) showed the raw stored value as a
     * percent, so the true-size default read "50%" and a saved
     * 0.19 read "19%" — meaningless to the player.
     */
    fun padScaleFactor(padScale: Float): Float = 0.5f + padScale.coerceIn(0f, 1f)

    /** Slider percent (50..150) for a stored pad-scale value. */
    fun padScalePercent(padScale: Float): Float = padScaleFactor(padScale) * 100f

    /** Stored pad-scale value for a slider percent (50..150). */
    fun percentToPadScale(percent: Float): Float = (percent.coerceIn(50f, 150f) / 100f - 0.5f).coerceIn(0f, 1f)

    /**
     * Convert a pad-scale value saved under the old 0.7 + 0.6x
     * mapping to the new one, preserving the rendered size exactly:
     * 0.5 + new = 0.7 + 0.6 * old, so new = 0.2 + 0.6 * old. The
     * default 0.5 is the fixed point and stays 0.5 (100%).
     */
    fun migrateLegacyPadScale(legacy: Float): Float = (0.2f + 0.6f * legacy.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    /**
     * Shrink-to-fit factor for screens smaller than the 800x360
     * landscape / 360x800 portrait design space. Never grows past 1:
     * bigger screens keep the same dp pad at the edges.
     */
    fun fitScale(
        widthDp: Float,
        heightDp: Float,
    ): Float =
        if (widthDp >= heightDp) {
            min(widthDp / 800f, heightDp / 360f).coerceIn(0.6f, 1f)
        } else {
            // Portrait controls live in the bottom half below the game;
            // the old 0.78 cap shrank them into a tiny centered cluster
            // on Mike's phone. 0.92 keeps them thumb-sized while the
            // portrait anchor remap + edge clamp keep bounds inside.
            (0.92f * min(widthDp / 360f, heightDp / 800f)).coerceIn(0.6f, 0.92f)
        }

    // Landscape anchor fraction -> portrait anchor fraction. Left and
    // right clusters pull in from the edges, center pills spread out,
    // so clusters keep their shape instead of being edge-clamped.
    private val portraitXPoints =
        listOf(
            0f to 0.02f,
            0.07f to 0.11f,
            0.11f to 0.17f,
            0.16f to 0.30f,
            0.18f to 0.33f,
            0.36f to 0.26f,
            0.375f to 0.27f,
            0.455f to 0.42f,
            0.5f to 0.5f,
            0.545f to 0.58f,
            0.625f to 0.73f,
            0.74f to 0.56f,
            0.75f to 0.56f,
            0.815f to 0.68f,
            0.845f to 0.72f,
            0.885f to 0.82f,
            0.915f to 0.88f,
            0.93f to 0.90f,
            0.94f to 0.90f,
            1f to 0.97f,
        )

    fun portraitX(anchorX: Float): Float {
        val points = portraitXPoints
        if (anchorX <= points.first().first) return points.first().second
        for (index in 1 until points.size) {
            val (x1, y1) = points[index]
            if (anchorX <= x1) {
                val (x0, y0) = points[index - 1]
                if (x1 == x0) return y1
                return y0 + (y1 - y0) * (anchorX - x0) / (x1 - x0)
            }
        }
        return points.last().second
    }

    /**
     * Bounds of one control in dp inside a [widthDp] x [heightDp] safe
     * area. [padScale] is the side's size slider (0..1, default 0.5),
     * [controlScale] the per-button multiplier, [offsetX]/[offsetY]
     * the saved user drag offset as a screen fraction. The whole
     * control (pill width included, not just its hit radius) is kept
     * inside the edge margin.
     */
    fun bounds(
        control: ApexControl,
        widthDp: Float,
        heightDp: Float,
        padScale: Float = 0.5f,
        controlScale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ): ApexControlBounds {
        val portrait = heightDp > widthDp
        val fit = fitScale(widthDp, heightDp)
        val sizeScale = padScaleFactor(padScale) * controlScale.coerceIn(0.6f, 1.8f) * fit
        val radius = control.sizeDp / 2f * sizeScale
        val halfWidth = if (isPill(control)) control.sizeDp * 0.625f * sizeScale else radius
        val halfHeight = if (isPill(control)) control.sizeDp * 0.275f * sizeScale else radius
        val anchorX = if (portrait && !control.isMenu) portraitX(control.anchorX) else control.anchorX
        val anchorY =
            when {
                control.isMenu -> control.anchorY
                // Bottom system-pill row (SELECT/START/L3/R3 at
                // landscape y=0.93) pins near the portrait foot so
                // the enlarged portrait face diamond cannot overlap
                // START (SNES face-bottom overlapped it at fit 0.92).
                portrait && control.anchorY >= 0.90f -> 0.955f
                portrait -> 0.52f + control.anchorY * 0.44f
                else -> control.anchorY
            }
        // Diamond/row spacing scales with the same fit factor as the
        // buttons, so spacing and diameter shrink together on small
        // screens instead of buttons collapsing onto each other.
        val centerX =
            ((anchorX + offsetX) * widthDp + control.offsetXDp * fit)
                .coerceIn(
                    halfWidth + EDGE_MARGIN_DP,
                    (widthDp - halfWidth - EDGE_MARGIN_DP)
                        .coerceAtLeast(halfWidth + EDGE_MARGIN_DP),
                )
        val centerY =
            ((anchorY + offsetY) * heightDp + control.offsetYDp * fit)
                .coerceIn(
                    halfHeight + EDGE_MARGIN_DP,
                    (heightDp - halfHeight - EDGE_MARGIN_DP)
                        .coerceAtLeast(halfHeight + EDGE_MARGIN_DP),
                )
        return ApexControlBounds(control, centerX, centerY, radius, halfWidth, halfHeight)
    }
}
