package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.radial.settings.TouchControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Pad
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Side
import com.swordfish.touchinput.controller.R as TouchR

/**
 * Edit panel shown over the game. Drag handles live in [EditTouchDragHandles];
 * everything here saves automatically to the current game's layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuEditTouchControls(
    viewModel: BaseGameScreenViewModel,
    controllerConfig: ControllerConfig,
    settings: Settings,
    snap: Boolean,
    onSnapChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var side by remember { mutableStateOf(Side.BOTH) }
    val pad = settings.pad(side)

    fun edit(change: Pad.() -> Pad) = viewModel.updateTouchControllerSettings(settings.edit(side, change))

    Card(
        modifier =
            modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(8.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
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
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                PadSlider(R.string.touch_position_x, pad.offsetX, offsetXRange()) {
                    edit { copy(offsetX = it) }
                }
                PadSlider(R.string.touch_position_y, pad.offsetY, offsetYRange()) {
                    edit { copy(offsetY = it) }
                }
                PadSlider(R.string.touch_size, pad.scale) { edit { copy(scale = it) } }
                PadSlider(R.string.touch_horizontal, pad.marginX) { edit { copy(marginX = it) } }
                PadSlider(R.string.touch_vertical, pad.marginY) { edit { copy(marginY = it) } }
                PadSlider(R.string.touch_opacity, settings.opacity) {
                    viewModel.updateTouchControllerSettings(settings.copy(opacity = it.coerceAtLeast(0.25f)))
                }
                if (controllerConfig.allowTouchRotation) {
                    PadSlider(R.string.touch_rotation, pad.rotation) { edit { copy(rotation = it) } }
                }
                SwitchRow(R.string.touch_snap, snap, onSnapChange)
                SwitchRow(R.string.touch_hide_side, pad.hidden) { hidden ->
                    edit { copy(hidden = hidden) }
                }
                SwitchRow(R.string.touch_hide_all, settings.hideAll) {
                    viewModel.updateTouchControllerSettings(settings.copy(hideAll = it))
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
                                viewModel.updateTouchControllerSettings(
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
                TouchComboSettings(controllerConfig, settings, viewModel::updateTouchControllerSettings)
                SwitchRow(R.string.touch_diagonals, settings.allowDiagonals) {
                    viewModel.updateTouchControllerSettings(settings.copy(allowDiagonals = it))
                }
                PresetSettings(viewModel, settings)
            }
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
                Button(onClick = { viewModel.showEditControls(false) }) {
                    Text(stringResource(TouchR.string.touch_customize_button_done))
                }
            }
        }
    }
}

private fun offsetXRange(): ClosedFloatingPointRange<Float> =
    TouchControllerSettingsManager.MIN_OFFSET_X..TouchControllerSettingsManager.MAX_OFFSET_X

private fun offsetYRange(): ClosedFloatingPointRange<Float> =
    TouchControllerSettingsManager.MIN_OFFSET_Y..TouchControllerSettingsManager.MAX_OFFSET_Y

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
            TouchControlIds.key(keyCode) to label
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(presetName)
            TextButton(
                onClick = {
                    presets[presetName]?.let(viewModel::updateTouchControllerSettings)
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

/**
 * Large drag handles over each cluster, only present in edit mode so play
 * touches can never move controls by accident.
 */
@Composable
internal fun EditTouchDragHandles(
    settings: Settings,
    screenWidth: Dp,
    screenHeight: Dp,
    snap: Boolean,
    onUpdate: (Settings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        DragHandle(
            label = stringResource(R.string.touch_drag_left),
            side = Side.LEFT,
            settings = settings,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            snap = snap,
            onUpdate = onUpdate,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        DragHandle(
            label = stringResource(R.string.touch_drag_right),
            side = Side.RIGHT,
            settings = settings,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            snap = snap,
            onUpdate = onUpdate,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
private fun DragHandle(
    label: String,
    side: Side,
    settings: Settings,
    screenWidth: Dp,
    screenHeight: Dp,
    snap: Boolean,
    onUpdate: (Settings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentSettings by rememberUpdatedState(settings)
    val pad = settings.pad(side)
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            modifier
                .offset(
                    x = screenWidth * pad.offsetX,
                    y = -(screenHeight * pad.offsetY),
                )
                .size(190.dp)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .border(2.dp, accent, RoundedCornerShape(20.dp))
                .semantics { contentDescription = label }
                .pointerInput(side, snap, screenWidth, screenHeight) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val current = currentSettings
                        val currentPad = current.pad(side)
                        // dragAmount is in pixels; offsets are screen fractions.
                        var newX =
                            currentPad.offsetX +
                                dragAmount.x / (screenWidth.value * density)
                        var newY =
                            currentPad.offsetY -
                                dragAmount.y / (screenHeight.value * density)
                        if (snap) {
                            newX = TouchControllerSettingsManager.snapOffset(newX)
                            newY = TouchControllerSettingsManager.snapOffset(newY)
                        }
                        onUpdate(
                            current.edit(side) {
                                copy(
                                    offsetX = TouchControllerSettingsManager.clampOffsetX(newX),
                                    offsetY = TouchControllerSettingsManager.clampOffsetY(newY),
                                )
                            },
                        )
                    }
                },
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            label,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier =
                Modifier
                    .padding(top = 10.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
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
