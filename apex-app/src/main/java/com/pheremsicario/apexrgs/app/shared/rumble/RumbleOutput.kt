package com.pheremsicario.apexrgs.app.shared.rumble

import com.swordfish.libretrodroid.RumbleEvent
import kotlin.math.roundToInt

internal class RumbleOutput(
    private val adjustable: Boolean,
    private val cancel: () -> Unit,
    private val vibrate: (Int) -> Unit,
) {
    private var active = false

    fun applyEvent(event: RumbleEvent) {
        val strong = event.strengthStrong
        val weak = event.strengthWeak
        val amplitude = ((strong * 0.66f + weak * 0.33f) * 0.5f * 255).roundToInt().coerceIn(0, 255)
        // Fixed-strength motors need a threshold on the raw signal. A single motor could
        // never reach the old threshold after mixing and scaling the two channels.
        if (amplitude == 0 || (!adjustable && maxOf(strong, weak) < 0.8f)) {
            stop()
        } else {
            // A controller may disconnect between receiving the event and calling Android.
            runCatching { vibrate(amplitude) }.onSuccess { active = true }
        }
    }

    fun stop() {
        if (!active) return
        active = false
        runCatching { cancel() }
    }
}
