package com.pheremsicario.apexrgs.touchinput.apex

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Screen geometry of one control for hit testing, in pixels. */
data class ApexGeometry(
    val control: ApexControl,
    val centerX: Float,
    val centerY: Float,
    val radiusPx: Float,
    val halfWidthPx: Float = radiusPx,
    val halfHeightPx: Float = radiusPx,
)

object ApexStickMath {
    /**
     * Raw stick vector (components in -1..1, y down) with radial deadzone
     * and sensitivity applied. Magnitude is clamped to 1.
     */
    fun process(
        x: Float,
        y: Float,
        deadzone: Float,
        sensitivity: Float,
    ): Pair<Float, Float> {
        val magnitude = hypot(x, y)
        if (magnitude < deadzone || magnitude == 0f) return 0f to 0f
        val scaled =
            ((magnitude - deadzone) / (1f - deadzone).coerceAtLeast(0.01f) * sensitivity)
                .coerceIn(0f, 1f)
        return (x / magnitude * scaled) to (y / magnitude * scaled)
    }

    /**
     * Discrete D-pad direction from a vector in units of the D-pad radius.
     * Returns components in -1/0/1 (y down). [threshold] is the dead radius.
     *
     * Mike's verdict on the old 45-degree sectors: directions too close
     * together, hitting two at once. Cardinal sectors are now wide and
     * the diagonal band narrow: a diagonal needs the touch angle within
     * ~13 degrees of the diagonal axis (minor/major axis ratio above
     * tan(32deg)), and hysteresis around [previous] means sliding
     * slightly off a cardinal does not add a second direction, while a
     * deliberate diagonal holds until the angle clearly leaves it.
     */
    fun discreteDirection(
        x: Float,
        y: Float,
        allowDiagonals: Boolean,
        threshold: Float = 0.22f,
        previous: Pair<Float, Float> = 0f to 0f,
    ): Pair<Float, Float> {
        val magnitude = hypot(x, y)
        if (magnitude < threshold) return 0f to 0f
        val cardinal =
            if (abs(x) >= abs(y)) {
                (if (x > 0) 1f else -1f) to 0f
            } else {
                0f to (if (y > 0) 1f else -1f)
            }
        if (!allowDiagonals) return cardinal
        val ratio = minOf(abs(x), abs(y)) / maxOf(abs(x), abs(y)).coerceAtLeast(0.0001f)
        val wasDiagonal = previous.first != 0f && previous.second != 0f
        // Enter a diagonal only near the diagonal axis (ratio above
        // tan(34deg) from a cardinal, tan(32deg) from neutral); leave
        // it only when clearly cardinal again (below tan(26deg)).
        val diagonalThreshold =
            when {
                wasDiagonal -> 0.488f
                previous.first != 0f || previous.second != 0f -> 0.675f
                else -> 0.625f
            }
        if (ratio <= diagonalThreshold) return cardinal
        return (if (x > 0) 1f else -1f) to (if (y > 0) 1f else -1f)
    }
}

/**
 * Apex multitouch state machine. Pure Kotlin: the renderer feeds pointer
 * events with control geometry, this returns the input events to send.
 * Each pointer id owns one control, so stick + shoulder + face button can
 * be held at the same time. Buttons slide (moving a finger onto another
 * button transfers the press), the D-pad slides through 8 directions, and
 * sticks are fixed visible by default, or floating pop-up (base where
 * the thumb touches) per stick when enabled in settings.
 */
class ApexInputEngine(
    private val controls: List<ApexControl>,
    var mirrorStickToDpad: Boolean = false,
    var allowDiagonals: Boolean = true,
    var floatingLeftStick: Boolean = false,
    var floatingRightStick: Boolean = false,
    var deadzone: Float = 0.15f,
    var sensitivity: Float = 1f,
) {
    private class Pointer(
        var control: ApexControl,
        var baseX: Float,
        var baseY: Float,
        var x: Float,
        var y: Float,
        val downX: Float,
        val downY: Float,
        val downTimeMs: Long,
        val radiusPx: Float,
        var dpadDirection: Pair<Float, Float> = 0f to 0f,
        var dragged: Boolean = false,
    ) {
        fun exceedsTapSlop(
            x: Float,
            y: Float,
        ): Boolean = hypot(x - downX, y - downY) >= radiusPx * 0.35f
    }

    private val pointers = mutableMapOf<Long, Pointer>()
    private val heldCButtons = mutableSetOf<N64CButton>()
    private var emittedKeys: Set<Int> = emptySet()
    private var emittedDirections: Map<Int, Pair<Float, Float>> = emptyMap()
    private var mirrorDirection: Pair<Float, Float> = 0f to 0f

    fun pressedControlIds(): Set<String> = pointers.values.map { it.control.id }.toSet()

    /** True while this pointer is driving a control (vs. missing every control). */
    fun ownsPointer(pointerId: Long): Boolean = pointerId in pointers

    /** Current stick knob vector per control id, for rendering. */
    fun stickVector(controlId: String): Pair<Float, Float>? {
        val pointer = pointers.values.firstOrNull { it.control.id == controlId } ?: return null
        if (pointer.control.kind != ApexControlKind.STICK) return null
        val raw = rawStickVector(pointer)
        return raw.first.coerceIn(-1f, 1f) to raw.second.coerceIn(-1f, 1f)
    }

    /** Floating stick base per control id, for rendering. */
    fun stickBase(controlId: String): Pair<Float, Float>? {
        val pointer = pointers.values.firstOrNull { it.control.id == controlId } ?: return null
        if (pointer.control.kind != ApexControlKind.STICK) return null
        return pointer.baseX to pointer.baseY
    }

    fun dpadDirection(controlId: String): Pair<Float, Float> {
        val pointer = pointers.values.firstOrNull { it.control.id == controlId } ?: return 0f to 0f
        if (pointer.control.kind != ApexControlKind.DPAD) return 0f to 0f
        // Stored on the pointer by currentDirections() so hysteresis
        // state and the rendered active arm always agree.
        return pointer.dpadDirection
    }

    fun onDown(
        pointerId: Long,
        x: Float,
        y: Float,
        geometries: List<ApexGeometry>,
        hiddenIds: Set<String>,
        nowMs: Long = 0L,
    ): List<ApexEvent> {
        val hit = hitTest(x, y, geometries, hiddenIds) ?: return emptyList()
        val control = hit.control
        // One pointer per stick/dpad; buttons may share a key (two Z buttons).
        if ((control.kind == ApexControlKind.DPAD || control.kind == ApexControlKind.STICK) &&
            pointers.values.any { it.control.id == control.id }
        ) {
            return emptyList()
        }
        val baseX: Float
        val baseY: Float
        if (control.kind == ApexControlKind.STICK && isFloating(control)) {
            baseX = x
            baseY = y
        } else {
            baseX = hit.centerX
            baseY = hit.centerY
        }
        pointers[pointerId] =
            Pointer(control, baseX, baseY, x, y, x, y, nowMs, hit.radiusPx.coerceAtLeast(1f))
        return diffEvents()
    }

    fun onMove(
        pointerId: Long,
        x: Float,
        y: Float,
        geometries: List<ApexGeometry>,
        hiddenIds: Set<String>,
    ): List<ApexEvent> {
        val pointer = pointers[pointerId] ?: return emptyList()
        pointer.x = x
        pointer.y = y
        // A fast stick sweep can end exactly where it started.
        if (pointer.control.stickPressKey != null && pointer.exceedsTapSlop(x, y)) {
            pointer.dragged = true
        }
        // Hold shortcuts until lift. Sliding between ordinary buttons must never trigger a combo.
        if (pointer.control.kind == ApexControlKind.BUTTON &&
            !pointer.control.isMenu &&
            pointer.control.comboKeyCode == null
        ) {
            // Face-button slide: transfer the press to the button now under
            // the finger; sliding off every button releases it.
            val hit =
                geometries
                    .filter { it.control.kind == ApexControlKind.BUTTON && !it.control.isMenu }
                    .filter { it.control.comboKeyCode == null && it.control.id !in hiddenIds }
                    .minByOrNull { hypot(x - it.centerX, y - it.centerY) - it.radiusPx }
            if (hit != null && hypot(x - hit.centerX, y - hit.centerY) <= hit.radiusPx * 1.25f) {
                pointer.control = hit.control
            } else if (hypot(x - pointer.baseX, y - pointer.baseY) > pointer.radiusPx * 2.2f) {
                pointers.remove(pointerId)
            }
        }
        return diffEvents()
    }

    fun onUp(
        pointerId: Long,
        x: Float,
        y: Float,
        nowMs: Long = 0L,
    ): List<ApexEvent> {
        val pointer = pointers.remove(pointerId) ?: return emptyList()
        val events = diffEvents().toMutableList()
        // Stick center tap = L3/R3 press, fixed visible style only.
        // Floating pop-up sticks appear on touch, so a tap there is just
        // grabbing the stick, never a hidden button press.
        val pressKey = pointer.control.stickPressKey
        if (pointer.control.kind == ApexControlKind.STICK && pressKey != null && !isFloating(pointer.control)) {
            val centerDistance = hypot(pointer.downX - pointer.baseX, pointer.downY - pointer.baseY)
            val quickTap = nowMs == 0L || nowMs - pointer.downTimeMs <= 350L
            if (quickTap &&
                !pointer.dragged && !pointer.exceedsTapSlop(x, y) &&
                pressKey !in emittedKeys &&
                centerDistance < pointer.radiusPx * 0.45f
            ) {
                events += ApexEvent.Button(pressKey, true)
                events += ApexEvent.Button(pressKey, false)
            }
        }
        return events
    }

    fun onCancel(pointerId: Long): List<ApexEvent> {
        pointers.remove(pointerId)
        return diffEvents()
    }

    /** Release everything: pause, edit mode, hide, rotation, dispose. */
    fun releaseAll(): List<ApexEvent> {
        pointers.clear()
        mirrorDirection = 0f to 0f
        return diffEvents()
    }

    private fun isFloating(control: ApexControl): Boolean =
        when (control.motionSource) {
            ApexMotionSource.LEFT_STICK -> floatingLeftStick
            ApexMotionSource.RIGHT_STICK -> floatingRightStick
            else -> false
        }

    private fun hitTest(
        x: Float,
        y: Float,
        geometries: List<ApexGeometry>,
        hiddenIds: Set<String>,
    ): ApexGeometry? {
        val visible = geometries.filter { it.control.id !in hiddenIds || it.control.isMenu }
        // Buttons first (smallest targets), then D-pad, then stick zones.
        val button =
            visible
                .filter { it.control.kind == ApexControlKind.BUTTON }
                .filter {
                    if (it.control.comboKeyCode != null) {
                        abs(x - it.centerX) <= it.halfWidthPx && abs(y - it.centerY) <= it.halfHeightPx
                    } else {
                        hypot(x - it.centerX, y - it.centerY) <= it.radiusPx * 1.2f
                    }
                }
                .minByOrNull { hypot(x - it.centerX, y - it.centerY) }
        if (button != null) return button
        visible.firstOrNull {
            it.control.kind == ApexControlKind.C_BUTTONS &&
                N64CButton.hit((x - it.centerX) / it.radiusPx, (y - it.centerY) / it.radiusPx) != null
        }?.let { return it }
        val dpad =
            visible
                .filter { it.control.kind == ApexControlKind.DPAD }
                .filter { hypot(x - it.centerX, y - it.centerY) <= it.radiusPx * 1.25f }
                .minByOrNull { hypot(x - it.centerX, y - it.centerY) }
        if (dpad != null) return dpad
        return visible
            .filter { it.control.kind == ApexControlKind.STICK }
            .filter { hypot(x - it.centerX, y - it.centerY) <= it.radiusPx * 1.9f }
            .minByOrNull { hypot(x - it.centerX, y - it.centerY) }
    }

    private fun rawStickVector(pointer: Pointer): Pair<Float, Float> =
        ((pointer.x - pointer.baseX) / pointer.radiusPx) to
            ((pointer.y - pointer.baseY) / pointer.radiusPx)

    private fun currentKeys(): Set<Int> =
        buildSet {
            for (pointer in pointers.values) {
                val control = pointer.control
                if (control.kind != ApexControlKind.BUTTON) continue
                control.keyCode?.let { add(it) }
                control.comboKeyCode?.let { add(it) }
            }
        }

    internal fun isCButtonPressed(button: N64CButton): Boolean = button in heldCButtons

    private fun Pointer.cButton(): N64CButton? = N64CButton.hit((x - baseX) / radiusPx, (y - baseY) / radiusPx)

    private fun currentDirections(): Map<Int, Pair<Float, Float>> {
        val result = mutableMapOf<Int, Pair<Float, Float>>()
        heldCButtons.clear()
        var physicalDpad: Pair<Float, Float>? = null
        var leftStick: Pair<Float, Float>? = null
        for (pointer in pointers.values) {
            val source = pointer.control.motionSource ?: continue
            when (pointer.control.kind) {
                ApexControlKind.DPAD -> {
                    val direction =
                        ApexStickMath.discreteDirection(
                            (pointer.x - pointer.baseX) / pointer.radiusPx,
                            (pointer.y - pointer.baseY) / pointer.radiusPx,
                            allowDiagonals,
                            previous = pointer.dpadDirection,
                        )
                    pointer.dpadDirection = direction
                    result[source] = direction
                    if (source == ApexMotionSource.DPAD) physicalDpad = direction
                }
                ApexControlKind.C_BUTTONS -> {
                    // Mupen reads C buttons on the right axes. Combine separate fingers,
                    // never turn one off-center tap into a diagonal D-pad press.
                    val button = pointer.cButton() ?: continue
                    if (!heldCButtons.add(button)) continue
                    val previous = result[source] ?: (0f to 0f)
                    result[source] = (previous.first + button.dx) to (previous.second + button.dy)
                }
                ApexControlKind.STICK -> {
                    val raw = rawStickVector(pointer)
                    val processed =
                        ApexStickMath.process(raw.first, raw.second, deadzone, sensitivity)
                    result[source] = processed
                    if (source == ApexMotionSource.LEFT_STICK) leftStick = processed
                }
                ApexControlKind.BUTTON -> Unit
            }
        }
        // Stick-to-D-pad mirror for games that only read the D-pad. The
        // physical D-pad wins while it is touched.
        val hasDpadControl =
            controls.any {
                it.kind == ApexControlKind.DPAD && it.motionSource == ApexMotionSource.DPAD
            }
        if (mirrorStickToDpad && hasDpadControl && physicalDpad == null && leftStick != null) {
            mirrorDirection =
                ApexStickMath.discreteDirection(
                    leftStick.first,
                    leftStick.second,
                    allowDiagonals,
                    threshold = 0.35f,
                    previous = mirrorDirection,
                )
            result[ApexMotionSource.DPAD] = mirrorDirection
        }
        return result
    }

    private fun diffEvents(): List<ApexEvent> {
        val events = mutableListOf<ApexEvent>()
        val keys = currentKeys()
        for (key in emittedKeys - keys) events += ApexEvent.Button(key, false)
        for (key in keys - emittedKeys) events += ApexEvent.Button(key, true)
        emittedKeys = keys

        val directions = currentDirections()
        val sources = emittedDirections.keys + directions.keys
        for (source in sources) {
            val next = directions[source] ?: (0f to 0f)
            val previous = emittedDirections[source] ?: (0f to 0f)
            val changed =
                (next.first * 1000).roundToInt() != (previous.first * 1000).roundToInt() ||
                    (next.second * 1000).roundToInt() != (previous.second * 1000).roundToInt()
            if (changed) {
                events += ApexEvent.Direction(source, next.first, next.second)
            }
        }
        emittedDirections = directions
        return events
    }
}
