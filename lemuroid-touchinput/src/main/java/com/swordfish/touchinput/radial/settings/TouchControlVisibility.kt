package com.swordfish.touchinput.radial.settings

import androidx.compose.runtime.compositionLocalOf

/**
 * Which individual controls are hidden, and whether the edit overlay is up.
 * Hidden controls are not composed in play (invisible and non-touchable);
 * in edit mode they render ghosted so they can be found and unhidden.
 */
data class TouchControlVisibility(
    val hiddenControls: Set<String> = emptySet(),
    val hideAll: Boolean = false,
    val editMode: Boolean = false,
) {
    fun isHidden(controlId: String): Boolean = hideAll || controlId in hiddenControls

    /** True when the control should not be composed at all right now. */
    fun isGone(controlId: String): Boolean = isHidden(controlId) && !editMode

    /** Ghost alpha for a hidden control shown during editing, else full. */
    fun alphaFor(controlId: String): Float = if (isHidden(controlId) && editMode) GHOST_ALPHA else 1f

    companion object {
        const val GHOST_ALPHA = 0.3f
    }
}

val LocalTouchControlVisibility =
    compositionLocalOf { TouchControlVisibility() }
