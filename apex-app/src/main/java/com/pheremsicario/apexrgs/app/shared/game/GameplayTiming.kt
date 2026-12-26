package com.pheremsicario.apexrgs.app.shared.game

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs

// Only consider rates at the current resolution. Leave 50 Hz displays and fixed-rate panels alone.
internal fun preferredGameRefreshRate(
    current: Float,
    supported: List<Float>,
): Float? {
    if (!current.isFinite() || current < 59.9f || supported.none { it.isFinite() && it > 60.1f }) return null
    return supported.filter { it in 59.9f..60.1f }.minByOrNull { abs(it - 60f) }
}

/** Temporary fast-forward muting must never overwrite the player's sound toggle. */
internal class GamePlayback(private val muteOnFastForward: Boolean) {
    val fastForward = MutableStateFlow(false)
    var soundEnabled = true

    // Only the selected multiplier persists. Every session starts at normal speed.
    fun frameSpeed(multiplier: Int): Int = if (fastForward.value) multiplier.coerceIn(2, 8) else 1

    val outputEnabled: Boolean
        get() = soundEnabled && !(muteOnFastForward && fastForward.value)
}
