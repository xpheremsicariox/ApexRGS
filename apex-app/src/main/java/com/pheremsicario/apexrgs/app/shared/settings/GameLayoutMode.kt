package com.pheremsicario.apexrgs.app.shared.settings

/**
 * Landscape layout presets. Compact/Mini keep the game centered in the
 * black space between the touch pads (SNES-style side margins) instead of
 * overlaying controls on a full-screen game, e.g. PSP/PS2 widescreen.
 */
enum class GameLayoutMode {
    FULL,
    COMPACT,
    MINI,
    ;

    /** Side-margin pads instead of overlaying the game (landscape only). */
    fun forceSideMargins(isLandscape: Boolean): Boolean = isLandscape && this != FULL

    /** Extra horizontal viewport inset, as a fraction of screen width. */
    fun viewportInsetFraction(): Float =
        when (this) {
            FULL, COMPACT -> 0f
            MINI -> 0.06f
        }

    companion object {
        fun parse(value: String?): GameLayoutMode =
            when (value) {
                "compact" -> COMPACT
                "mini" -> MINI
                else -> FULL
            }
    }
}
