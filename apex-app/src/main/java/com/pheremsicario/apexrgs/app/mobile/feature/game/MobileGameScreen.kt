package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.content.Intent
import android.content.IntentFilter
import android.graphics.RectF
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.pheremsicario.apexrgs.app.shared.game.BaseGameScreenViewModel
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.ApexRailTab
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.shared.settings.GameLayoutMode
import com.pheremsicario.apexrgs.app.shared.settings.HapticFeedbackMode
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.touchinput.apex.ApexControl
import com.pheremsicario.apexrgs.touchinput.apex.ApexController
import com.pheremsicario.apexrgs.touchinput.apex.apexOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControlOffset
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    val osdColorState =
        indexPreferenceState(
            "apex_osd_color",
            "green",
            listOf("green", "white", "blue", "yellow"),
        )
    val osdPositionState =
        indexPreferenceState(
            "apex_osd_position",
            "top_left",
            listOf("top_left", "top_right", "top_center", "bottom_left"),
        )
    // 0 Auto (hide with physical pad), 1 Always, 2 Off, 3 Auto-hide.
    val touchModeState =
        indexPreferenceState(
            "apex_touch_controls_mode",
            "auto",
            listOf("auto", "always", "off", "auto_hide"),
        )
    val autoHide = touchModeState.value == 3
    var autoHidden by remember(autoHide) { mutableStateOf(false) }
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(autoHide) {
                    if (!autoHide) return@pointerInput
                    coroutineScope {
                        // One timeout after the last finger lifts. A held pad must stay visible.
                        fun hideAfterIdle() =
                            launch {
                                delay(5_000)
                                autoHidden = true
                            }

                        var timeout: Job? = hideAfterIdle()
                        awaitPointerEventScope {
                            while (true) {
                                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                                if (changes.none { it.pressed != it.previousPressed }) continue
                                timeout?.cancel()
                                autoHidden = false
                                timeout = if (changes.any { it.pressed }) null else hideAfterIdle()
                            }
                        }
                    }
                },
    ) {
        val isLandscape = constraints.maxWidth > constraints.maxHeight
        val screenContext = LocalContext.current
        val layoutMode =
            remember {
                GameLayoutMode.parse(
                    SharedPreferencesHelper.getSharedPreferences(screenContext).getString(
                        screenContext.getString(com.pheremsicario.apexrgs.R.string.pref_key_game_layout_mode),
                        "full",
                    ),
                )
            }
        val showFpsOsd =
            booleanPreferenceState(
                com.pheremsicario.apexrgs.R.string.pref_key_show_fps_osd,
                true,
            )
        val forceSideMargins = layoutMode.forceSideMargins(isLandscape)
        val viewportInset =
            if (isLandscape) maxWidth * layoutMode.viewportInsetFraction() else 0.dp

        // Breadcrumb only real transitions: the initial effect run
        // previously recorded a false "rotated portrait" at first
        // composition, which read as a rotate right before a crash.
        val previousLandscapeState = remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(isLandscape) {
            val orientation =
                if (isLandscape) {
                    TouchControllerSettingsManager.Orientation.LANDSCAPE
                } else {
                    TouchControllerSettingsManager.Orientation.PORTRAIT
                }
            viewModel.onScreenOrientationChanged(orientation)
            val previous = previousLandscapeState.value
            previousLandscapeState.value = isLandscape
            if (previous != null && previous != isLandscape) {
                GameExitDiagnostics.recordAction(
                    screenContext,
                    if (isLandscape) "rotated landscape" else "rotated portrait",
                )
            }
        }

        val controllerConfigState = remember(viewModel) { viewModel.getTouchControllerConfig() }.collectAsState(null)
        val touchControlsVisibleState =
            remember(viewModel) { viewModel.isTouchControllerVisible() }
                .collectAsState(false)
        val density = LocalDensity.current
        val cutout = WindowInsets.displayCutout
        val touchControllerSettingsState =
            remember(viewModel, density, cutout) {
                viewModel.getTouchControlsSettings(density, cutout)
            }.collectAsState(null)

        // Optimistic copy so rapid drag deltas never apply to a stale base.
        // Holders (not bare delegates) so every callback handed to the
        // overlay/menu can be remembered once: fresh lambdas each
        // recomposition made ApexController/MenuEdit unskippable, so a
        // rail tab tap recomposed + redrew the whole overlay canvas
        // and game container -- the tab-switch delay Mike feels.
        val pendingSettingsState =
            remember { mutableStateOf<TouchControllerSettingsManager.Settings?>(null) }
        var pendingSettings by pendingSettingsState
        val selectedControlIdState = remember { mutableStateOf<String?>(null) }
        var selectedControlId by selectedControlIdState
        val draggingControlState = remember { mutableStateOf(false) }
        var draggingControl by draggingControlState
        val rawTouchControllerSettings = touchControllerSettingsState.value
        val touchControllerSettings = pendingSettings ?: rawTouchControllerSettings
        LaunchedEffect(rawTouchControllerSettings, draggingControl) {
            if (!draggingControl &&
                pendingSettings != null &&
                rawTouchControllerSettings != pendingSettings
            ) {
                pendingSettings = null
            }
        }
        val currentControllerConfig = controllerConfigState.value
        // Rail menu open (touch ≡ / quick actions / Edit Controls).
        val editControlsMode by viewModel.isEditControlShown().collectAsState(false)
        val railInitialTab by viewModel
            .railMenuInitialTab()
            .collectAsState(ApexRailTab.PLAY)
        val railOpenCount by viewModel.railMenuOpenCount().collectAsState(0)
        // Active rail tab; null = panel collapsed to rail only.
        // lastRailTab remembers where collapse came from: collapsed
        // from Controller still drags full-screen, collapsed from any
        // other tab never touches controls behind the panel.
        val railTabState = remember { mutableStateOf<ApexRailTab?>(null) }
        var railTab by railTabState
        val lastRailTabState = remember { mutableStateOf<ApexRailTab?>(null) }
        var lastRailTab by lastRailTabState
        // True only in collapsed edit mode (panel+rail hidden, slim
        // toolbar, controls draggable). While any menu panel is open
        // the overlay is input-blocked: no game input, no edit select,
        // no stuck pressed visuals fighting menu scroll.
        val menuEditingState = remember { mutableStateOf(false) }
        var menuEditing by menuEditingState
        val controllerEditActive = editControlsMode && menuEditing
        // Same false-positive guard: initial false is not a menu close.
        val previousMenuState = remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(editControlsMode) {
            val previousMenu = previousMenuState.value
            previousMenuState.value = editControlsMode
            if (previousMenu != null && previousMenu != editControlsMode) {
                GameExitDiagnostics.recordAction(
                    screenContext,
                    if (editControlsMode) "menu opened" else "menu closed",
                )
            }
            if (!editControlsMode) {
                railTab = null
                lastRailTab = null
                menuEditing = false
                selectedControlId = null
                draggingControl = false
            }
        }
        val snapDragState = remember { mutableStateOf(false) }
        var snapDrag by snapDragState

        val updateTouchSettings: (TouchControllerSettingsManager.Settings) -> Unit =
            remember(viewModel) {
                { next ->
                    // Normalize at the boundary so legacy values (old
                    // pad-scale mapping, old skin default) migrate
                    // before the preview renders, not only after the
                    // debounced persist lands.
                    val normalized = next.normalized()
                    pendingSettingsState.value = normalized
                    viewModel.updateTouchControllerSettings(normalized)
                }
            }
        val latestSettings = rememberUpdatedState(touchControllerSettings)
        val moveControl: (ApexControl, Float, Float) -> Unit =
            remember(updateTouchSettings) {
                { control, deltaX, deltaY ->
                    val base = pendingSettingsState.value ?: latestSettings.value
                    base?.let { settings ->
                        val current = settings.apexOffset(control)
                        var newX = current.first + deltaX
                        var newY = current.second + deltaY
                        if (snapDragState.value) {
                            newX = TouchControllerSettingsManager.snapOffset(newX)
                            newY = TouchControllerSettingsManager.snapOffset(newY)
                        }
                        // Drop the migrated legacy entry so the Apex
                        // offset is the single source of truth from
                        // the first drag on.
                        val withoutLegacy =
                            control.legacyId?.let {
                                settings.copy(controlOffsets = settings.controlOffsets - it)
                            } ?: settings
                        updateTouchSettings(
                            withoutLegacy.withControlOffset(
                                control.id,
                                TouchControlOffset(newX, newY),
                            ),
                        )
                    }
                }
            }

        val onSelectControl = remember { { id: String? -> selectedControlIdState.value = id } }
        val onDragActiveChange = remember { { active: Boolean -> draggingControlState.value = active } }
        val onOverlayEvents =
            remember(viewModel) {
                { events: List<com.pheremsicario.apexrgs.touchinput.apex.ApexEvent> ->
                    viewModel.handleVirtualInputEvent(events)
                }
            }
        val onSnapChange = remember { { snap: Boolean -> snapDragState.value = snap } }
        val onEditModeChange = remember { { editing: Boolean -> menuEditingState.value = editing } }
        val onTabChange =
            remember {
                { tab: ApexRailTab? ->
                    GameExitDiagnostics.recordAction(
                        screenContext,
                        "menu tab " + (tab?.name ?: "collapsed"),
                    )
                    railTabState.value = tab
                    if (tab != null) {
                        lastRailTabState.value = tab
                        if (tab != ApexRailTab.CONTROLLER) {
                            // Leaving Controller: no stale selection
                            // or drag leaks into another tab.
                            selectedControlIdState.value = null
                            draggingControlState.value = false
                        }
                    }
                }
            }
        val onShowFpsOsdChange = remember(showFpsOsd) { { show: Boolean -> showFpsOsd.value = show } }
        val onOsdColorChange = remember(osdColorState) { { index: Int -> osdColorState.value = index } }
        val onOsdPositionChange =
            remember(osdPositionState) { { index: Int -> osdPositionState.value = index } }
        val onTouchModeChange =
            remember(touchModeState) { { index: Int -> touchModeState.value = index } }

        val hapticFeedbackMode =
            viewModel
                .getTouchHapticFeedbackMode()
                .collectAsState(HapticFeedbackMode.NONE)

        val localContext = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current
        val fullScreenPosition = remember { mutableStateOf<Rect?>(null) }
        val viewportPosition = remember { mutableStateOf<Rect?>(null) }

        AndroidView(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { fullScreenPosition.value = it.boundsInRoot() },
            factory = {
                viewModel.createRetroView(localContext, lifecycle)
            },
        )

        val fullPos = fullScreenPosition.value
        val viewPos = viewportPosition.value

        LaunchedEffect(fullPos, viewPos) {
            if (fullPos == null || viewPos == null) return@LaunchedEffect
            if (fullPos.isEmpty || viewPos.isEmpty) return@LaunchedEffect
            val viewport =
                RectF(
                    (viewPos.left - fullPos.left) / fullPos.width,
                    (viewPos.top - fullPos.top) / fullPos.height,
                    (viewPos.right - fullPos.left) / fullPos.width,
                    (viewPos.bottom - fullPos.top) / fullPos.height,
                )
            viewModel.retroGameView.updateViewport(viewport)
        }

        val isVisible =
            touchControllerSettings != null &&
                currentControllerConfig != null &&
                touchControlsVisibleState.value

        ConstraintLayout(
            modifier = Modifier.fillMaxSize(),
            constraintSet =
                GameScreenLayout.buildConstraintSet(
                    isLandscape,
                    (currentControllerConfig?.allowTouchOverlay ?: true) && !forceSideMargins,
                    isVisible,
                ),
        ) {
            Box(
                modifier =
                    Modifier
                        .layoutId(GameScreenLayout.CONSTRAINTS_GAME_VIEW)
                        .padding(horizontal = viewportInset)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                        .onGloballyPositioned { viewportPosition.value = it.boundsInRoot() },
            )

            if (isVisible) {
                // Container anchor only; the old central ≡ hold
                // animation is gone, touch ≡ opens the rail at once.
                Box(
                    modifier =
                        Modifier.layoutId(GameScreenLayout.CONSTRAINTS_GAME_CONTAINER),
                )
            }
        }

        // Apex Controller Engine: one overlay for every system. Controls
        // sit at the screen edges; touches that miss every control are not
        // consumed, so the game view (DS/3DS touch) stays reachable.
        val overlayVisible =
            touchControllerSettings != null &&
                currentControllerConfig != null &&
                (
                    editControlsMode ||
                        when (touchModeState.value) {
                            1 -> true
                            2 -> false
                            3 -> touchControlsVisibleState.value && !autoHidden
                            else -> touchControlsVisibleState.value
                        }
                )
        if (overlayVisible && currentControllerConfig != null && touchControllerSettings != null) {
            ApexController(
                controllerId = currentControllerConfig.touchControllerID,
                settings = touchControllerSettings,
                editMode = controllerEditActive,
                inputBlocked = editControlsMode && !controllerEditActive,
                selectedControlId = selectedControlId,
                onSelectControl = onSelectControl,
                onMoveControl = moveControl,
                onDragActiveChange = onDragActiveChange,
                onEvents = onOverlayEvents,
                pressHaptics = hapticFeedbackMode.value != HapticFeedbackMode.NONE,
                showSnapGrid = snapDrag,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        val isLoading =
            viewModel.loadingState
                .collectAsState(true)
                .value

        if (!isLoading) {
            if (!editControlsMode) {
                GameQuickActions(viewModel, Modifier.align(Alignment.TopCenter))
            }
            if (showFpsOsd.value && !editControlsMode) {
                // Default top-left inset clear of the trigger stack;
                // position/color come from the rail Game tab.
                val osdColor =
                    listOf(
                        Color(0xFF69F0AE),
                        Color.White,
                        Color(0xFF64B5F6),
                        Color(0xFFFFD54F),
                    )[osdColorState.value.coerceIn(0, 3)]
                val osdModifier =
                    when (osdPositionState.value) {
                        1 ->
                            Modifier
                                .align(Alignment.TopEnd)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .displayCutoutPadding()
                                .padding(
                                    top = 8.dp,
                                    end = if (isLandscape) 150.dp else 12.dp,
                                )
                        2 ->
                            Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .displayCutoutPadding()
                                .padding(top = 52.dp)
                        3 ->
                            Modifier
                                .align(Alignment.BottomStart)
                                .displayCutoutPadding()
                                .padding(start = 12.dp, bottom = 12.dp)
                        else ->
                            Modifier
                                .align(Alignment.TopStart)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .displayCutoutPadding()
                                .padding(
                                    top = 8.dp,
                                    start = if (isLandscape) 150.dp else 12.dp,
                                )
                    }
                FpsSpeedOsd(osdModifier, osdColor)
            }
            if (
                touchControlsVisibleState.value &&
                currentControllerConfig != null &&
                touchControllerSettings != null &&
                !touchControllerSettings.hideAll &&
                !editControlsMode
            ) {
                TouchComboButton(
                    viewModel,
                    currentControllerConfig.touchControllerID,
                    touchControllerSettings,
                    Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(8.dp),
                )
            }
        }

        if (
            editControlsMode &&
            currentControllerConfig != null &&
            touchControllerSettings != null
        ) {
            // Buttons are their own drag handles in edit mode; game input
            // is released and swallowed by the view model while editing.
            MenuEditTouchControls(
                viewModel = viewModel,
                controllerConfig = currentControllerConfig,
                settings = touchControllerSettings,
                selectedControlId = selectedControlId,
                dragging = draggingControl,
                snap = snapDrag,
                onSnapChange = onSnapChange,
                onUpdate = updateTouchSettings,
                showFpsOsd = showFpsOsd.value,
                onShowFpsOsdChange = onShowFpsOsdChange,
                osdColorIndex = osdColorState.value,
                onOsdColorChange = onOsdColorChange,
                osdPositionIndex = osdPositionState.value,
                onOsdPositionChange = onOsdPositionChange,
                touchModeIndex = touchModeState.value,
                onTouchModeChange = onTouchModeChange,
                initialTab = railInitialTab,
                openCount = railOpenCount,
                onEditModeChange = onEditModeChange,
                onTabChange = onTabChange,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

/**
 * Reference-setup OSD: small white "60 FPS  100%" top-left, clear
 * of the L2/R2 pills and the menu button, all
 * systems. FPS is measured emulated frames per second; speed is that
 * against the core's nominal rate. Toggle in Performance tab.
 */
@Composable
private fun FpsSpeedOsd(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF69F0AE),
) {
    val context = LocalContext.current
    val osd = remember { mutableStateOf<Triple<Int, Int, Int?>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, context) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            osd.value = null
            var lastFrames = LibretroDroid.getEmulatedFrames()
            var lastTime = SystemClock.elapsedRealtime()
            var battery: Int? = null
            var nextBatteryRead = 0L
            while (true) {
                delay(1_000)
                val now = SystemClock.elapsedRealtime()
                val frames = LibretroDroid.getEmulatedFrames()
                val target = LibretroDroid.getNominalFps()
                val elapsed = now - lastTime
                val fps =
                    if (frames > lastFrames && elapsed > 0 && target > 0) {
                        ((frames - lastFrames) * 1000f / elapsed).roundToInt()
                    } else {
                        0
                    }
                // Keep the FPS counter responsive without querying Android for charge every second.
                if (fps > 0 && now >= nextBatteryRead) {
                    battery =
                        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { intent ->
                            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                            if (level >= 0 && scale > 0) level * 100 / scale else null
                        }
                    nextBatteryRead = now + 60_000
                }
                osd.value = if (fps > 0) Triple(fps, (fps * 100f / target).roundToInt(), battery) else null
                lastTime = now
                lastFrames = frames
            }
        }
    }
    osd.value?.let { (fps, speed, battery) ->
        Text(
            text =
                if (battery != null) {
                    "$fps FPS  $speed%  BAT $battery%"
                } else {
                    "$fps FPS  $speed%"
                },
            color = color,
            fontSize = 11.sp,
            modifier =
                modifier
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}
