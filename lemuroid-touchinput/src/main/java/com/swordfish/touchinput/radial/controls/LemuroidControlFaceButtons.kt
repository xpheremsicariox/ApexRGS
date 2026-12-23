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
import com.swordfish.touchinput.radial.ui.LemuroidCompositeForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.controls.ControlButton
import gg.padkit.controls.ControlFaceButtons
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlin.math.cos
import kotlin.math.sin

context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    rotationInDegrees: Float = 0f,
    ids: PersistentList<Id.Key>,
    includeComposite: Boolean = true,
    applyPadding: Boolean = true,
    trackPointers: Boolean = true,
    background: @Composable () -> Unit = { LemuroidControlBackground() },
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val visibility = LocalTouchControlVisibility.current
    // Untouched clusters keep the PadKit composite (slide between buttons).
    // In edit mode, or once a button is moved/hidden, buttons render
    // individually so each one can be dragged anywhere and hiding one
    // never reflows the others.
    val customized =
        visibility.editMode ||
            ids.any {
                visibility.hasOffset(TouchControlIds.key(it.value)) ||
                    visibility.isHidden(TouchControlIds.key(it.value))
            }
    if (customized) {
        IndividualFaceButtons(
            modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier },
            positions =
                ids.mapIndexed { index, id ->
                    val angle = Math.toRadians((rotationInDegrees + index * 360f / ids.size).toDouble())
                    FaceButtonPosition(
                        id = id,
                        centerX = cos(angle).toFloat() * FACE_RADIUS_FRACTION,
                        centerY = sin(angle).toFloat() * FACE_RADIUS_FRACTION,
                        sizeFraction = FACE_BUTTON_FRACTION,
                    )
                },
            visibility = visibility,
            background = background,
            idsForegrounds = idsForegrounds,
        )
        return
    }
    ControlFaceButtons(
        modifier =
            modifier
                .run { if (applyPadding) padding(theme.padding) else modifier },
        includeComposite = includeComposite,
        ids = ids,
        trackPointers = trackPointers,
        rotationInDegrees = rotationInDegrees,
        foreground = { id, pressed ->
            Box(Modifier.alpha(visibility.alphaFor(TouchControlIds.key(id.value)))) {
                (idsForegrounds[id]!!)(pressed)
            }
        },
        background = background,
        foregroundComposite = { LemuroidCompositeForeground(it) },
    )
}

context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    primaryAnchors: PersistentList<Anchor<Id.Key>>,
    background: @Composable () -> Unit = { LemuroidControlBackground() },
    applyPadding: Boolean = true,
    trackPointers: Boolean = true,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val visibility = LocalTouchControlVisibility.current
    val allIds = primaryAnchors.flatMap { it.buttons }
    val customized =
        visibility.editMode ||
            allIds.any {
                visibility.hasOffset(TouchControlIds.key(it.value)) ||
                    visibility.isHidden(TouchControlIds.key(it.value))
            }
    if (customized) {
        IndividualFaceButtons(
            modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier },
            positions =
                primaryAnchors.flatMap { anchor ->
                    anchor.buttons.map { id ->
                        FaceButtonPosition(
                            id = id,
                            centerX = anchor.position.x * ANCHOR_SPREAD_FRACTION,
                            centerY = anchor.position.y * ANCHOR_SPREAD_FRACTION,
                            sizeFraction = ANCHOR_BUTTON_FRACTION,
                        )
                    }
                },
            visibility = visibility,
            background = background,
            idsForegrounds = idsForegrounds,
        )
        return
    }
    val visibleAnchors =
        primaryAnchors
            .mapNotNull { anchor ->
                val buttons =
                    anchor.buttons
                        .filterNot { visibility.isGone(TouchControlIds.key(it.value)) }
                        .toPersistentSet()
                if (buttons.isEmpty()) null else anchor.copy(buttons = buttons)
            }.toPersistentList()
    if (visibleAnchors.isEmpty()) {
        Box(modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier })
        return
    }
    ControlFaceButtons(
        modifier =
            modifier
                .run { if (applyPadding) padding(theme.padding) else modifier },
        primaryAnchors = visibleAnchors,
        compositeAnchors = persistentListOf(),
        trackPointers = trackPointers,
        foreground = { id, pressed ->
            Box(Modifier.alpha(visibility.alphaFor(TouchControlIds.key(id.value)))) {
                (idsForegrounds[id]!!)(pressed)
            }
        },
        background = background,
        foregroundComposite = { LemuroidCompositeForeground(it) },
    )
}

private data class FaceButtonPosition(
    val id: Id.Key,
    /** Button center as a fraction of the cluster size, from its center. */
    val centerX: Float,
    val centerY: Float,
    val sizeFraction: Float,
)

/**
 * Face buttons as separate controls at their normal diamond spots, each
 * with its own saved offset and edit-mode drag handle.
 */
context(PadKitScope)
@Composable
private fun IndividualFaceButtons(
    modifier: Modifier,
    positions: List<FaceButtonPosition>,
    visibility: TouchControlVisibility,
    background: @Composable () -> Unit,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    BoxWithConstraints(modifier = modifier) {
        val clusterSize = min(maxWidth, maxHeight)
        if (!visibility.editMode) {
            Box(Modifier.fillMaxSize()) { background() }
        }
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
                        .editableTouchControl(controlId)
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

// Diamond geometry matching the composite dial: buttons sit on a ring
// around the cluster center.
private const val FACE_RADIUS_FRACTION = 0.30f
private const val FACE_BUTTON_FRACTION = 0.38f

// Central-anchor clusters (Genesis 6 / Arcade 6): anchor positions are
// normalized to the dial radius, spread to match the composite layout.
private const val ANCHOR_SPREAD_FRACTION = 0.36f
private const val ANCHOR_BUTTON_FRACTION = 0.30f
