package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.content.Intent
import android.content.IntentFilter
import android.graphics.RectF
import android.os.BatteryManager
import android.os.SystemClock
import android.widget.Toast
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
import androidx.compose.foundation.shape.CutCornerShape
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
import androidx.compose.ui.zIndex
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.pheremsicario.apexrgs.app.shared.game.BaseGameScreenViewModel
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.ApexRailTab
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.shared.settings.AutoTuningStore
import com.pheremsicario.apexrgs.app.shared.settings.GameLayoutMode
import com.pheremsicario.apexrgs.app.shared.settings.GameSpeedWindow
import com.pheremsicario.apexrgs.app.shared.settings.HapticFeedbackMode
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.shared.settings.TuningDecision
import com.pheremsicario.apexrgs.app.shared.settings.TuningEngine
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.touchinput.apex.ApexController
import com.pheremsicario.apexrgs.touchinput.apex.ApexEditSession
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    // Physical pad MENU opens the same navy rail as touch.
    LaunchedEffect(viewModel) { viewModel.setGamepadMenuOpensRail() }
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

        // Keep the preview until storage acknowledges this exact layout. Releasing
        // a finger can precede the debounced write by several frames.
        val currentControllerConfig = controllerConfigState.value
        val pendingSettingsState =
            remember(viewModel, isLandscape, currentControllerConfig?.touchControllerID) {
                mutableStateOf<TouchControllerSettingsManager.Settings?>(null)
            }
        var pendingSettings by pendingSettingsState
        val draggingControlState = remember { mutableStateOf(false) }
        var draggingControl by draggingControlState
        val rawTouchControllerSettings = touchControllerSettingsState.value
        val touchControllerSettings = pendingSettings ?: rawTouchControllerSettings
        LaunchedEffect(rawTouchControllerSettings, pendingSettingsState) {
            if (rawTouchControllerSettings == pendingSettings) pendingSettings = null
        }
        // Rail menu open (touch ≡ / quick actions / Edit Controls).
        val editControlsMode by viewModel.isEditControlShown().collectAsState(false)
        val railInitialTab by viewModel
            .railMenuInitialTab()
            .collectAsState(ApexRailTab.PLAY)
        val railOpenCount by viewModel.railMenuOpenCount().collectAsState(0)
        // True only in collapsed edit mode (panel+rail hidden, slim
        // toolbar, controls draggable). While any menu panel is open
        // the overlay is input-blocked: no game input, no edit select,
        // no stuck pressed visuals fighting menu scroll.
        val menuEditingState = remember { mutableStateOf(false) }
        var menuEditing by menuEditingState
        val controllerEditActive = editControlsMode && menuEditing
        val editSession =
            remember(pendingSettingsState, controllerEditActive, railOpenCount) { ApexEditSession() }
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
                menuEditing = false
                draggingControl = false
            }
        }
        val snapDragState = remember { mutableStateOf(false) }
        var snapDrag by snapDragState

        val updateTouchSettings: (TouchControllerSettingsManager.Settings) -> Unit =
            remember(viewModel, pendingSettingsState) {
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
        val resetTouchControls =
            remember(viewModel, pendingSettingsState) {
                {
                    pendingSettingsState.value = null
                    viewModel.resetTouchControls()
                }
            }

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
                    if (tab != null && tab != ApexRailTab.CONTROLLER) {
                        draggingControlState.value = false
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

        LaunchedEffect(fullPos, viewPos, isLandscape) {
            if (fullPos == null || fullPos.isEmpty) return@LaunchedEffect
            // A collapsed game-view box (portrait layout before the
            // controls settle) must never reach native as a tiny or
            // zero viewport — that is a black game area with live
            // controls. Fall back to the portrait game area (full
            // width, top 48%) or the full screen in landscape.
            val measured =
                viewPos?.takeIf { !it.isEmpty }?.let {
                    RectF(
                        (it.left - fullPos.left) / fullPos.width,
                        (it.top - fullPos.top) / fullPos.height,
                        (it.right - fullPos.left) / fullPos.width,
                        (it.bottom - fullPos.top) / fullPos.height,
                    )
                }
            val usable =
                measured != null &&
                    measured.width() >= 0.5f &&
                    measured.height() >= 0.2f
            val viewport =
                if (usable && !isLandscape) {
                    // Portrait game area is the top 48% by design.
                    // Before the controls settle the measured box is
                    // full-height; sending that, then the settled
                    // top-48% rect, resized the viewport mid-launch
                    // under the starting GS thread. Cap it from the
                    // first layout so the rect never changes.
                    RectF(
                        measured!!.left,
                        measured.top,
                        measured.right,
                        minOf(measured.bottom, 0.48f),
                    )
                } else if (usable) {
                    measured!!
                } else {
                    GameExitDiagnostics.recordAction(
                        screenContext,
                        "viewport fallback landscape=$isLandscape measured=" +
                            (
                                measured?.let { "%.3f,%.3f-%.3f,%.3f".format(it.left, it.top, it.right, it.bottom) }
                                    ?: "none"
                            ),
                    )
                    if (isLandscape) RectF(0f, 0f, 1f, 1f) else RectF(0f, 0f, 1f, 0.48f)
                }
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
        // consumed by the overlay.
        val layoutControls =
            if (currentControllerConfig != null && touchControllerSettings != null) {
                val id = currentControllerConfig.touchControllerID
                remember(
                    id,
                    touchControllerSettings.comboFirst,
                    touchControllerSettings.comboSecond,
                    touchControllerSettings.extraComboFirst,
                    touchControllerSettings.extraComboSecond,
                    touchControllerSettings.numberedShortcuts,
                    touchControllerSettings.classicN64Anchors,
                    touchControllerSettings.hiddenControls,
                    touchControllerSettings.hideAll,
                    touchControllerSettings.hiddenLeft,
                    touchControllerSettings.right?.hidden,
                ) { touchLayoutControls(id, touchControllerSettings) }
            } else {
                emptyList()
            }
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
                controls = layoutControls,
                settings = touchControllerSettings,
                editMode = controllerEditActive,
                inputBlocked = editControlsMode && !controllerEditActive,
                editSession = editSession,
                onEditSettings = updateTouchSettings,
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

        val speeds = remember(viewModel) { GameSpeedWindow() }
        // Automatic Performance Tuning samples on its own, whether or
        // not the FPS overlay is showing: the overlay meter above only
        // runs while visible, and tuning must not depend on it.
        val tuningMenuOpen by rememberUpdatedState(editControlsMode)
        val tuningLoading by rememberUpdatedState(isLoading)
        LaunchedEffect(viewModel) {
            val keys = viewModel.ps2Keys ?: return@LaunchedEffect
            val prefs = SharedPreferencesHelper.getSharedPreferences(screenContext)
            var engine: TuningEngine? = null
            var previous: GameFrameSample? = null
            var lastPersisted: String? = null
            while (true) {
                delay(1_000)
                if (!AutoTuningStore.isEnabled(prefs, keys)) {
                    engine = null
                    previous = null
                    lastPersisted = null
                    continue
                }
                // A preset tap or manual tweak cancels a pending trial
                // in prefs; reload instead of judging a stale trial.
                val persisted = AutoTuningStore.loadState(prefs, keys)
                if (engine == null || persisted.encode() != lastPersisted) {
                    engine = TuningEngine(persisted)
                    lastPersisted = persisted.encode()
                }
                val active = engine
                val current =
                    GameFrameSample(
                        timeMs = SystemClock.elapsedRealtime(),
                        ticks = LibretroDroid.getEmulatedFrames(),
                        pictures = LibretroDroid.getSubmittedVideoFrames(),
                        targetHz = LibretroDroid.getNominalFps(),
                    )
                val speed = previous?.let { current.since(it).speed }
                previous = current
                val before = active.state.encode()
                val decision =
                    active.record(
                        speedPercent =
                            if (tuningLoading || tuningMenuOpen) null else speed,
                        fastForward = viewModel.fastForward.value,
                        values = AutoTuningStore.currentValues(prefs, keys),
                    )
                when (decision) {
                    is TuningDecision.ApplyStep -> {
                        AutoTuningStore.writeRow(
                            prefs,
                            keys,
                            decision.step.setting,
                            decision.step.to,
                        )
                        if (decision.step.setting.live) {
                            LibretroDroid.setFrameCap(Ps2Graphics.frameCapFps(decision.step.to))
                        }
                        AutoTuningStore.saveState(prefs, keys, decision.state)
                        GameExitDiagnostics.recordAction(
                            screenContext,
                            "auto tuning step applied: ${decision.step.describe()}",
                        )
                        Toast
                            .makeText(
                                screenContext,
                                decision.state.statusText(),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                    is TuningDecision.KeepStep -> {
                        AutoTuningStore.saveState(prefs, keys, decision.state)
                        GameExitDiagnostics.recordAction(
                            screenContext,
                            "auto tuning step kept: ${decision.step.describe()}",
                        )
                        Toast
                            .makeText(
                                screenContext,
                                decision.state.statusText(),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                    is TuningDecision.RevertStep -> {
                        AutoTuningStore.writeRow(
                            prefs,
                            keys,
                            decision.step.setting,
                            decision.step.from,
                        )
                        if (decision.step.setting.live) {
                            LibretroDroid.setFrameCap(
                                Ps2Graphics.frameCapFps(decision.step.from),
                            )
                        }
                        AutoTuningStore.saveState(prefs, keys, decision.state)
                        GameExitDiagnostics.recordAction(
                            screenContext,
                            "auto tuning step reverted: ${decision.step.describe()}",
                        )
                        Toast
                            .makeText(
                                screenContext,
                                decision.state.statusText(),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                    is TuningDecision.None ->
                        if (decision.state.encode() != before) {
                            AutoTuningStore.saveState(prefs, keys, decision.state)
                        }
                }
                lastPersisted = decision.state.encode()
            }
        }
        if (!isLoading) {
            if (!editControlsMode) {
                GameQuickActions(viewModel, Modifier.align(Alignment.TopCenter))
            }
            if (showFpsOsd.value && !editControlsMode) {
                // Default top-left inset clear of the trigger stack;
                // position/color come from the rail Game tab.
                val osdColor =
                    listOf(
                        Color(0xFFFF2A44),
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
                FpsSpeedOsd(osdModifier, osdColor, ps2 = viewModel.ps2Keys != null) { speed ->
                    speeds.record(speed, viewModel.fastForward.value)
                }
            }
        }

        if (
            editControlsMode &&
            currentControllerConfig != null &&
            touchControllerSettings != null
        ) {
            // Buttons are their own drag handles in edit mode; game input
            // is released and swallowed by the view model while editing.
            GameMenuColors {
                MenuEditTouchControls(
                    viewModel = viewModel,
                    controllerConfig = currentControllerConfig,
                    allControls = layoutControls,
                    settings = touchControllerSettings,
                    editSession = editSession,
                    dragging = draggingControl,
                    snap = snapDrag,
                    onSnapChange = onSnapChange,
                    onUpdate = updateTouchSettings,
                    onReset = resetTouchControls,
                    recentSpeed = if (showFpsOsd.value) speeds.median() else null,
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
        }

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color(0xFFE1062C))
            }
        }
    }
}

/** Keep the meter visible during startup, mode switches and stalls. */
@Composable
private fun FpsSpeedOsd(
    modifier: Modifier,
    color: Color,
    ps2: Boolean,
    onSpeed: (Int?) -> Unit,
) {
    val context = LocalContext.current
    var reading by remember(ps2) { mutableStateOf(GameFrameReading()) }
    var battery by remember { mutableStateOf<Int?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, context, ps2) {
        fun sample(): GameFrameSample {
            val ticks = LibretroDroid.getEmulatedFrames()
            return GameFrameSample(
                timeMs = SystemClock.elapsedRealtime(),
                ticks = ticks,
                pictures = if (ps2) LibretroDroid.getSubmittedVideoFrames() else ticks,
                targetHz = LibretroDroid.getNominalFps(),
            )
        }

        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            reading = GameFrameReading()
            onSpeed(null)
            var previous = sample()
            var nextBatteryRead = 0L
            while (true) {
                delay(1_000)
                val current = sample()
                reading = current.since(previous)
                previous = current
                onSpeed(reading.speed)
                if (current.timeMs >= nextBatteryRead) {
                    battery =
                        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { intent ->
                            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                            if (level >= 0 && scale > 0) level * 100 / scale else null
                        }
                    nextBatteryRead = current.timeMs + 60_000
                }
            }
        }
    }
    Text(
        text = reading.label(battery),
        color = color,
        fontSize = 11.sp,
        modifier =
            modifier
                .zIndex(1f)
                .background(Color.Black.copy(alpha = 0.78f), CutCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}
