package com.swordfish.touchinput.apex

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpOrCanceled
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.swordfish.touchinput.radial.sensors.TiltSensor
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import kotlin.math.hypot

/** Saved offset for a control, migrating pre-Apex (legacy id) layouts. */
fun TouchControllerSettingsManager.Settings.apexOffset(control: ApexControl): Pair<Float, Float> {
    val own = offsetFor(control.id)
    if (!own.isZero()) return own.x to own.y
    val legacy = control.legacyId?.let { offsetFor(it) }
    return if (legacy != null && !legacy.isZero()) legacy.x to legacy.y else 0f to 0f
}

/** Hidden state for a control, migrating pre-Apex (legacy id) layouts. */
fun TouchControllerSettingsManager.Settings.apexHidden(control: ApexControl): Boolean {
    if (control.isMenu) return false
    if (hideAll) return true
    if (control.id in hiddenControls) return true
    if (control.legacyId != null && control.legacyId in hiddenControls) return true
    val sideHidden =
        if (control.anchorX < 0.5f) {
            pad(TouchControllerSettingsManager.Side.LEFT).hidden
        } else {
            pad(TouchControllerSettingsManager.Side.RIGHT).hidden
        }
    return sideHidden
}

private val ApexBlack = Color(0xCC0A0A0C)
private val ApexRed = Color(0xFFD92632)
private val ApexWhite = Color(0xFFF2F2F2)

/** Apex look: filled controls only, never outline rings. */
object ApexStyle {
    const val OUTLINE_WIDTH = 0f
}

/**
 * Controls that render at all. Hidden controls render nothing in play AND
 * edit (no ghost, outline or placeholder); unhide via the edit menu list
 * or Show all. Menu always renders.
 */
fun apexVisibleControls(
    controls: List<ApexControl>,
    settings: TouchControllerSettingsManager.Settings,
): List<ApexControl> = controls.filter { !settings.apexHidden(it) }

/** Motion tilt -> stick vector with neutral hold angle, deadzone, sensitivity. */
object ApexMotionMapper {
    fun map(
        rawX: Float,
        rawYDown: Float,
        neutralX: Float,
        neutralYDown: Float,
        deadzone: Float,
        sensitivity: Float,
    ): Pair<Float, Float> =
        ApexStickMath.process(
            rawX - neutralX,
            rawYDown - neutralYDown,
            deadzone,
            sensitivity,
        )
}

/**
 * Apex Controller Engine renderer + touch handling for every system.
 * Individual black/red controls, no cluster discs. Play and edit use the
 * exact same geometry; edit mode drags controls instead of sending input.
 * Touches that miss every control are not consumed, so DS/3DS touchscreen
 * areas stay reachable.
 */
@Composable
fun ApexController(
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    editMode: Boolean,
    selectedControlId: String?,
    onSelectControl: (String?) -> Unit,
    onMoveControl: (ApexControl, Float, Float) -> Unit,
    onDragActiveChange: (Boolean) -> Unit,
    onEvents: (List<ApexEvent>) -> Unit,
    pressHaptics: Boolean,
    /** False when paused/menu open: motion auto-disables and releases. */
    resumed: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val controls = remember(controllerId) { ApexSpecs.controls(controllerId) }
    val engine = remember(controllerId) { ApexInputEngine(controls) }
    engine.mirrorStickToDpad = settings.mirrorStickToDpad
    engine.allowDiagonals = settings.allowDiagonals
    engine.floatingSticks = settings.floatingSticks
    engine.deadzone = settings.stickDeadzone
    engine.sensitivity = settings.stickSensitivity

    var tick by remember { mutableIntStateOf(0) }
    val haptics = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val currentSettings by rememberUpdatedState(settings)
    val currentOnEvents by rememberUpdatedState(onEvents)
    val currentOnMove by rememberUpdatedState(onMoveControl)
    val currentOnSelect by rememberUpdatedState(onSelectControl)
    val currentOnDrag by rememberUpdatedState(onDragActiveChange)
    val currentHaptics by rememberUpdatedState(pressHaptics)

    // Entering edit mode or leaving the screen must never leave input stuck.
    LaunchedEffect(editMode, controllerId) {
        val events = engine.releaseAll()
        if (events.isNotEmpty()) currentOnEvents(events)
        tick++
    }
    DisposableEffect(controllerId) {
        onDispose {
            val events = engine.releaseAll()
            if (events.isNotEmpty()) currentOnEvents(events)
        }
    }

    // Motion control (optional, default off): gyro/rotation-vector tilt
    // drives the chosen stick. Auto-disabled in edit mode and on pause
    // (menu open), axes release to neutral, sensor absence is a no-op here
    // and a message in the edit menu.
    val motionContext = LocalContext.current
    val tiltSensor = remember(motionContext) { TiltSensor(motionContext) }
    val motionSource =
        when (settings.motionStick) {
            "left" ->
                controls
                    .firstOrNull {
                        it.kind == ApexControlKind.STICK &&
                            it.motionSource == ApexMotionSource.LEFT_STICK
                    }?.motionSource
            "right" ->
                controls
                    .firstOrNull {
                        it.kind == ApexControlKind.STICK &&
                            it.motionSource == ApexMotionSource.RIGHT_STICK
                    }?.motionSource
            else -> null
        }
    var motionNeutral by remember(controllerId) { mutableStateOf(0f to 0f) }
    var motionCalibratePending by remember(controllerId) { mutableStateOf(true) }
    LaunchedEffect(settings.motionCalibrateNonce) {
        if (settings.motionCalibrateNonce > 0) motionCalibratePending = true
    }
    val motionActive = motionSource != null && !editMode && resumed && tiltSensor.isAvailable()
    LaunchedEffect(motionActive, motionSource, settings.mirrorStickToDpad) {
        if (!motionActive || motionSource == null) {
            // Release/neutral: clear axes (and mirrored D-pad) on disable,
            // edit, pause/menu, or source switch.
            val release = mutableListOf<ApexEvent>()
            release += ApexEvent.Direction(ApexMotionSource.LEFT_STICK, 0f, 0f)
            release += ApexEvent.Direction(ApexMotionSource.RIGHT_STICK, 0f, 0f)
            if (settings.mirrorStickToDpad) {
                release += ApexEvent.Direction(ApexMotionSource.DPAD, 0f, 0f)
            }
            currentOnEvents(release)
            return@LaunchedEffect
        }
        var lastSent: Pair<Float, Float>? = null
        tiltSensor.getTiltEvents(0.5f).collect { values ->
            if (values.size < 2) return@collect
            val rawX = values[0]
            val rawYDown = -values[1]
            if (motionCalibratePending) {
                motionNeutral = rawX to rawYDown
                motionCalibratePending = false
            }
            val mapped =
                ApexMotionMapper.map(
                    rawX,
                    rawYDown,
                    motionNeutral.first,
                    motionNeutral.second,
                    settings.motionDeadzone,
                    settings.motionSensitivity,
                )
            val previous = lastSent
            val changed =
                previous == null ||
                    kotlin.math.abs(mapped.first - previous.first) > 0.01f ||
                    kotlin.math.abs(mapped.second - previous.second) > 0.01f
            if (changed) {
                lastSent = mapped
                val events =
                    mutableListOf<ApexEvent>(
                        ApexEvent.Direction(motionSource, mapped.first, mapped.second),
                    )
                if (motionSource == ApexMotionSource.LEFT_STICK &&
                    settings.mirrorStickToDpad &&
                    controls.any {
                        it.kind == ApexControlKind.DPAD &&
                            it.motionSource == ApexMotionSource.DPAD
                    }
                ) {
                    val discrete =
                        ApexStickMath.discreteDirection(
                            mapped.first,
                            mapped.second,
                            settings.allowDiagonals,
                            threshold = 0.35f,
                        )
                    events +=
                        ApexEvent.Direction(
                            ApexMotionSource.DPAD,
                            discrete.first,
                            discrete.second,
                        )
                }
                currentOnEvents(events)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val portrait = heightPx > widthPx
        val densityValue = density.density

        fun geometryFor(control: ApexControl): ApexGeometry {
            val scaleFactor =
                (0.75f + 0.75f * currentSettings.scale.coerceIn(0f, 1f)) *
                    currentSettings.scaleFor(control.id)
            val radius = control.sizeDp / 2f * scaleFactor * densityValue
            val offset = currentSettings.apexOffset(control)
            val anchorY = if (portrait) 0.50f + control.anchorY * 0.46f else control.anchorY
            val centerX =
                ((control.anchorX + offset.first) * widthPx + control.offsetXDp * densityValue)
                    .coerceIn(radius, (widthPx - radius).coerceAtLeast(radius))
            val centerY =
                ((anchorY + offset.second) * heightPx + control.offsetYDp * densityValue)
                    .coerceIn(radius, (heightPx - radius).coerceAtLeast(radius))
            return ApexGeometry(control, centerX, centerY, radius)
        }

        val geometries = controls.map { geometryFor(it) }
        val currentGeometries by rememberUpdatedState(geometries)
        val hiddenIds =
            controls.filter { currentSettings.apexHidden(it) }.map { it.id }.toSet()
        val currentHidden by rememberUpdatedState(hiddenIds)

        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(controllerId, editMode) {
                        awaitPointerEventScope {
                            var editPointerId: Long? = null
                            var editControlId: String? = null
                            var lastX = 0f
                            var lastY = 0f
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                for (change in event.changes) {
                                    val pointerId = change.id.value
                                    val x = change.position.x
                                    val y = change.position.y
                                    if (editMode) {
                                        when {
                                            change.pressed && !change.previousPressed -> {
                                                val hit =
                                                    currentGeometries
                                                        .filter {
                                                            hypot(x - it.centerX, y - it.centerY) <=
                                                                it.radiusPx * 1.3f
                                                        }.minByOrNull {
                                                            hypot(x - it.centerX, y - it.centerY)
                                                        }
                                                if (hit != null) {
                                                    editPointerId = pointerId
                                                    editControlId = hit.control.id
                                                    lastX = x
                                                    lastY = y
                                                    currentOnSelect(hit.control.id)
                                                    currentOnDrag(true)
                                                    change.consume()
                                                }
                                            }
                                            change.pressed && change.positionChanged() -> {
                                                if (pointerId == editPointerId && editControlId != null) {
                                                    val dx = (x - lastX) / widthPx
                                                    val dy = (y - lastY) / heightPx
                                                    lastX = x
                                                    lastY = y
                                                    if (dx != 0f || dy != 0f) {
                                                        currentOnMove(
                                                            controls.first { it.id == editControlId },
                                                            dx,
                                                            dy,
                                                        )
                                                    }
                                                    change.consume()
                                                }
                                            }
                                            change.changedToUpOrCanceled() -> {
                                                if (pointerId == editPointerId) {
                                                    editPointerId = null
                                                    editControlId = null
                                                    currentOnDrag(false)
                                                    change.consume()
                                                }
                                            }
                                        }
                                    } else {
                                        val events =
                                            when {
                                                change.pressed && !change.previousPressed ->
                                                    engine.onDown(
                                                        pointerId,
                                                        x,
                                                        y,
                                                        currentGeometries,
                                                        currentHidden,
                                                        change.uptimeMillis,
                                                    )
                                                change.pressed && change.positionChanged() ->
                                                    engine.onMove(
                                                        pointerId,
                                                        x,
                                                        y,
                                                        currentGeometries,
                                                        currentHidden,
                                                    )
                                                change.changedToUpOrCanceled() ->
                                                    engine.onUp(pointerId, x, y, change.uptimeMillis)
                                                else -> emptyList()
                                            }
                                        if (events.isNotEmpty()) {
                                            if (currentHaptics &&
                                                events.any { it is ApexEvent.Button && it.pressed }
                                            ) {
                                                haptics.performHapticFeedback(
                                                    HapticFeedbackType.LongPress,
                                                )
                                            }
                                            currentOnEvents(events)
                                            change.consume()
                                        } else if (engine.pressedControlIds().isNotEmpty() &&
                                            change.pressed
                                        ) {
                                            change.consume()
                                        }
                                        tick++
                                    }
                                }
                            }
                        }
                    },
        ) {
            // Read tick so press/stick visuals redraw on every pointer event.
            @Suppress("UNUSED_EXPRESSION")
            tick
            val opacity = settings.opacity.coerceIn(0.25f, 1f)
            val pressed = engine.pressedControlIds()
            for (geometry in geometries) {
                val control = geometry.control
                if (settings.apexHidden(control)) continue
                val alpha = opacity
                val center = Offset(geometry.centerX, geometry.centerY)
                val radius = geometry.radiusPx * if (editMode && control.id == selectedControlId) 1.12f else 1f
                val isPressed = control.id in pressed
                val selected = editMode && control.id == selectedControlId
                when (control.kind) {
                    ApexControlKind.BUTTON -> {
                        drawCircle(
                            color =
                                if (isPressed ||
                                    selected
                                ) {
                                    ApexRed.copy(alpha = alpha)
                                } else {
                                    ApexBlack.copy(alpha = alpha)
                                },
                            radius = radius,
                            center = center,
                        )
                        drawLabel(
                            textMeasurer = textMeasurer,
                            label = if (control.isMenu) "≡" else control.label,
                            center = center,
                            radius = radius,
                            alpha = alpha,
                        )
                    }
                    ApexControlKind.DPAD -> {
                        val arm = radius * 0.38f
                        val direction = engine.dpadDirection(control.id)
                        // Plus-shaped D-pad: two rounded bars, no disc.
                        drawRoundRect(
                            color =
                                if (selected) {
                                    ApexRed.copy(
                                        alpha = alpha * 0.85f,
                                    )
                                } else {
                                    ApexBlack.copy(alpha = alpha)
                                },
                            topLeft = Offset(center.x - arm, center.y - radius),
                            size = Size(arm * 2, radius * 2),
                            cornerRadius = CornerRadius(arm * 0.5f),
                        )
                        drawRoundRect(
                            color =
                                if (selected) {
                                    ApexRed.copy(
                                        alpha = alpha * 0.85f,
                                    )
                                } else {
                                    ApexBlack.copy(alpha = alpha)
                                },
                            topLeft = Offset(center.x - radius, center.y - arm),
                            size = Size(radius * 2, arm * 2),
                            cornerRadius = CornerRadius(arm * 0.5f),
                        )
                        val arrows =
                            listOf(
                                Triple("▲", 0f, -1f),
                                Triple("▼", 0f, 1f),
                                Triple("◀", -1f, 0f),
                                Triple("▶", 1f, 0f),
                            )
                        for ((arrow, dx, dy) in arrows) {
                            val active =
                                (dx != 0f && direction.first == dx) ||
                                    (dy != 0f && direction.second == dy)
                            drawLabel(
                                textMeasurer = textMeasurer,
                                label = arrow,
                                center = Offset(center.x + dx * radius * 0.68f, center.y + dy * radius * 0.68f),
                                radius = radius * 0.42f,
                                alpha = alpha,
                                color = if (active) ApexRed else ApexWhite,
                            )
                        }
                        if (control.label != "D-pad") {
                            drawLabel(
                                textMeasurer = textMeasurer,
                                label = control.label,
                                center = Offset(center.x, center.y + radius + 14f * densityValue),
                                radius = radius * 0.5f,
                                alpha = alpha,
                            )
                        }
                    }
                    ApexControlKind.STICK -> {
                        // Floating pop-up style: stick appears where the
                        // thumb touches, invisible until then. Edit mode
                        // always shows it so it can be moved/hidden.
                        if (settings.floatingSticks && !editMode && !isPressed) continue
                        val base = engine.stickBase(control.id)
                        val baseCenter =
                            if (base != null && settings.floatingSticks) {
                                Offset(base.first, base.second)
                            } else {
                                center
                            }
                        val vector = engine.stickVector(control.id) ?: (0f to 0f)
                        drawCircle(
                            color = ApexBlack.copy(alpha = alpha * 0.7f),
                            radius = radius,
                            center = baseCenter,
                        )
                        val knob =
                            Offset(
                                baseCenter.x + vector.first * radius * 0.55f,
                                baseCenter.y + vector.second * radius * 0.55f,
                            )
                        drawCircle(
                            color =
                                if (isPressed ||
                                    selected
                                ) {
                                    ApexRed.copy(alpha = alpha)
                                } else {
                                    ApexBlack.copy(alpha = alpha)
                                },
                            radius = radius * 0.45f,
                            center = knob,
                        )
                        drawLabel(
                            textMeasurer = textMeasurer,
                            label = control.label.substringBefore(" "),
                            center = Offset(center.x, center.y + radius + 14f * densityValue),
                            radius = radius * 0.5f,
                            alpha = alpha,
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    label: String,
    center: Offset,
    radius: Float,
    alpha: Float,
    color: Color = ApexWhite,
) {
    if (label.isBlank()) return
    val fontSize = (radius * 0.62f / density).coerceIn(9f, 26f)
    val layout =
        textMeasurer.measure(
            text = label,
            style =
                TextStyle(
                    color = color.copy(alpha = alpha),
                    fontSize = fontSize.sp,
                    fontWeight = FontWeight.Bold,
                ),
        )
    drawText(
        textLayoutResult = layout,
        topLeft =
            Offset(
                center.x - layout.size.width / 2f,
                center.y - layout.size.height / 2f,
            ),
    )
}
