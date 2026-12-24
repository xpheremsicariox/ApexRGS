package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.game.viewmodel.ApexRailTab
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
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

private val ApexPanelColor = Color(0xF21C1E22)
private val ApexAccent = Color(0xFF2E9BFF)
private val ApexSecondaryText = Color(0xFF9AA0A6)
private val ApexDivider = Color(0xFF2C2F36)
private val ApexRailCircle = Color(0xCC23262B)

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
 * Primary in-game menu: right-side icon rail (Game / Display / Fixes /
 * Performance / Controller) with a large rounded panel, per-game
 * header, chips, toggles and sliders, opened by touch ≡ or quick
 * actions on the Game tab (Edit Controls from the old dialog lands on
 * Controller). Every control calls a real view-model or settings
 * action; core-specific renderer/fix rows open the old dialog as a
 * core-options surface instead of faking switches the core cannot
 * honor. Tapping the active rail icon collapses the panel; collapsed
 * from Controller, buttons can still be dragged full-screen, while
 * every other tab leaves controls behind the panel untouched. While a
 * button is being dragged the whole menu hides. Everything saves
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
    showFpsOsd: Boolean = true,
    onShowFpsOsdChange: (Boolean) -> Unit = {},
    initialTab: ApexRailTab = ApexRailTab.PLAY,
    openCount: Int = 0,
    onTabChange: (ApexRailTab?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Keyed by opening: every ≡/quick-action/Edit-Controls open starts
    // on its initial tab, never the stale tab from last time. Null is
    // the collapsed-panel state (rail only).
    var tab by remember(openCount, initialTab) {
        mutableStateOf<ApexRailTab?>(initialTab)
    }
    LaunchedEffect(tab) { onTabChange(tab) }
    val panelScroll = remember(tab) { ScrollState(0) }
    var side by remember { mutableStateOf(Side.BOTH) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    var slotLoadMode by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(!viewModel.soundEnabled) }
    val scope = rememberCoroutineScope()
    val layoutModeState =
        indexPreferenceState(
            R.string.pref_key_game_layout_mode,
            "full",
            listOf("full", "compact", "mini"),
        )
    val rumbleState = booleanPreferenceState(R.string.pref_key_enable_rumble, false)
    val deviceRumbleState =
        booleanPreferenceState(R.string.pref_key_enable_device_rumble, false)
    val isPs2 = controllerConfig.touchControllerID == TouchControllerID.PS2_DUALSHOCK
    val isMultiDisk =
        controllerConfig.touchControllerID == TouchControllerID.PSX ||
            controllerConfig.touchControllerID == TouchControllerID.PSX_DUALSHOCK

    if (dragging) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Surface(
                modifier = Modifier.padding(top = 7.dp, bottom = 2.dp),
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

    // Core-options rows only: close the rail, then the old dialog
    // shows renderer/texture/filter/core options and swap disc. It is
    // no longer the primary menu touch ≡ opens.
    fun openCoreOptions() {
        viewModel.showEditControls(false)
        viewModel.openCoreOptionsMenu()
    }

    // Right-side panel only, like the reference setup: landscape
    // panel takes about half the width (Controller tab narrower and
    // more translucent so the pad stays visible), portrait wider.
    // Safe-drawing insets keep panel and rail clear of the status
    // bar, cutout and gesture bar.
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val landscape = maxWidth > maxHeight
        val panelFraction =
            when {
                tab == ApexRailTab.CONTROLLER && landscape -> 0.36f
                tab == ApexRailTab.CONTROLLER -> 0.64f
                landscape -> 0.52f
                else -> 0.72f
            }
        val panelWidth = (maxWidth * panelFraction).coerceAtMost(520.dp)
        Row(
            modifier = Modifier.fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab != null) {
                Surface(
                    modifier =
                        Modifier
                            .width(panelWidth)
                            .fillMaxHeight()
                            .consumeMenuTouches(),
                    shape = RoundedCornerShape(20.dp),
                    color =
                        ApexPanelColor.copy(
                            alpha = if (tab == ApexRailTab.CONTROLLER) 0.88f else 0.96f,
                        ),
                    contentColor = Color.White,
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            // Opaque panel body (Controller stays
                            // translucent): only the active tab draws,
                            // nothing ghosts through from behind.
                            .background(
                                if (tab == ApexRailTab.CONTROLLER) {
                                    ApexPanelColor.copy(alpha = 0.88f)
                                } else {
                                    ApexPanelColor
                                },
                            ).drawWithContent {
                                drawContent()
                                // Scroll cue: fade at the panel foot
                                // when more rows sit below the fold.
                                val fadeHeight = 26.dp.toPx()
                                drawRect(
                                    brush =
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, ApexPanelColor),
                                            startY = size.height - fadeHeight,
                                            endY = size.height,
                                        ),
                                    topLeft = Offset(0f, size.height - fadeHeight),
                                    size = Size(size.width, fadeHeight),
                                )
                            }.verticalScroll(panelScroll)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                )
                                Text(
                                    controllerDisplayName(controllerConfig.touchControllerID),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                            }
                            Button(
                                onClick = { viewModel.showEditControls(false) },
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = ApexAccent,
                                        contentColor = Color.White,
                                    ),
                            ) {
                                Text(stringResource(TouchR.string.touch_customize_button_done))
                            }
                        }
                        when (tab) {
                            ApexRailTab.PLAY -> {
                                SectionLabel(R.string.apex_menu_play)
                                if (viewModel.supportsFastForward) {
                                    val fast by viewModel.fastForward.collectAsState()
                                    SwitchRow(R.string.game_menu_fast_forward, fast) {
                                        viewModel.setFastForward(it)
                                    }
                                } else {
                                    DisabledRow(
                                        R.string.game_menu_fast_forward,
                                        R.string.apex_menu_ff_unsupported,
                                    )
                                }
                                SectionLabel(R.string.apex_menu_save_states)
                                if (viewModel.supportsQuickSave) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ApexChip(
                                            selected = slotLoadMode,
                                            onClick = { slotLoadMode = true },
                                            label = {
                                                Text(stringResource(R.string.apex_menu_slot_load))
                                            },
                                        )
                                        ApexChip(
                                            selected = !slotLoadMode,
                                            onClick = { slotLoadMode = false },
                                            label = {
                                                Text(stringResource(R.string.apex_menu_slot_save))
                                            },
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        (0 until 7).forEach { slot ->
                                            ApexChip(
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
                                                label = { Text((slot + 1).toString()) },
                                            )
                                        }
                                    }
                                    MenuRow(R.string.quick_save) {
                                        viewModel.saveQuickSave()
                                    }
                                    MenuRow(
                                        R.string.quick_load,
                                        enabled =
                                            viewModel.hasQuickSave.collectAsState().value,
                                    ) { confirmAction = "quickload" }
                                } else {
                                    Text(
                                        stringResource(R.string.apex_menu_no_states),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApexSecondaryText,
                                    )
                                }
                                MenuRow(R.string.game_menu_restart) {
                                    confirmAction = "restart"
                                }
                                if (isMultiDisk) {
                                    MenuRow(
                                        R.string.apex_menu_swap_disc,
                                        R.string.apex_menu_opens_game_menu,
                                    ) { openCoreOptions() }
                                } else {
                                    DisabledRow(
                                        R.string.apex_menu_swap_disc,
                                        R.string.apex_menu_single_disc,
                                    )
                                }
                                MenuRow(R.string.apex_menu_close_game) {
                                    confirmAction = "quit"
                                }
                            }
                            ApexRailTab.DISPLAY -> {
                                SectionLabel(R.string.apex_menu_renderer)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ApexChip(
                                        selected = true,
                                        onClick = {},
                                        label = {
                                            Text(
                                                stringResource(R.string.apex_menu_renderer_opengl),
                                            )
                                        },
                                    )
                                    ApexChip(
                                        selected = false,
                                        onClick = {},
                                        enabled = false,
                                        label = {
                                            Text(
                                                stringResource(R.string.apex_menu_renderer_vulkan),
                                            )
                                        },
                                    )
                                    ApexChip(
                                        selected = false,
                                        onClick = {},
                                        enabled = false,
                                        label = {
                                            Text(
                                                stringResource(
                                                    R.string.apex_menu_renderer_software,
                                                ),
                                            )
                                        },
                                    )
                                }
                                Text(
                                    stringResource(R.string.apex_menu_not_in_core),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                MenuRow(
                                    R.string.apex_menu_upscale,
                                    R.string.apex_menu_opens_game_menu,
                                ) { openCoreOptions() }
                                SectionLabel(R.string.apex_menu_display_mode)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        R.string.apex_menu_layout_full,
                                        R.string.apex_menu_layout_compact,
                                        R.string.apex_menu_layout_mini,
                                    ).forEachIndexed { index, labelId ->
                                        ApexChip(
                                            selected = layoutModeState.value == index,
                                            onClick = { layoutModeState.value = index },
                                            label = { Text(stringResource(labelId)) },
                                        )
                                    }
                                }
                                Text(
                                    stringResource(R.string.apex_menu_display_mode_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                MenuRow(
                                    R.string.apex_menu_texture_filtering,
                                    R.string.apex_menu_opens_game_menu,
                                ) { openCoreOptions() }
                                MenuRow(
                                    R.string.apex_menu_screen_filter,
                                    R.string.apex_menu_opens_game_menu,
                                ) { openCoreOptions() }
                                PadSlider(
                                    R.string.touch_size,
                                    settings.pad(Side.BOTH).scale,
                                ) { value ->
                                    onUpdate(settings.edit(Side.BOTH) { it.copy(scale = value) })
                                }
                                PadSlider(R.string.touch_opacity, settings.opacity) {
                                    onUpdate(settings.copy(opacity = it.coerceAtLeast(0.25f)))
                                }
                            }
                            ApexRailTab.FIXES -> {
                                SectionLabel(R.string.apex_menu_fixes)
                                MenuRow(
                                    R.string.apex_menu_core_options_disk,
                                    R.string.apex_menu_open_core_options_hint,
                                ) { openCoreOptions() }
                                MenuRow(R.string.touch_reset_game_layout) {
                                    viewModel.resetTouchControls()
                                }
                                MenuRow(R.string.game_menu_restart) {
                                    confirmAction = "restart"
                                }
                            }
                            ApexRailTab.PERFORMANCE -> {
                                SectionLabel(R.string.apex_menu_performance)
                                if (viewModel.supportsFastForward) {
                                    val fast by viewModel.fastForward.collectAsState()
                                    SwitchRow(R.string.game_menu_fast_forward, fast) {
                                        viewModel.setFastForward(it)
                                    }
                                } else {
                                    DisabledRow(
                                        R.string.game_menu_fast_forward,
                                        R.string.apex_menu_ff_unsupported,
                                    )
                                }
                                SwitchRow(R.string.apex_menu_mute_audio, muted) {
                                    muted = it
                                    viewModel.setGameAudio(!it)
                                }
                                SwitchRow(R.string.apex_menu_fps_osd, showFpsOsd) {
                                    onShowFpsOsdChange(it)
                                }
                                if (isPs2) {
                                    DisabledRow(
                                        R.string.apex_menu_ee_cycle,
                                        R.string.apex_menu_play_core_no_ee,
                                    )
                                    DisabledRow(
                                        R.string.apex_menu_mtvu,
                                        R.string.apex_menu_play_core_no_ee,
                                    )
                                    DisabledRow(
                                        R.string.apex_menu_iop_thread,
                                        R.string.apex_menu_play_core_no_ee,
                                    )
                                    DisabledRow(
                                        R.string.apex_menu_recompiler,
                                        R.string.apex_menu_play_core_no_ee,
                                    )
                                }
                                MenuRow(
                                    R.string.apex_menu_core_options_disk,
                                    R.string.apex_menu_opens_game_menu,
                                ) { openCoreOptions() }
                            }
                            ApexRailTab.CONTROLLER, null -> {
                                SectionLabel(R.string.apex_menu_touch_layout)
                                Text(
                                    stringResource(R.string.apex_menu_drag_controls_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ApexChip(
                                        selected = false,
                                        onClick = { tab = null },
                                        label = {
                                            Text(
                                                stringResource(
                                                    R.string.apex_menu_drag_controls,
                                                ),
                                            )
                                        },
                                    )
                                }
                                SectionLabel(R.string.settings_title_enable_rumble)
                                SwitchRow(
                                    R.string.apex_menu_game_rumble,
                                    rumbleState.value,
                                    R.string.apex_menu_game_rumble_hint,
                                ) { rumbleState.value = it }
                                SwitchRow(
                                    R.string.apex_menu_phone_vibration,
                                    deviceRumbleState.value,
                                    R.string.apex_menu_phone_vibration_hint,
                                ) { deviceRumbleState.value = it }
                                Text(
                                    stringResource(R.string.apex_menu_rumble_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                SectionLabel(R.string.apex_menu_touch_layout)
                                Text(
                                    stringResource(R.string.touch_edit_drag_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ApexChip(
                                        selected = snap,
                                        onClick = { onSnapChange(!snap) },
                                        label = { Text(stringResource(R.string.touch_snap)) },
                                    )
                                    ApexChip(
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
                                        ApexChip(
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
                                        TouchControllerSettingsManager.SKIN_GHOST to
                                            R.string.apex_menu_skin_ghost,
                                        TouchControllerSettingsManager.SKIN_CONSOLE to
                                            R.string.apex_menu_skin_console,
                                        TouchControllerSettingsManager.SKIN_APEX to
                                            R.string.apex_menu_skin_apex,
                                    ).forEach { (skin, labelId) ->
                                        ApexChip(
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
                                        ApexChip(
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
                                    color = ApexSecondaryText,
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
                                            ApexChip(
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
                                SectionLabel(R.string.apex_menu_macros)
                                Text(
                                    stringResource(R.string.apex_menu_hotkeys),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                TouchComboSettings(controllerConfig, settings, onUpdate)
                                SectionLabel(R.string.apex_menu_analog_sticks)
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
                                    color = ApexSecondaryText,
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
            Column(
                modifier =
                    Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .background(
                            ApexPanelColor.copy(alpha = 0.92f),
                            RoundedCornerShape(20.dp),
                        ).padding(vertical = 10.dp)
                        .consumeMenuTouches(),
                verticalArrangement =
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RailItem(
                    icon = Icons.Default.Menu,
                    labelId = R.string.apex_menu_play,
                    selected = tab == ApexRailTab.PLAY,
                ) { tab = if (tab == ApexRailTab.PLAY) null else ApexRailTab.PLAY }
                RailItem(
                    icon = Icons.Default.Image,
                    labelId = R.string.apex_menu_display,
                    selected = tab == ApexRailTab.DISPLAY,
                ) { tab = if (tab == ApexRailTab.DISPLAY) null else ApexRailTab.DISPLAY }
                RailItem(
                    icon = Icons.Default.Tune,
                    labelId = R.string.apex_menu_fixes,
                    selected = tab == ApexRailTab.FIXES,
                ) { tab = if (tab == ApexRailTab.FIXES) null else ApexRailTab.FIXES }
                RailItem(
                    icon = Icons.Default.FastForward,
                    labelId = R.string.apex_menu_performance,
                    selected = tab == ApexRailTab.PERFORMANCE,
                ) {
                    tab =
                        if (tab == ApexRailTab.PERFORMANCE) {
                            null
                        } else {
                            ApexRailTab.PERFORMANCE
                        }
                }
                RailItem(
                    icon = Icons.Default.SportsEsports,
                    labelId = R.string.apex_menu_controller,
                    selected = tab == ApexRailTab.CONTROLLER,
                ) {
                    tab =
                        if (tab == ApexRailTab.CONTROLLER) {
                            null
                        } else {
                            ApexRailTab.CONTROLLER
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

/**
 * Swallow touches that land on menu chrome but miss every row/button,
 * so they cannot fall through to the touch pad behind the panel and
 * select, drag or press a control there. Children (rows, chips,
 * scroll) consume first in the main pass; this only eats leftovers.
 */
private fun Modifier.consumeMenuTouches(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
            }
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
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clickable(onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .background(
                        color = if (selected) ApexAccent else ApexRailCircle,
                        shape = CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Grey uppercase section label, reference-menu style. */
@Composable
private fun SectionLabel(labelId: Int) {
    Text(
        stringResource(labelId).uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = ApexSecondaryText,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Label-left row with optional grey secondary line and faint divider. */
@Composable
private fun MenuRow(
    labelId: Int,
    secondaryId: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = 6.dp),
    ) {
        Text(
            stringResource(labelId),
            color = if (enabled) Color.White else ApexSecondaryText,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (secondaryId != null) {
            Text(
                stringResource(secondaryId),
                color = ApexSecondaryText,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    HorizontalDivider(color = ApexDivider)
}

/** Honest disabled row: visible like the reference, reason underneath. */
@Composable
private fun DisabledRow(
    labelId: Int,
    secondaryId: Int,
) {
    MenuRow(labelId, secondaryId, enabled = false) {}
}

/** Blue-selected chip matching the reference menu accent. */
@Composable
private fun ApexChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = label,
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = Color(0xFF26292F),
                labelColor = Color.White,
                selectedContainerColor = ApexAccent,
                selectedLabelColor = Color.White,
                disabledContainerColor = Color(0xFF14161A),
                disabledLabelColor = Color(0xFF5F646C),
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = enabled,
                selected = selected,
                borderColor = ApexDivider,
                selectedBorderColor = ApexAccent,
                disabledBorderColor = Color(0xFF1E2025),
            ),
    )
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
    secondaryId: Int? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val label = stringResource(labelId)
    Row(
        modifier = Modifier.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (secondaryId != null) {
                Text(
                    stringResource(secondaryId),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                )
            }
        }
        Switch(
            modifier = Modifier.semantics { contentDescription = label },
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ApexAccent,
                    uncheckedThumbColor = ApexSecondaryText,
                    uncheckedTrackColor = Color(0xFF26292F),
                ),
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
        colors =
            SliderDefaults.colors(
                thumbColor = ApexAccent,
                activeTrackColor = ApexAccent,
                inactiveTrackColor = Color(0xFF26292F),
            ),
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
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ApexAccent,
                    uncheckedThumbColor = ApexSecondaryText,
                    uncheckedTrackColor = Color(0xFF26292F),
                ),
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
