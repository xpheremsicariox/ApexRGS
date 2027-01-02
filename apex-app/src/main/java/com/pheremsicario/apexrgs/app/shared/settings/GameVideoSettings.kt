package com.pheremsicario.apexrgs.app.shared.settings

import kotlin.math.roundToInt

data class GameVideoSettings(
    val profile: PerformanceProfile,
    val screenFilter: String,
    val hdQuality: HDModeQuality?,
    val immersiveMode: Boolean,
    val batterySaver: Boolean = false,
    /** Why the saver overlay is on: battery-preset, global-switch, both, or null. Logged every launch. */
    val batterySaverSource: String? = null,
    val ps2Graphics: Ps2Graphics? = null,
) {
    // Reduce only the EGL buffer. Keep touch coordinates and the core's timing unchanged.
    val maxSurfaceHeight: Int?
        get() =
            when {
                batterySaver && ps2Graphics != null -> 480
                batterySaver -> PerformanceProfile.SPEED.maxHeight
                else -> profile.maxHeight
            }

    // The materialized adaptive row decides; the profile label no
    // longer forces it. Quality's bundle simply writes it off.
    val adaptivePs2Output: Boolean
        get() =
            ps2Graphics != null &&
                ps2Graphics.adaptiveOutput &&
                !batterySaver &&
                (ps2Graphics.scale == null || ps2Graphics.scale == "auto" || ps2Graphics.scale == "1x")

    fun resolve(
        lowRam: Boolean,
        glesVersion: Int,
    ): GameVideoSettings {
        if (maxSurfaceHeight != null) {
            return copy(screenFilter = "smooth", hdQuality = null, immersiveMode = false)
        }

        return when {
            hdQuality != null && glesVersion < 3 -> copy(hdQuality = HDModeQuality.LOW)
            hdQuality == null && screenFilter == "auto" && (lowRam || glesVersion < 3) -> copy(screenFilter = "smooth")
            else -> this
        }
    }

    // Keep the view and touch coordinates at layout size. Only scale the EGL surface.
    fun fixedSurfaceSize(
        width: Int,
        height: Int,
    ): Pair<Int, Int>? {
        val shortEdge = maxSurfaceHeight?.toFloat() ?: return null
        if (width <= 0 || height <= 0) return null

        val longEdge = shortEdge * 16 / 9
        val scale = minOf(longEdge / maxOf(width, height), shortEdge / minOf(width, height))
        if (scale >= 1f) return null

        // Keep even dimensions for video pipelines with chroma subsampling.
        fun even(value: Int): Int = (value - value % 2).coerceAtLeast(2)
        return even((width * scale).roundToInt()) to even((height * scale).roundToInt())
    }
}
