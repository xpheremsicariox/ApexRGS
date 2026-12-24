package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.settings.TouchControlVisibility
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlin.math.cos
import kotlin.math.sin

/**
 * Face buttons always render as individual buttons, in edit mode and
 * in play, at the exact same positions and size. There is no composite
 * cluster rendering and no cluster background circle: switching modes
 * must never move a button, and a moved/hidden button must never
 * regain the big cluster dial behind it. (Trade-off: no slide-between
 * -buttons composite; each button is its own touch target, which is
 * also what makes single-button dragging honest.)
 */
context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    rotationInDegrees: Float = 0f,
    ids: PersistentList<Id.Key>,
    applyPadding: Boolean = true,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val visibility = LocalTouchControlVisibility.current
    IndividualFaceButtons(
        modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier },
        positions =
            FaceButtonGeometry
                .positions(ids.size, rotationInDegrees)
                .mapIndexed { index, center ->
                    FaceButtonPosition(
                        id = ids[index],
                        centerX = center.first,
                        centerY = center.second,
                        sizeFraction = FaceButtonGeometry.BUTTON_FRACTION,
                    )
                },
        visibility = visibility,
        idsForegrounds = idsForegrounds,
    )
}

context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    primaryAnchors: PersistentList<Anchor<Id.Key>>,
    applyPadding: Boolean = true,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val visibility = LocalTouchControlVisibility.current
    IndividualFaceButtons(
        modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier },
        positions =
            primaryAnchors.flatMap { anchor ->
                anchor.buttons.map { id ->
                    FaceButtonPosition(
                        id = id,
                        centerX = anchor.position.x * FaceButtonGeometry.ANCHOR_SPREAD_FRACTION,
                        centerY = anchor.position.y * FaceButtonGeometry.ANCHOR_SPREAD_FRACTION,
                        sizeFraction = FaceButtonGeometry.ANCHOR_BUTTON_FRACTION,
                    )
                }
            },
        visibility = visibility,
        idsForegrounds = idsForegrounds,
    )
}

/**
 * Diamond geometry for face clusters, as fractions of the cluster
 * size. Pure math so tests can prove every default button sits fully
 * inside the cluster box (extent <= 0.5), buttons do not overlap each
 * other, and the four-button diamond puts index 3 on top, 0 right,
 * 1 bottom, 2 left (PSX order: circle, cross, square, triangle).
 */
object FaceButtonGeometry {
    const val RADIUS_FRACTION = 0.30f
    const val BUTTON_FRACTION = 0.38f

    // Central-anchor clusters (Genesis 6 / Arcade 6): anchor positions
    // are normalized to the dial radius, spread to match the dial.
    const val ANCHOR_SPREAD_FRACTION = 0.36f
    const val ANCHOR_BUTTON_FRACTION = 0.30f

    /** Button centers (x, y) as fractions of cluster size, from center. */
    fun positions(
        count: Int,
        rotationInDegrees: Float = 0f,
    ): List<Pair<Float, Float>> {
        if (count <= 0) return emptyList()
        if (count == 1) return listOf(0f to 0f)
        return (0 until count).map { index ->
            val angle = Math.toRadians((rotationInDegrees + index * 360f / count).toDouble())
            (cos(angle).toFloat() * RADIUS_FRACTION) to (sin(angle).toFloat() * RADIUS_FRACTION)
        }
    }
}

private data class FaceButtonPosition(
    val id: Id.Key,
    /** Button center as a fraction of the cluster size, from its center. */
    val centerX: Float,
    val centerY: Float,
    val sizeFraction: Float,
)

/**
 * Face buttons as separate controls at their normal diamond spots,
 * each with its own saved offset and edit-mode drag handle. The box
 * always fills the primary-dial slot in both modes: if it wrapped its
 * content in one mode and filled in the other, the cluster center
 * would shift between edit and play (the PS1 Triangle-under-Start /
 * buttons-clipped-off-bottom bug). No cluster background is drawn;
 * each button carries its own background.
 */
context(PadKitScope)
@Composable
private fun IndividualFaceButtons(
    modifier: Modifier,
    positions: List<FaceButtonPosition>,
    visibility: TouchControlVisibility,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val clusterSize = min(maxWidth, maxHeight)
        positions.forEach { position ->
            val controlId = TouchControlIds.key(position.id.value)
            if (visibility.isGone(controlId)) return@forEach
            val buttonSize = clusterSize * position.sizeFraction
            ControlButton(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = clusterSize * position.centerX,
                            y = clusterSize * position.centerY,
                        ).size(buttonSize)
                        .editableTouchControl(controlId, clampOnScreen = true)
                        .alpha(visibility.alphaFor(controlId)),
                id = position.id,
                foreground = { pressed ->
                    Box(Modifier.padding(2.dp)) {
                        (idsForegrounds[position.id]!!)(pressed)
                    }
                },
                background = { LemuroidControlBackground() },
            )
        }
    }
}
