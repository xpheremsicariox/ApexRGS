package com.pheremsicario.apexrgs.touchinput.apex

import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControlOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Side
import kotlin.math.max
import kotlin.math.min

/** Use the same safe-area coordinates for the overlay, selection, and stored edits. */
fun Settings.controlBounds(
    control: ApexControl,
    width: Float,
    height: Float,
): ApexControlBounds {
    val sideScale =
        when {
            control.anchorX < 0.35f -> pad(Side.LEFT).scale
            control.anchorX > 0.65f -> pad(Side.RIGHT).scale
            else -> scale
        }
    val offset = apexOffset(control)
    return ApexLayoutMath.bounds(
        control,
        width,
        height,
        sideScale,
        scaleFor(control.id),
        offset.first,
        offset.second,
        ApexButtonStyle.fromSetting(buttonStyle),
    )
}

data class ApexEditBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(
        x: Float,
        y: Float,
    ): Boolean = x in left..right && y in top..bottom

    fun select(bounds: List<ApexControlBounds>): Set<String> =
        bounds.filter { contains(it.centerXDp, it.centerYDp) }.mapTo(mutableSetOf()) { it.control.id }

    companion object {
        fun between(
            x: Float,
            y: Float,
            endX: Float,
            endY: Float,
        ) = ApexEditBox(min(x, endX), min(y, endY), max(x, endX), max(y, endY))
    }
}

/** Snapshot at gesture start. Each preview is a single settings update for the entire selection. */
class ApexControlGroup(
    private val settings: Settings,
    private val width: Float,
    private val height: Float,
    private val members: List<ApexControlBounds>,
) {
    init {
        require(members.isNotEmpty() && width > 0 && height > 0)
    }

    val box =
        ApexEditBox(
            members.minOf { it.leftDp },
            members.minOf { it.topDp },
            members.maxOf { it.rightDp },
            members.maxOf { it.bottomDp },
        )
    private val centerX = (box.left + box.right) / 2f
    private val centerY = (box.top + box.bottom) / 2f
    private val margin = ApexLayoutMath.EDGE_MARGIN_DP
    private val minFactor = members.maxOf { 0.6f / settings.scaleFor(it.control.id) }
    private val maxFactor =
        minOf(
            members.minOf { 1.8f / settings.scaleFor(it.control.id) },
            (width - 2 * margin) / (box.right - box.left),
            (height - 2 * margin) / (box.bottom - box.top),
        ).coerceAtLeast(1f)

    val canGrow get() = maxFactor > 1.0001f
    val canShrink get() = minFactor < 0.9999f

    private fun Settings.place(
        key: ApexControlBounds,
        x: Float,
        y: Float,
    ): Settings =
        withApexOffset(
            key.control,
            TouchControlOffset((x - key.originXDp) / width, (y - key.originYDp) / height),
        )

    fun move(
        dx: Float,
        dy: Float,
        snap: Boolean,
    ): Settings {
        fun align(
            value: Float,
            extent: Float,
        ) = if (snap) TouchControllerSettingsManager.snapOffset(value / extent) * extent else value
        return transform(align(centerX + dx, width), align(centerY + dy, height), 1f)
    }

    fun resize(factor: Float): Settings = transform(centerX, centerY, factor.coerceIn(minFactor, maxFactor))

    // Clamp the whole box once, so a key reaching an edge never squashes its neighbours.
    private fun transform(
        x: Float,
        y: Float,
        factor: Float,
    ): Settings {
        fun fit(
            value: Float,
            span: Float,
            extent: Float,
        ): Float {
            val inset = margin + span * factor / 2f
            return value.coerceIn(inset, (extent - inset).coerceAtLeast(inset))
        }
        val targetX = fit(x, box.right - box.left, width)
        val targetY = fit(y, box.bottom - box.top, height)
        var result = settings
        for (key in members) {
            val id = key.control.id
            if (factor != 1f) result = result.withControlScale(id, settings.scaleFor(id) * factor)
            result =
                result.place(
                    key,
                    targetX + (key.centerXDp - centerX) * factor,
                    targetY + (key.centerYDp - centerY) * factor,
                )
        }
        return result
    }

    /** Reject impossible edge swaps instead of silently shifting a larger button. */
    fun swap(): Settings? {
        if (members.size != 2) return null
        val (a, b) = members
        val next = settings.place(a, b.centerXDp, b.centerYDp).place(b, a.centerXDp, a.centerYDp)

        fun reaches(
            key: ApexControlBounds,
            target: ApexControlBounds,
        ): Boolean {
            val moved = next.controlBounds(key.control, width, height)
            return kotlin.math.abs(moved.centerXDp - target.centerXDp) < 0.01f &&
                kotlin.math.abs(moved.centerYDp - target.centerYDp) < 0.01f
        }
        return next.takeIf { reaches(a, b) && reaches(b, a) }
    }
}
