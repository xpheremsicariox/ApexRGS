package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Pad
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Side
import com.swordfish.touchinput.controller.R as TouchR

@Composable
internal fun MenuEditTouchControls(
    viewModel: BaseGameScreenViewModel,
    controllerConfig: ControllerConfig,
    settings: Settings,
) {
    var side by remember { mutableStateOf(Side.BOTH) }
    val pad = settings.pad(side)

    fun edit(change: Pad.() -> Pad) = viewModel.updateTouchControllerSettings(settings.edit(side, change))

    Dialog(onDismissRequest = { viewModel.showEditControls(false) }) {
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Side.entries.forEach { target ->
                        val label =
                            when (target) {
                                Side.BOTH -> R.string.touch_both
                                Side.LEFT -> R.string.touch_left
                                Side.RIGHT -> R.string.touch_right
                            }
                        FilterChip(
                            selected = side == target,
                            onClick = { side = target },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    PadSlider(R.string.touch_size, pad.scale) { edit { copy(scale = it) } }
                    PadSlider(R.string.touch_horizontal, pad.marginX) { edit { copy(marginX = it) } }
                    PadSlider(R.string.touch_vertical, pad.marginY) { edit { copy(marginY = it) } }
                    PadSlider(R.string.touch_opacity, settings.opacity) {
                        viewModel.updateTouchControllerSettings(settings.copy(opacity = it.coerceAtLeast(0.25f)))
                    }
                    TouchComboSettings(controllerConfig, settings, viewModel::updateTouchControllerSettings)
                    if (controllerConfig.allowTouchRotation) {
                        PadSlider(R.string.touch_rotation, pad.rotation) { edit { copy(rotation = it) } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val label = stringResource(R.string.touch_diagonals)
                        Text(label, modifier = Modifier.weight(1f))
                        Switch(
                            modifier = Modifier.semantics { contentDescription = label },
                            checked = settings.allowDiagonals,
                            onCheckedChange = {
                                viewModel.updateTouchControllerSettings(
                                    settings.copy(allowDiagonals = it),
                                )
                            },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { viewModel.resetTouchControls() }) {
                        Text(stringResource(R.string.touch_reset_layout))
                    }
                    TextButton(onClick = { viewModel.showEditControls(false) }) {
                        Text(stringResource(TouchR.string.touch_customize_button_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun PadSlider(
    labelId: Int,
    value: Float,
    onChange: (Float) -> Unit,
) {
    val label = stringResource(labelId)
    Text(label, style = MaterialTheme.typography.labelLarge)
    Slider(value = value, onValueChange = onChange, modifier = Modifier.semantics { contentDescription = label })
}

@Composable
private fun TouchComboSettings(
    controllerConfig: ControllerConfig,
    settings: Settings,
    onChange: (Settings) -> Unit,
) {
    val buttons = touchComboButtons(controllerConfig.touchControllerID)
    if (buttons.size < 2) return
    val enabled =
        settings.comboFirst?.let(buttons::containsKey) == true &&
            settings.comboSecond?.let(buttons::containsKey) == true &&
            settings.comboFirst != settings.comboSecond
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.touch_combo_enable), modifier = Modifier.weight(1f))
        Switch(
            checked = enabled,
            onCheckedChange = {
                onChange(
                    if (it) {
                        settings.copy(comboFirst = buttons.keys.first(), comboSecond = buttons.keys.elementAt(1))
                    } else {
                        settings.copy(comboFirst = null, comboSecond = null)
                    },
                )
            },
        )
    }
    if (enabled) {
        Text(stringResource(R.string.touch_combo_hint), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ComboPicker(buttons, settings.comboFirst, settings.comboSecond) {
                onChange(settings.copy(comboFirst = it))
            }
            ComboPicker(buttons, settings.comboSecond, settings.comboFirst) {
                onChange(settings.copy(comboSecond = it))
            }
        }
    }
}

@Composable
private fun ComboPicker(
    buttons: Map<Int, String>,
    selected: Int?,
    excluded: Int?,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(selected?.let { buttons[it] }.orEmpty())
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            buttons.filterKeys { it != excluded }.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelect(key)
                    },
                )
            }
        }
    }
}
