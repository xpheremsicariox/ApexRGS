package com.swordfish.touchinput.radial.controls

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun LemuroidControlButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    label: String? = null,
    icon: Int? = null,
    // Set when a layout renders the same key twice (e.g. N64 Z), so this
    // instance moves/hides separately from its twin. See
    // TouchControlIds.keyInstance.
    editControlId: String? = null,
) {
    val theme = LocalLemuroidPadTheme.current
    val visibility = LocalTouchControlVisibility.current
    val controlId = editControlId ?: TouchControlIds.key(id.value)
    // The menu button always stays, so hidden controls can be brought back.
    if (id.value != KeyEvent.KEYCODE_BUTTON_MODE && visibility.isGone(controlId)) {
        Box(modifier = modifier.padding(theme.padding))
        return
    }
    ControlButton(
        modifier =
            modifier
                .editableTouchControl(
                    controlId,
                ).padding(theme.padding)
                .alpha(visibility.alphaFor(controlId)),
        id = id,
        foreground = { LemuroidButtonForeground(pressed = it, icon = icon, label = label) },
        background = { LemuroidControlBackground() },
    )
}
