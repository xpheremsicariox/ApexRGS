package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.CheatDialog
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSwipeTabStrip
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexTabPager
import com.pheremsicario.apexrgs.app.shared.game.ApexControllerSection
import com.pheremsicario.apexrgs.app.shared.game.ApexFixGroup
import com.pheremsicario.apexrgs.app.shared.game.ApexMenuCoreOption
import com.pheremsicario.apexrgs.app.shared.game.ApexMenuCoreOptions
import com.pheremsicario.apexrgs.app.shared.game.BaseGameScreenViewModel
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.game.GamePlayback
import com.pheremsicario.apexrgs.app.shared.game.PerformancePresetOptions
import com.pheremsicario.apexrgs.app.shared.game.PerformancePresetPicker
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.ApexRailTab
import com.pheremsicario.apexrgs.app.shared.settings.HardwareScanner
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.intPreferenceState
import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.lib.core.PcsxRearmedOptions
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.touchinput.apex.ApexControl
import com.pheremsicario.apexrgs.touchinput.apex.ApexControlKind
import com.pheremsicario.apexrgs.touchinput.apex.ApexEditSession
import com.pheremsicario.apexrgs.touchinput.apex.ApexEditTool
import com.pheremsicario.apexrgs.touchinput.apex.ApexLayoutMath
import com.pheremsicario.apexrgs.touchinput.apex.ApexMotionSource
import com.pheremsicario.apexrgs.touchinput.apex.ApexSpecs
import com.pheremsicario.apexrgs.touchinput.apex.apexHidden
import com.pheremsicario.apexrgs.touchinput.apex.apexOffset
import com.pheremsicario.apexrgs.touchinput.apex.withApexOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControlOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Pad
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Side
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.pheremsicario.apexrgs.touchinput.controller.R as TouchR

private data class MenuPalette(
    val label: Int,
    val panel: Color,
    val rail: Color,
    val card: Color,
    val chip: Color,
    val accent: Color,
    val secondary: Color,
    val divider: Color,
)

private val menuPalettes =
    listOf(
        MenuPalette(
            R.string.menu_color_navy,
            Color(0xFF0A0507),
            Color(0xFF050203),
            Color(0xFF171014),
            Color(0xFF241318),
            Color(0xFFE1062C),
            Color(0xFFC9B8BC),
            Color(0xFF5A1622),
        ),
    )

private val LocalPalette = staticCompositionLocalOf { menuPalettes.first() }

@Composable
internal fun GameMenuColors(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPalette provides menuPalettes.first(),
        content = content,
    )
}

private val ApexPanelColor: Color @Composable get() = LocalPalette.current.panel
private val ApexRailColor: Color @Composable get() = LocalPalette.current.rail
private val ApexCardColor: Color @Composable get() = LocalPalette.current.card
private val ApexChipColor: Color @Composable get() = LocalPalette.current.chip
private val ApexAccent: Color @Composable get() = LocalPalette.current.accent
private val ApexSecondaryText: Color @Composable get() = LocalPalette.current.secondary
private val ApexDivider: Color @Composable get() = LocalPalette.current.divider
private val ApexDanger = Color(0xFFE5484D)
private val ApexBolt = Color(0xFFE1062C)
private val ApexGreen = Color(0xFFFF2A44)

private fun controllerDisplayName(id: TouchControllerID): String =
    when (id) {
        TouchControllerID.GB -> "Game Boy pad"
        TouchControllerID.NES -> "NES pad"
        TouchControllerID.GBA -> "Game Boy Advance pad"
        TouchControllerID.SNES -> "SNES pad"
        TouchControllerID.PSX -> "PlayStation pad"
        TouchControllerID.PS2_DISC -> "DualShock 2 pad"
        TouchControllerID.PSX_DUALSHOCK -> "DualShock pad"
        TouchControllerID.PSP -> "PSP pad"
        TouchControllerID.N64 -> "Nintendo 64 pad"
        TouchControllerID.GAMECUBE -> "GameCube pad"
        TouchControllerID.DREAMCAST -> "Dreamcast pad"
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
    allControls: List<ApexControl>,
    settings: Settings,
    editSession: ApexEditSession,
    dragging: Boolean,
    snap: Boolean,
    onSnapChange: (Boolean) -> Unit,
    onUpdate: (Settings) -> Unit,
    onReset: () -> Unit,
    recentSpeed: Int? = null,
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
    onEditModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // The pause menu's Edit Controls shortcut goes straight to the canvas.
    val startEditing = initialTab == ApexRailTab.CONTROLLER
    var tab by remember(openCount, initialTab) {
        mutableStateOf<ApexRailTab?>(if (startEditing) null else initialTab)
    }
    // Tabs run across in this order; the pager slides whole pages
    // between them and the chip strip auto-scrolls to the selected
    // chip. Page content is clipped, never crossfaded.
    val tabOrder =
        listOf(
            ApexRailTab.PLAY,
            ApexRailTab.DISPLAY,
            ApexRailTab.PERFORMANCE,
            ApexRailTab.FIXES,
            ApexRailTab.CONTROLLER,
        )
    val pagerState =
        rememberPagerState(
            initialPage = tabOrder.indexOf(initialTab).coerceAtLeast(0),
            pageCount = { tabOrder.size },
        )
    LaunchedEffect(openCount, initialTab) { onTabChange(tab) }
    LaunchedEffect(openCount) { viewModel.refreshRailMenuData() }
    // Reset scroll per tab/subpage; LazyColumn only composes visible
    // rows, so a 76-option Fixes tab no longer composes every row on
    // switch (the old scrolling Column did, and tabs lagged seconds).
    var fixGroup by remember(openCount) { mutableStateOf<ApexFixGroup?>(null) }
    // One scroll state per tab, kept across tab switches and
    // rotation: the old single state was recreated on every tab/sub
    // change, so scroll position reset and reverse scrolling fought
    // a fresh list. Fixes group pages get their own state per group.
    val playListState = remember { LazyListState() }
    val displayListState = remember { LazyListState() }
    val fixesListState = remember { LazyListState() }
    val performanceListState = remember { LazyListState() }
    val controllerListState = remember { LazyListState() }
    val fixGroupListState = remember(fixGroup) { LazyListState() }
    // Count of sliders currently pressed/dragging; scroll locks only
    // while at least one is active and always releases (SliderRow
    // reports inactive on dispose, so a removed slider cannot leave
    // the panel permanently unscrollable).
    var sliderActiveCount by remember { mutableIntStateOf(0) }
    // Collapsed edit mode: panel + rail hidden, slim toolbar only.
    var editing by remember(openCount, initialTab) { mutableStateOf(startEditing) }
    // Debug-only tab timing (logcat, nothing on screen): rail tap to
    // first composed frame of the new tab, so a phone test can prove
    // or disprove tab delay with numbers.
    var tabTapAtMs by remember { mutableStateOf(0L) }
    LaunchedEffect(tab) {
        val tappedAt = tabTapAtMs
        if (tappedAt > 0L && tab != null) {
            androidx.compose.runtime.withFrameNanos { }
            android.util.Log.d(
                "ApexMenu",
                "tab $tab first frame " +
                    (android.os.SystemClock.elapsedRealtime() - tappedAt) + "ms after tap",
            )
        }
    }
    var toolbarFraction by remember(openCount) { mutableStateOf(0f) }
    var toolbarHeightPx by remember { mutableIntStateOf(0) }
    var toolbarMinimized by remember(openCount) { mutableStateOf(false) }
    var showEditOptions by remember(openCount) { mutableStateOf(false) }
    LaunchedEffect(editing) { onEditModeChange(editing) }
    var side by remember { mutableStateOf(Side.BOTH) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    var selectedSlot by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(!viewModel.soundEnabled) }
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
    val batterySaverState = booleanPreferenceState(R.string.pref_key_battery_saver, false)
    val effectsEnabled = !performanceModeState.value && !batterySaverState.value
    val profileState = rememberGameProfile(viewModel.menuGame)
    val ps2Keys = viewModel.ps2Keys
    // Hoisted preset-owned rows: Display and Performance cards share
    // these states, so a preset tap moves chips in both tabs.
    val ps2Rows = ps2Keys?.let { rememberPs2PresetRows(it, profileState) }
    var choosingPreset by remember(viewModel.menuGame) { mutableStateOf(false) }
    if (choosingPreset) {
        GamePresetDialog(
            viewModel.menuGame,
            profileState,
            recentSpeed,
            onApplyPs2Preset = ps2Rows?.let { rows -> { key: String -> rows.applyPreset(key) } },
        ) { choosingPreset = false }
    }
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
    var showCheats by remember(viewModel.menuGame) { mutableStateOf(false) }
    if (showCheats) {
        CheatDialog(
            game = viewModel.menuGame,
            running = true,
            disc = diskState.first,
            release = viewModel.retroGameView.discRelease,
            onSaved = viewModel.retroGameView::refreshCheats,
        ) { showCheats = false }
    }
    val fastForward by viewModel.fastForward.collectAsState()
    val ffSpeed by viewModel.fastForwardSpeed.collectAsState()
    val autoSaveEnabled by viewModel.railAutoSaveEnabled.collectAsState()
    val autoSaveDate by viewModel.railAutoSaveDate.collectAsState()
    val isPsx = viewModel.menuSystemId == "psx"
    val psxBiosStatus by viewModel.railPsxBiosStatus.collectAsState()
    val selectedPad by viewModel.railSelectedPad.collectAsState()
    val activePad by viewModel.railActivePad.collectAsState()
    val acceptedControllerId by viewModel.railAcceptedControllerId.collectAsState()
    val controllerMatchNote by viewModel.railControllerMatchNote.collectAsState()
    val physicalAnalogEvents by viewModel.railPhysicalAnalogEvents.collectAsState()
    val touchAnalogEvents by viewModel.railTouchAnalogEvents.collectAsState()
    val lastTouchAnalog by viewModel.railLastTouchAnalog.collectAsState()
    val touchButtonEvents by viewModel.railTouchButtonEvents.collectAsState()
    val lastTouchButton by viewModel.railLastTouchButton.collectAsState()
    val headerCover = remember(openCount) { viewModel.menuCoverUrl }
    val headerTitle = remember(openCount) { viewModel.touchControlsGameTitle() }
    val headerFormat = remember(openCount) { viewModel.menuFormat }
    val headerSystem = remember(openCount) { viewModel.menuSystemLabel }
    val headerCore = remember(openCount) { viewModel.menuCoreName }
    val headerChanged = remember(coreOptions) { viewModel.menuChangedCoreOptions }

    if (dragging) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Surface(
                modifier = Modifier.padding(top = 7.dp, bottom = 2.dp),
                shape = CutCornerShape(8.dp),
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
    val hideable = remember(allControls) { hideableControls(allControls) }
    val selectedControl = allControls.firstOrNull { it.id == editSession.ids.singleOrNull() }
    val selectedLabel =
        selectedControl?.let {
            if (it.isMenu) {
                stringResource(R.string.touch_menu_button)
            } else {
                hideable.firstOrNull { pair -> pair.first == it.id }?.second
                    ?: stringResource(R.string.touch_button)
            }
        }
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
        // Tapping the open tab collapses the panel; tapping another
        // chip slides the pager to that page. The parent is told in
        // the same batch as the tap.
        if (tab == next) {
            tab = null
            onTabChange(null)
        } else {
            tab = next
            fixGroup = null
            editing = false
            onTabChange(next)
            scope.launch { pagerState.animateScrollToPage(tabOrder.indexOf(next)) }
        }
        tabTapAtMs = android.os.SystemClock.elapsedRealtime()
    }

    // A swipe settles on a new page: that page becomes the open
    // tab. Chip taps already set the tab, so this only fires for
    // real page changes and never loops back into the pager.
    LaunchedEffect(pagerState.currentPage) {
        val pageTab = tabOrder[pagerState.currentPage]
        if (tab != null && tab != pageTab) {
            tab = pageTab
            fixGroup = null
            onTabChange(pageTab)
        }
    }

    @Composable
    fun Header(layout: ApexMenuLayout) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val cover = headerCover
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(layout.headerCoverDp.dp)
                            .clip(CutCornerShape(6.dp))
                            .border(1.dp, ApexDivider, CutCornerShape(6.dp))
                            .background(ApexCardColor),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(layout.headerCoverDp.dp)
                            .clip(CutCornerShape(6.dp))
                            .border(1.dp, ApexDivider, CutCornerShape(6.dp))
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
                // Title gets the full column width and wraps to two
                // lines; format chip + changed marker moved to the
                // subtitle row so they no longer squeeze the title
                // into "Luigi's Ma…" in portrait.
                Text(
                    headerTitle.ifBlank { stringResource(R.string.touch_edit_title) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        stringResource(R.string.apex_scope_this_game),
                        color = ApexAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .border(1.dp, ApexAccent, CutCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                    Text(
                        headerFormat,
                        color = ApexSecondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .border(1.dp, ApexDivider, CutCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                    Text(
                        "$headerSystem · $headerCore · " +
                            controllerDisplayName(controllerConfig.touchControllerID),
                        style = MaterialTheme.typography.bodySmall,
                        color = ApexSecondaryText,
                        // Landscape: one line, pad name ellipsizes
                        // first. Portrait: wrap instead of clipping.
                        maxLines = if (layout.landscape) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val changed = headerChanged
                    if (changed > 0) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .background(ApexDanger, CircleShape),
                        )
                        Text(
                            "\u25c6$changed",
                            color = ApexAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
            Button(
                onClick = { viewModel.showEditControls(false) },
                shape = CutCornerShape(6.dp),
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
                modifier = Modifier.height(40.dp),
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
                title = stringResource(R.string.game_menu_fast_forward),
                subtitle =
                    if (fastForward) {
                        stringResource(R.string.apex_menu_ff_on, ffSpeed)
                    } else {
                        stringResource(R.string.apex_menu_ff_off)
                    },
                checked = fastForward,
                toggleWholeRow = true,
                onCheckedChange = viewModel::setFastForward,
            )
            val speeds = GamePlayback.multipliers
            ChipRow(
                stringResource(R.string.apex_menu_ff_speed),
                speeds.map { "$it×" },
                speeds.indexOf(ffSpeed),
            ) { viewModel.setFastForwardSpeed(speeds[it]) }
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
                listOfNotNull(
                    if (ApexMenuCoreOptions.isRestartRequired(option)) {
                        stringResource(R.string.apex_menu_applies_next_start)
                    } else {
                        null
                    },
                    option.helpText,
                ).joinToString(" ").ifBlank { null }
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
    fun PlayMainCard() {
        MenuCard {
            ActionRow(
                stringResource(R.string.perf_preset_game),
                stringResource(R.string.perf_preset_hint),
                chevron = true,
            ) { choosingPreset = true }
            ActionRow(
                stringResource(R.string.apex_menu_resume),
                stringResource(R.string.apex_menu_resume_hint),
            ) { viewModel.showEditControls(false) }
            if (CheatFormat.hasBrowser(viewModel.menuSystemId)) {
                ActionRow(stringResource(R.string.game_cheats), viewModel.menuGame.displayName()) {
                    showCheats = true
                }
            }
            SpeedRows()
            if (ps2Keys != null) {
                ActionRow(
                    stringResource(R.string.ps2_cards_title),
                    stringResource(R.string.ps2_cards_hint),
                ) { confirmAction = "ps2cards" }
            } else if (viewModel.supportsQuickSave) {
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
    }

    @Composable
    fun PlayOnScreenCard() {
        MenuCard(stringResource(R.string.apex_menu_on_screen)) {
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
                    .commit()
            }
        }
    }

    @Composable
    fun PlaySavesCard() {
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
                    stringResource(
                        if (viewModel.menuSystemId == "gc") {
                            R.string.gc_memory_card_hint
                        } else {
                            R.string.apex_menu_no_states
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                )
            }
        }
    }

    @Composable
    fun DisplayFilterCard() {
        MenuCard {
            ChipRow(
                stringResource(R.string.apex_menu_screen_filter),
                stringResource(R.string.apex_menu_screen_filter_hint),
                shaderLabels,
                shaderState.value.coerceAtLeast(0),
                enabled = effectsEnabled && !hdModeState.value,
            ) { shaderState.value = it }
            SwitchRow(
                stringResource(R.string.apex_menu_hd_mode),
                stringResource(R.string.apex_menu_screen_filter_hint),
                hdModeState.value,
                enabled = effectsEnabled,
            ) { hdModeState.value = it }
            if (hdModeState.value && effectsEnabled) {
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
                enabled = effectsEnabled,
            ) { immersiveState.value = it }
        }
    }

    @Composable
    fun DisplayLayoutCard() {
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
    }

    @Composable
    fun FixesListCards(
        fixCounts: Map<ApexFixGroup, Int>,
        totalCount: Int,
    ) {
        if (isPsx) {
            MenuCard(stringResource(R.string.apex_menu_psx_bios_card)) {
                Text(
                    psxBiosStatus ?: stringResource(R.string.apex_menu_psx_bios_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                )
                HorizontalDivider(color = ApexDivider)
                Text(
                    stringResource(
                        R.string.apex_menu_psx_memory_card,
                        viewModel.menuMemoryCardName,
                    ) +
                        if (viewModel.menuIsMultiDiscFile) {
                            " " + stringResource(R.string.apex_menu_psx_memory_card_multidisc)
                        } else {
                            " " + stringResource(R.string.apex_menu_psx_memory_card_note)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSecondaryText,
                )
            }
        }
        MenuCard(
            stringResource(R.string.apex_menu_fixes_for_game, totalCount),
        ) {
            // Catch-all only: groups with nothing left after the
            // Display/Performance/Controller options are taken out
            // do not show at all.
            ApexFixGroup.entries
                .filter { (fixCounts[it] ?: 0) > 0 }
                .forEach { entry ->
                    ActionRow(
                        fixGroupTitle(entry),
                        trailing = "${fixCounts[entry] ?: 0}",
                        chevron = true,
                    ) { fixGroup = entry }
                }
        }
    }

    @Composable
    fun FixesGroupExtra(optionsEmpty: Boolean) {
        if (!coreOptionsLoading && optionsEmpty) {
            Text(
                stringResource(R.string.apex_menu_no_fixes_group),
                style = MaterialTheme.typography.bodySmall,
                color = ApexSecondaryText,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    @Composable
    fun PerformanceTuningCard() {
        MenuCard {
            SwitchRow(
                stringResource(R.string.settings_title_battery_saver),
                stringResource(R.string.settings_description_battery_saver),
                checked = batterySaverState.value,
                toggleWholeRow = true,
            ) { batterySaverState.value = it }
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
    }

    @Composable
    fun PerformanceAudioCard() {
        MenuCard {
            if (ps2Keys != null) {
                SwitchRow(
                    stringResource(R.string.ps2_global_saver),
                    stringResource(R.string.settings_description_battery_saver),
                    checked = batterySaverState.value,
                    toggleWholeRow = true,
                ) { batterySaverState.value = it }
            }
            SwitchRow(
                stringResource(R.string.apex_menu_mute_audio),
                stringResource(R.string.apex_menu_mute_hint),
                muted,
            ) {
                muted = it
                viewModel.setGameAudio(!it)
            }
            var volume by remember { mutableIntStateOf(viewModel.gameVolumePercent) }
            SliderRow(
                stringResource(R.string.apex_menu_volume),
                volume.toFloat(),
                0f..100f,
                valueLabel = "$volume%",
                subtitle = stringResource(R.string.apex_menu_volume_hint),
            ) {
                volume = it.toInt()
                viewModel.setGameVolume(volume)
            }
        }
    }

    @Composable
    fun SectionTitle(title: String) {
        Text(
            title.uppercase(),
            color = ApexAccent,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            letterSpacing = 1.6.sp,
            fontSize = 12.sp,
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

    // The same editor also restores hidden buttons and edits entire sides.
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    fun EditExtrasCard(compact: Boolean) {
        MenuCard {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (compact) {
                    ApexChip(selected = false, onClick = { confirmAction = "layout" }) {
                        Text(stringResource(R.string.touch_reset_layout))
                    }
                    ApexChip(selected = snap, onClick = { onSnapChange(!snap) }) {
                        Text(stringResource(R.string.touch_snap))
                    }
                }
                ApexChip(
                    selected = false,
                    onClick = {
                        onUpdate(
                            settings
                                .copy(hiddenControls = emptySet(), hideAll = false)
                                .edit(Side.BOTH) { it.copy(hidden = false) },
                        )
                        showEditOptions = false
                    },
                ) { Text(stringResource(R.string.touch_show_all)) }
                ApexChip(
                    selected = false,
                    onClick = {
                        showEditOptions = false
                        editing = false
                        tab = ApexRailTab.CONTROLLER
                        onTabChange(ApexRailTab.CONTROLLER)
                    },
                ) { Text(stringResource(R.string.apex_edit_panel)) }
            }
            HorizontalDivider(color = ApexDivider)
            TouchComboSettings(controllerConfig, settings, onUpdate)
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
                hideable.forEach { (controlId, label) ->
                    val control = allControls.firstOrNull { it.id == controlId }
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
        }
    }

    fun LazyListScope.controllerItems(controllerCoreOptions: List<ApexMenuCoreOption>) {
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
                        MenuCard {
                            ActionRow(
                                stringResource(R.string.game_menu_edit_touch_controls),
                                stringResource(R.string.apex_menu_drag_controls_hint),
                                chevron = true,
                            ) {
                                editing = true
                                toolbarMinimized = false
                                showEditOptions = false
                                tab = null
                                onTabChange(null)
                            }
                            HorizontalDivider(color = ApexDivider)
                            ActionRow(
                                stringResource(R.string.touch_reset_layout),
                                stringResource(R.string.apex_edit_reset_hint),
                            ) { confirmAction = "layout" }
                        }
                    }
                ApexControllerSection.BUTTON_STYLE_SKIN ->
                    item(key = "controller-style-skin") {
                        // Button style (shape/spacing) and skin color
                        // are separate choices, labeled as such.
                        // Style applies live: overlay controls beside
                        // the panel redraw in the new style at once,
                        // and it saves per game with the skin.
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MenuCard(stringResource(R.string.apex_menu_button_style)) {
                                val styles =
                                    listOf(
                                        TouchControllerSettingsManager.STYLE_RETRO,
                                        TouchControllerSettingsManager.STYLE_ARCADE,
                                        TouchControllerSettingsManager.STYLE_CONSOLE,
                                        TouchControllerSettingsManager.STYLE_MOBILE,
                                    )
                                ChipRow(
                                    stringResource(R.string.apex_menu_button_style),
                                    stringResource(
                                        when (settings.buttonStyle) {
                                            TouchControllerSettingsManager.STYLE_RETRO ->
                                                R.string.apex_menu_style_retro_hint
                                            TouchControllerSettingsManager.STYLE_ARCADE ->
                                                R.string.apex_menu_style_arcade_hint
                                            TouchControllerSettingsManager.STYLE_MOBILE ->
                                                R.string.apex_menu_style_mobile_hint
                                            else -> R.string.apex_menu_style_console_hint
                                        },
                                    ),
                                    listOf(
                                        stringResource(R.string.apex_menu_style_retro),
                                        stringResource(R.string.apex_menu_style_arcade),
                                        stringResource(R.string.apex_menu_style_console),
                                        stringResource(R.string.apex_menu_style_mobile),
                                    ),
                                    styles.indexOf(settings.buttonStyle).coerceAtLeast(0),
                                ) { index ->
                                    onUpdate(settings.copy(buttonStyle = styles[index]))
                                }
                            }
                            MenuCard(stringResource(R.string.apex_menu_skin_color)) {
                                ChipRow(
                                    stringResource(R.string.apex_menu_skin_color),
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
                    }
                ApexControllerSection.ANALOG -> {
                    item(key = "controller-analog") {
                        MenuCard(stringResource(R.string.apex_menu_analog_sticks)) {
                            val padOptions = viewModel.railPadOptions
                            if (padOptions.size > 1) {
                                val padRecovery =
                                    isPsx &&
                                        PcsxRearmedOptions.liveSwitchRecoveryNeeded(
                                            activePad?.name,
                                            selectedPad?.name,
                                        )
                                // Recovery banner FIRST in the card,
                                // never below diagnostics/fold. Live
                                // switch is proven on supporting
                                // games (Parasite Eve II); a game
                                // that rejects it (MK4 insert-
                                // controller) gets Switch back
                                // visible immediately, not a dead
                                // pad with no way out. Restart lives
                                // in Play only.
                                if (padRecovery) {
                                    Text(
                                        stringResource(
                                            R.string.apex_menu_pad_recovery,
                                            selectedPad?.name ?: "?",
                                            activePad?.name ?: "?",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApexDanger,
                                    )
                                    ActionRow(
                                        stringResource(
                                            R.string.apex_menu_pad_switch_back,
                                            activePad?.name ?: "?",
                                        ),
                                        stringResource(
                                            R.string.apex_menu_pad_switch_back_hint,
                                        ),
                                    ) {
                                        activePad?.name?.let { bootName ->
                                            viewModel.setRailPadType(bootName)
                                        }
                                    }
                                }
                                ChipRow(
                                    stringResource(R.string.apex_menu_pad_type),
                                    stringResource(R.string.apex_menu_pad_type_hint),
                                    padOptions.map { option ->
                                        val label = stringResource(option.displayName)
                                        if (padRecovery && option.name == activePad?.name) {
                                            stringResource(
                                                R.string.apex_menu_pad_boot_chip,
                                                label,
                                            )
                                        } else {
                                            label
                                        }
                                    },
                                    padOptions
                                        .indexOfFirst { it.name == selectedPad?.name }
                                        .coerceAtLeast(0),
                                ) { index ->
                                    // Live apply, no dialog friction.
                                    viewModel.setRailPadType(padOptions[index].name)
                                }
                                // Diagnostics name the LIVE pad
                                // (core/overlay now) plus boot pad
                                // when recovery is showing.
                                Text(
                                    stringResource(
                                        R.string.apex_menu_pad_diagnostics,
                                        selectedPad?.name ?: activePad?.name ?: "?",
                                        selectedPad?.libretroDescriptor
                                            ?: activePad?.libretroDescriptor ?: "?",
                                        acceptedControllerId?.toString() ?: "?",
                                        PcsxRearmedOptions.padTypeFor(
                                            selectedPad?.name ?: activePad?.name,
                                        ) ?: "?",
                                        physicalAnalogEvents.toString(),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                                if (padRecovery) {
                                    Text(
                                        stringResource(
                                            R.string.apex_menu_pad_boot_diagnostics,
                                            activePad?.name ?: "?",
                                            selectedPad?.name ?: "?",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApexDanger,
                                    )
                                }
                                controllerMatchNote?.let { note ->
                                    Text(
                                        note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApexSecondaryText,
                                    )
                                }
                                Text(
                                    stringResource(
                                        R.string.apex_menu_touch_analog_diagnostics,
                                        touchButtonEvents.toString(),
                                        lastTouchButton ?: "—",
                                        touchAnalogEvents.toString(),
                                        lastTouchAnalog ?: "—",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ApexSecondaryText,
                                )
                            }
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
                            val stickControls = allControls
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
                        // Summary + expandable detail: the full list was
                        // every button row repeating the pad name, a
                        // long repetitive scroll (Mike's video).
                        var mappingExpanded by remember { mutableStateOf(false) }
                        val mappingControls = hideable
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
                            ActionRow(
                                stringResource(R.string.apex_menu_mapping_touch),
                                controllerDisplayName(controllerConfig.touchControllerID) +
                                    " · " + mappingControls.size,
                                chevron = true,
                            ) { mappingExpanded = !mappingExpanded }
                            if (mappingExpanded) {
                                HorizontalDivider(color = ApexDivider)
                                mappingControls.forEach { (_, label) ->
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
                            }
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
                                TextButton(onClick = onReset) {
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

    /**
     * Horizontally scrolling tab chips, reference layout in Sith
     * style: labels never shrink, the selected chip is crimson
     * filled and the strip auto-scrolls it into view as pages
     * swipe or chips are tapped. Tapping the open chip collapses
     * the panel. A dot marks tabs holding changed core options.
     */
    @Composable
    fun TopTabChips(changedTabs: Set<Int>) {
        ApexSwipeTabStrip(
            labels =
                listOf(
                    stringResource(R.string.apex_menu_play),
                    stringResource(R.string.apex_menu_display),
                    stringResource(R.string.apex_menu_performance),
                    stringResource(R.string.apex_menu_fixes),
                    stringResource(R.string.apex_menu_controller),
                ),
            icons =
                listOf(
                    Icons.Default.Menu,
                    Icons.Default.Monitor,
                    Icons.Default.FlashOn,
                    Icons.Default.Build,
                    Icons.Default.SportsEsports,
                ),
            selectedIndex = pagerState.currentPage,
            changedTabs = changedTabs,
            onSelect = { selectTab(tabOrder[it]) },
        )
    }

    @Composable
    fun Panel(layout: ApexMenuLayout) {
        // Grouping/filtering cached per core-options list, computed
        // once here instead of inside every tab recomposition.
        // Wiimote options only on Wii: Dolphin exposes them for
        // GameCube games too and they polluted the Controller tab.
        val visibleCoreOptions =
            remember(coreOptions, headerSystem) {
                ApexMenuCoreOptions
                    .visibleOptions(coreOptions, headerSystem)
                    .filter { it.disabledReason == null }
            }
        val displayOptions =
            remember(visibleCoreOptions) {
                ApexMenuCoreOptions.displayOptions(visibleCoreOptions)
            }
        val performanceOptions =
            remember(visibleCoreOptions) {
                ApexMenuCoreOptions.performanceOptions(visibleCoreOptions)
            }
        val controllerCoreOptions =
            remember(visibleCoreOptions) {
                ApexMenuCoreOptions.controllerOptions(visibleCoreOptions)
            }
        val fixCounts =
            remember(visibleCoreOptions) {
                ApexFixGroup.entries.associateWith {
                    ApexMenuCoreOptions.fixOptions(visibleCoreOptions, it).size
                }
            }
        val currentFixOptions =
            remember(visibleCoreOptions, fixGroup) {
                fixGroup?.let { ApexMenuCoreOptions.fixOptions(visibleCoreOptions, it) }
                    ?: emptyList()
            }

        fun listStateFor(pageTab: ApexRailTab): LazyListState =
            when (pageTab) {
                ApexRailTab.PLAY -> playListState
                ApexRailTab.DISPLAY -> displayListState
                ApexRailTab.FIXES -> if (fixGroup == null) fixesListState else fixGroupListState
                ApexRailTab.PERFORMANCE -> performanceListState
                ApexRailTab.CONTROLLER -> controllerListState
            }
        val listState = listStateFor(tab ?: ApexRailTab.PLAY)

        // Dot on a tab chip when that tab holds a core option
        // changed from its default.
        fun List<ApexMenuCoreOption>.anyChanged() = any { it.defaultValue != null && it.defaultValue != it.current }
        val changedTabs =
            buildSet {
                if (displayOptions.anyChanged()) add(1)
                if (performanceOptions.anyChanged()) add(2)
                if (visibleCoreOptions.anyChanged() &&
                    !displayOptions.anyChanged() &&
                    !performanceOptions.anyChanged() &&
                    !controllerCoreOptions.anyChanged()
                ) {
                    add(3)
                }
                if (controllerCoreOptions.anyChanged()) add(4)
            }

        fun LazyListScope.tabItems(pageTab: ApexRailTab) {
            when (pageTab) {
                ApexRailTab.PLAY -> {
                    item(key = "play-main") { PlayMainCard() }
                    item(key = "play-on-screen") { PlayOnScreenCard() }
                    item(key = "play-saves") { PlaySavesCard() }
                }
                ApexRailTab.DISPLAY -> {
                    if (ps2Keys != null) {
                        item(key = "display-renderer") {
                            Ps2GraphicsCard(
                                viewModel,
                                ps2Keys,
                                batterySaverState.value,
                                ps2Rows!!,
                                viewModel.menuGame.fileUri,
                            )
                        }
                    }
                    if (ps2Keys == null) {
                        item(key = "display-core-title") {
                            SectionTitle(
                                stringResource(R.string.apex_menu_core_display),
                            )
                        }
                    }
                    if (ps2Keys == null && displayOptions.isEmpty()) {
                        item(key = "display-core-empty") {
                            CoreOptionsEmptyOrLoading(empty = true)
                        }
                    }
                    items(
                        displayOptions,
                        key = { "display-${it.key}" },
                    ) { option -> CoreOptionCard(option) }
                    item(key = "display-filter") { DisplayFilterCard() }
                    item(key = "display-layout") { DisplayLayoutCard() }
                }
                ApexRailTab.FIXES -> {
                    val group = fixGroup
                    if (ps2Keys != null) {
                        item(key = "fixes-ps2") {
                            MenuCard(stringResource(R.string.ps2_fixes_title)) {
                                Text(
                                    stringResource(R.string.ps2_fixes_hint),
                                    color = ApexSecondaryText,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else if (group == null) {
                        item(key = "fixes-list") {
                            Column(
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp),
                            ) { FixesListCards(fixCounts, fixCounts.values.sum()) }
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
                                currentFixOptions.isEmpty(),
                            )
                        }
                    }
                }
                ApexRailTab.PERFORMANCE -> {
                    if (ps2Keys != null) {
                        item(key = "performance-ps2") {
                            Ps2PerformanceCard(ps2Keys, ps2Rows!!, viewModel.menuGame.fileUri)
                        }
                    }
                    if (ps2Keys == null) {
                        item(key = "performance-tuning") {
                            PerformanceTuningCard()
                        }
                    }
                    item(key = "performance-audio") {
                        PerformanceAudioCard()
                    }
                    if (ps2Keys == null) {
                        item(key = "performance-core-title") {
                            SectionTitle(
                                stringResource(
                                    R.string.apex_menu_core_performance,
                                ),
                            )
                        }
                    }
                    if (ps2Keys == null && performanceOptions.isEmpty()) {
                        item(key = "performance-core-empty") {
                            CoreOptionsEmptyOrLoading(empty = true)
                        }
                    }
                    items(
                        performanceOptions,
                        key = { "performance-${it.key}" },
                    ) { option -> CoreOptionCard(option) }
                }
                ApexRailTab.CONTROLLER ->
                    controllerItems(controllerCoreOptions)
            }
        }
        Surface(
            modifier =
                Modifier
                    .width(layout.panelWidthDp.dp)
                    .fillMaxHeight(),
            shape = CutCornerShape(10.dp),
            color = ApexPanelColor,
            contentColor = Color.White,
            border = BorderStroke(1.dp, ApexAccent.copy(alpha = 0.55f)),
            shadowElevation = 10.dp,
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
                TopTabChips(changedTabs)
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(
                        LocalSliderDragActive provides { active ->
                            sliderActiveCount =
                                if (active) {
                                    sliderActiveCount + 1
                                } else {
                                    (sliderActiveCount - 1).coerceAtLeast(0)
                                }
                        },
                    ) {
                        // Swipe or tap slides whole tab pages across.
                        // Pages are clipped, never crossfaded, so
                        // text cannot overlap mid-transition. A
                        // slider drag locks both pager and list.
                        ApexTabPager(
                            state = pagerState,
                            userScrollEnabled = sliderActiveCount == 0,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val pageTab = tabOrder[page]
                            LazyColumn(
                                state = listStateFor(pageTab),
                                userScrollEnabled = sliderActiveCount == 0,
                                contentPadding =
                                    PaddingValues(end = 14.dp, bottom = 44.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .clip(CutCornerShape(8.dp)),
                            ) {
                                tabItems(pageTab)
                            }
                        }
                    }
                    // Scroll affordances: a slim draggable scrollbar on
                    // the panel edge (drag or tap to jump anywhere,
                    // including straight back to the top) plus a
                    // More/Top pill. More hides at the bottom and Top
                    // replaces it, so reverse scrolling never depends
                    // on a hard fling (Mike: "Can't scroll back up").
                    val scrollInfo by remember(listState) {
                        derivedStateOf {
                            val info = listState.layoutInfo
                            val first = info.visibleItemsInfo.firstOrNull()
                            val last = info.visibleItemsInfo.lastOrNull()
                            Triple(
                                ApexMenuLayoutMath.scrollProgress(
                                    firstVisibleIndex = listState.firstVisibleItemIndex,
                                    firstVisibleOffsetPx =
                                        listState.firstVisibleItemScrollOffset,
                                    firstVisibleSizePx = first?.size ?: 0,
                                    totalCount = info.totalItemsCount,
                                ),
                                ApexMenuLayoutMath.isAtBottom(
                                    lastVisibleIndex = last?.index ?: -1,
                                    lastVisibleBottomPx =
                                        (last?.offset ?: 0) + (last?.size ?: 0),
                                    viewportEndPx = info.viewportEndOffset,
                                    totalCount = info.totalItemsCount,
                                ),
                                info.totalItemsCount,
                            )
                        }
                    }
                    val (scrollProgress, atBottom, totalItems) = scrollInfo
                    val canScrollBackward by remember(listState) {
                        derivedStateOf { listState.canScrollBackward }
                    }
                    if (!pagerState.isScrollInProgress && totalItems > 1 && (canScrollBackward || !atBottom)) {
                        BoxWithConstraints(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(16.dp)
                                .pointerInput(listState, totalItems) {
                                    detectTapGestures { offset ->
                                        val target =
                                            ApexMenuLayoutMath.scrollTargetIndex(
                                                offset.y / size.height,
                                                totalItems,
                                            )
                                        scope.launch { listState.scrollToItem(target) }
                                    }
                                }.pointerInput(listState, totalItems) {
                                    detectVerticalDragGestures { change, _ ->
                                        change.consume()
                                        val target =
                                            ApexMenuLayoutMath.scrollTargetIndex(
                                                change.position.y / size.height,
                                                totalItems,
                                            )
                                        scope.launch { listState.scrollToItem(target) }
                                    }
                                },
                        ) {
                            val thumbHeight = (maxHeight * 0.18f).coerceAtLeast(36.dp)
                            val thumbTravel = (maxHeight - thumbHeight).coerceAtLeast(0.dp)
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(y = thumbTravel * scrollProgress)
                                    .width(5.dp)
                                    .height(thumbHeight)
                                    .background(
                                        ApexAccent.copy(alpha = 0.75f),
                                        CutCornerShape(3.dp),
                                    ),
                            )
                        }
                    }
                    if (!pagerState.isScrollInProgress && (!atBottom || canScrollBackward)) {
                        val showTop = atBottom && canScrollBackward
                        Surface(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 20.dp, bottom = 4.dp)
                                    .clickable {
                                        scope.launch {
                                            if (showTop) {
                                                listState.animateScrollToItem(0)
                                            } else {
                                                val info = listState.layoutInfo
                                                listState.animateScrollToItem(
                                                    ApexMenuLayoutMath.moreScrollTarget(
                                                        firstVisibleIndex =
                                                            listState.firstVisibleItemIndex,
                                                        visibleCount =
                                                            info.visibleItemsInfo.size,
                                                        totalCount = info.totalItemsCount,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                            shape = CutCornerShape(8.dp),
                            color = ApexAccent,
                            contentColor = Color.White,
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                if (showTop) {
                                    "⌃  " + stringResource(R.string.apex_menu_top)
                                } else {
                                    "⌄  " + stringResource(R.string.apex_menu_more)
                                },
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

    // Selection tools appear beside the bar so selecting a button never shifts the main actions.
    @Composable
    fun SelectionTools() {
        Surface(
            shape = CutCornerShape(8.dp),
            color = ApexPanelColor.copy(alpha = 0.94f),
            contentColor = Color.White,
        ) {
            Row(
                modifier =
                    Modifier
                        .horizontalScroll(
                            rememberScrollState(),
                        ).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val tool = editSession.tool
                if (tool == ApexEditTool.GROUP) {
                    GroupTools(editSession, onUpdate)
                } else if (tool == ApexEditTool.SWAP) {
                    val hint =
                        when {
                            editSession.swapBlocked -> R.string.apex_edit_swap_blocked
                            selectedControl != null -> R.string.apex_edit_swap_second
                            else -> R.string.apex_edit_swap_first
                        }
                    Text(stringResource(hint), fontSize = 12.sp)
                } else if (selectedControl != null) {
                    val id = selectedControl.id
                    val scale = settings.scaleFor(id)
                    ApexChip(
                        selected = false,
                        enabled = scale > 0.6f,
                        onClick = { onUpdate(settings.withControlScale(id, scale - 0.1f)) },
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = stringResource(R.string.apex_edit_size_down),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        "${(scale * 100).toInt()}%",
                        color = ApexAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                    ApexChip(
                        selected = false,
                        enabled = scale < 1.8f,
                        onClick = { onUpdate(settings.withControlScale(id, scale + 0.1f)) },
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.apex_edit_size_up),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (selectedIsMenu) {
                        Text(selectedLabel.orEmpty(), fontSize = 12.sp)
                    } else {
                        ApexChip(
                            selected = selectedHidden,
                            onClick = { toggleSelectedHidden() },
                        ) {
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
                        }
                    }
                    ApexChip(
                        selected = false,
                        enabled = settings.apexOffset(selectedControl) != (0f to 0f),
                        onClick = { onUpdate(settings.withApexOffset(selectedControl, TouchControlOffset())) },
                    ) { Text(stringResource(R.string.touch_reset_position), fontSize = 12.sp) }
                }
            }
        }
    }

    // The toolbar scrolls horizontally for tools and drags vertically as a whole.
    @Composable
    fun EditToolbar(
        barModifier: Modifier,
        compact: Boolean,
    ) {
        if (toolbarMinimized) {
            Surface(
                modifier = barModifier.clickable { toolbarMinimized = false },
                shape = CutCornerShape(8.dp),
                color = ApexPanelColor.copy(alpha = 0.88f),
                contentColor = Color.White,
                shadowElevation = 6.dp,
            ) {
                Text(
                    stringResource(R.string.apex_edit_show_bar),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            return
        }
        Surface(
            modifier = barModifier.fillMaxWidth(),
            shape = CutCornerShape(8.dp),
            color = ApexPanelColor.copy(alpha = 0.92f),
            contentColor = Color.White,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { toolbarFraction = if (toolbarFraction < 0.5f) 1f else 0f }) {
                    Icon(
                        if (toolbarFraction >= 0.5f) {
                            Icons.Default.KeyboardArrowUp
                        } else {
                            Icons.Default.KeyboardArrowDown
                        },
                        contentDescription = stringResource(R.string.apex_edit_move_bar),
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tool = editSession.tool
                    ApexChip(
                        selected = tool == ApexEditTool.GROUP,
                        onClick = {
                            showEditOptions = false
                            editSession.toggle(ApexEditTool.GROUP)
                        },
                    ) { Text(stringResource(R.string.apex_edit_group), fontSize = 13.sp) }
                    ApexChip(
                        selected = tool == ApexEditTool.SWAP,
                        onClick = {
                            showEditOptions = false
                            editSession.toggle(ApexEditTool.SWAP)
                        },
                    ) { Text(stringResource(R.string.apex_edit_swap), fontSize = 13.sp) }
                    if (!compact) {
                        ApexChip(selected = snap, onClick = { onSnapChange(!snap) }) {
                            Text(stringResource(R.string.touch_snap), fontSize = 13.sp)
                        }
                        ApexChip(selected = false, onClick = { confirmAction = "layout" }) {
                            Text(stringResource(R.string.touch_reset_layout), fontSize = 13.sp)
                        }
                    }
                }
                ApexChip(
                    selected = showEditOptions,
                    onClick = { showEditOptions = !showEditOptions },
                ) { Text(stringResource(R.string.apex_menu_more), fontSize = 13.sp) }
                val minimize = {
                    showEditOptions = false
                    toolbarMinimized = true
                }
                if (compact) {
                    IconButton(onClick = minimize) {
                        Icon(Icons.Default.VisibilityOff, stringResource(R.string.apex_edit_minimize))
                    }
                } else {
                    ApexChip(selected = false, onClick = minimize) {
                        Text(stringResource(R.string.apex_edit_minimize), fontSize = 13.sp)
                    }
                }
                ApexChip(
                    selected = true,
                    onClick = {
                        editing = false
                        viewModel.showEditControls(false)
                    },
                ) { Text(stringResource(TouchR.string.touch_customize_button_done), fontSize = 13.sp) }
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
        if (editing && tab == null) {
            val travelPx = (constraints.maxHeight - toolbarHeightPx).coerceAtLeast(0)
            val travel = with(LocalDensity.current) { travelPx.toDp() }
            val top = travel * toolbarFraction
            val dragState =
                rememberDraggableState { delta ->
                    toolbarFraction = ApexMenuLayoutMath.dragToolbar(toolbarFraction, delta, travelPx)
                }
            val compact = maxWidth.value < 600f * LocalDensity.current.fontScale.coerceAtLeast(1f)
            EditToolbar(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = top)
                    .onSizeChanged { toolbarHeightPx = it.height }
                    .draggable(state = dragState, orientation = Orientation.Vertical),
                compact,
            )
            val hasSelection = editSession.tool != ApexEditTool.SINGLE || selectedControl != null
            if (!toolbarMinimized && (showEditOptions || hasSelection) && toolbarHeightPx > 0) {
                // Keep the tools on the roomier side without shifting the bar under the finger.
                val above = toolbarFraction >= 0.5f
                val room = if (above) top else travel - top
                val optionsHeight = minOf(maxHeight * 0.55f, (room - 4.dp).coerceAtLeast(0.dp))
                val edgeOffset = if (above) top - maxHeight - 4.dp else maxHeight - room + 4.dp
                Column(
                    Modifier
                        .align(if (above) Alignment.BottomCenter else Alignment.TopCenter)
                        .offset(y = edgeOffset)
                        .heightIn(max = optionsHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (showEditOptions) EditExtrasCard(compact) else SelectionTools()
                }
            }
        } else {
            if (tab != null) {
                Panel(layout)
            } else {
                Surface(
                    modifier =
                        Modifier
                            .align(
                                if (menuOnRight) Alignment.TopEnd else Alignment.TopStart,
                            ).clickable { selectTab(ApexRailTab.PLAY) },
                    shape = CutCornerShape(8.dp),
                    color = ApexPanelColor,
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, ApexAccent),
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = null,
                            tint = ApexAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            stringResource(R.string.apex_menu_play),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                        )
                    }
                }
            }
        }
    }

    when (confirmAction) {
        "layout" ->
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = { Text(stringResource(R.string.apex_edit_reset_title)) },
                text = { Text(stringResource(R.string.apex_edit_reset_description)) },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            showEditOptions = false
                            editSession.choose(ApexEditTool.SINGLE)
                            side = Side.BOTH
                            onUpdate(settings.resetButtonLayout())
                        },
                    ) { Text(stringResource(R.string.touch_reset_layout)) }
                },
            )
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
        "quit", "ps2cards" -> {
            val manageCards = confirmAction == "ps2cards" && ps2Keys != null
            AlertDialog(
                onDismissRequest = { confirmAction = null },
                title = {
                    Text(stringResource(if (manageCards) R.string.ps2_cards_title else R.string.pause_quit_title))
                },
                text = {
                    Text(stringResource(if (manageCards) R.string.ps2_cards_confirm else R.string.pause_progress))
                },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmAction = null
                            viewModel.requestFinish(openPs2Cards = manageCards)
                        },
                    ) {
                        Text(
                            stringResource(if (manageCards) R.string.ps2_cards_quit else R.string.game_menu_quit),
                            color = ApexDanger,
                        )
                    }
                },
            )
        }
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
        },
    )

/** Grouped panel card: thin crimson border, small corner cut,
 * letterspaced section header, dense rows inside. */
@Composable
private fun MenuCard(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(ApexCardColor)
                .border(1.dp, ApexDivider, CutCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (title != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    Modifier
                        .size(width = 12.dp, height = 2.dp)
                        .background(ApexAccent),
                )
                Text(
                    title.uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.4.sp,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Color.White else ApexSecondaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = ApexSecondaryText,
                    fontSize = 13.sp,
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
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    toggleWholeRow: Boolean = false,
    changed: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            if (toggleWholeRow) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
            } else {
                Modifier.heightIn(min = 48.dp)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (changed) "$title  ●" else title,
                color = if (enabled) Color.White else ApexSecondaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = ApexSecondaryText,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            modifier = if (toggleWholeRow) Modifier else Modifier.semantics { contentDescription = title },
            checked = checked,
            onCheckedChange = if (toggleWholeRow) null else onCheckedChange,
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

/**
 * Shared by the in-game rail menu and the pre-launch per-game
 * settings screen: same rows, same keys, no duplicate definitions.
 * [viewModel] is null before launch, when there is no running game
 * to report active graphics from.
 *
 * Advanced rows live in accordion groups that expand in place, one
 * at a time, each with a changed dot and plain info. Every row is a
 * real ARMSX2 core option (docs.libretro.com/library/armsx2) or a
 * frontend row labelled as such; invented options are not shown.
 */
@Composable
internal fun Ps2GraphicsCard(
    viewModel: BaseGameScreenViewModel?,
    keys: Ps2Graphics.Keys,
    globalSaver: Boolean,
    rows: Ps2PresetRows,
    gameFileUri: String,
) {
    val limited =
        globalSaver ||
            rows.label == Ps2Graphics.BATTERY ||
            (rows.label == Ps2Graphics.CUSTOM && rows.base == Ps2Graphics.BATTERY)
    val auto = stringResource(R.string.ps2_graphics_auto)
    MenuCard(stringResource(R.string.ps2_graphics_title)) {
        viewModel?.retroGameView?.ps2ActiveGraphics?.let { (active, multiplier) ->
            Text(
                stringResource(R.string.ps2_graphics_active, active, multiplier),
                color = Color.White,
                fontSize = 14.sp,
            )
        }
        Text(stringResource(R.string.ps2_graphics_restart), color = ApexSecondaryText, fontSize = 13.sp)
        // Renderer is an explicit per-game pick, never preset-owned.
        // The scan only resolves what Auto/Vulkan would launch as;
        // the note says exactly that, including the Vulkan frontend
        // fallback, so the chip never claims more than will run.
        val cardContext = LocalContext.current.applicationContext
        val scan by produceState<com.pheremsicario.apexrgs.app.shared.settings.HardwareScan?>(
            null,
            gameFileUri,
        ) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        HardwareScanner.get(
                            cardContext,
                            SharedPreferencesHelper.getSharedPreferences(cardContext),
                        )
                    }.getOrNull()
                }
        }
        val rendererChoice =
            Ps2Graphics.rendererChoices.getOrNull(rows.renderer.value) ?: Ps2Graphics.RENDERER_AUTO
        val resolved =
            Ps2Graphics.resolveRenderer(rendererChoice, scan?.gpuRenderer, scan?.vulkanDevice ?: false)
        ChipRow(
            stringResource(R.string.ps2_renderer),
            when (rendererChoice) {
                Ps2Graphics.VULKAN -> stringResource(R.string.ps2_renderer_vulkan_note)
                Ps2Graphics.SOFTWARE -> stringResource(R.string.ps2_renderer_software_note)
                Ps2Graphics.OPENGL -> stringResource(R.string.ps2_renderer_opengl_note)
                else -> stringResource(R.string.ps2_renderer_auto_note, resolved.applied)
            },
            listOf(auto, Ps2Graphics.OPENGL, Ps2Graphics.VULKAN, Ps2Graphics.SOFTWARE),
            rows.renderer.value.coerceAtLeast(0),
            changed = rows.renderer.value != 0,
        ) { rows.renderer.value = it }

        // Engine patch toggles, keyed by the disc CRC GameLoader
        // identified at boot (same keys it reads next start). No
        // CRC yet: rows stay visible but disabled with the reason.
        val prefs = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
        val releases =
            remember(gameFileUri) {
                Ps2Extras.releases(prefs.getString(Ps2Extras.releaseKey(gameFileUri), null))
            }
        val patchHint =
            if (releases.isEmpty()) {
                stringResource(R.string.ps2_patches_unidentified_hint)
            } else {
                stringResource(R.string.ps2_patches_hint)
            }
        val widescreenPatch =
            booleanPreferenceState("${Ps2Extras.WIDESCREEN}_${releases.firstOrNull().orEmpty()}", false)
        val noInterlacingPatch =
            booleanPreferenceState("${Ps2Extras.DEINTERLACE}_${releases.firstOrNull().orEmpty()}", false)

        var expanded by remember(gameFileUri) { mutableStateOf<String?>(null) }

        @Composable
        fun Group(
            id: String,
            title: String,
            description: String,
            changed: Boolean,
            content: @Composable () -> Unit,
        ) {
            ApexChevronGroupRow(
                title = title,
                description = description,
                scope = stringResource(R.string.apex_scope_this_game),
                changed = changed,
                expanded = expanded == id,
                onToggle = { expanded = if (expanded == id) null else id },
                content = content,
            )
        }

        Group(
            "display",
            stringResource(R.string.ps2_group_display),
            stringResource(R.string.ps2_group_display_hint),
            changed =
                rows.aspectRatio.value != 0 ||
                    rows.deinterlacing.value != 0 ||
                    widescreenPatch.value ||
                    noInterlacingPatch.value,
        ) {
            ChipRow(
                stringResource(R.string.ps2_aspect),
                stringResource(R.string.ps2_aspect_hint),
                listOf("Auto", "4:3", "16:9", "Stretch"),
                rows.aspectRatio.value.coerceAtLeast(0),
                changed = rows.aspectRatio.value != 0,
            ) { rows.aspectRatio.value = it }
            ChipRow(
                stringResource(R.string.ps2_deinterlacing),
                stringResource(R.string.ps2_deinterlacing_hint),
                Ps2Graphics.deinterlacings,
                rows.deinterlacing.value.coerceAtLeast(0),
                changed = rows.deinterlacing.value != 0,
            ) { rows.deinterlacing.value = it }
            SwitchRow(
                stringResource(R.string.ps2_widescreen_patch),
                patchHint,
                checked = widescreenPatch.value,
                enabled = releases.isNotEmpty(),
                toggleWholeRow = true,
                changed = widescreenPatch.value,
            ) { widescreenPatch.value = it }
            SwitchRow(
                stringResource(R.string.ps2_no_interlacing_patch),
                patchHint,
                checked = noInterlacingPatch.value,
                enabled = releases.isNotEmpty(),
                toggleWholeRow = true,
                changed = noInterlacingPatch.value,
            ) { noInterlacingPatch.value = it }
        }
        Group(
            "upscaling",
            stringResource(R.string.ps2_group_upscaling),
            stringResource(R.string.ps2_group_upscaling_hint),
            changed =
                rows.scale.value != 0 ||
                    !rows.adaptiveOutput.value ||
                    rows.textureFiltering.value != Ps2Graphics.textureFilters.indexOf("Bilinear (PS2)") ||
                    rows.trilinearFiltering.value != 0 ||
                    rows.anisotropicFiltering.value != 0 ||
                    rows.fxaa.value,
        ) {
            ChipRow(
                stringResource(R.string.ps2_graphics_scale),
                stringResource(R.string.ps2_graphics_scale_hint),
                listOf(auto, stringResource(R.string.ps2_graphics_native), "2×", "3×", "4×"),
                rows.scale.value.coerceAtLeast(0),
                enabled = !limited,
                changed = rows.scale.value != 0,
            ) {
                rows.scale.value = it
                rows.manualTweak()
            }
            SwitchRow(
                stringResource(R.string.ps2_graphics_adaptive),
                stringResource(R.string.ps2_graphics_adaptive_hint),
                checked = rows.adaptiveOutput.value,
                toggleWholeRow = true,
                changed = !rows.adaptiveOutput.value,
            ) {
                rows.adaptiveOutput.value = it
                rows.manualTweak()
            }
            ChipRow(
                stringResource(R.string.ps2_texture_filtering),
                stringResource(R.string.ps2_texture_filtering_hint),
                Ps2Graphics.textureFilters,
                rows.textureFiltering.value.coerceAtLeast(0),
                changed =
                    rows.textureFiltering.value !=
                        Ps2Graphics.textureFilters.indexOf("Bilinear (PS2)"),
            ) {
                rows.textureFiltering.value = it
                rows.manualTweak()
            }
            ChipRow(
                stringResource(R.string.ps2_trilinear),
                null,
                Ps2Graphics.trilinearFilters,
                rows.trilinearFiltering.value.coerceAtLeast(0),
                changed = rows.trilinearFiltering.value != 0,
            ) {
                rows.trilinearFiltering.value = it
                rows.manualTweak()
            }
            ChipRow(
                stringResource(R.string.ps2_anisotropic),
                stringResource(R.string.ps2_anisotropic_hint),
                listOf(auto, "Off", "2×", "4×", "8×", "16×"),
                rows.anisotropicFiltering.value.coerceAtLeast(0),
                changed = rows.anisotropicFiltering.value != 0,
            ) {
                rows.anisotropicFiltering.value = it
                rows.manualTweak()
            }
            SwitchRow(
                stringResource(R.string.ps2_fxaa),
                stringResource(R.string.ps2_fxaa_hint),
                checked = rows.fxaa.value,
                toggleWholeRow = true,
                changed = rows.fxaa.value,
            ) {
                rows.fxaa.value = it
                rows.manualTweak()
            }
        }
        Group(
            "software",
            stringResource(R.string.ps2_group_software),
            stringResource(R.string.ps2_group_software_hint),
            changed = rows.swThreads.value != Ps2Graphics.swThreadCounts.indexOf("2"),
        ) {
            ChipRow(
                stringResource(R.string.ps2_sw_threads),
                stringResource(R.string.ps2_sw_threads_hint),
                Ps2Graphics.swThreadCounts,
                rows.swThreads.value.coerceAtLeast(0),
                changed = rows.swThreads.value != Ps2Graphics.swThreadCounts.indexOf("2"),
            ) { rows.swThreads.value = it }
            Text(
                stringResource(R.string.ps2_sw_note),
                color = ApexSecondaryText,
                fontSize = 12.sp,
            )
        }
        Group(
            "hardware",
            stringResource(R.string.ps2_group_hardware),
            stringResource(R.string.ps2_group_hardware_hint),
            changed =
                rows.blendingAccuracy.value != Ps2Graphics.blendingLevels.indexOf("Basic") ||
                    rows.dithering.value != 0 ||
                    !rows.mipmapping.value,
        ) {
            ChipRow(
                stringResource(R.string.ps2_blending),
                stringResource(R.string.ps2_blending_hint),
                Ps2Graphics.blendingLevels,
                rows.blendingAccuracy.value.coerceAtLeast(0),
                changed =
                    rows.blendingAccuracy.value != Ps2Graphics.blendingLevels.indexOf("Basic"),
            ) {
                rows.blendingAccuracy.value = it
                rows.manualTweak()
            }
            ChipRow(
                stringResource(R.string.ps2_dithering),
                null,
                Ps2Graphics.ditherings,
                rows.dithering.value.coerceAtLeast(0),
                changed = rows.dithering.value != 0,
            ) {
                rows.dithering.value = it
                rows.manualTweak()
            }
            SwitchRow(
                stringResource(R.string.ps2_mipmapping),
                null,
                checked = rows.mipmapping.value,
                toggleWholeRow = true,
                changed = !rows.mipmapping.value,
            ) {
                rows.mipmapping.value = it
                rows.manualTweak()
            }
        }
        Group(
            "system",
            stringResource(R.string.ps2_group_system),
            stringResource(R.string.ps2_group_system_hint),
            changed = rows.showFps.value || !rows.fastBoot.value,
        ) {
            SwitchRow(
                stringResource(R.string.ps2_show_fps),
                stringResource(R.string.ps2_show_fps_hint),
                checked = rows.showFps.value,
                toggleWholeRow = true,
                changed = rows.showFps.value,
            ) { rows.showFps.value = it }
            SwitchRow(
                stringResource(R.string.ps2_fast_boot),
                stringResource(R.string.ps2_fast_boot_hint),
                checked = rows.fastBoot.value,
                toggleWholeRow = true,
                changed = !rows.fastBoot.value,
            ) { rows.fastBoot.value = it }
        }
        if (limited) {
            Text(stringResource(R.string.ps2_graphics_limited), color = ApexSecondaryText, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun Ps2PerformanceCard(
    keys: Ps2Graphics.Keys,
    rows: Ps2PresetRows,
    gameFileUri: String,
) {
    MenuCard(stringResource(R.string.ps2_perf_title)) {
        Text(stringResource(R.string.ps2_perf_restart), color = ApexSecondaryText, fontSize = 13.sp)
        var expanded by remember(gameFileUri) { mutableStateOf<String?>("tuning") }

        @Composable
        fun Group(
            id: String,
            title: String,
            description: String,
            changed: Boolean,
            content: @Composable () -> Unit,
        ) {
            ApexChevronGroupRow(
                title = title,
                description = description,
                scope = stringResource(R.string.apex_scope_this_game),
                changed = changed,
                expanded = expanded == id,
                onToggle = { expanded = if (expanded == id) null else id },
                content = content,
            )
        }

        val clockIndex = Ps2Graphics.eeCycleRates.indexOf(Ps2Graphics.CLOCK_DEFAULT)
        Group(
            "tuning",
            stringResource(R.string.ps2_group_tuning),
            stringResource(R.string.ps2_group_tuning_hint),
            changed =
                rows.label != Ps2Graphics.INHERIT ||
                    rows.autoTuning.value ||
                    rows.eeCycleRate.value != clockIndex,
        ) {
            // One simple picker everywhere. Auto applies what this
            // phone recommends (detection internal, no spec readout);
            // tapping a preset batch-writes every owned row and the
            // chips move to the bundle values. Renderer is not
            // preset-owned and never flips on a preset tap.
            val cardContext = LocalContext.current.applicationContext
            val recommended by produceState<PerformanceProfile?>(null, gameFileUri) {
                value =
                    withContext(Dispatchers.IO) {
                        val scan =
                            runCatching {
                                HardwareScanner.get(
                                    cardContext,
                                    SharedPreferencesHelper.getSharedPreferences(cardContext),
                                )
                            }.getOrNull()
                        scan?.autoProfile(SystemID.PS2_DISC) ?: PerformanceProfile.BALANCED
                    }
            }
            var autoChosen by remember(rows.label) { mutableStateOf(false) }
            if (rows.label == Ps2Graphics.CUSTOM) {
                Text(
                    stringResource(R.string.perf_preset_custom_note),
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                )
            }
            PerformancePresetPicker(
                options = PerformancePresetOptions.forSystem(isPs2 = true),
                selectedKey =
                    when {
                        autoChosen -> Ps2Graphics.INHERIT
                        rows.label == Ps2Graphics.CUSTOM -> null
                        else -> rows.label
                    },
                onSelect = { key ->
                    if (key == Ps2Graphics.INHERIT) {
                        autoChosen = true
                        recommended?.let { rows.applyPreset(it.key) }
                    } else {
                        autoChosen = false
                        rows.applyPreset(key)
                    }
                },
                dark = true,
            )
            AutomaticTuningRow(rows)
            ChipRow(
                stringResource(R.string.ps2_clock_speed),
                stringResource(R.string.ps2_clock_speed_hint),
                listOf("50%", "60%", "75%", "100%", "130%", "180%", "300%"),
                rows.eeCycleRate.value.coerceAtLeast(0),
                changed = rows.eeCycleRate.value != clockIndex,
            ) {
                rows.eeCycleRate.value = it
                rows.clockTweaked()
            }
            if (rows.clockOwnRow) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ps2_clock_scope_game, rows.globalClock),
                        color = ApexSecondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { rows.clearClockToGlobal() }) {
                        Text(stringResource(R.string.ps2_clock_use_global), color = ApexAccent)
                    }
                }
            } else {
                Text(
                    stringResource(R.string.ps2_clock_scope_global, rows.globalClock),
                    color = ApexSecondaryText,
                    fontSize = 12.sp,
                )
            }
        }
        Group(
            "recompiler",
            stringResource(R.string.ps2_group_recompiler),
            stringResource(R.string.ps2_group_recompiler_hint),
            changed = rows.eeCycleSkip.value != 0 || !rows.mtvu.value || !rows.instantVu1.value,
        ) {
            ChipRow(
                stringResource(R.string.ps2_ee_cycle_skip),
                stringResource(R.string.ps2_ee_cycle_skip_hint),
                listOf("Off", "Mild", "Moderate", "Maximum"),
                rows.eeCycleSkip.value.coerceAtLeast(0),
                changed = rows.eeCycleSkip.value != 0,
            ) {
                rows.eeCycleSkip.value = it
                rows.manualTweak()
            }
            SwitchRow(
                stringResource(R.string.ps2_mtvu),
                stringResource(R.string.ps2_mtvu_hint),
                checked = rows.mtvu.value,
                toggleWholeRow = true,
                changed = !rows.mtvu.value,
            ) {
                rows.mtvu.value = it
                rows.manualTweak()
            }
            SwitchRow(
                stringResource(R.string.ps2_instant_vu1),
                stringResource(R.string.ps2_instant_vu1_hint),
                checked = rows.instantVu1.value,
                toggleWholeRow = true,
                changed = !rows.instantVu1.value,
            ) {
                rows.instantVu1.value = it
                rows.manualTweak()
            }
        }
        Group(
            "hardware",
            stringResource(R.string.ps2_group_hardware),
            stringResource(R.string.ps2_group_hardware_perf_hint),
            changed = rows.hwDownloadMode.value != 0,
        ) {
            ChipRow(
                stringResource(R.string.ps2_hw_download),
                stringResource(R.string.ps2_hw_download_hint),
                Ps2Graphics.hwDownloadModes,
                rows.hwDownloadMode.value.coerceAtLeast(0),
                changed = rows.hwDownloadMode.value != 0,
            ) {
                rows.hwDownloadMode.value = it
                rows.manualTweak()
            }
        }
        Group(
            "frame-audio",
            stringResource(R.string.ps2_group_frame_audio),
            stringResource(R.string.ps2_group_frame_audio_hint),
            changed =
                rows.frameCap.value != 0 ||
                    rows.audioBuffer.value != Ps2Graphics.audioBuffers.indexOf("standard"),
        ) {
            ChipRow(
                stringResource(R.string.ps2_frame_cap),
                stringResource(R.string.ps2_frame_cap_hint),
                listOf(stringResource(R.string.ps2_frame_cap_native), "30", "60"),
                rows.frameCap.value.coerceAtLeast(0),
                changed = rows.frameCap.value != 0,
            ) {
                rows.frameCap.value = it
                LibretroDroid.setFrameCap(Ps2Graphics.frameCapFps(Ps2Graphics.frameCaps.getOrNull(it)))
                rows.manualTweak()
            }
            ChipRow(
                stringResource(R.string.ps2_audio_buffer),
                stringResource(R.string.ps2_audio_buffer_hint),
                listOf(
                    stringResource(R.string.ps2_audio_buffer_large),
                    stringResource(R.string.ps2_audio_buffer_standard),
                    stringResource(R.string.ps2_audio_buffer_low),
                ),
                rows.audioBuffer.value.coerceAtLeast(0),
                changed =
                    rows.audioBuffer.value != Ps2Graphics.audioBuffers.indexOf("standard"),
            ) {
                rows.audioBuffer.value = it
                rows.manualTweak()
            }
        }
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
    ChipRow(title, null, options, selectedIndex, enabled = true, onSelect = onSelect)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(
    title: String,
    subtitle: String?,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    changed: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    if (ApexMenuCoreOptions.usesSelectRow(options.size)) {
        SelectRow(if (changed) "$title  ●" else title, subtitle, options, selectedIndex, enabled, onSelect)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            if (changed) "$title  ●" else title,
            color = if (enabled) Color.White else ApexSecondaryText,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (subtitle != null) {
            Text(subtitle, color = ApexSecondaryText, fontSize = 13.sp)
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
                        label = { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupTools(
    session: ApexEditSession,
    onUpdate: (Settings) -> Unit,
) {
    val group = session.group
    if (group == null) {
        Text(stringResource(R.string.apex_edit_group_hint), fontSize = 12.sp)
        return
    }
    ApexChip(
        selected = false,
        enabled = group.canShrink,
        onClick = { onUpdate(group.resize(1f / 1.1f)) },
    ) {
        Icon(Icons.Default.Remove, stringResource(R.string.apex_edit_size_down), Modifier.size(18.dp))
    }
    Text(
        stringResource(R.string.apex_edit_group_count, session.ids.size),
        color = ApexAccent,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
    )
    ApexChip(
        selected = false,
        enabled = group.canGrow,
        onClick = { onUpdate(group.resize(1.1f)) },
    ) {
        Icon(Icons.Default.Add, stringResource(R.string.apex_edit_size_up), Modifier.size(18.dp))
    }
    ApexChip(selected = false, onClick = { session.choose(ApexEditTool.GROUP) }) {
        Text(stringResource(R.string.apex_edit_clear_group), fontSize = 12.sp)
    }
}

/** Selected chips use the current menu accent. */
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
                ).clip(CutCornerShape(6.dp))
                .background(
                    when {
                        selected -> ApexAccent
                        else -> ApexChipColor
                    },
                ).border(
                    1.dp,
                    when {
                        selected -> ApexAccent
                        else -> ApexDivider
                    },
                    CutCornerShape(6.dp),
                ).clickable(enabled = enabled, onClick = onClick)
                .padding(
                    horizontal = if (fixedWidth != null) 4.dp else 13.dp,
                    vertical = 9.dp,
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
                            selected -> Color.White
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
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (subtitle != null) {
            Text(subtitle, color = ApexSecondaryText, fontSize = 13.sp)
        }
        Box {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(CutCornerShape(6.dp))
                        .background(ApexChipColor)
                        .border(1.dp, ApexAccent, CutCornerShape(10.dp))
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
    var reportedActive by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active != reportedActive) {
            reportedActive = active
            setDragActive(active)
        }
    }
    // A slider removed mid-drag (tab switch, scroll) must release the
    // panel scroll lock, or the whole menu stops scrolling.
    DisposableEffect(Unit) {
        onDispose {
            if (reportedActive) setDragActive(false)
        }
    }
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

private fun hideableControls(allControls: List<ApexControl>): List<Pair<String, String>> {
    val controls = allControls.filter { !it.isMenu }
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
        // Short default so the field never truncates mid-title in
        // portrait ("Luigi's M…"): drop region/revision suffixes.
        mutableStateOf(
            viewModel
                .touchControlsGameTitle()
                .substringBefore(" (")
                .trim()
                .take(40),
        )
    }
    Text(
        stringResource(R.string.touch_presets),
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    )
    // Portrait/narrow panel: name field and Save stack full-width
    // instead of squeezing side by side and truncating the name.
    BoxWithConstraints {
        if (maxWidth < 340.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 2,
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.touch_preset_save))
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.weight(1f),
                    singleLine = false,
                    maxLines = 2,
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
    val keys = buttons.keys.sortedBy { buttons[it] in listOf("Start", "Select") }
    val pairs =
        listOf(settings.comboFirst to settings.comboSecond, settings.extraComboFirst to settings.extraComboSecond)
    pairs.forEachIndexed { index, (first, second) ->
        val enabled = first in keys && second in keys && first != second
        val controlId = if (index == 0) COMBO_CONTROL_ID else EXTRA_COMBO_CONTROL_ID

        fun update(
            a: Int?,
            b: Int?,
        ): Settings =
            if (index == 0) {
                settings.copy(comboFirst = a, comboSecond = b)
            } else {
                settings.copy(extraComboFirst = a, extraComboSecond = b)
            }
        SwitchRow(
            stringResource(R.string.touch_combo_enable, index + 1),
            checked = enabled,
        ) { checked ->
            if (checked) {
                val other = pairs[1 - index]
                val ordered = keys.sortedBy { it == other.first || it == other.second }
                onChange(update(ordered[0], ordered[1]).withControlHidden(controlId, false))
            } else {
                onChange(update(null, null))
            }
        }
        if (enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    ComboPicker(buttons, first, second) { onChange(update(it, second)) }
                }
                Box(Modifier.weight(1f)) {
                    ComboPicker(buttons, second, first) { onChange(update(first, it)) }
                }
            }
        }
    }
    if (pairs.any { (first, second) -> first in keys && second in keys && first != second }) {
        SwitchRow(
            stringResource(R.string.touch_combo_numbers),
            checked = settings.numberedShortcuts,
        ) { onChange(settings.copy(numberedShortcuts = it)) }
        Text(
            stringResource(R.string.touch_combo_hint),
            style = MaterialTheme.typography.bodySmall,
            color = ApexSecondaryText,
        )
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
