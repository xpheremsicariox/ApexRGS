package com.pheremsicario.apexrgs.app.shared.settings

/** Fractions of the available game area. The core still fits its original aspect ratio inside this box. */
data class GameViewport(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun scaled(
        size: String,
        alignment: String,
    ): GameViewport {
        val percent = size.toIntOrNull() ?: return this
        if (percent !in 50..99) return this
        val scale = percent / 100f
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
