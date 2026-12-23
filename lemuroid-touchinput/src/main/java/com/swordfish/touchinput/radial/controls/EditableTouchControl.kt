package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility

/**
 * Applies a control's saved free-move offset, and in edit mode makes the
 * control itself the drag handle: tap selects it, drag moves it anywhere.
 * The selected control gets a red outline, other controls a faint one so
 * it is obvious every button can be grabbed. Game input is already
 * swallowed by the view model while editing, so dragging never presses
 * the button in game.
 */
@Composable
fun Modifier.editableTouchControl(controlId: String): Modifier {
    val visibility = LocalTouchControlVisibility.current
    val currentVisibility by rememberUpdatedState(visibility)
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.coerceAtLeast(1)
    val screenHeightDp = configuration.screenHeightDp.coerceAtLeast(1)
    val offset = visibility.offsetFor(controlId)

    var result =
        this.offset(
            x = (screenWidthDp * offset.x).dp,
            y = (screenHeightDp * offset.y).dp,
        )
    if (!visibility.editMode) return result

    val selected = visibility.selectedControlId == controlId
    result =
        result
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) Color(0xFFD92632) else Color.White.copy(alpha = 0.35f),
                shape = CircleShape,
            ).pointerInput(controlId) {
                detectTapGestures(onTap = { currentVisibility.onSelectControl(controlId) })
            }.pointerInput(controlId, screenWidthDp, screenHeightDp) {
                detectDragGestures(
                    onDragStart = {
                        currentVisibility.onSelectControl(controlId)
                        currentVisibility.onDragActiveChange(true)
                    },
                    onDragEnd = { currentVisibility.onDragActiveChange(false) },
                    onDragCancel = { currentVisibility.onDragActiveChange(false) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentVisibility.onMoveControl(
                            controlId,
                            dragAmount.x / (screenWidthDp * density),
                            dragAmount.y / (screenHeightDp * density),
                        )
                    },
                )
            }
    return result
}
