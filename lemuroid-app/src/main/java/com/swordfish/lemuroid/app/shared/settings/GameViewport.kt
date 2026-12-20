package com.swordfish.lemuroid.app.shared.settings

/** Fractions of the available game area. The core still fits its original aspect ratio inside this box. */
data class GameViewport(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun scaled(
        size: String,
        alignment: String,
    ): GameViewport {
        val scale =
            when (size) {
                "90" -> 0.9f
                "80" -> 0.8f
                "70" -> 0.7f
                else -> return this
            }
        val dx = (right - left) * (1 - scale) / 2
        val dy = (bottom - top) * (1 - scale)
        val offset =
            when (alignment) {
                "top" -> 0f
                "bottom" -> dy
                else -> dy / 2
            }
        return GameViewport(left + dx, top + offset, right - dx, bottom - dy + offset)
    }
}
