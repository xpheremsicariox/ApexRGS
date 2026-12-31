package com.pheremsicario.apexrgs.touchinput.apex

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerSettingsManager.Settings

enum class ApexEditTool { SINGLE, GROUP, SWAP }

/** Temporary selection shared by the canvas and the toolbar. Only actual layout changes are saved. */
class ApexEditSession {
    var tool by mutableStateOf(ApexEditTool.SINGLE)
        private set
    var ids by mutableStateOf(emptySet<String>())
        internal set
    var swapBlocked by mutableStateOf(false)
        internal set
    var group by mutableStateOf<ApexControlGroup?>(null)
        internal set
    internal var marquee by mutableStateOf<ApexEditBox?>(null)

    fun toggle(next: ApexEditTool) = choose(if (tool == next) ApexEditTool.SINGLE else next)

    fun choose(next: ApexEditTool) {
        tool = next
        ids = emptySet()
        group = null
        marquee = null
        swapBlocked = false
    }
}

internal class ApexEditFrame(
    val settings: Settings,
    val visible: List<ApexControlBounds>,
    val width: Float,
    val height: Float,
) {
    fun group(ids: Set<String>): ApexControlGroup? {
        val keys = visible.filter { it.control.id in ids }
        return if (keys.isEmpty()) null else ApexControlGroup(settings, width, height, keys)
    }

    fun hit(
        x: Float,
        y: Float,
    ): ApexControl? {
        fun distance(key: ApexControlBounds): Float {
            val nx = (x - key.centerXDp) / (key.halfWidthDp * 1.25f)
            val ny = (y - key.centerYDp) / (key.halfHeightDp * 1.45f)
            return nx * nx + ny * ny
        }
        return visible.minByOrNull(::distance)?.takeIf { distance(it) <= 1f }?.control
    }
}

private fun ApexEditSession.tap(
    hit: ApexControl?,
    frame: ApexEditFrame,
    update: (Settings) -> Unit,
) {
    when (tool) {
        ApexEditTool.SINGLE -> ids = setOfNotNull(hit?.id)
        ApexEditTool.GROUP ->
            ids =
                when {
                    hit == null -> emptySet()
                    hit.id in ids -> ids - hit.id
                    else -> ids + hit.id
                }
        ApexEditTool.SWAP -> {
            swapBlocked = false
            if (hit == null || hit.id in ids) {
                ids = emptySet()
            } else if (ids.isEmpty()) {
                ids = setOf(hit.id)
            } else {
                val next = frame.group(ids + hit.id)?.swap()
                if (next == null) {
                    swapBlocked = true
                } else {
                    update(next)
                    choose(ApexEditTool.SINGLE)
                    ids = setOf(hit.id)
                }
            }
        }
    }
}

internal suspend fun PointerInputScope.editControls(
    session: ApexEditSession,
    frame: () -> ApexEditFrame?,
    snap: () -> Boolean,
    update: (Settings) -> Unit,
    onDrag: (Boolean) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start = frame() ?: return@awaitEachGesture
        val x = down.position.x / density
        val y = down.position.y / density
        val hit = start.hit(x, y)
        val tool = session.tool
        if (tool == ApexEditTool.SINGLE && hit == null) return@awaitEachGesture
        down.consume()
        val group = if (tool == ApexEditTool.GROUP) start.group(session.ids) else null
        val moveGroup = group != null && (group.box.contains(x, y) || (hit != null && hit.id in session.ids))
        val single =
            if (tool == ApexEditTool.SINGLE && hit != null) {
                session.ids = setOf(hit.id)
                ApexControlDrag(start.settings, hit, down.position, size.width.toFloat(), size.height.toFloat())
            } else {
                null
            }
        var dragged = false
        var last = start.settings
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                change.consume()
                val delta = change.position - down.position
                if (!dragged && delta.getDistance() > viewConfiguration.touchSlop) {
                    dragged = true
                    if (tool != ApexEditTool.SWAP) onDrag(true)
                }
                if (!dragged && !change.pressed) {
                    session.tap(hit, start, update)
                    break
                }
                if (!dragged) continue
                val next =
                    when {
                        tool == ApexEditTool.SWAP -> null
                        single != null && hit != null ->
                            start.settings.withApexOffset(hit, single.offsetAt(change.position, snap()))
                        moveGroup && group != null -> group.move(delta.x / density, delta.y / density, snap())
                        else -> {
                            val box =
                                ApexEditBox.between(x, y, change.position.x / density, change.position.y / density)
                            session.marquee = box
                            session.ids = box.select(start.visible)
                            null
                        }
                    }
                if (next != null && next != last) {
                    update(next)
                    last = next
                }
                if (!change.pressed) break
            }
        } finally {
            session.marquee = null
            if (dragged && tool != ApexEditTool.SWAP) onDrag(false)
        }
    }
}

internal fun DrawScope.drawEditBox(
    box: ApexEditBox,
    color: Color,
    selecting: Boolean,
) {
    val pad = if (selecting) 0f else 4f
    val topLeft = Offset((box.left - pad) * density, (box.top - pad) * density)
    val extent = Size((box.right - box.left + 2 * pad) * density, (box.bottom - box.top + 2 * pad) * density)
    drawRect(color, topLeft, extent, alpha = if (selecting) 0.16f else 0.06f)
    drawRect(color, topLeft, extent, style = Stroke(1.5f * density))
}
