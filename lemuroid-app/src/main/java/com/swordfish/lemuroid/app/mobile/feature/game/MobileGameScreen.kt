package com.swordfish.lemuroid.app.mobile.feature.game

import android.graphics.RectF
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.settings.GameLayoutMode
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.touchinput.apex.ApexControl
import com.swordfish.touchinput.apex.ApexController
import com.swordfish.touchinput.apex.apexOffset
import com.swordfish.touchinput.radial.settings.TouchControlOffset
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = constraints.maxWidth > constraints.maxHeight
        val screenContext = LocalContext.current
        val layoutMode =
            remember {
                GameLayoutMode.parse(
                    SharedPreferencesHelper.getSharedPreferences(screenContext).getString(
                        screenContext.getString(com.swordfish.lemuroid.R.string.pref_key_game_layout_mode),
                        "full",
                    ),
                )
            }
        val showFpsOsd =
            booleanPreferenceState(
                com.swordfish.lemuroid.R.string.pref_key_show_fps_osd,
                true,
            )
        val forceSideMargins = layoutMode.forceSideMargins(isLandscape)
        val viewportInset =
            if (isLandscape) maxWidth * layoutMode.viewportInsetFraction() else 0.dp

        LaunchedEffect(isLandscape) {
            val orientation =
                if (isLandscape) {
                    TouchControllerSettingsManager.Orientation.LANDSCAPE
                } else {
                    TouchControllerSettingsManager.Orientation.PORTRAIT
                }
            viewModel.onScreenOrientationChanged(orientation)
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
        var pendingSettings by remember {
            mutableStateOf<TouchControllerSettingsManager.Settings?>(null)
        }
        var selectedControlId by remember { mutableStateOf<String?>(null) }
        var draggingControl by remember { mutableStateOf(false) }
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
        val editControlsMode by viewModel.isEditControlShown().collectAsState(false)
        var snapDrag by remember { mutableStateOf(false) }

        val updateTouchSettings: (TouchControllerSettingsManager.Settings) -> Unit = { next ->
            pendingSettings = next
            viewModel.updateTouchControllerSettings(next)
        }
        val moveControl: (ApexControl, Float, Float) -> Unit = { control, deltaX, deltaY ->
            val base = pendingSettings ?: touchControllerSettings
            base?.let { settings ->
                val current = settings.apexOffset(control)
                var newX = current.first + deltaX
                var newY = current.second + deltaY
                if (snapDrag) {
                    newX = TouchControllerSettingsManager.snapOffset(newX)
                    newY = TouchControllerSettingsManager.snapOffset(newY)
                }
                // Drop the migrated legacy entry so the Apex offset is the
                // single source of truth from the first drag on.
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
                GameScreenRunningCentralMenu(
                    modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_GAME_CONTAINER),
                    viewModel = viewModel,
                )
            }
        }

        // Apex Controller Engine: one overlay for every system. Controls
        // sit at the screen edges; touches that miss every control are not
        // consumed, so the game view (DS/3DS touch) stays reachable.
        if (isVisible && currentControllerConfig != null && touchControllerSettings != null) {
            ApexController(
                controllerId = currentControllerConfig.touchControllerID,
                settings = touchControllerSettings,
                editMode = editControlsMode,
                selectedControlId = selectedControlId,
                onSelectControl = { selectedControlId = it },
                onMoveControl = moveControl,
                onDragActiveChange = { draggingControl = it },
                onEvents = { viewModel.handleVirtualInputEvent(it) },
                pressHaptics = hapticFeedbackMode.value != HapticFeedbackMode.NONE,
                modifier = Modifier.fillMaxSize(),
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
                FpsSpeedOsd(
                    Modifier
                        .align(Alignment.TopEnd)
                        .displayCutoutPadding()
                        .padding(top = 8.dp, end = 64.dp),
                )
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
                onSnapChange = { snapDrag = it },
                onUpdate = updateTouchSettings,
                showFpsOsd = showFpsOsd.value,
                onShowFpsOsdChange = { showFpsOsd.value = it },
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

@Composable
private fun GameScreenRunningCentralMenu(
    modifier: Modifier = Modifier,
    viewModel: BaseGameScreenViewModel,
) {
    val menuPressed = viewModel.isMenuPressed().collectAsState(false)
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (menuPressed.value) {
            Box(
                modifier =
                    Modifier
                        .size(72.dp)
                        .alpha(0.9f)
                        .background(Color(0xFFD92632), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "≡", color = Color.White, fontSize = 32.sp)
            }
        }
    }
}

/**
 * Reference-setup OSD: small white "60 FPS  100%" top-right, all
 * systems. FPS is measured emulated frames per second; speed is that
 * against the core's nominal rate. Toggle in Performance tab.
 */
@Composable
private fun FpsSpeedOsd(modifier: Modifier = Modifier) {
    val osd = remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(Unit) {
        var lastFrames = LibretroDroid.getEmulatedFrames()
        var lastTime = SystemClock.elapsedRealtime()
        while (true) {
            delay(1000)
            val now = SystemClock.elapsedRealtime()
            val frames = LibretroDroid.getEmulatedFrames()
            val target = LibretroDroid.getNominalFps()
            val elapsed = now - lastTime
            if (frames >= lastFrames && elapsed > 0 && target > 0) {
                val fps = ((frames - lastFrames) * 1000f / elapsed).roundToInt()
                val speed = (fps * 100f / target).roundToInt()
                osd.value = fps to speed
            }
            lastTime = now
            lastFrames = frames
        }
    }
    osd.value?.let { (fps, speed) ->
        Text(
            text = "$fps FPS  $speed%",
            color = Color.White,
            fontSize = 12.sp,
            modifier =
                modifier
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}
