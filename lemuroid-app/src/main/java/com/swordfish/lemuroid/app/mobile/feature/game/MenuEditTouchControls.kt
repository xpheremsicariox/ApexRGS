package com.swordfish.lemuroid.app.mobile.feature.game

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.ApexControllerSection
import com.swordfish.lemuroid.app.shared.game.ApexFixGroup
import com.swordfish.lemuroid.app.shared.game.ApexMenuCoreOption
import com.swordfish.lemuroid.app.shared.game.ApexMenuCoreOptions
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.game.viewmodel.ApexRailTab
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.touchinput.apex.ApexControlKind
import com.swordfish.touchinput.apex.ApexLayoutMath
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.swordfish.touchinput.controller.R as TouchR

// Menu color tokens: back to the blue/navy reference palette at
// Mike's call ("go back to that blue"). Deep navy panel, darker
// navy rail, lighter navy cards, blue accent for selected rail /
// chips / toggles / sliders / Done. Red survives only as the small
// changed-from-default dot and destructive actions. The controller
// skin stays Apex black/red; only the menu is blue.
private val ApexPanelColor = Color(0xFF0F2438)
private val ApexRailColor = Color(0xFF0B1C2E)
private val ApexCardColor = Color(0xFF1B3049)
private val ApexChipColor = Color(0xFF132A42)
private val ApexAccent = Color(0xFF64A8FF)
private val ApexDanger = Color(0xFFE5484D)
private val ApexBolt = Color(0xFFFFC94D)
private val ApexGreen = Color(0xFF69F0AE)
private val ApexSecondaryText = Color(0xFF9FB3C8)
private val ApexDivider = Color(0xFF2A4560)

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

/** True while any menu slider is pressed/dragging: panel scroll locks. */
private val LocalSliderDragActive =
    staticCompositionLocalOf<(Boolean) -> Unit> { {} }

private enum class ControllerSub {
    SKINS,
    HOTKEYS,
    ANALOG,
    MAPPING,
    EDIT,
    PRESETS,
}

/**
 * Primary in-game menu matching the reference setup Mike supplied:
 * navy right-side panel (~55% landscape) plus separate navy rail
 * strip, dense scrollable cards, chips/toggles/sliders, per-game
 * header, Fixes/Controller submenus. Every row is wired to a real
 * frontend or core setting; rows a core cannot honor are disabled
 * with the reason, never fake toggles. Core options render inline
 * grouped Display/Performance/Fixes. Tapping the active rail icon
 * collapses to rail only; collapsed from Controller edit, buttons
 * drag full-screen. While dragging the menu hides.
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
    osdColorIndex: Int = 0,
    onOsdColorChange: (Int) -> Unit = {},
    osdPositionIndex: Int = 0,
    onOsdPositionChange: (Int) -> Unit = {},
    touchModeIndex: Int = 0,
    onTouchModeChange: (Int) -> Unit = {},
    initialTab: ApexRailTab = ApexRailTab.PLAY,
    openCount: Int = 0,
    onTabChange: (ApexRailTab?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var tab by remember(openCount, initialTab) {
        mutableStateOf<ApexRailTab?>(initialTab)
    }
    LaunchedEffect(tab) { onTabChange(tab) }
    LaunchedEffect(openCount) { viewModel.refreshRailMenuData() }
    // Reset scroll per tab/subpage; LazyColumn only composes visible
    // rows, so a 76-option Fixes tab no longer composes every row on
    // switch (the old scrolling Column did, and tabs lagged seconds).
    var fixGroupState = remember(openCount) { mutableStateOf<ApexFixGroup?>(null) }
    var controllerSubState = remember(openCount) { mutableStateOf<ControllerSub?>(null) }
    val listState =
        remember(tab, fixGroupState.value, controllerSubState.value) { LazyListState() }
    var sliderActive by remember { mutableStateOf(false) }
    var side by remember { mutableStateOf(Side.BOTH) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    var selectedSlot by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(!viewModel.soundEnabled) }
    var fixGroup by fixGroupState
    var controllerSub by controllerSubState
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    var menuOnRight by remember(openCount) {
        mutableStateOf(prefs.getString("apex_quick_menu_side", "right") != "left")
    }

    val layoutModeState =
        indexPreferenceState(
            R.string.pref_key_game_layout_mode,
            "full",
            listOf("full", "compact", "mini"),
        )
    val rumbleState = booleanPreferenceState(R.string.pref_key_enable_rumble, false)
    val deviceRumbleState =
        booleanPreferenceState(R.string.pref_key_enable_device_rumble, false)
    val vibrationStrength = intPreferenceState("apex_vibration_strength", 100)
    val performanceModeState =
        booleanPreferenceState(R.string.pref_key_performance_mode, false)
    val profileState =
        indexPreferenceState(
            viewModel.menuPerformanceProfileKey,
            "inherit",
            listOf("inherit", "speed", "balanced", "quality"),
        )
    val hdModeState = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val hdQualityState =
        intPreferenceState(stringResource(R.string.pref_key_hd_mode_quality), 1)
    val immersiveState =
        booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)
    val shaderValues = stringArrayResource(R.array.pref_key_shader_filter_values).toList()
    val shaderLabels = stringArrayResource(R.array.pref_key_shader_filter_display_names).toList()
    val shaderState =
        indexPreferenceState(R.string.pref_key_shader_filter, "auto", shaderValues)
    val gameSizeValues = stringArrayResource(R.array.game_size_values).toList()
    val gameSizeState =
        indexPreferenceState(R.string.pref_key_game_size, "100", gameSizeValues)
    val alignmentState =
        indexPreferenceState(
            R.string.pref_key_viewport_alignment,
            "center",
            listOf("top", "center", "bottom"),
        )

    val coreOptions by viewModel.railCoreOptions.collectAsState()
    val coreOptionsLoading by viewModel.railCoreOptionsLoading.collectAsState()
    val diskState by viewModel.railDiskState.collectAsState()
    val slotDates by viewModel.railSlotDates.collectAsState()
    val physicalPads by viewModel.railPhysicalPads.collectAsState()
    val gpuRenderer by viewModel.railGpuRenderer.collectAsState()
    val fastForward by viewModel.fastForward.collectAsState()
    val ffSpeed by viewModel.fastForwardSpeed.collectAsState()
    val frameLimit by viewModel.frameLimit.collectAsState()
    val autoSaveEnabled by viewModel.railAutoSaveEnabled.collectAsState()
    val autoSaveDate by viewModel.railAutoSaveDate.collectAsState()
    val isPs2 = controllerConfig.touchControllerID == TouchControllerID.PS2_DUALSHOCK

    if (dragging) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Surface(
                modifier = Modifier.padding(top = 7.dp, bottom = 2.dp),
                shape = RoundedCornerShape(16.dp),
                color = ApexPanelColor.copy(alpha = 0.9f),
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
        val withoutLegacy =
            control.legacyId?.let {
                settings.copy(hiddenControls = settings.hiddenControls - it)
            } ?: settings
        onUpdate(withoutLegacy.withControlHidden(control.id, !selectedHidden))
    }

    fun selectTab(next: ApexRailTab) {
        if (tab == next) {
            tab = null
        } else {
            tab = next
            fixGroup = null
            // Reopening Controller from the edit toolbar/rail returns
            // to the Edit page, not the Controller root.
            if (next != ApexRailTab.CONTROLLER) {
                controllerSub = null
            }
        }
    }

    @Composable
    fun Header(layout: ApexMenuLayout) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val cover = viewModel.menuCoverUrl
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(layout.headerCoverDp.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexCardColor),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(layout.headerCoverDp.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexCardColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint = ApexAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        viewModel
                            .touchControlsGameTitle()
                            .ifBlank { stringResource(R.string.touch_edit_title) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        viewModel.menuFormat,
                        color = ApexSecondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .border(1.dp, ApexDivider, RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                    // Changed-from-default marker inline: the old
                    // third header row ("Set by the game database /
                    // Changed from default (n)") overflowed the panel
                    // width and clipped. Dot + count cannot overflow;
                    // the title ellipsizes to make room.
                    val changed = viewModel.menuChangedCoreOptions
                    if (changed > 0) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .background(ApexDanger, CircleShape),
                        )
                        Text(
                            "\u25c6$changed",
                            color = Color(0xFFB388FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    "${viewModel.menuSystemLabel} · ${viewModel.menuCoreName} · " +
                        controllerDisplayName(controllerConfig.touchControllerID),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = { viewModel.showEditControls(false) },
                contentPadding =
                    androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 12.dp,
                        vertical = 0.dp,
                    ),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ApexAccent,
                        contentColor = Color.White,
                    ),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    stringResource(TouchR.string.touch_customize_button_done),
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    fun OsdRows() {
        SwitchRow(
            stringResource(R.string.apex_menu_fps_osd),
            checked = showFpsOsd,
        ) { onShowFpsOsdChange(it) }
        ChipRow(
            stringResource(R.string.apex_menu_osd_color),
            listOf(
                stringResource(R.string.apex_menu_osd_green),
                stringResource(R.string.apex_menu_osd_white),
                stringResource(R.string.apex_menu_osd_blue),
                stringResource(R.string.apex_menu_osd_yellow),
            ),
            osdColorIndex,
            onOsdColorChange,
        )
        ChipRow(
            stringResource(R.string.apex_menu_stats_position),
            listOf(
                stringResource(R.string.apex_menu_pos_top_left),
                stringResource(R.string.apex_menu_pos_top_right),
                stringResource(R.string.apex_menu_pos_top_center),
                stringResource(R.string.apex_menu_pos_bottom_left),
            ),
            osdPositionIndex,
            onOsdPositionChange,
        )
    }

    @Composable
    fun SpeedRows() {
        if (viewModel.supportsFastForward) {
            SwitchRow(
                stringResource(R.string.apex_menu_frame_limit),
                stringResource(R.string.apex_menu_frame_limit_hint),
                frameLimit,
            ) { viewModel.setFrameLimit(it) }
            SwitchRow(
                stringResource(R.string.game_menu_fast_forward),
                checked = fastForward,
            ) { viewModel.setFastForward(it) }
            ChipRow(
                stringResource(R.string.apex_menu_ff_speed),
                listOf("2x", "3x", "4x", "8x"),
                listOf(2, 3, 4, 8).indexOf(ffSpeed).coerceAtLeast(0),
            ) { viewModel.setFastForwardSpeed(listOf(2, 3, 4, 8)[it]) }
        } else {
            DisabledRow(
                stringResource(R.string.game_menu_fast_forward),
                stringResource(R.string.apex_menu_ff_unsupported),
            )
        }
    }

    /**
     * One core option as its own lazy item card. Restart-required
     * options (resolution class) are labeled before the tap and only
     * persist; the ViewModel never pushes them into the running core.
     * Options with many values render as a compact select row instead
     * of a chip wall (Resolution had 10 chips, Locked CPU Speed 13).
     */
    @Composable
    fun CoreOptionCard(option: ApexMenuCoreOption) {
        MenuCard {
            val markedTitle =
                if (option.defaultValue != null && option.defaultValue != option.current) {
                    option.title + "  \u25cf"
                } else {
                    option.title
                }
            val subtitle =
                if (ApexMenuCoreOptions.isRestartRequired(option)) {
                    stringResource(R.string.apex_menu_applies_next_start)
                } else {
                    null
                }
            if (option.isBoolean) {
                SwitchRow(
                    markedTitle,
                    subtitle,
                    checked = option.current == "enabled",
                ) { enabled ->
                    viewModel.setRailCoreOption(
                        option.key,
                        if (enabled) "enabled" else "disabled",
                    )
                }
            } else {
                ChipRow(
                    markedTitle,
                    subtitle,
                    option.values.map { it.second },
                    option.values
                        .indexOfFirst { it.first == option.current }
                        .coerceAtLeast(0),
                ) { index ->
                    viewModel.setRailCoreOption(option.key, option.values[index].first)
                }
            }
        }
    }

    @Composable
    fun CoreOptionsEmptyOrLoading(empty: Boolean) {
        if (coreOptionsLoading) {
            Text(
                stringResource(R.string.apex_menu_loading_options),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        } else if (empty) {
            Text(
                stringResource(R.string.apex_menu_no_core_options),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    @Composable
    fun PlayTab() {
        MenuCard {
            ActionRow(
                stringResource(R.string.apex_menu_resume),
                stringResource(R.string.apex_menu_resume_hint),
            ) { viewModel.showEditControls(false) }
            if (viewModel.supportsQuickSave) {
                SwitchRow(
                    stringResource(R.string.apex_menu_autosave_progress),
                    stringResource(R.string.apex_menu_autosave_hint),
                    autoSaveEnabled,
                ) { viewModel.setRailAutoSaveEnabled(it) }
                ActionRow(
                    stringResource(R.string.apex_menu_delete_progress),
                    if (autoSaveDate != null) {
                        stringResource(R.string.apex_menu_delete_progress_hint)
                    } else {
                        stringResource(R.string.apex_menu_delete_progress_none)
                    },
                    enabled = autoSaveDate != null,
                ) { confirmAction = "deleteprogress" }
            } else {
                DisabledRow(
                    stringResource(R.string.apex_menu_autosave_progress),
                    stringResource(R.string.apex_menu_autosave_unsupported),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_delete_progress),
                    stringResource(R.string.apex_menu_autosave_unsupported),
                )
            }
            if (!viewModel.supportsFastForward) {
                DisabledRow(
                    stringResource(R.string.apex_menu_ff_resume),
                    stringResource(R.string.apex_menu_ff_unsupported),
                )
            }
            if (viewModel.supportsFastForward) {
                ActionRow(
                    stringResource(R.string.apex_menu_ff_resume),
                    stringResource(R.string.apex_menu_ff_resume_hint),
                ) {
                    viewModel.setFastForwardSpeed(8)
                    viewModel.setFastForward(true)
                    viewModel.showEditControls(false)
                }
            }
            ActionRow(
                stringResource(R.string.game_menu_restart),
                stringResource(R.string.apex_menu_restart_hint),
            ) { confirmAction = "restart" }
            if (viewModel.hasMultiDisk && diskState.second > 1) {
                Text(
                    stringResource(R.string.apex_menu_swap_disc),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    stringResource(R.string.apex_menu_swap_disc_hint),
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0 until diskState.second).forEach { disc ->
                        ApexChip(
                            selected = disc == diskState.first,
                            onClick = { viewModel.changeRailDisk(disc) },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.apex_menu_disc_number,
                                        disc + 1,
                                    ),
                                )
                            },
                        )
                    }
                }
            } else {
                DisabledRow(
                    stringResource(R.string.apex_menu_swap_disc),
                    stringResource(R.string.apex_menu_single_disc),
                )
            }
            ActionRow(
                stringResource(R.string.apex_menu_capture),
                stringResource(R.string.apex_menu_capture_hint),
            ) { viewModel.saveScreenshotToGallery() }
            ActionRow(
                stringResource(R.string.apex_menu_report),
                stringResource(R.string.apex_menu_report_hint),
            ) {
                scope.launch {
                    val report = viewModel.diagnosticsText()
                    val intent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "ApexRGS problem report")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                    context.startActivity(Intent.createChooser(intent, null))
                }
            }
            ActionRow(
                stringResource(R.string.apex_menu_close_game),
                stringResource(R.string.apex_menu_close_hint),
            ) { confirmAction = "quit" }
        }
        MenuCard(stringResource(R.string.apex_menu_on_screen)) {
            DisabledRow(
                stringResource(R.string.apex_menu_tap_pause),
                stringResource(R.string.apex_menu_tap_pause_hint),
            )
            DisabledRow(
                stringResource(R.string.apex_menu_second_screen),
                stringResource(R.string.apex_menu_second_screen_hint),
            )
            SpeedRows()
            OsdRows()
            ChipRow(
                stringResource(R.string.apex_menu_quick_side),
                listOf(
                    stringResource(R.string.apex_menu_left),
                    stringResource(R.string.apex_menu_right),
                ),
                if (menuOnRight) 1 else 0,
            ) { index ->
                menuOnRight = index == 1
                prefs
                    .edit()
                    .putString("apex_quick_menu_side", if (menuOnRight) "right" else "left")
                    .apply()
            }
        }
        MenuCard(stringResource(R.string.apex_menu_load_manage_saves)) {
            if (viewModel.supportsQuickSave) {
                val slotDate = slotDates.getOrNull(selectedSlot)
                Text(
                    stringResource(R.string.apex_menu_slot, selectedSlot + 1),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    if (slotDate == null) {
                        stringResource(R.string.apex_menu_slot_empty)
                    } else {
                        SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
                            .format(Date(slotDate))
                    },
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                )
                BoxWithConstraints {
                    val slotWidth =
                        minOf(40.dp, (maxWidth - 24.dp) / 7).coerceAtLeast(22.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (0 until 7).forEach { slot ->
                            ApexChip(
                                selected = slot == selectedSlot,
                                onClick = { selectedSlot = slot },
                                fixedWidth = slotWidth,
                                label = {
                                    Text(
                                        (slot + 1).toString(),
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.saveSlot(selectedSlot)
                                viewModel.refreshRailMenuData()
                            }
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = ApexCardColor,
                                contentColor = Color.White,
                            ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(R.string.apex_menu_save_state),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.loadSlot(selectedSlot)
                                viewModel.showEditControls(false)
                            }
                        },
                        enabled = slotDate != null,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = ApexCardColor,
                                contentColor = ApexAccent,
                                disabledContainerColor = ApexChipColor,
                                disabledContentColor = ApexSecondaryText,
                            ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(R.string.apex_menu_load_state),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                ActionRow(stringResource(R.string.quick_save)) {
                    viewModel.saveQuickSave()
                }
                ActionRow(
                    stringResource(R.string.quick_load),
                    enabled = viewModel.hasQuickSave.collectAsState().value,
                ) { confirmAction = "quickload" }
            } else {
                Text(
                    stringResource(R.string.apex_menu_no_states),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                )
            }
        }
    }

    @Composable
    fun DisplayTopCards() {
        MenuCard(stringResource(R.string.apex_menu_renderer)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ApexChip(
                    selected = true,
                    onClick = {},
                    label = { Text(stringResource(R.string.apex_menu_renderer_auto)) },
                )
                ApexChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.apex_menu_renderer_opengl)) },
                )
                ApexChip(
                    selected = false,
                    onClick = {},
                    enabled = false,
                    label = { Text(stringResource(R.string.apex_menu_renderer_vulkan)) },
                )
                ApexChip(
                    selected = false,
                    onClick = {},
                    enabled = false,
                    label = { Text(stringResource(R.string.apex_menu_renderer_software)) },
                )
            }
            Text(
                stringResource(R.string.apex_menu_not_in_core),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
            )
        }
        MenuCard(stringResource(R.string.apex_menu_gpu_driver)) {
            Text(
                gpuRenderer ?: Build.MODEL,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.apex_menu_gpu_hint),
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.apex_menu_gpu_active),
                    color = ApexGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier =
                        Modifier
                            .border(1.dp, ApexGreen, RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }

    @Composable
    fun DisplayBottomCards() {
        MenuCard {
            ChipRow(
                stringResource(R.string.apex_menu_screen_filter),
                stringResource(R.string.apex_menu_screen_filter_hint),
                shaderLabels,
                shaderState.value.coerceAtLeast(0),
                enabled = !performanceModeState.value && !hdModeState.value,
            ) { shaderState.value = it }
            SwitchRow(
                stringResource(R.string.apex_menu_hd_mode),
                stringResource(R.string.apex_menu_screen_filter_hint),
                hdModeState.value,
                enabled = !performanceModeState.value,
            ) { hdModeState.value = it }
            if (hdModeState.value) {
                ChipRow(
                    stringResource(R.string.apex_menu_hd_quality),
                    listOf(
                        stringResource(R.string.apex_menu_low),
                        stringResource(R.string.apex_menu_medium),
                        stringResource(R.string.apex_menu_high),
                    ),
                    hdQualityState.value.coerceIn(0, 2),
                ) { hdQualityState.value = it }
            }
            SwitchRow(
                stringResource(R.string.apex_menu_immersive),
                stringResource(R.string.apex_menu_screen_filter_hint),
                immersiveState.value,
                enabled = !performanceModeState.value,
            ) { immersiveState.value = it }
        }
        MenuCard {
            ChipRow(
                stringResource(R.string.apex_menu_display_mode),
                stringResource(R.string.apex_menu_display_mode_hint),
                listOf(
                    stringResource(R.string.apex_menu_layout_full),
                    stringResource(R.string.apex_menu_layout_compact),
                    stringResource(R.string.apex_menu_layout_mini),
                ),
                layoutModeState.value.coerceAtLeast(0),
            ) { layoutModeState.value = it }
            ChipRow(
                stringResource(R.string.apex_menu_game_size),
                stringResource(R.string.apex_menu_display_mode_hint),
                gameSizeValues.map { "$it%" },
                gameSizeState.value.coerceAtLeast(0),
            ) { gameSizeState.value = it }
            ChipRow(
                stringResource(R.string.apex_menu_alignment),
                stringResource(R.string.apex_menu_display_mode_hint),
                listOf(
                    stringResource(R.string.apex_menu_align_top),
                    stringResource(R.string.apex_menu_align_center),
                    stringResource(R.string.apex_menu_align_bottom),
                ),
                alignmentState.value.coerceAtLeast(0),
            ) { alignmentState.value = it }
        }
        MenuCard {
            DisabledRow(
                stringResource(R.string.apex_menu_overlay_artwork),
                stringResource(R.string.apex_menu_overlay_artwork_hint),
            )
            DisabledRow(
                stringResource(R.string.apex_menu_texture_packs),
                stringResource(R.string.apex_menu_texture_packs_hint),
            )
            DisabledRow(
                stringResource(R.string.apex_menu_shader_packs),
                stringResource(R.string.apex_menu_shader_packs_hint),
            )
        }
    }

    @Composable
    fun FixesListCards(fixCounts: Map<ApexFixGroup, Int>) {
        MenuCard(
            stringResource(R.string.apex_menu_fixes_for_game, coreOptions.size),
        ) {
            ApexFixGroup.entries.forEach { entry ->
                ActionRow(
                    fixGroupTitle(entry),
                    trailing = "${fixCounts[entry] ?: 0}",
                    chevron = true,
                ) { fixGroup = entry }
            }
        }
        MenuCard {
            ActionRow(stringResource(R.string.touch_reset_game_layout)) {
                viewModel.resetTouchControls()
            }
            ActionRow(
                stringResource(R.string.game_menu_restart),
                stringResource(R.string.apex_menu_restart_hint),
            ) { confirmAction = "restart" }
        }
    }

    @Composable
    fun FixesGroupExtra(
        group: ApexFixGroup,
        optionsEmpty: Boolean,
    ) {
        if (group == ApexFixGroup.PINE) {
            Text(
                stringResource(R.string.apex_menu_pine_hint),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (isPs2 && group == ApexFixGroup.RECOMPILER) {
            MenuCard {
                DisabledRow(
                    stringResource(R.string.apex_menu_ee_cycle),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_mtvu),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_iop_thread),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_recompiler),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
            }
        } else if (group != ApexFixGroup.PINE && !coreOptionsLoading && optionsEmpty) {
            Text(
                stringResource(R.string.apex_menu_no_fixes_group),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    @Composable
    fun PerformanceTopCards() {
        MenuCard {
            SwitchRow(
                stringResource(R.string.apex_menu_auto_tuning),
                stringResource(R.string.apex_menu_auto_tuning_hint),
                performanceModeState.value,
            ) { performanceModeState.value = it }
            ChipRow(
                stringResource(R.string.apex_menu_profile),
                stringResource(R.string.apex_menu_profile_hint),
                listOf(
                    stringResource(R.string.apex_menu_profile_inherit),
                    stringResource(R.string.apex_menu_profile_speed),
                    stringResource(R.string.apex_menu_profile_balanced),
                    stringResource(R.string.apex_menu_profile_quality),
                ),
                profileState.value.coerceAtLeast(0),
            ) { profileState.value = it }
        }
        MenuCard {
            SpeedRows()
            DisabledRow(
                stringResource(R.string.apex_menu_fps_cap),
                stringResource(R.string.apex_menu_fps_cap_hint),
            )
            DisabledRow(
                stringResource(R.string.apex_menu_frame_skip),
                stringResource(R.string.apex_menu_frame_skip_hint),
            )
            SwitchRow(
                stringResource(R.string.apex_menu_mute_audio),
                stringResource(R.string.apex_menu_mute_hint),
                muted,
            ) {
                muted = it
                viewModel.setGameAudio(!it)
            }
        }
    }

    @Composable
    fun PerformanceBottomCards(coreOptionsEmpty: Boolean) {
        if (isPs2) {
            MenuCard {
                DisabledRow(
                    stringResource(R.string.apex_menu_ee_cycle),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_mtvu),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_iop_thread),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_recompiler),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_ee_clamping),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_vu_clamping),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_ee_round),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_fast_cdvd),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
                DisabledRow(
                    stringResource(R.string.apex_menu_vu1_aot),
                    stringResource(R.string.apex_menu_play_core_no_ee),
                )
            }
        } else if (!coreOptionsLoading && coreOptionsEmpty) {
            Text(
                stringResource(R.string.apex_menu_no_perf_options),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        MenuCard(stringResource(R.string.apex_menu_stats)) {
            OsdRows()
        }
    }

    @Composable
    fun SectionTitle(title: String) {
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }

    /** Pad Size slider reading 50-150%, 100% = true default size. */
    @Composable
    fun PadSizeSliderRow(
        scale: Float,
        onScale: (Float) -> Unit,
    ) {
        SliderRow(
            stringResource(R.string.touch_size),
            ApexLayoutMath.padScalePercent(scale),
            50f..150f,
            valueLabel = "${ApexLayoutMath.padScalePercent(scale).toInt()}%",
            subtitle = stringResource(R.string.apex_menu_size_hint),
        ) { percent -> onScale(ApexLayoutMath.percentToPadScale(percent)) }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    fun EditLayoutCard() {
        MenuCard(stringResource(R.string.apex_menu_edit_layout)) {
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
                        Text(stringResource(R.string.apex_menu_drag_controls))
                    },
                )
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
                                .copy(hiddenControls = emptySet(), hideAll = false)
                                .edit(Side.BOTH) { it.copy(hidden = false) },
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
            if (selectedLabel != null && selectedControlId != null) {
                Text(
                    stringResource(R.string.touch_selected, selectedLabel),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    TextButton(
                        onClick = {
                            onUpdate(settings.copy(controlOffsets = emptyMap()))
                        },
                        enabled = settings.controlOffsets.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.touch_reset_positions))
                    }
                }
                SliderRow(
                    stringResource(R.string.touch_button_size),
                    settings.scaleFor(selectedControlId),
                    0.6f..1.8f,
                    formatPercent = true,
                ) {
                    onUpdate(settings.withControlScale(selectedControlId, it))
                }
            }
            ChipRow(
                stringResource(R.string.touch_size),
                listOf(
                    stringResource(R.string.touch_both),
                    stringResource(R.string.touch_left),
                    stringResource(R.string.touch_right),
                ),
                Side.entries.indexOf(side),
            ) { side = Side.entries[it] }
            PadSizeSliderRow(pad.scale) { value -> edit { copy(scale = value) } }
            SliderRow(
                stringResource(R.string.touch_opacity),
                settings.opacity,
                0.25f..1f,
                formatPercent = true,
            ) { onUpdate(settings.copy(opacity = it.coerceAtLeast(0.25f))) }
            if (controllerConfig.allowTouchRotation) {
                SliderRow(
                    stringResource(R.string.touch_rotation),
                    pad.rotation,
                    0f..1f,
                    formatPercent = true,
                ) { value -> edit { copy(rotation = value) } }
            }
            SwitchRow(
                stringResource(R.string.touch_hide_side),
                checked = pad.hidden,
            ) { hidden -> edit { copy(hidden = hidden) } }
            SwitchRow(
                stringResource(R.string.touch_hide_all),
                checked = settings.hideAll,
            ) { onUpdate(settings.copy(hideAll = it)) }
            Text(
                stringResource(R.string.touch_hide_buttons),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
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
                                    withoutLegacy.withControlHidden(controlId, !hidden),
                                )
                            },
                            label = { Text(label) },
                        )
                    }
            }
        }
    }

    /**
     * Controller tab flattened into ONE scroll in logical order
     * (ApexControllerSection.entries): on-screen mode, edit layout,
     * skins + size + opacity together, analog (+ core controller
     * options), hotkeys/macros, mapping, rumble, presets/reset.
     * Mike: "controller options in different places" — no more
     * hunting subpages. The Edit page remains only as the toolbar's
     * Panel return target.
     */
    fun LazyListScope.controllerItems(controllerCoreOptions: List<ApexMenuCoreOption>) {
        if (controllerSub == ControllerSub.EDIT) {
            item(key = "controller-edit") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionRow(
                        "‹  " + stringResource(R.string.apex_menu_back),
                        stringResource(R.string.apex_menu_edit_layout),
                    ) { controllerSub = null }
                    EditLayoutCard()
                }
            }
            return
        }
        ApexControllerSection.entries.forEach { section ->
            when (section) {
                ApexControllerSection.ON_SCREEN ->
                    item(key = "controller-on-screen") {
                        MenuCard {
                            ChipRow(
                                stringResource(R.string.apex_menu_on_screen_controls),
                                stringResource(R.string.apex_menu_controls_hint),
                                listOf(
                                    stringResource(R.string.apex_menu_controls_auto),
                                    stringResource(R.string.apex_menu_controls_always),
                                    stringResource(R.string.apex_menu_controls_off),
                                    stringResource(R.string.apex_menu_controls_autohide),
                                ),
                                touchModeIndex,
                                onSelect = onTouchModeChange,
                            )
                        }
                    }
                ApexControllerSection.EDIT_LAYOUT ->
                    item(key = "controller-edit-layout") {
                        MenuCard(stringResource(R.string.apex_menu_edit_layout)) {
                            Text(
                                stringResource(R.string.apex_menu_drag_controls_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = ApexSecondaryText,
                            )
                            ActionRow(
                                stringResource(R.string.apex_menu_edit_layout),
                                stringResource(R.string.apex_menu_edit_layout_hint),
                                chevron = true,
                            ) {
                                // Straight to the pad: panel collapses,
                                // edit toolbar floats, controls drag.
                                controllerSub = ControllerSub.EDIT
                                tab = null
                            }
                            ActionRow(
                                stringResource(R.string.touch_show_all),
                            ) {
                                onUpdate(
                                    settings
                                        .copy(hiddenControls = emptySet(), hideAll = false)
                                        .edit(Side.BOTH) { it.copy(hidden = false) },
                                )
                            }
                            ActionRow(
                                stringResource(R.string.touch_reset_game_layout),
                            ) { viewModel.resetTouchControls() }
                        }
                    }
                ApexControllerSection.SKINS_SIZE_OPACITY ->
                    item(key = "controller-skins") {
                        MenuCard(stringResource(R.string.apex_menu_skins)) {
                            ChipRow(
                                stringResource(R.string.apex_menu_skin),
                                controllerDisplayName(controllerConfig.touchControllerID),
                                listOf(
                                    stringResource(R.string.apex_menu_skin_apex),
                                    stringResource(R.string.apex_menu_skin_ghost),
                                    stringResource(R.string.apex_menu_skin_console),
                                ),
                                listOf(
                                    TouchControllerSettingsManager.SKIN_APEX,
                                    TouchControllerSettingsManager.SKIN_GHOST,
                                    TouchControllerSettingsManager.SKIN_CONSOLE,
                                ).indexOf(settings.skin).coerceAtLeast(0),
                            ) { index ->
                                onUpdate(
                                    settings.copy(
                                        skin =
                                            listOf(
                                                TouchControllerSettingsManager.SKIN_APEX,
                                                TouchControllerSettingsManager.SKIN_GHOST,
                                                TouchControllerSettingsManager.SKIN_CONSOLE,
                                            )[index],
                                    ),
                                )
                            }
                            PadSizeSliderRow(
                                settings.pad(Side.BOTH).scale,
                            ) { value ->
                                onUpdate(settings.edit(Side.BOTH) { it.copy(scale = value) })
                            }
                            SliderRow(
                                stringResource(R.string.touch_opacity),
                                settings.opacity,
                                0.25f..1f,
                                formatPercent = true,
                            ) { onUpdate(settings.copy(opacity = it.coerceAtLeast(0.25f))) }
                        }
                    }
                ApexControllerSection.ANALOG -> {
                    item(key = "controller-analog") {
                        MenuCard(stringResource(R.string.apex_menu_analog_sticks)) {
                            SwitchRow(
                                stringResource(R.string.touch_diagonals),
                                checked = settings.allowDiagonals,
                            ) { onUpdate(settings.copy(allowDiagonals = it)) }
                            if (ApexSpecs.supportsStickDpadMirror(
                                    controllerConfig.touchControllerID,
                                )
                            ) {
                                SwitchRow(
                                    stringResource(R.string.touch_mirror_stick),
                                    checked = settings.mirrorStickToDpad,
                                ) { onUpdate(settings.copy(mirrorStickToDpad = it)) }
                            }
                            val stickControls =
                                ApexSpecs.controls(controllerConfig.touchControllerID)
                            if (stickControls.any {
                                    it.kind == ApexControlKind.STICK &&
                                        it.motionSource == ApexMotionSource.LEFT_STICK
                                }
                            ) {
                                SwitchRow(
                                    stringResource(R.string.touch_floating_left_stick),
                                    checked = settings.floatingLeftStick,
                                ) { onUpdate(settings.copy(floatingLeftStick = it)) }
                            }
                            if (stickControls.any {
                                    it.kind == ApexControlKind.STICK &&
                                        it.motionSource == ApexMotionSource.RIGHT_STICK
                                }
                            ) {
                                SwitchRow(
                                    stringResource(R.string.touch_floating_right_stick),
                                    checked = settings.floatingRightStick,
                                ) { onUpdate(settings.copy(floatingRightStick = it)) }
                            }
                            Text(
                                stringResource(R.string.touch_floating_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = ApexSecondaryText,
                            )
                            SliderRow(
                                stringResource(R.string.touch_deadzone),
                                settings.stickDeadzone,
                                0f..0.4f,
                                formatPercent = true,
                            ) { onUpdate(settings.copy(stickDeadzone = it)) }
                            SliderRow(
                                stringResource(R.string.touch_sensitivity),
                                settings.stickSensitivity,
                                0.5f..2f,
                                valueLabel = "%.2fx".format(settings.stickSensitivity),
                            ) { onUpdate(settings.copy(stickSensitivity = it)) }
                        }
                    }
                    if (controllerCoreOptions.isNotEmpty()) {
                        item(key = "controller-core-title") {
                            SectionTitle(stringResource(R.string.apex_menu_core_controller))
                        }
                        items(controllerCoreOptions, key = { "core-${it.key}" }) { option ->
                            CoreOptionCard(option)
                        }
                    }
                }
                ApexControllerSection.HOTKEYS_MACROS ->
                    item(key = "controller-hotkeys") {
                        MenuCard(stringResource(R.string.apex_menu_hotkeys)) {
                            Text(
                                stringResource(R.string.apex_menu_hotkeys_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = ApexSecondaryText,
                            )
                            TouchComboSettings(controllerConfig, settings, onUpdate)
                        }
                    }
                ApexControllerSection.MAPPING ->
                    item(key = "controller-mapping") {
                        MenuCard(stringResource(R.string.apex_menu_mapping)) {
                            if (physicalPads.isEmpty()) {
                                Text(
                                    stringResource(R.string.apex_menu_mapping_none),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                )
                            } else {
                                physicalPads.forEach { padName ->
                                    Text(padName, color = Color.White, fontSize = 14.sp)
                                }
                            }
                            Text(
                                stringResource(R.string.apex_menu_mapping_touch),
                                style = MaterialTheme.typography.bodySmall,
                                color = ApexSecondaryText,
                            )
                            HorizontalDivider(color = ApexDivider)
                            hideableControls(controllerConfig.touchControllerID)
                                .forEach { (_, label) ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            label,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            controllerDisplayName(
                                                controllerConfig.touchControllerID,
                                            ),
                                            color = ApexSecondaryText,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            DisabledRow(
                                stringResource(R.string.apex_menu_multitap),
                                stringResource(R.string.apex_menu_multitap_hint),
                            )
                            DisabledRow(
                                stringResource(R.string.apex_menu_usb_keyboard),
                                stringResource(R.string.apex_menu_not_in_apexrgs),
                            )
                            DisabledRow(
                                stringResource(R.string.apex_menu_gesture),
                                stringResource(R.string.apex_menu_not_in_apexrgs),
                            )
                        }
                    }
                ApexControllerSection.RUMBLE ->
                    item(key = "controller-rumble") {
                        MenuCard(stringResource(R.string.settings_title_enable_rumble)) {
                            SwitchRow(
                                stringResource(R.string.apex_menu_game_rumble),
                                stringResource(R.string.apex_menu_game_rumble_hint),
                                rumbleState.value,
                            ) { rumbleState.value = it }
                            SwitchRow(
                                stringResource(R.string.apex_menu_phone_vibration),
                                stringResource(R.string.apex_menu_phone_vibration_hint),
                                deviceRumbleState.value,
                            ) { deviceRumbleState.value = it }
                            SliderRow(
                                stringResource(R.string.apex_menu_vibration_strength),
                                vibrationStrength.value.toFloat(),
                                0f..100f,
                                valueLabel = "${vibrationStrength.value}%",
                                subtitle = stringResource(R.string.apex_menu_vibration_hint),
                            ) { vibrationStrength.value = it.toInt() }
                            Text(
                                stringResource(R.string.apex_menu_rumble_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = ApexSecondaryText,
                            )
                        }
                    }
                ApexControllerSection.PRESETS_RESET ->
                    item(key = "controller-presets") {
                        MenuCard(stringResource(R.string.apex_menu_presets_reset)) {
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
                                    Text(stringResource(R.string.touch_reset_system_layout))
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

    @Composable
    fun Panel(layout: ApexMenuLayout) {
        // Grouping/filtering cached per core-options list, computed
        // once here instead of inside every tab recomposition.
        val displayOptions =
            remember(coreOptions) { ApexMenuCoreOptions.displayOptions(coreOptions) }
        val performanceOptions =
            remember(coreOptions) { ApexMenuCoreOptions.performanceOptions(coreOptions) }
        val controllerCoreOptions =
            remember(coreOptions) { ApexMenuCoreOptions.controllerOptions(coreOptions) }
        val fixCounts =
            remember(coreOptions) {
                ApexFixGroup.entries.associateWith {
                    ApexMenuCoreOptions.fixOptions(coreOptions, it).size
                }
            }
        val currentFixOptions =
            remember(coreOptions, fixGroup) {
                fixGroup?.let { ApexMenuCoreOptions.fixOptions(coreOptions, it) }
                    ?: emptyList()
            }
        Surface(
            modifier =
                Modifier
                    .width(layout.panelWidthDp.dp)
                    .fillMaxHeight()
                    .consumeMenuTouches(),
            shape = RoundedCornerShape(16.dp),
            color = ApexPanelColor,
            contentColor = Color.White,
            shadowElevation = 8.dp,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(ApexPanelColor)
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Header (and Done) fixed on opaque panel color, never
                // scrolls away; the lazy viewport below is clipped so
                // rows can never draw under or through the header.
                Header(layout)
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(
                        LocalSliderDragActive provides { active -> sliderActive = active },
                    ) {
                        LazyColumn(
                            state = listState,
                            // Slider drag locks panel scroll so a
                            // slightly diagonal thumb drag adjusts the
                            // slider instead of scrolling the tab.
                            userScrollEnabled = !sliderActive,
                            contentPadding = PaddingValues(bottom = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp)),
                        ) {
                            when (tab) {
                                ApexRailTab.PLAY ->
                                    item(key = "play") {
                                        Column(
                                            verticalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) { PlayTab() }
                                    }
                                ApexRailTab.DISPLAY -> {
                                    item(key = "display-top") {
                                        Column(
                                            verticalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) { DisplayTopCards() }
                                    }
                                    item(key = "display-core-title") {
                                        SectionTitle(
                                            stringResource(R.string.apex_menu_core_display),
                                        )
                                    }
                                    if (displayOptions.isEmpty()) {
                                        item(key = "display-core-empty") {
                                            CoreOptionsEmptyOrLoading(empty = true)
                                        }
                                    }
                                    items(
                                        displayOptions,
                                        key = { "display-${it.key}" },
                                    ) { option -> CoreOptionCard(option) }
                                    item(key = "display-bottom") {
                                        Column(
                                            verticalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) { DisplayBottomCards() }
                                    }
                                }
                                ApexRailTab.FIXES -> {
                                    val group = fixGroup
                                    if (group == null) {
                                        item(key = "fixes-list") {
                                            Column(
                                                verticalArrangement =
                                                    Arrangement.spacedBy(8.dp),
                                            ) { FixesListCards(fixCounts) }
                                        }
                                    } else {
                                        item(key = "fixes-back") {
                                            ActionRow(
                                                "‹  " +
                                                    stringResource(R.string.apex_menu_back),
                                                fixGroupTitle(group),
                                            ) { fixGroup = null }
                                        }
                                        item(key = "fixes-title") {
                                            SectionTitle(fixGroupTitle(group))
                                        }
                                        if (currentFixOptions.isEmpty() &&
                                            coreOptionsLoading
                                        ) {
                                            item(key = "fixes-loading") {
                                                CoreOptionsEmptyOrLoading(empty = false)
                                            }
                                        }
                                        items(
                                            currentFixOptions,
                                            key = { "fix-${it.key}" },
                                        ) { option -> CoreOptionCard(option) }
                                        item(key = "fixes-extra") {
                                            FixesGroupExtra(
                                                group,
                                                currentFixOptions.isEmpty(),
                                            )
                                        }
                                    }
                                }
                                ApexRailTab.PERFORMANCE -> {
                                    item(key = "performance-top") {
                                        Column(
                                            verticalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) { PerformanceTopCards() }
                                    }
                                    item(key = "performance-core-title") {
                                        SectionTitle(
                                            stringResource(
                                                R.string.apex_menu_core_performance,
                                            ),
                                        )
                                    }
                                    if (performanceOptions.isEmpty() && !isPs2) {
                                        item(key = "performance-core-empty") {
                                            CoreOptionsEmptyOrLoading(empty = true)
                                        }
                                    }
                                    items(
                                        performanceOptions,
                                        key = { "performance-${it.key}" },
                                    ) { option -> CoreOptionCard(option) }
                                    item(key = "performance-bottom") {
                                        Column(
                                            verticalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) {
                                            PerformanceBottomCards(
                                                performanceOptions.isEmpty(),
                                            )
                                        }
                                    }
                                }
                                ApexRailTab.CONTROLLER ->
                                    controllerItems(controllerCoreOptions)
                                null -> Unit
                            }
                        }
                    }
                    // "More" is a real page-down button now (it was a
                    // dead pill overlapping row text): bottom-end,
                    // opaque, clear of the text column, scrolls one
                    // page with one item of overlap.
                    val canScrollForward by remember(listState) {
                        derivedStateOf { listState.canScrollForward }
                    }
                    if (canScrollForward) {
                        Surface(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 4.dp, bottom = 4.dp)
                                    .clickable {
                                        val info = listState.layoutInfo
                                        val target =
                                            ApexMenuLayoutMath.moreScrollTarget(
                                                firstVisibleIndex =
                                                    listState.firstVisibleItemIndex,
                                                visibleCount =
                                                    info.visibleItemsInfo.size,
                                                totalCount = info.totalItemsCount,
                                            )
                                        scope.launch {
                                            listState.animateScrollToItem(target)
                                        }
                                    },
                            shape = RoundedCornerShape(12.dp),
                            color = ApexAccent,
                            contentColor = Color.White,
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                "⌄  " + stringResource(R.string.apex_menu_more),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier =
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun Rail(layout: ApexMenuLayout) {
        Column(
            modifier =
                Modifier
                    .width(layout.railWidthDp.dp)
                    .fillMaxHeight()
                    .background(ApexRailColor, RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp)
                    .consumeMenuTouches(),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Top),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RailItem(
                Icons.Default.Menu,
                R.string.apex_menu_play,
                tab == ApexRailTab.PLAY,
                layout.railItemDp,
            ) { selectTab(ApexRailTab.PLAY) }
            RailItem(
                Icons.Default.Monitor,
                R.string.apex_menu_display,
                tab == ApexRailTab.DISPLAY,
                layout.railItemDp,
            ) { selectTab(ApexRailTab.DISPLAY) }
            RailItem(
                Icons.Default.Build,
                R.string.apex_menu_fixes,
                tab == ApexRailTab.FIXES,
                layout.railItemDp,
            ) { selectTab(ApexRailTab.FIXES) }
            RailItem(
                Icons.Default.FlashOn,
                R.string.apex_menu_performance,
                tab == ApexRailTab.PERFORMANCE,
                layout.railItemDp,
                accent = ApexBolt,
            ) { selectTab(ApexRailTab.PERFORMANCE) }
            RailItem(
                Icons.Default.SportsEsports,
                R.string.apex_menu_controller,
                tab == ApexRailTab.CONTROLLER,
                layout.railItemDp,
            ) { selectTab(ApexRailTab.CONTROLLER) }
        }
    }

    /**
     * Floating edit toolbar shown while the panel is collapsed in
     * Edit mode: the whole pad stays visible and draggable, and the
     * actions that used to hide inside the panel (hide/show, resize,
     * snap, reset, back to panel, done) sit on top. Tapping a button
     * selects it (blue fill); dragging moves only that button.
     */
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    fun EditToolbar(landscape: Boolean) {
        Surface(
            modifier =
                Modifier
                    .padding(
                        // Clear the shoulder stack on the left and
                        // the rail on whichever side it sits.
                        start =
                            when {
                                landscape -> 176.dp
                                menuOnRight -> 8.dp
                                else -> 72.dp
                            },
                        end = if (menuOnRight) 72.dp else 8.dp,
                        top = 6.dp,
                    ).consumeMenuTouches(),
            shape = RoundedCornerShape(16.dp),
            color = ApexPanelColor,
            contentColor = Color.White,
            shadowElevation = 8.dp,
        ) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    selectedLabel ?: stringResource(R.string.apex_edit_tap_select),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .widthIn(max = 150.dp)
                            .padding(top = 6.dp, end = 2.dp),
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
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                    )
                    ApexChip(
                        selected = false,
                        onClick = {
                            onUpdate(
                                settings.withControlScale(
                                    selectedControlId,
                                    settings.scaleFor(selectedControlId) - 0.1f,
                                ),
                            )
                        },
                        label = {
                            Text(
                                stringResource(R.string.apex_edit_size_down),
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                    )
                    Text(
                        "${(settings.scaleFor(selectedControlId) * 100).toInt()}%",
                        color = ApexAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    ApexChip(
                        selected = false,
                        onClick = {
                            onUpdate(
                                settings.withControlScale(
                                    selectedControlId,
                                    settings.scaleFor(selectedControlId) + 0.1f,
                                ),
                            )
                        },
                        label = {
                            Text(
                                stringResource(R.string.apex_edit_size_up),
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                    )
                    ApexChip(
                        selected = false,
                        onClick = {
                            onUpdate(
                                settings.withControlOffset(
                                    selectedControlId,
                                    TouchControlOffset(),
                                ),
                            )
                        },
                        enabled = !settings.offsetFor(selectedControlId).isZero(),
                        label = {
                            Text(
                                stringResource(R.string.touch_reset_position),
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                    )
                }
                ApexChip(
                    selected = snap,
                    onClick = { onSnapChange(!snap) },
                    label = {
                        Text(
                            stringResource(R.string.touch_snap),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    },
                )
                ApexChip(
                    selected = false,
                    onClick = {
                        onUpdate(
                            settings
                                .copy(hiddenControls = emptySet(), hideAll = false)
                                .edit(Side.BOTH) { it.copy(hidden = false) },
                        )
                    },
                    label = {
                        Text(
                            stringResource(R.string.touch_show_all),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    },
                )
                ApexChip(
                    selected = false,
                    onClick = { tab = ApexRailTab.CONTROLLER },
                    label = {
                        Text(
                            stringResource(R.string.apex_edit_panel),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    },
                )
                ApexChip(
                    selected = true,
                    onClick = { viewModel.showEditControls(false) },
                    label = {
                        Text(
                            stringResource(TouchR.string.touch_customize_button_done),
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = if (menuOnRight) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        val layout = ApexMenuLayoutMath.compute(maxWidth.value, maxHeight.value)
        val landscape = maxWidth > maxHeight
        Row(
            modifier = Modifier.fillMaxHeight(),
            horizontalArrangement =
                Arrangement.spacedBy(
                    layout.gapDp.dp,
                    if (menuOnRight) Alignment.End else Alignment.Start,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (menuOnRight) {
                if (tab != null) Panel(layout)
                Rail(layout)
            } else {
                Rail(layout)
                if (tab != null) Panel(layout)
            }
        }
        if (tab == null && controllerSub == ControllerSub.EDIT) {
            Box(Modifier.align(Alignment.TopStart)) {
                EditToolbar(landscape = landscape)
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
                        Text(stringResource(R.string.game_menu_quit), color = ApexDanger)
                    }
                },
            )
        "deleteprogress" ->
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = { Text(stringResource(R.string.apex_menu_delete_progress)) },
                text = { Text(stringResource(R.string.apex_menu_delete_progress_hint)) },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            viewModel.deleteRailAutoSave()
                        },
                    ) {
                        Text(
                            stringResource(R.string.apex_menu_delete_progress),
                            color = ApexDanger,
                        )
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
private fun fixGroupTitle(group: ApexFixGroup): String =
    stringResource(
        when (group) {
            ApexFixGroup.DISPLAY -> R.string.apex_menu_fix_display
            ApexFixGroup.UPSCALING -> R.string.apex_menu_fix_upscaling
            ApexFixGroup.HARDWARE -> R.string.apex_menu_fix_hardware
            ApexFixGroup.SOFTWARE -> R.string.apex_menu_fix_software
            ApexFixGroup.GAMEDB -> R.string.apex_menu_fix_gamedb
            ApexFixGroup.RECOMPILER -> R.string.apex_menu_fix_recompiler
            ApexFixGroup.MEMORY -> R.string.apex_menu_fix_memory
            ApexFixGroup.PINE -> R.string.apex_menu_fix_pine
        },
    )

/**
 * Swallow touches on menu chrome so they cannot fall through to the
 * touch pad behind the panel. Children consume first.
 */
private fun Modifier.consumeMenuTouches(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
            }
        }
    }

/** Rail icon: blue rounded-square outline when selected, like reference. */
@Composable
private fun RailItem(
    icon: ImageVector,
    labelId: Int,
    selected: Boolean,
    itemDp: Float = 48f,
    accent: Color = ApexAccent,
    onClick: () -> Unit,
) {
    val label = stringResource(labelId)
    Box(
        modifier =
            Modifier
                .size(itemDp.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size((itemDp - 6f).dp)
                    .background(
                        if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
                        RoundedCornerShape(12.dp),
                    ).then(
                        if (selected) {
                            Modifier.border(1.5.dp, accent, RoundedCornerShape(12.dp))
                        } else {
                            Modifier
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) accent else ApexSecondaryText,
                modifier = Modifier.size(if (itemDp < 46f) 20.dp else 23.dp),
            )
        }
    }
}

/** Lighter navy card grouping dense rows, reference style. */
@Composable
private fun MenuCard(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(ApexCardColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (title != null) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            )
        }
        content()
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    chevron: Boolean = false,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Color.White else ApexSecondaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Text(
                trailing,
                color = ApexSecondaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        if (chevron) {
            Text("›", color = ApexSecondaryText, fontSize = 20.sp)
        }
    }
}

@Composable
private fun DisabledRow(
    title: String,
    subtitle: String,
) {
    ActionRow(title, subtitle, enabled = false) {}
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Color.White else ApexSecondaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            modifier = Modifier.semantics { contentDescription = title },
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ApexAccent,
                    uncheckedThumbColor = ApexSecondaryText,
                    uncheckedTrackColor = ApexChipColor,
                    uncheckedBorderColor = ApexDivider,
                    disabledCheckedTrackColor = ApexDivider,
                    disabledUncheckedTrackColor = ApexChipColor,
                ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    ChipRow(title, null, options, selectedIndex, true, onSelect)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(
    title: String,
    subtitle: String?,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    if (ApexMenuCoreOptions.usesSelectRow(options.size)) {
        SelectRow(title, subtitle, options, selectedIndex, enabled, onSelect)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            color = if (enabled) Color.White else ApexSecondaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        if (subtitle != null) {
            Text(subtitle, color = ApexSecondaryText, fontSize = 12.sp)
        }
        BoxWithConstraints {
            val chipMax = maxWidth
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                options.forEachIndexed { index, label ->
                    ApexChip(
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                        enabled = enabled,
                        maxWidth = chipMax,
                        label = { Text(label, fontSize = 12.sp) },
                    )
                }
            }
        }
    }
}

/** Dark navy chip, blue outline + blue text when selected. */
@Composable
private fun ApexChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    maxWidth: Dp = 220.dp,
    fixedWidth: Dp? = null,
    label: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .then(
                    if (fixedWidth != null) {
                        Modifier.width(fixedWidth)
                    } else {
                        Modifier.widthIn(max = maxWidth)
                    },
                ).clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        selected -> ApexAccent.copy(alpha = 0.16f)
                        else -> ApexChipColor
                    },
                ).border(
                    1.dp,
                    when {
                        selected -> ApexAccent
                        else -> ApexDivider
                    },
                    RoundedCornerShape(10.dp),
                ).clickable(enabled = enabled, onClick = onClick)
                .padding(
                    horizontal = if (fixedWidth != null) 4.dp else 10.dp,
                    vertical = 6.dp,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(color = Color.Transparent) {
            Box {
                // Tint via composition local substitute: wrap label text
                // color by re-emitting with alpha when disabled.
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides
                        when {
                            !enabled -> ApexSecondaryText.copy(alpha = 0.55f)
                            selected -> ApexAccent
                            else -> Color.White
                        },
                ) {
                    label()
                }
            }
        }
    }
}

/**
 * Compact select row for options with many values: title + current
 * value button opening a dropdown, instead of a wall of chips that
 * made tabs compose slowly and scroll forever.
 */
@Composable
private fun SelectRow(
    title: String,
    subtitle: String?,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            color = if (enabled) Color.White else ApexSecondaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        if (subtitle != null) {
            Text(subtitle, color = ApexSecondaryText, fontSize = 12.sp)
        }
        Box {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexChipColor)
                        .border(1.dp, ApexAccent, RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled) { expanded = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    options.getOrNull(selectedIndex).orEmpty(),
                    color = ApexAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("⌄", color = ApexAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier =
                    Modifier
                        .heightIn(max = 320.dp)
                        .background(ApexCardColor),
            ) {
                options.forEachIndexed { index, label ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (index == selectedIndex) "●  $label" else label,
                                color =
                                    if (index == selectedIndex) {
                                        ApexAccent
                                    } else {
                                        Color.White
                                    },
                                fontSize = 13.sp,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(index)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formatPercent: Boolean = false,
    valueLabel: String? = null,
    subtitle: String? = null,
    onChange: (Float) -> Unit,
) {
    // Local value while touching: the thumb follows the finger even
    // if the hoisted settings state recomposes or a debounced persist
    // emits an older value mid-drag. Previously every tick round-
    // tripped through root settings state and the whole non-lazy tab
    // recomposed, so drags stalled and only taps registered.
    var localValue by remember(title) { mutableStateOf(value) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val active = pressed || dragged
    val setDragActive = LocalSliderDragActive.current
    LaunchedEffect(active) { setDragActive(active) }
    LaunchedEffect(value, active) {
        if (!active) localValue = value
    }
    val shown = if (active) localValue else value
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                if (active || valueLabel == null) {
                    when {
                        formatPercent -> "${(shown * 100).toInt()}%"
                        valueLabel != null && !active -> valueLabel
                        valueRange.endInclusive > 20f -> "${shown.toInt()}%"
                        else -> "%.2f".format(shown)
                    }
                } else {
                    valueLabel
                },
                color = ApexAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (subtitle != null) {
            Text(subtitle, color = ApexSecondaryText, fontSize = 12.sp)
        }
        Slider(
            value = shown.coerceIn(valueRange),
            onValueChange = { next ->
                localValue = next
                onChange(next)
            },
            valueRange = valueRange,
            interactionSource = interactionSource,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .semantics { contentDescription = title },
            colors =
                SliderDefaults.colors(
                    thumbColor = ApexAccent,
                    activeTrackColor = ApexAccent,
                    inactiveTrackColor = ApexChipColor,
                ),
        )
    }
}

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
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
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
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = ApexAccent,
                    contentColor = Color.White,
                ),
        ) {
            Text(stringResource(R.string.touch_preset_save))
        }
    }
    presets.keys.sorted().forEach { presetName ->
        FlowRow(
            verticalArrangement = Arrangement.Center,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                presetName,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp),
            )
            TextButton(onClick = { presets[presetName]?.let(onUpdate) }) {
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
    SwitchRow(
        stringResource(R.string.touch_combo_enable),
        checked = enabled,
    ) {
        onChange(
            if (it) {
                settings.copy(
                    comboFirst = buttons.keys.first(),
                    comboSecond = buttons.keys.elementAt(1),
                )
            } else {
                settings.copy(comboFirst = null, comboSecond = null)
            },
        )
    }
    if (enabled) {
        Text(
            stringResource(R.string.touch_combo_hint),
            style = MaterialTheme.typography.bodySmall,
            color = ApexSecondaryText,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                ComboPicker(buttons, settings.comboFirst, settings.comboSecond) {
                    onChange(settings.copy(comboFirst = it))
                }
            }
            Box(Modifier.weight(1f)) {
                ComboPicker(buttons, settings.comboSecond, settings.comboFirst) {
                    onChange(settings.copy(comboSecond = it))
                }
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
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                selected?.let { buttons[it] }.orEmpty(),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
