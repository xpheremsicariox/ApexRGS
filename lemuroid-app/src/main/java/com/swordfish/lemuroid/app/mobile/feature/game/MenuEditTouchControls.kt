package com.swordfish.lemuroid.app.mobile.feature.game

import android.view.KeyEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.settings.TouchControlOffset
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Pad
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Side
import com.swordfish.touchinput.controller.R as TouchR

/**
 * Edit controls overlay: a slim top toolbar that never covers the game,
 * plus an optional expanded panel. Buttons themselves are the drag
 * handles (tap to select, drag anywhere); while a button is being
 * dragged the whole menu hides so the full screen stays visible.
 * Everything saves automatically to the current game's layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuEditTouchControls(
    viewModel: BaseGameScreenViewModel,
    controllerConfig: ControllerConfig,
    settings: Settings,
    selectedControlId: String?,
    dragging: Boolean,
    snap: Boolean,
    onSnapChange: (Boolean) -> Unit,
    onUpdate: (Settings) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (dragging) {
        Surface(
            modifier = modifier.padding(top = 8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        ) {
            Text(
                stringResource(R.string.touch_release_to_finish),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        return
    }

    var expanded by remember { mutableStateOf(false) }
    var side by remember { mutableStateOf(Side.BOTH) }
    val pad = settings.pad(side)
    val selectedLabel = selectedControlLabel(controllerConfig.touchControllerID, selectedControlId)
    val selectedHidden = selectedControlId != null && settings.isControlHidden(selectedControlId)
    val selectedIsMenu = selectedControlId == TouchControlIds.key(KeyEvent.KEYCODE_BUTTON_MODE)

    fun edit(change: Pad.() -> Pad) = onUpdate(settings.edit(side, change))

    fun toggleSelectedHidden() {
        val controlId = selectedControlId ?: return
        if (selectedIsMenu) return
        onUpdate(settings.withControlHidden(controlId, controlId !in settings.hiddenControls))
    }

    Column(
        modifier = modifier.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier =
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (selectedLabel == null) {
                        stringResource(R.string.touch_tap_button)
                    } else {
                        stringResource(R.string.touch_selected, selectedLabel)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
                if (selectedControlId != null && !selectedIsMenu) {
                    FilterChip(
                        selected = selectedHidden,
                        onClick = { toggleSelectedHidden() },
                        label = {
                            Text(
                                stringResource(
                                    if (selectedHidden) {
                                        R.string.touch_show_selected
                                    } else {
                                        R.string.touch_hide_selected
                                    },
                                    selectedLabel.orEmpty(),
                                ),
                            )
                        },
                    )
                }
                FilterChip(
                    selected = snap,
                    onClick = { onSnapChange(!snap) },
                    label = { Text(stringResource(R.string.touch_snap)) },
                )
                TextButton(
                    onClick = {
                        onUpdate(
                            settings
                                .copy(hiddenControls = emptySet(), hideAll = false)
                                .edit(Side.BOTH) { it.copy(hidden = false) },
                        )
                    },
                ) {
                    Text(stringResource(R.string.touch_show_all))
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        stringResource(
                            if (expanded) R.string.touch_less else R.string.touch_more,
                        ),
                    )
                }
                Button(onClick = { viewModel.showEditControls(false) }) {
                    Text(stringResource(TouchR.string.touch_customize_button_done))
                }
            }
        }
        if (expanded) {
            Card(
                modifier =
                    Modifier
                        .padding(top = 8.dp)
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.touch_edit_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val gameTitle = viewModel.touchControlsGameTitle()
                    if (gameTitle.isNotBlank()) {
                        Text(
                            stringResource(R.string.touch_edit_for_game, gameTitle),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        stringResource(R.string.touch_edit_drag_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (selectedControlId != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!selectedIsMenu) {
                                FilterChip(
                                    selected = selectedHidden,
                                    onClick = { toggleSelectedHidden() },
                                    label = {
                                        Text(
                                            stringResource(
                                                if (selectedHidden) {
                                                    R.string.touch_show_selected
                                                } else {
                                                    R.string.touch_hide_selected
                                                },
                                                selectedLabel.orEmpty(),
                                            ),
                                        )
                                    },
                                )
                            }
                            TextButton(
                                onClick = {
                                    onUpdate(
                                        settings.withControlOffset(
                                            selectedControlId,
                                            TouchControlOffset(),
                                        ),
                                    )
                                },
                                enabled = !settings.offsetFor(selectedControlId).isZero(),
                            ) {
                                Text(stringResource(R.string.touch_reset_position))
                            }
                        }
                    }
                    TextButton(
                        onClick = { onUpdate(settings.copy(controlOffsets = emptyMap())) },
                        enabled = settings.controlOffsets.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.touch_reset_positions))
                    }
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
                    PadSlider(R.string.touch_size, pad.scale) { edit { copy(scale = it) } }
                    PadSlider(R.string.touch_opacity, settings.opacity) {
                        onUpdate(settings.copy(opacity = it.coerceAtLeast(0.25f)))
                    }
                    if (controllerConfig.allowTouchRotation) {
                        PadSlider(R.string.touch_rotation, pad.rotation) {
                            edit { copy(rotation = it) }
                        }
                    }
                    SwitchRow(R.string.touch_hide_side, pad.hidden) { hidden ->
                        edit { copy(hidden = hidden) }
                    }
                    SwitchRow(R.string.touch_hide_all, settings.hideAll) {
                        onUpdate(settings.copy(hideAll = it))
                    }
                    Text(
                        stringResource(R.string.touch_hide_buttons),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        stringResource(R.string.touch_hide_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        hideableControls(controllerConfig.touchControllerID).forEach { (controlId, label) ->
                            FilterChip(
                                selected = controlId in settings.hiddenControls,
                                onClick = {
                                    onUpdate(
                                        settings.withControlHidden(
                                            controlId,
                                            controlId !in settings.hiddenControls,
                                        ),
                                    )
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    TouchComboSettings(controllerConfig, settings, onUpdate)
                    SwitchRow(R.string.touch_diagonals, settings.allowDiagonals) {
                        onUpdate(settings.copy(allowDiagonals = it))
                    }
                    PresetSettings(viewModel, settings, onUpdate)
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = { viewModel.resetTouchControls() }) {
                            Text(stringResource(R.string.touch_reset_game_layout))
                        }
                        TextButton(onClick = { viewModel.resetSystemTouchControls() }) {
                            Text(stringResource(R.string.touch_reset_system_layout))
                        }
                        TextButton(
                            onClick = { viewModel.saveTouchControlsAsSystemDefault(settings) },
                        ) {
                            Text(stringResource(R.string.touch_save_system_default))
                        }
                    }
                }
            }
        }
    }
}

/** Human label for the selected control, for the toolbar. */
@Composable
private fun selectedControlLabel(
    controllerId: TouchControllerID,
    controlId: String?,
): String? {
    if (controlId == null) return null
    if (controlId == TouchControlIds.key(KeyEvent.KEYCODE_BUTTON_MODE)) {
        return stringResource(R.string.touch_menu_button)
    }
    return hideableControls(controllerId).firstOrNull { it.first == controlId }?.second
        ?: stringResource(R.string.touch_button)
}

/** Controls that can be hidden individually for this controller. */
@Composable
private fun hideableControls(id: TouchControllerID): List<Pair<String, String>> {
    val controls = mutableListOf(TouchControlIds.DPAD to stringResource(R.string.touch_dpad))
    if (id in LEFT_STICK_CONTROLLERS) {
        controls += TouchControlIds.LEFT_STICK to stringResource(R.string.touch_left_stick)
    }
    if (id in RIGHT_STICK_CONTROLLERS) {
        controls += TouchControlIds.RIGHT_STICK to stringResource(R.string.touch_right_stick)
    }
    if (id == TouchControllerID.N64) {
        controls += TouchControlIds.C_BUTTONS to stringResource(R.string.touch_c_buttons)
    }
    controls +=
        touchComboButtons(id).map { (keyCode, label) ->
            // N64 renders Z twice (face cluster + left side); the plain
            // key id is the face one, the left one has an instance id.
            val shownLabel =
                if (id == TouchControllerID.N64 && keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
                    "Z (right)"
                } else {
                    label
                }
            TouchControlIds.key(keyCode) to shownLabel
        }
    if (id == TouchControllerID.N64) {
        controls +=
            TouchControlIds.keyInstance(KeyEvent.KEYCODE_BUTTON_L2, "left") to "Z (left)"
    }
    return controls
}

private val LEFT_STICK_CONTROLLERS =
    setOf(
        TouchControllerID.PSP,
        TouchControllerID.N64,
        TouchControllerID.GAMECUBE,
        TouchControllerID.PSX_DUALSHOCK,
        TouchControllerID.PS2_DUALSHOCK,
        TouchControllerID.NINTENDO_3DS,
        TouchControllerID.DOS,
    )

private val RIGHT_STICK_CONTROLLERS =
    setOf(
        TouchControllerID.GAMECUBE,
        TouchControllerID.PSX_DUALSHOCK,
        TouchControllerID.PS2_DUALSHOCK,
        TouchControllerID.NINTENDO_3DS,
        TouchControllerID.DOS,
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetSettings(
    viewModel: BaseGameScreenViewModel,
    settings: Settings,
    onUpdate: (Settings) -> Unit,
) {
    val presets by remember(viewModel) { viewModel.getTouchControlPresets() }
        .collectAsState(emptyMap())
    var name by remember(viewModel) {
        mutableStateOf(viewModel.touchControlsGameTitle())
    }
    Text(
        stringResource(R.string.touch_presets),
        style = MaterialTheme.typography.labelLarge,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.touch_preset_name_hint)) },
        )
        Button(
            onClick = { viewModel.saveTouchControlPreset(name, settings) },
            enabled = name.isNotBlank(),
        ) {
            Text(stringResource(R.string.touch_preset_save))
        }
    }
    presets.keys.sorted().forEach { presetName ->
        FlowRow(
            verticalArrangement = Arrangement.Center,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(presetName)
            TextButton(
                onClick = {
                    presets[presetName]?.let(onUpdate)
                },
            ) {
                Text(stringResource(R.string.touch_preset_load))
            }
            TextButton(onClick = { viewModel.duplicateTouchControlPreset(presetName) }) {
                Text(stringResource(R.string.touch_preset_duplicate))
            }
            TextButton(onClick = { viewModel.deleteTouchControlPreset(presetName) }) {
                Text(stringResource(R.string.touch_preset_delete))
            }
        }
    }
}

@Composable
private fun SwitchRow(
    labelId: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val label = stringResource(labelId)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(
            modifier = Modifier.semantics { contentDescription = label },
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun PadSlider(
    labelId: Int,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit,
) {
    val label = stringResource(labelId)
    Text(label, style = MaterialTheme.typography.labelLarge)
    Slider(
        value = value.coerceIn(valueRange),
        onValueChange = onChange,
        valueRange = valueRange,
        modifier = Modifier.semantics { contentDescription = label },
    )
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
