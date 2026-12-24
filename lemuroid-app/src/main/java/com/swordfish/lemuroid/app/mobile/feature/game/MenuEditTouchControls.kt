package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.apex.ApexControlKind
import com.swordfish.touchinput.apex.ApexMotionSource
import com.swordfish.touchinput.apex.ApexSpecs
import com.swordfish.touchinput.apex.apexHidden
import com.swordfish.touchinput.radial.settings.TouchControlOffset
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Pad
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Side
import kotlinx.coroutines.launch
import com.swordfish.touchinput.controller.R as TouchR

private enum class ApexMenuTab {
    PLAY,
    DISPLAY,
    FIXES,
    PERFORMANCE,
    CONTROLLER,
}

private val ApexPanelColor = Color(0xFF101014)
private val ApexAccent = Color(0xFFD92632)

/** Factual pad name for the panel header. No logos, just the layout. */
private fun controllerDisplayName(id: TouchControllerID): String =
    when (id) {
        TouchControllerID.GB -> "Game Boy pad"
        TouchControllerID.NES -> "NES pad"
        TouchControllerID.GBA -> "Game Boy Advance pad"
        TouchControllerID.SNES -> "SNES pad"
        TouchControllerID.DESMUME, TouchControllerID.MELONDS -> "Nintendo DS pad"
        TouchControllerID.PSX -> "PlayStation pad"
        TouchControllerID.PSX_DUALSHOCK -> "DualShock pad"
        TouchControllerID.PS2_DUALSHOCK -> "DualShock 2 pad"
        TouchControllerID.PSP -> "PSP pad"
        TouchControllerID.N64 -> "Nintendo 64 pad"
        TouchControllerID.GAMECUBE -> "GameCube pad"
        TouchControllerID.NINTENDO_3DS -> "Nintendo 3DS pad"
        TouchControllerID.GENESIS_3 -> "Genesis 3-button pad"
        TouchControllerID.GENESIS_6 -> "Genesis 6-button pad"
        TouchControllerID.SMS -> "Master System pad"
        TouchControllerID.GG -> "Game Gear pad"
        TouchControllerID.ATARI2600 -> "Atari 2600 joystick"
        TouchControllerID.ATARI7800 -> "Atari 7800 pad"
        TouchControllerID.ARCADE_4 -> "Arcade stick · 4 buttons"
        TouchControllerID.ARCADE_6 -> "Arcade stick · 6 buttons"
        TouchControllerID.LYNX -> "Atari Lynx pad"
        TouchControllerID.PCE -> "PC Engine pad"
        TouchControllerID.NGP -> "Neo Geo Pocket pad"
        TouchControllerID.DOS -> "DOS gamepad"
        TouchControllerID.WS_LANDSCAPE, TouchControllerID.WS_PORTRAIT -> "WonderSwan pad"
    }

/**
 * In-game setup: right-side icon rail (Play / Display / Fixes /
 * Performance / Controller) with a large rounded panel, per-game
 * header, chips, toggles and sliders. Every control calls a real
 * view-model or settings action; core-specific renderer/fix options
 * open the existing game menu instead of faking switches the core
 * cannot honor. Tapping the active rail icon collapses the panel so
 * buttons can be dragged with the full screen visible; while a button
 * is being dragged the whole menu hides. Everything saves
 * automatically to the current game's layout.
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
    var tab by remember { mutableStateOf<ApexMenuTab?>(ApexMenuTab.CONTROLLER) }
    var side by remember { mutableStateOf(Side.BOTH) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    var slotLoadMode by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(!viewModel.soundEnabled) }
    val scope = rememberCoroutineScope()

    if (dragging) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Surface(
                modifier = Modifier.padding(top = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = ApexPanelColor.copy(alpha = 0.85f),
                contentColor = Color.White,
            ) {
                Text(
                    stringResource(R.string.touch_release_to_finish),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        return
    }

    val pad = settings.pad(side)
    val selectedLabel = selectedControlLabel(controllerConfig.touchControllerID, selectedControlId)
    val selectedControl =
        ApexSpecs
            .controls(controllerConfig.touchControllerID)
            .firstOrNull { it.id == selectedControlId }
    val selectedHidden = selectedControl?.let { settings.apexHidden(it) } ?: false
    val selectedIsMenu = selectedControl?.isMenu == true

    fun edit(change: Pad.() -> Pad) = onUpdate(settings.edit(side, change))

    fun toggleSelectedHidden() {
        val control = selectedControl ?: return
        if (selectedIsMenu) return
        // Clear any migrated legacy entry so the Apex id is authoritative.
        val withoutLegacy =
            control.legacyId?.let {
                settings.copy(hiddenControls = settings.hiddenControls - it)
            } ?: settings
        onUpdate(withoutLegacy.withControlHidden(control.id, !selectedHidden))
    }

    fun openCoreOptions() {
        viewModel.showEditControls(false)
        viewModel.openGameMenu()
    }

    Box(
        modifier = modifier.fillMaxSize().padding(8.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab != null) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = 350.dp)
                            .fillMaxWidth(0.78f)
                            .heightIn(max = 600.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = ApexPanelColor.copy(alpha = 0.94f),
                    contentColor = Color.White,
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                val gameTitle = viewModel.touchControlsGameTitle()
                                Text(
                                    gameTitle.ifBlank {
                                        stringResource(R.string.touch_edit_title)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                )
                                Text(
                                    controllerDisplayName(controllerConfig.touchControllerID),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                            }
                            Button(onClick = { viewModel.showEditControls(false) }) {
                                Text(stringResource(TouchR.string.touch_customize_button_done))
                            }
                        }
                        when (tab) {
                            ApexMenuTab.PLAY -> {
                                if (viewModel.supportsFastForward) {
                                    val fast by viewModel.fastForward.collectAsState()
                                    SwitchRow(R.string.game_menu_fast_forward, fast) {
                                        viewModel.setFastForward(it)
                                    }
                                }
                                if (viewModel.supportsQuickSave) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.saveQuickSave() },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(stringResource(R.string.quick_save))
                                        }
                                        OutlinedButton(
                                            onClick = { confirmAction = "quickload" },
                                            enabled = viewModel.hasQuickSave.collectAsState().value,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(stringResource(R.string.quick_load))
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = !slotLoadMode,
                                            onClick = { slotLoadMode = false },
                                            label = {
                                                Text(stringResource(R.string.apex_menu_slot_save))
                                            },
                                        )
                                        FilterChip(
                                            selected = slotLoadMode,
                                            onClick = { slotLoadMode = true },
                                            label = {
                                                Text(stringResource(R.string.apex_menu_slot_load))
                                            },
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        (0 until 4).forEach { slot ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    scope.launch {
                                                        if (slotLoadMode) {
                                                            viewModel.loadSlot(slot)
                                                            viewModel.showEditControls(false)
                                                        } else {
                                                            viewModel.saveSlot(slot)
                                                        }
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        stringResource(
                                                            R.string.game_menu_state,
                                                            (slot + 1).toString(),
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        stringResource(R.string.apex_menu_no_states),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFB8B8C0),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { confirmAction = "restart" },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(stringResource(R.string.game_menu_restart))
                                    }
                                    OutlinedButton(
                                        onClick = { confirmAction = "quit" },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            stringResource(R.string.game_menu_quit),
                                            color = ApexAccent,
                                        )
                                    }
                                }
                            }
                            ApexMenuTab.DISPLAY -> {
                                PadSlider(
                                    R.string.touch_size,
                                    settings.pad(Side.BOTH).scale,
                                ) { value ->
                                    onUpdate(settings.edit(Side.BOTH) { copy(scale = value) })
                                }
                                PadSlider(R.string.touch_opacity, settings.opacity) {
                                    onUpdate(settings.copy(opacity = it.coerceAtLeast(0.25f)))
                                }
                                Button(
                                    onClick = { openCoreOptions() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.apex_menu_open_core_options))
                                }
                                Text(
                                    stringResource(R.string.apex_menu_open_core_options_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                            }
                            ApexMenuTab.FIXES -> {
                                Button(
                                    onClick = { openCoreOptions() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.apex_menu_open_core_options))
                                }
                                Text(
                                    stringResource(R.string.apex_menu_open_core_options_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                                OutlinedButton(
                                    onClick = { confirmAction = "restart" },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.game_menu_restart))
                                }
                                OutlinedButton(
                                    onClick = { viewModel.resetTouchControls() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.touch_reset_game_layout))
                                }
                            }
                            ApexMenuTab.PERFORMANCE -> {
                                if (viewModel.supportsFastForward) {
                                    val fast by viewModel.fastForward.collectAsState()
                                    SwitchRow(R.string.game_menu_fast_forward, fast) {
                                        viewModel.setFastForward(it)
                                    }
                                }
                                SwitchRow(R.string.apex_menu_mute_audio, muted) {
                                    muted = it
                                    viewModel.setGameAudio(!it)
                                }
                                Button(
                                    onClick = { openCoreOptions() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.apex_menu_open_core_options))
                                }
                                Text(
                                    stringResource(R.string.apex_menu_open_core_options_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                            }
                            ApexMenuTab.CONTROLLER, null -> {
                                Text(
                                    stringResource(R.string.touch_edit_drag_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = snap,
                                        onClick = { onSnapChange(!snap) },
                                        label = { Text(stringResource(R.string.touch_snap)) },
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onUpdate(
                                                settings
                                                    .copy(
                                                        hiddenControls = emptySet(),
                                                        hideAll = false,
                                                    ).edit(Side.BOTH) { it.copy(hidden = false) },
                                            )
                                        },
                                        label = {
                                            Text(stringResource(R.string.touch_show_all))
                                        },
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
                                }
                                if (selectedLabel != null) {
                                    Text(
                                        stringResource(R.string.touch_selected, selectedLabel),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = {
                                                onUpdate(
                                                    settings.withControlOffset(
                                                        selectedControlId!!,
                                                        TouchControlOffset(),
                                                    ),
                                                )
                                            },
                                            enabled =
                                                !settings
                                                    .offsetFor(selectedControlId!!)
                                                    .isZero(),
                                        ) {
                                            Text(stringResource(R.string.touch_reset_position))
                                        }
                                        TextButton(
                                            onClick = {
                                                onUpdate(
                                                    settings.copy(controlOffsets = emptyMap()),
                                                )
                                            },
                                            enabled = settings.controlOffsets.isNotEmpty(),
                                        ) {
                                            Text(stringResource(R.string.touch_reset_positions))
                                        }
                                    }
                                    PadSlider(
                                        R.string.touch_button_size,
                                        settings.scaleFor(selectedControlId!!),
                                        0.6f..1.8f,
                                    ) {
                                        onUpdate(
                                            settings.withControlScale(selectedControlId!!, it),
                                        )
                                    }
                                }
                                Text(
                                    stringResource(R.string.apex_menu_skin),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        TouchControllerSettingsManager.SKIN_CONSOLE to
                                            R.string.apex_menu_skin_console,
                                        TouchControllerSettingsManager.SKIN_APEX to
                                            R.string.apex_menu_skin_apex,
                                        TouchControllerSettingsManager.SKIN_GHOST to
                                            R.string.apex_menu_skin_ghost,
                                    ).forEach { (skin, labelId) ->
                                        FilterChip(
                                            selected = settings.skin == skin,
                                            onClick = { onUpdate(settings.copy(skin = skin)) },
                                            label = { Text(stringResource(labelId)) },
                                        )
                                    }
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
                                // Size applies live to the chosen side(s);
                                // Both is the default, one slider, both hands.
                                PadSlider(R.string.touch_size, pad.scale) {
                                    edit { copy(scale = it) }
                                }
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
                                    color = Color(0xFFB8B8C0),
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    hideableControls(controllerConfig.touchControllerID)
                                        .forEach { (controlId, label) ->
                                            val control =
                                                ApexSpecs
                                                    .controls(controllerConfig.touchControllerID)
                                                    .firstOrNull { it.id == controlId }
                                            val hidden =
                                                control?.let { settings.apexHidden(it) } ?: false
                                            FilterChip(
                                                selected = hidden,
                                                onClick = {
                                                    val withoutLegacy =
                                                        control?.legacyId?.let {
                                                            settings.copy(
                                                                hiddenControls =
                                                                    settings.hiddenControls - it,
                                                            )
                                                        } ?: settings
                                                    onUpdate(
                                                        withoutLegacy.withControlHidden(
                                                            controlId,
                                                            !hidden,
                                                        ),
                                                    )
                                                },
                                                label = { Text(label) },
                                            )
                                        }
                                }
                                Text(
                                    stringResource(R.string.apex_menu_hotkeys),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                TouchComboSettings(controllerConfig, settings, onUpdate)
                                SwitchRow(R.string.touch_diagonals, settings.allowDiagonals) {
                                    onUpdate(settings.copy(allowDiagonals = it))
                                }
                                if (ApexSpecs.supportsStickDpadMirror(
                                        controllerConfig.touchControllerID,
                                    )
                                ) {
                                    SwitchRow(
                                        R.string.touch_mirror_stick,
                                        settings.mirrorStickToDpad,
                                    ) {
                                        onUpdate(settings.copy(mirrorStickToDpad = it))
                                    }
                                }
                                val stickControls =
                                    ApexSpecs.controls(controllerConfig.touchControllerID)
                                if (stickControls.any {
                                        it.kind == ApexControlKind.STICK &&
                                            it.motionSource == ApexMotionSource.LEFT_STICK
                                    }
                                ) {
                                    SwitchRow(
                                        R.string.touch_floating_left_stick,
                                        settings.floatingLeftStick,
                                    ) {
                                        onUpdate(settings.copy(floatingLeftStick = it))
                                    }
                                }
                                if (stickControls.any {
                                        it.kind == ApexControlKind.STICK &&
                                            it.motionSource == ApexMotionSource.RIGHT_STICK
                                    }
                                ) {
                                    SwitchRow(
                                        R.string.touch_floating_right_stick,
                                        settings.floatingRightStick,
                                    ) {
                                        onUpdate(settings.copy(floatingRightStick = it))
                                    }
                                }
                                Text(
                                    stringResource(R.string.touch_floating_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8B8C0),
                                )
                                PadSlider(
                                    R.string.touch_deadzone,
                                    settings.stickDeadzone,
                                    0f..0.4f,
                                ) {
                                    onUpdate(settings.copy(stickDeadzone = it))
                                }
                                PadSlider(
                                    R.string.touch_sensitivity,
                                    settings.stickSensitivity,
                                    0.5f..2f,
                                ) {
                                    onUpdate(settings.copy(stickSensitivity = it))
                                }
                                PresetSettings(viewModel, settings, onUpdate)
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    TextButton(onClick = { viewModel.resetTouchControls() }) {
                                        Text(stringResource(R.string.touch_reset_game_layout))
                                    }
                                    TextButton(
                                        onClick = { viewModel.resetSystemTouchControls() },
                                    ) {
                                        Text(
                                            stringResource(R.string.touch_reset_system_layout),
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.saveTouchControlsAsSystemDefault(settings)
                                        },
                                    ) {
                                        Text(stringResource(R.string.touch_save_system_default))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.width(68.dp),
                shape = RoundedCornerShape(24.dp),
                color = ApexPanelColor.copy(alpha = 0.94f),
                contentColor = Color.White,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RailItem(
                        icon = Icons.Default.PlayArrow,
                        labelId = R.string.apex_menu_play,
                        selected = tab == ApexMenuTab.PLAY,
                    ) { tab = if (tab == ApexMenuTab.PLAY) null else ApexMenuTab.PLAY }
                    RailItem(
                        icon = Icons.Default.Image,
                        labelId = R.string.apex_menu_display,
                        selected = tab == ApexMenuTab.DISPLAY,
                    ) { tab = if (tab == ApexMenuTab.DISPLAY) null else ApexMenuTab.DISPLAY }
                    RailItem(
                        icon = Icons.Default.Tune,
                        labelId = R.string.apex_menu_fixes,
                        selected = tab == ApexMenuTab.FIXES,
                    ) { tab = if (tab == ApexMenuTab.FIXES) null else ApexMenuTab.FIXES }
                    RailItem(
                        icon = Icons.Default.FastForward,
                        labelId = R.string.apex_menu_performance,
                        selected = tab == ApexMenuTab.PERFORMANCE,
                    ) {
                        tab =
                            if (tab == ApexMenuTab.PERFORMANCE) {
                                null
                            } else {
                                ApexMenuTab.PERFORMANCE
                            }
                    }
                    RailItem(
                        icon = Icons.Default.SportsEsports,
                        labelId = R.string.apex_menu_controller,
                        selected = tab == ApexMenuTab.CONTROLLER,
                    ) {
                        tab =
                            if (tab == ApexMenuTab.CONTROLLER) {
                                null
                            } else {
                                ApexMenuTab.CONTROLLER
                            }
                    }
                }
            }
        }
    }

    when (confirmAction) {
        "restart" ->
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = { Text(stringResource(R.string.pause_restart_title)) },
                text = { Text(stringResource(R.string.pause_progress)) },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            scope.launch {
                                viewModel.reset()
                                viewModel.showEditControls(false)
                            }
                        },
                    ) {
                        Text(stringResource(R.string.game_menu_restart))
                    }
                },
            )
        "quit" ->
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = { Text(stringResource(R.string.pause_quit_title)) },
                text = { Text(stringResource(R.string.pause_progress)) },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            viewModel.requestFinish()
                        },
                    ) {
                        Text(stringResource(R.string.game_menu_quit), color = ApexAccent)
                    }
                },
            )
        "quickload" ->
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = { Text(stringResource(R.string.quick_load)) },
                text = { Text(stringResource(R.string.quick_load_warning)) },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            viewModel.loadQuickSave()
                            viewModel.showEditControls(false)
                        },
                    ) {
                        Text(stringResource(R.string.game_menu_load))
                    }
                },
            )
    }
}

@Composable
private fun RailItem(
    icon: ImageVector,
    labelId: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(labelId)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    color = if (selected) ApexAccent else Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                ).clickable(onClick = onClick)
                .semantics { contentDescription = label }
                .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Human label for the selected control, for the toolbar. */
@Composable
private fun selectedControlLabel(
    controllerId: TouchControllerID,
    controlId: String?,
): String? {
    if (controlId == null) return null
    val control = ApexSpecs.controls(controllerId).firstOrNull { it.id == controlId }
    if (control?.isMenu == true) return stringResource(R.string.touch_menu_button)
    return hideableControls(controllerId).firstOrNull { it.first == controlId }?.second
        ?: stringResource(R.string.touch_button)
}

/** Every Apex control that can be hidden individually (menu always stays). */
@Composable
private fun hideableControls(id: TouchControllerID): List<Pair<String, String>> {
    val controls = ApexSpecs.controls(id).filter { !it.isMenu }
    val duplicateLabels =
        controls.groupBy { it.label }.filterValues { it.size > 1 }.keys
    return controls.map { control ->
        val label =
            if (control.label in duplicateLabels) {
                val side =
                    when {
                        "left" in control.id -> " (left)"
                        "right" in control.id -> " (right)"
                        else -> ""
                    }
                control.label + side
            } else {
                control.label
            }
        control.id to label
    }
}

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
