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
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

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
 * Console pad skins: original Apex art that echoes each system's real
 * pad (DualShock symbols, SNES colors, GameCube A/B/C-stick, Genesis
 * rows...) without logos or copied artwork. [fill] is the button body,
 * [label] the legend color. Skin modes: console colors, apex
 * black/red, ghost translucent grey.
 */
private data class PadSkin(
    val fill: Color,
    val label: Color,
)

private val SkinDark = PadSkin(Color(0xE61B1B20), ApexWhite)

// Apex black/red (default): charcoal-black body lifted enough to
// read on black margins, white legends, red only as accent
// (PlayStation symbols, thin edge ring, stick ticks, pressed fill).
// Black dominant, red not bleeding everywhere, never a red pad.
private val SkinApex = PadSkin(Color(0xE61E1E24), ApexWhite)
private val ApexEdge = Color(0xFF6E1A22)

// Menu button tokens: black pill, restrained red ring + glyph.
private val MenuButtonFill = Color(0xE6141418)
private val MenuButtonLabel = Color(0xFFE5484D)
private val SkinGrey = PadSkin(Color(0xE63A3A42), ApexWhite)

private fun consoleSkin(
    controllerId: TouchControllerID,
    label: String,
): PadSkin =
    when (controllerId) {
        TouchControllerID.PSX,
        TouchControllerID.PSX_DUALSHOCK,
        TouchControllerID.PS2_DUALSHOCK,
        TouchControllerID.PSP,
        ->
            when (label) {
                // Classic symbol colors on a near-black body.
                "△" -> PadSkin(Color(0xE6161E1A), Color(0xFF4CC38A))
                "○" -> PadSkin(Color(0xE61E1618), Color(0xFFE5484D))
                "×" -> PadSkin(Color(0xE6161826), Color(0xFF8B9CF9))
                "□" -> PadSkin(Color(0xE6261620), Color(0xFFF28BB4))
                else -> SkinDark
            }
        TouchControllerID.SNES ->
            when (label) {
                "A" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                "B" -> PadSkin(Color(0xE6E9B93C), Color(0xFF1B1B20))
                "X" -> PadSkin(Color(0xE62E6FDB), ApexWhite)
                "Y" -> PadSkin(Color(0xE63FAE6A), ApexWhite)
                else -> SkinGrey
            }
        TouchControllerID.GB ->
            if (label == "A" || label == "B") {
                PadSkin(Color(0xE6A4133C), ApexWhite)
            } else {
                SkinGrey
            }
        TouchControllerID.GBA ->
            if (label == "A" || label == "B") {
                PadSkin(Color(0xE65B4B8A), ApexWhite)
            } else {
                SkinGrey
            }
        TouchControllerID.NES ->
            if (label == "A" || label == "B") {
                PadSkin(Color(0xE6D92632), ApexWhite)
            } else {
                SkinGrey
            }
        TouchControllerID.DESMUME,
        TouchControllerID.MELONDS,
        TouchControllerID.NINTENDO_3DS,
        ->
            when (label) {
                "A" -> PadSkin(Color(0xE62A2A30), Color(0xFFE5484D))
                "B" -> PadSkin(Color(0xE62A2A30), Color(0xFFE9B93C))
                "X" -> PadSkin(Color(0xE62A2A30), Color(0xFF5B8DEF))
                "Y" -> PadSkin(Color(0xE62A2A30), Color(0xFF4CC38A))
                else -> SkinGrey
            }
        TouchControllerID.N64 ->
            when (label) {
                "A" -> PadSkin(Color(0xE62E5FDB), ApexWhite)
                "B" -> PadSkin(Color(0xE63FAE6A), ApexWhite)
                "START" -> PadSkin(Color(0xE6D92632), ApexWhite)
                "Z" -> SkinGrey
                else -> SkinDark
            }
        TouchControllerID.GAMECUBE ->
            when (label) {
                "A" -> PadSkin(Color(0xE63FAE6A), ApexWhite)
                "B" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                "Z" -> PadSkin(Color(0xE66C4AB0), ApexWhite)
                "X", "Y" -> SkinGrey
                else -> SkinDark
            }
        TouchControllerID.GENESIS_3,
        TouchControllerID.GENESIS_6,
        ->
            when (label) {
                "A", "B", "C" -> PadSkin(Color(0xE6232328), Color(0xFFE5484D))
                "X", "Y", "Z" -> PadSkin(Color(0xE63A3A42), ApexWhite)
                else -> SkinDark
            }
        TouchControllerID.ARCADE_4,
        TouchControllerID.ARCADE_6,
        ->
            when (label) {
                "1" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                "2" -> PadSkin(Color(0xE6E9B93C), Color(0xFF1B1B20))
                "3" -> PadSkin(Color(0xE63FAE6A), ApexWhite)
                "4" -> PadSkin(Color(0xE62E6FDB), ApexWhite)
                "5" -> PadSkin(Color(0xE66C4AB0), ApexWhite)
                "6" -> PadSkin(Color(0xE6E07B2A), ApexWhite)
                else -> SkinDark
            }
        TouchControllerID.SMS,
        TouchControllerID.GG,
        ->
            if (label == "1" || label == "2") {
                PadSkin(Color(0xE62E5FDB), ApexWhite)
            } else {
                SkinDark
            }
        TouchControllerID.ATARI2600,
        TouchControllerID.ATARI7800,
        ->
            when (label) {
                "FIRE", "1" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                "2" -> PadSkin(Color(0xE6E07B2A), ApexWhite)
                else -> SkinDark
            }
        TouchControllerID.PCE ->
            if (label == "I" || label == "II") {
                PadSkin(Color(0xE6E07B2A), ApexWhite)
            } else {
                SkinDark
            }
        TouchControllerID.LYNX,
        TouchControllerID.NGP,
        TouchControllerID.WS_LANDSCAPE,
        TouchControllerID.WS_PORTRAIT,
        ->
            when (label) {
                "A" -> PadSkin(Color(0xE6E07B2A), ApexWhite)
                "B" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                else -> SkinDark
            }
        TouchControllerID.DOS ->
            when (label) {
                "A" -> PadSkin(Color(0xE63FAE6A), ApexWhite)
                "B" -> PadSkin(Color(0xE6D63A31), ApexWhite)
                "X" -> PadSkin(Color(0xE62E6FDB), ApexWhite)
                "Y" -> PadSkin(Color(0xE6E9B93C), Color(0xFF1B1B20))
                else -> SkinDark
            }
    }

private fun buttonSkin(
    controllerId: TouchControllerID,
    control: ApexControl,
    skinMode: String,
): PadSkin =
    when {
        skinMode == TouchControllerSettingsManager.SKIN_GHOST ->
            // Reference material: translucent mid-grey everywhere
            // (readable over a black game, like the video), classic
            // symbol colors kept on PlayStation legends.
            PadSkin(
                GhostFill,
                if (control.label in PlayStationSymbols) {
                    consoleSkin(controllerId, control.label).label
                } else {
                    ApexWhite
                },
            )
        control.isMenu -> PadSkin(MenuButtonFill, MenuButtonLabel)
        skinMode == TouchControllerSettingsManager.SKIN_APEX ->
            if (control.label in PlayStationSymbols) {
                SkinApex.copy(label = ApexRed)
            } else {
                SkinApex
            }
        else -> consoleSkin(controllerId, control.label)
    }

private val GhostFill = Color(0xFF7A7F87)
private val GhostKnob = Color(0xFFA8ADB5)
private val GhostAccent = Color(0xFF2E9BFF)
private val PlayStationSymbols = setOf("△", "○", "×", "□")

/** Shoulders and system keys render as wide pills, like real pads. */
private val PillLabels =
    setOf(
        "L",
        "R",
        "L1",
        "L2",
        "R1",
        "R2",
        "ZL",
        "ZR",
        "L½",
        "R½",
        "L soft",
        "R soft",
        "SELECT",
        "START",
        "L3",
        "R3",
        "MODE",
        "HOME",
        "PAUSE",
        "COIN",
        "RESET",
        "RUN",
        "OPTION",
        "MIC",
        "LID",
        "ROTATE",
        "DIFF A",
        "DIFF B",
        "OPT 1",
        "OPT 2",
        "⌨",
    )

/** Stick knob color per system (C-stick yellow, Circle Pad light...). */
private fun knobColor(
    controllerId: TouchControllerID,
    control: ApexControl,
    skinMode: String,
): Color =
    when {
        skinMode == TouchControllerSettingsManager.SKIN_GHOST -> GhostKnob
        skinMode == TouchControllerSettingsManager.SKIN_APEX -> Color(0xFF2A2A32)
        controllerId == TouchControllerID.GAMECUBE && control.label == "C-stick" ->
            Color(0xFFE9B93C)
        controllerId == TouchControllerID.NINTENDO_3DS && control.label == "Circle Pad" ->
            Color(0xFFC9CCD1)
        controllerId == TouchControllerID.N64 -> Color(0xFF8A8F98)
        controllerId == TouchControllerID.PSP -> Color(0xFF2A2A30)
        else -> Color(0xFF17171C)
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

private fun isFloatingStick(
    control: ApexControl,
    settings: TouchControllerSettingsManager.Settings,
): Boolean =
    when (control.motionSource) {
        ApexMotionSource.LEFT_STICK -> settings.floatingLeftStick
        ApexMotionSource.RIGHT_STICK -> settings.floatingRightStick
        else -> false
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
    showSnapGrid: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val controls = remember(controllerId) { ApexSpecs.controls(controllerId) }
    val engine = remember(controllerId) { ApexInputEngine(controls) }
    engine.mirrorStickToDpad = settings.mirrorStickToDpad
    engine.allowDiagonals = settings.allowDiagonals
    engine.floatingLeftStick = settings.floatingLeftStick
    engine.floatingRightStick = settings.floatingRightStick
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val portrait = heightPx > widthPx
        val densityValue = density.density

        // Portrait screens are narrow: shrink pads a little so the
        // diamond/shoulders fit the width instead of overlapping.
        val portraitFactor =
            if (portrait) {
                (widthPx / densityValue / 420f).coerceIn(0.72f, 1f)
            } else {
                1f
            }

        fun geometryFor(control: ApexControl): ApexGeometry {
            // Each side reads its own pad scale, so the Size slider on
            // Both/Left/Right resizes exactly those controls, live.
            // Center controls (select/start/menu) follow the left pad,
            // which Both also writes.
            val sideScale =
                when {
                    control.anchorX < 0.35f ->
                        currentSettings.pad(TouchControllerSettingsManager.Side.LEFT).scale
                    control.anchorX > 0.65f ->
                        currentSettings.pad(TouchControllerSettingsManager.Side.RIGHT).scale
                    else -> currentSettings.scale
                }
            val scaleFactor =
                (0.75f + 0.75f * sideScale.coerceIn(0f, 1f)) *
                    currentSettings.scaleFor(control.id) * portraitFactor
            val radius = control.sizeDp / 2f * scaleFactor * densityValue
            val offset = currentSettings.apexOffset(control)
            val anchorY =
                when {
                    control.isMenu -> control.anchorY
                    portrait -> 0.50f + control.anchorY * 0.46f
                    else -> control.anchorY
                }
            // Keep the whole control on screen with a small edge
            // margin: face diamond / D-pad defaults sat exactly on
            // the edge and read as clipped.
            val marginPx = 6f * densityValue
            val centerX =
                ((control.anchorX + offset.first) * widthPx + control.offsetXDp * densityValue)
                    .coerceIn(
                        radius + marginPx,
                        (widthPx - radius - marginPx).coerceAtLeast(radius + marginPx),
                    )
            val centerY =
                ((anchorY + offset.second) * heightPx + control.offsetYDp * densityValue)
                    .coerceIn(
                        radius + marginPx,
                        (heightPx - radius - marginPx).coerceAtLeast(radius + marginPx),
                    )
            return ApexGeometry(control, centerX, centerY, radius)
        }

        val geometries = controls.map { geometryFor(it) }
        val currentGeometries by rememberUpdatedState(geometries)
        val hiddenIds =
            controls.filter { currentSettings.apexHidden(it) }.map { it.id }.toSet()
        val currentHidden by rememberUpdatedState(hiddenIds)

        // Label layouts measured once per label/size, not per frame:
        // measuring ~20 labels on every pointer tick was render-path
        // work between a press and its visual/input response.
        val labelCache = remember { mutableMapOf<String, TextLayoutResult>() }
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
                                                        .filter { it.control.id !in currentHidden }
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
                                            change.changedToUp() -> {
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
                                                change.changedToUp() ->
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
                                        } else if (engine.ownsPointer(pointerId) && change.pressed) {
                                            // Holding a control: keep its moves.
                                            // A second finger that missed every
                                            // control stays unconsumed so DS/3DS
                                            // touchscreen taps still land.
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
            // Snap-to-grid must show the grid it snaps to.
            if (editMode && showSnapGrid) {
                // Lines match the real snap step (0.025 of screen).
                val gridColor = Color.White.copy(alpha = 0.10f)
                var gridX = size.width * 0.025f
                while (gridX < size.width) {
                    drawLine(gridColor, Offset(gridX, 0f), Offset(gridX, size.height), 1f)
                    gridX += size.width * 0.025f
                }
                var gridY = size.height * 0.025f
                while (gridY < size.height) {
                    drawLine(gridColor, Offset(0f, gridY), Offset(size.width, gridY), 1f)
                    gridY += size.height * 0.025f
                }
            }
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
                val skinMode = settings.skin
                val ghost = skinMode == TouchControllerSettingsManager.SKIN_GHOST
                // Ghost body sits at ~0.52-0.58 alpha even if a saved
                // opacity is low; labels stay full alpha. Dark-on-black
                // near-invisible controls are the bug this fixes.
                val bodyAlpha =
                    if (ghost) {
                        maxOf(alpha, 0.9f) * 0.58f
                    } else {
                        alpha
                    }
                val labelAlpha = if (ghost) 1f else alpha
                val apexSkin = skinMode == TouchControllerSettingsManager.SKIN_APEX
                val edgeColor = if (apexSkin) ApexEdge else Color(0xFF050506)
                when (control.kind) {
                    ApexControlKind.BUTTON -> {
                        val skin = buttonSkin(controllerId, control, skinMode)
                        val fill =
                            when {
                                selected || isPressed ->
                                    if (ghost) GhostAccent else ApexRed
                                else -> skin.fill
                            }
                        if (control.label in PillLabels || control.isMenu) {
                            // Shoulder / system pill, wider than tall.
                            val pillWidth = radius * 1.7f
                            val pillHeight = radius * 0.82f
                            drawRoundRect(
                                color =
                                    if (ghost) {
                                        fill.copy(alpha = bodyAlpha)
                                    } else {
                                        edgeColor.copy(alpha = bodyAlpha * 0.85f)
                                    },
                                topLeft =
                                    Offset(
                                        center.x - pillWidth / 2f,
                                        center.y - pillHeight / 2f,
                                    ),
                                size = Size(pillWidth, pillHeight),
                                cornerRadius = CornerRadius(pillHeight / 2f),
                            )
                            drawRoundRect(
                                color = fill.copy(alpha = bodyAlpha),
                                topLeft =
                                    Offset(
                                        center.x - pillWidth / 2f + radius * 0.06f,
                                        center.y - pillHeight / 2f + radius * 0.06f,
                                    ),
                                size =
                                    Size(
                                        pillWidth - radius * 0.12f,
                                        pillHeight - radius * 0.12f,
                                    ),
                                cornerRadius = CornerRadius(pillHeight / 2f),
                            )
                            drawLabel(
                                labelCache,
                                textMeasurer = textMeasurer,
                                label = if (control.isMenu) "≡" else control.label,
                                center = center,
                                radius = radius * if (control.isMenu) 0.72f else 0.52f,
                                alpha = labelAlpha,
                                color = if (isPressed || selected) ApexWhite else skin.label,
                            )
                        } else {
                            // Layered disc: dark bezel, console-colored
                            // body, soft top highlight. Filled shapes
                            // only, so hiding leaves nothing behind.
                            drawCircle(
                                color =
                                    if (ghost) {
                                        fill.copy(alpha = bodyAlpha)
                                    } else {
                                        edgeColor.copy(alpha = bodyAlpha * 0.85f)
                                    },
                                radius = radius,
                                center = center,
                            )
                            drawCircle(
                                color = fill.copy(alpha = bodyAlpha),
                                radius = radius * 0.88f,
                                center = center,
                            )
                            drawOval(
                                color = ApexWhite.copy(alpha = alpha * if (ghost) 0.30f else 0.16f),
                                topLeft =
                                    Offset(
                                        center.x - radius * 0.42f,
                                        center.y - radius * 0.62f,
                                    ),
                                size = Size(radius * 0.84f, radius * 0.42f),
                            )
                            drawLabel(
                                labelCache,
                                textMeasurer = textMeasurer,
                                label = if (control.isMenu) "≡" else control.label,
                                center = center,
                                radius = radius,
                                alpha = labelAlpha,
                                color = if (isPressed || selected) ApexWhite else skin.label,
                            )
                        }
                    }
                    ApexControlKind.DPAD -> {
                        val arm = radius * 0.38f
                        val direction = engine.dpadDirection(control.id)
                        val isCButtons = control.label == "C buttons"
                        val crossFill =
                            when {
                                selected -> if (ghost) GhostAccent else ApexRed
                                ghost -> GhostFill
                                isCButtons &&
                                    skinMode == TouchControllerSettingsManager.SKIN_CONSOLE ->
                                    Color(0xE6B8912A)
                                apexSkin -> Color(0xE62C2C34)
                                else -> Color(0xE61B1B20)
                            }
                        // Plus-shaped D-pad: two rounded bars, no disc.
                        drawRoundRect(
                            color = crossFill.copy(alpha = bodyAlpha),
                            topLeft = Offset(center.x - arm, center.y - radius),
                            size = Size(arm * 2, radius * 2),
                            cornerRadius = CornerRadius(arm * 0.5f),
                        )
                        drawRoundRect(
                            color = crossFill.copy(alpha = bodyAlpha),
                            topLeft = Offset(center.x - radius, center.y - arm),
                            size = Size(radius * 2, arm * 2),
                            cornerRadius = CornerRadius(arm * 0.5f),
                        )
                        // Center pivot dimple, like a real cross.
                        drawCircle(
                            color = Color(0xFF050506).copy(alpha = bodyAlpha * 0.7f),
                            radius = radius * 0.17f,
                            center = center,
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
                            if (active) {
                                drawCircle(
                                    color =
                                        (if (ghost) GhostAccent else ApexRed)
                                            .copy(alpha = alpha * 0.85f),
                                    radius = radius * 0.30f,
                                    center =
                                        Offset(
                                            center.x + dx * radius * 0.68f,
                                            center.y + dy * radius * 0.68f,
                                        ),
                                )
                            }
                            drawLabel(
                                labelCache,
                                textMeasurer = textMeasurer,
                                label = arrow,
                                center =
                                    Offset(
                                        center.x + dx * radius * 0.68f,
                                        center.y + dy * radius * 0.68f,
                                    ),
                                radius = radius * 0.42f,
                                alpha = labelAlpha,
                                color =
                                    when {
                                        active -> ApexWhite
                                        isCButtons &&
                                            skinMode ==
                                            TouchControllerSettingsManager.SKIN_CONSOLE ->
                                            Color(0xFF1B1B20)
                                        else -> ApexWhite
                                    },
                            )
                        }
                        if (control.label != "D-pad") {
                            drawLabel(
                                labelCache,
                                textMeasurer = textMeasurer,
                                label = control.label,
                                center = Offset(center.x, center.y + radius + 14f * densityValue),
                                radius = radius * 0.5f,
                                alpha = labelAlpha,
                            )
                        }
                    }
                    ApexControlKind.STICK -> {
                        // Floating pop-up style: stick appears where the
                        // thumb touches, invisible until then. Edit mode
                        // always shows it so it can be moved/hidden.
                        if (isFloatingStick(control, settings) && !editMode && !isPressed) continue
                        val base = engine.stickBase(control.id)
                        val baseCenter =
                            if (base != null && isFloatingStick(control, settings)) {
                                Offset(base.first, base.second)
                            } else {
                                center
                            }
                        val vector = engine.stickVector(control.id) ?: (0f to 0f)
                        // Stick well: layered filled discs + cardinal
                        // ticks, textured knob with grip dots.
                        drawCircle(
                            color =
                                (if (ghost) GhostFill else ApexBlack)
                                    .copy(alpha = bodyAlpha * if (ghost) 0.75f else 0.55f),
                            radius = radius,
                            center = baseCenter,
                        )
                        drawCircle(
                            color =
                                (if (ghost) GhostFill else Color(0xFF1C1C22))
                                    .copy(alpha = bodyAlpha * 0.85f),
                            radius = radius * 0.78f,
                            center = baseCenter,
                        )
                        for (tickIndex in 0 until 4) {
                            val angle = tickIndex * (Math.PI / 2).toFloat()
                            drawCircle(
                                color =
                                    if (apexSkin) {
                                        ApexRed.copy(alpha = alpha * 0.65f)
                                    } else {
                                        ApexWhite.copy(
                                            alpha = if (ghost) 0.55f else alpha * 0.35f,
                                        )
                                    },
                                radius = radius * 0.045f,
                                center =
                                    Offset(
                                        baseCenter.x + cos(angle) * radius * 0.88f,
                                        baseCenter.y + sin(angle) * radius * 0.88f,
                                    ),
                            )
                        }
                        val knob =
                            Offset(
                                baseCenter.x + vector.first * radius * 0.55f,
                                baseCenter.y + vector.second * radius * 0.55f,
                            )
                        val knobFill =
                            if (isPressed || selected) {
                                if (ghost) GhostAccent else ApexRed
                            } else {
                                knobColor(controllerId, control, skinMode)
                            }
                        drawCircle(
                            color =
                                (if (ghost) knobFill else edgeColor)
                                    .copy(alpha = bodyAlpha * 0.9f),
                            radius = radius * 0.48f,
                            center = knob,
                        )
                        drawCircle(
                            color = knobFill.copy(alpha = bodyAlpha),
                            radius = radius * 0.43f,
                            center = knob,
                        )
                        for (dotIndex in 0 until 8) {
                            val angle = dotIndex * (Math.PI / 4).toFloat()
                            drawCircle(
                                color = ApexWhite.copy(alpha = if (ghost) 0.40f else alpha * 0.22f),
                                radius = radius * 0.04f,
                                center =
                                    Offset(
                                        knob.x + cos(angle) * radius * 0.34f,
                                        knob.y + sin(angle) * radius * 0.34f,
                                    ),
                            )
                        }
                        drawOval(
                            color = ApexWhite.copy(alpha = alpha * if (ghost) 0.30f else 0.18f),
                            topLeft =
                                Offset(
                                    knob.x - radius * 0.24f,
                                    knob.y - radius * 0.34f,
                                ),
                            size = Size(radius * 0.48f, radius * 0.26f),
                        )
                        if (!isPressed &&
                            skinMode == TouchControllerSettingsManager.SKIN_CONSOLE &&
                            (
                                controllerId == TouchControllerID.PSX_DUALSHOCK ||
                                    controllerId == TouchControllerID.PS2_DUALSHOCK
                            )
                        ) {
                            // Restrained red center dot on DualShock knobs.
                            drawCircle(
                                color = ApexRed.copy(alpha = alpha * 0.9f),
                                radius = radius * 0.07f,
                                center = knob,
                            )
                        }
                        // Short knob label inside the stick (C / L / R):
                        // below-stick labels clipped at the screen foot
                        // and read as the wrong button.
                        val knobLabel =
                            when {
                                "C-stick" in control.label -> "C"
                                control.label.startsWith("Left") -> "L"
                                control.label.startsWith("Right") -> "R"
                                else -> ""
                            }
                        if (knobLabel.isNotEmpty()) {
                            drawLabel(
                                labelCache,
                                textMeasurer = textMeasurer,
                                label = knobLabel,
                                center = knob,
                                radius = radius * 0.34f,
                                alpha = labelAlpha,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    cache: MutableMap<String, TextLayoutResult>,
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
        cache.getOrPut("$label|$fontSize") {
            textMeasurer.measure(
                text = label,
                style =
                    TextStyle(
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.Bold,
                    ),
            )
        }
    drawText(
        textLayoutResult = layout,
        color = color.copy(alpha = alpha),
        topLeft =
            Offset(
                center.x - layout.size.width / 2f,
                center.y - layout.size.height / 2f,
            ),
    )
}
