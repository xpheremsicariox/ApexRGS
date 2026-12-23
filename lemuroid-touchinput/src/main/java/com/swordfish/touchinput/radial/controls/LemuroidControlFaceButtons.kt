package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.ui.LemuroidCompositeForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.controls.ControlFaceButtons
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet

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
    val visibleIds =
        ids.filterNot { visibility.isGone(TouchControlIds.key(it.value)) }.toPersistentList()
    if (visibleIds.isEmpty()) {
        Box(modifier = modifier.run { if (applyPadding) padding(theme.padding) else modifier })
        return
    }
    ControlFaceButtons(
        modifier =
            modifier
                .run { if (applyPadding) padding(theme.padding) else modifier },
        includeComposite = includeComposite,
        ids = visibleIds,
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
