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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility

/**
 * Applies a control's saved free-move offset, and in edit mode makes the
 * control itself the drag handle: tap selects it, drag moves it anywhere.
 * The selected control gets a red outline, other controls a faint one so
 * it is obvious every button can be grabbed. Game input is already
 * swallowed by the view model while editing, so dragging never presses
 * the button in game.
 *
 * With [clampOnScreen], the control (including its full size/radius) is
 * kept fully on screen in both modes: if a saved or dragged offset puts
 * any part past an edge, the offset is corrected back by exactly the
 * overflow. This also rescues layouts saved before the clamp existed.
 */
@Composable
fun Modifier.editableTouchControl(
    controlId: String,
    clampOnScreen: Boolean = false,
): Modifier {
    val visibility = LocalTouchControlVisibility.current
    val currentVisibility by rememberUpdatedState(visibility)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val screenWidthDp = configuration.screenWidthDp.coerceAtLeast(1)
    val screenHeightDp = configuration.screenHeightDp.coerceAtLeast(1)
    val offset = visibility.offsetFor(controlId)

    var result =
        this.offset(
            x = (screenWidthDp * offset.x).dp,
            y = (screenHeightDp * offset.y).dp,
        )
    if (clampOnScreen) {
        val screenWidthPx = screenWidthDp * density
        val screenHeightPx = screenHeightDp * density
        result =
            result.onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                val correction =
                    OnScreenClamp.correction(
                        left = bounds.left,
                        top = bounds.top,
                        right = bounds.right,
                        bottom = bounds.bottom,
                        screenWidth = screenWidthPx,
                        screenHeight = screenHeightPx,
                    )
                if (correction.first != 0f || correction.second != 0f) {
                    currentVisibility.onMoveControl(
                        controlId,
                        correction.first / screenWidthPx,
                        correction.second / screenHeightPx,
                    )
                }
            }
    }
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
                            dragAmount.x / (screenWidthDp * this.density),
                            dragAmount.y / (screenHeightDp * this.density),
                        )
                    },
                )
            }
    return result
}

/**
 * Pure on-screen clamp math, in pixels. Returns the (dx, dy) shift
 * that brings the whole bounds back inside the screen, or (0, 0) when
 * already fully inside (within a small epsilon, so layout rounding
 * never causes a correction loop). An axis where the control is
 * larger than the screen is left alone.
 */
object OnScreenClamp {
    private const val EPSILON_PX = 2f

    fun correction(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        screenWidth: Float,
        screenHeight: Float,
    ): Pair<Float, Float> {
        val dx =
            when {
                right - left >= screenWidth -> 0f
                left < -EPSILON_PX -> -left
                right > screenWidth + EPSILON_PX -> screenWidth - right
                else -> 0f
            }
        val dy =
            when {
                bottom - top >= screenHeight -> 0f
                top < -EPSILON_PX -> -top
                bottom > screenHeight + EPSILON_PX -> screenHeight - bottom
                else -> 0f
            }
        return dx to dy
    }
}
