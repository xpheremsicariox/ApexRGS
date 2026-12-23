package com.swordfish.touchinput.radial.settings

import androidx.compose.runtime.compositionLocalOf

/**
 * Which individual controls are hidden or moved, and whether the edit
 * overlay is up. Hidden controls are not composed in play (invisible and
 * non-touchable); in edit mode they render ghosted so they can be found
 * and unhidden. In edit mode every control can be tapped to select it
 * and dragged anywhere; [onMoveControl] receives screen-fraction deltas.
 */
data class TouchControlVisibility(
    val hiddenControls: Set<String> = emptySet(),
    val hideAll: Boolean = false,
    val editMode: Boolean = false,
    val controlOffsets: Map<String, TouchControlOffset> = emptyMap(),
    val selectedControlId: String? = null,
    val onSelectControl: (String) -> Unit = {},
    val onMoveControl: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onDragActiveChange: (Boolean) -> Unit = {},
) {
    fun isHidden(controlId: String): Boolean = hideAll || controlId in hiddenControls

    /** True when the control should not be composed at all right now. */
    fun isGone(controlId: String): Boolean = isHidden(controlId) && !editMode

    /** Ghost alpha for a hidden control shown during editing, else full. */
    fun alphaFor(controlId: String): Float = if (isHidden(controlId) && editMode) GHOST_ALPHA else 1f

    fun offsetFor(controlId: String): TouchControlOffset =
        controlOffsets[controlId]?.normalized() ?: TouchControlOffset()

    fun hasOffset(controlId: String): Boolean = !offsetFor(controlId).isZero()

    companion object {
        const val GHOST_ALPHA = 0.3f
    }
}

val LocalTouchControlVisibility =
    compositionLocalOf { TouchControlVisibility() }
