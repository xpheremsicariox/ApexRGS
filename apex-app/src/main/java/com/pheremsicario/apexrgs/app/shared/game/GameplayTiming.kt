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
internal class GamePlayback(
    private val muteOnFastForward: Boolean,
    savedMultiplier: Int = 2,
    savedSoundEnabled: Boolean = true,
    savedVolumePercent: Int = 100,
) {
    companion object {
        val multipliers = listOf(2, 3, 4, 8)
    }

    val fastForwardSpeed = MutableStateFlow(savedMultiplier.takeIf { it in multipliers } ?: multipliers.first())
    val fastForward = MutableStateFlow(false)

    // The player's mute choice persists across sessions (the caller
    // saves it); temporary mutes below never overwrite it.
    var soundEnabled = savedSoundEnabled

    // Frontend volume percent. Independent of mute/boost/focus:
    // outputEnabled still gates whether anything is heard at all.
    var volumePercent = savedVolumePercent.coerceIn(0, 100)

    // Temporary mute while another app/call holds audio focus.
    var focusMuted = false

    // Every session starts at normal speed.
    val frameSpeed: Int
        get() = if (fastForward.value) fastForwardSpeed.value else 1

    val outputEnabled: Boolean
        get() =
            soundEnabled && !focusMuted && !(muteOnFastForward && fastForward.value)
}
