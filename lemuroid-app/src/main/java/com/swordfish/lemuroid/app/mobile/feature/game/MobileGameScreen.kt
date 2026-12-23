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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelTouchControls.Companion.MENU_LOADING_ANIMATION_MILLIS
import com.swordfish.lemuroid.app.shared.settings.GameLayoutMode
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.LocalTouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControlVisibility
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.GlassSurface
import com.swordfish.touchinput.radial.ui.LemuroidButtonPressFeedback
import gg.padkit.PadKit
import gg.padkit.config.HapticFeedbackType
import gg.padkit.inputstate.InputState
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

        val tiltConfiguration = viewModel.getTiltConfiguration().collectAsState(TiltConfiguration.Disabled)
        val tiltSimulatedStates =
            remember(viewModel) { viewModel.getSimulatedTiltEvents() }.collectAsState(remember { InputState() })
        val tiltSimulatedControls = remember { derivedStateOf { tiltConfiguration.value.controlIds() } }
        val editControlsMode by viewModel.isEditControlShown().collectAsState(false)
        var snapDrag by remember { mutableStateOf(false) }

        val updateTouchSettings: (TouchControllerSettingsManager.Settings) -> Unit = { next ->
            pendingSettings = next
            viewModel.updateTouchControllerSettings(next)
        }
        val moveControl: (String, Float, Float) -> Unit = { controlId, deltaX, deltaY ->
            val base = pendingSettings ?: touchControllerSettings
            base?.let { updateTouchSettings(it.withControlMoved(controlId, deltaX, deltaY, snapDrag)) }
        }

        fun touchVisibility(hideAll: Boolean): TouchControlVisibility {
            val settings =
                touchControllerSettings
                    ?: return TouchControlVisibility(editMode = editControlsMode)
            return TouchControlVisibility(
                hiddenControls = settings.hiddenControls,
                hideAll = hideAll,
                editMode = editControlsMode,
                controlOffsets = settings.controlOffsets,
                selectedControlId = selectedControlId,
                onSelectControl = { selectedControlId = it },
                onMoveControl = moveControl,
                onDragActiveChange = { draggingControl = it },
            )
        }

        val touchGamePads = currentControllerConfig?.getTouchControllerConfig()
        val leftGamePad = touchGamePads?.leftComposable
        val rightGamePad = touchGamePads?.rightComposable

        val hapticFeedbackMode =
            viewModel
                .getTouchHapticFeedbackMode()
                .collectAsState(HapticFeedbackMode.NONE)

        val padHapticFeedback =
            when (hapticFeedbackMode.value) {
                HapticFeedbackMode.NONE -> HapticFeedbackType.NONE
                HapticFeedbackMode.PRESS -> HapticFeedbackType.PRESS
                HapticFeedbackMode.PRESS_RELEASE -> HapticFeedbackType.PRESS_RELEASE
            }

        PadKit(
            modifier = Modifier.fillMaxSize(),
            onInputEvents = { viewModel.handleVirtualInputEvent(it) },
            hapticFeedbackType = padHapticFeedback,
            simulatedState = tiltSimulatedStates,
            simulatedControlIds = tiltSimulatedControls,
        ) {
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
                    CompositionLocalProvider(
                        LocalLemuroidPadTheme provides
                            LemuroidPadTheme(
                                allowDiagonals = touchControllerSettings.allowDiagonals,
                                controller = currentControllerConfig.touchControllerID,
                            ),
                        LocalTouchControlVisibility provides
                            touchVisibility(touchControllerSettings.hideAll),
                    ) {
                        val showPadContainers = !touchControllerSettings.hideAll || editControlsMode
                        if (!isLandscape && showPadContainers) {
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_BOTTOM_CONTAINER),
                            )
                        } else if (
                            showPadContainers &&
                            (!currentControllerConfig.allowTouchOverlay || forceSideMargins)
                        ) {
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_LEFT_CONTAINER),
                            )
                            PadContainer(
                                modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_RIGHT_CONTAINER),
                            )
                        }

                        val leftPad =
                            touchControllerSettings.pad(
                                TouchControllerSettingsManager.Side.LEFT,
                            )
                        val rightPad =
                            touchControllerSettings.pad(
                                TouchControllerSettingsManager.Side.RIGHT,
                            )
                        if (!leftPad.hidden || editControlsMode) {
                            CompositionLocalProvider(
                                LocalTouchControlVisibility provides
                                    touchVisibility(
                                        touchControllerSettings.hideAll || leftPad.hidden,
                                    ),
                            ) {
                                leftGamePad?.invoke(
                                    this,
                                    Modifier
                                        .layoutId(GameScreenLayout.CONSTRAINTS_LEFT_PAD)
                                        .offset(
                                            x = maxWidth * leftPad.offsetX,
                                            y = -(maxHeight * leftPad.offsetY),
                                        ).alpha(
                                            touchControllerSettings.opacity.coerceIn(0.25f, 1f) *
                                                if (leftPad.hidden && editControlsMode) 0.35f else 1f,
                                        ),
                                    touchControllerSettings,
                                )
                            }
                        }
                        // Right pad always composes: its menu button is the way
                        // back into editing when everything else is hidden.
                        CompositionLocalProvider(
                            LocalTouchControlVisibility provides
                                touchVisibility(
                                    touchControllerSettings.hideAll || rightPad.hidden,
                                ),
                        ) {
                            rightGamePad?.invoke(
                                this,
                                Modifier
                                    .layoutId(GameScreenLayout.CONSTRAINTS_RIGHT_PAD)
                                    .offset(
                                        x = maxWidth * rightPad.offsetX,
                                        y = -(maxHeight * rightPad.offsetY),
                                    ).alpha(
                                        touchControllerSettings.opacity.coerceIn(0.25f, 1f) *
                                            if (rightPad.hidden && editControlsMode) 0.35f else 1f,
                                    ),
                                touchControllerSettings.forRightHand(),
                            )
                        }

                        GameScreenRunningCentralMenu(
                            modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_GAME_CONTAINER),
                            controllerConfig = currentControllerConfig,
                            touchControllerSettings = touchControllerSettings,
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }

        val isLoading =
            viewModel.loadingState
                .collectAsState(true)
                .value

        if (!isLoading) {
            if (!editControlsMode) {
                GameQuickActions(viewModel, Modifier.align(Alignment.TopCenter))
            }
            if (currentControllerConfig?.touchControllerID == TouchControllerID.GAMECUBE) {
                GameCubeSpeedIndicator(Modifier.align(Alignment.TopStart).displayCutoutPadding().padding(8.dp))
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
            // is swallowed by the view model while editing.
            MenuEditTouchControls(
                viewModel = viewModel,
                controllerConfig = currentControllerConfig,
                settings = touchControllerSettings,
                selectedControlId = selectedControlId,
                dragging = draggingControl,
                snap = snapDrag,
                onSnapChange = { snapDrag = it },
                onUpdate = updateTouchSettings,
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
private fun PadContainer(modifier: Modifier = Modifier) {
    val theme = LocalLemuroidPadTheme.current
    GlassSurface(
        modifier = modifier,
        cornerRadius = theme.level0CornerRadius,
        fillColor = theme.level0Fill,
        shadowColor = theme.level0Shadow,
        shadowWidth = theme.level0ShadowWidth,
    )
}

@Composable
private fun GameScreenRunningCentralMenu(
    modifier: Modifier = Modifier,
    viewModel: BaseGameScreenViewModel,
    touchControllerSettings: TouchControllerSettingsManager.Settings,
    controllerConfig: ControllerConfig,
) {
    val menuPressed = viewModel.isMenuPressed().collectAsState(false)
    Box(
        modifier = modifier.wrapContentSize(),
        contentAlignment = Alignment.Center,
    ) {
        LemuroidButtonPressFeedback(
            pressed = menuPressed.value,
            animationDurationMillis = MENU_LOADING_ANIMATION_MILLIS,
            icon = R.drawable.button_menu,
        )
    }
}

@Composable
private fun GameCubeSpeedIndicator(modifier: Modifier = Modifier) {
    val speed = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        var lastFrames = LibretroDroid.getEmulatedFrames()
        var lastTime = SystemClock.elapsedRealtime()
        while (true) {
            delay(2000)
            val now = SystemClock.elapsedRealtime()
            val frames = LibretroDroid.getEmulatedFrames()
            val target = LibretroDroid.getNominalFps()
            val elapsed = now - lastTime
            if (frames > lastFrames && elapsed > 0 && target > 0) {
                speed.value = ((frames - lastFrames) * 100000f / (elapsed * target)).roundToInt()
            }
            lastTime = now
            lastFrames = frames
        }
    }
    Text(
        text = speed.value?.let { "Speed: $it%" } ?: "Measuring speed",
        color = Color.White,
        fontSize = 12.sp,
        modifier = modifier.background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp)).padding(6.dp),
    )
}
