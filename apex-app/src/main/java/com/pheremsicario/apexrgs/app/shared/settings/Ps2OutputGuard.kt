package com.pheremsicario.apexrgs.app.shared.settings

/** Session-only display cap. Count emulated ticks so low-frame-rate movies keep full resolution. */
internal class Ps2OutputGuard {
    var reduced = false
        private set

    private var lastMs = 0L
    private var lastTicks = 0
    private var lastHz = 0f
    private var streakMs = 0L
    private var recoveryMs = 30_000L

    fun resetSamples() {
        lastHz = 0f
        streakMs = 0L
    }

    /** Return true only when the surface needs to change. Called roughly once a second. */
    fun sample(
        nowMs: Long,
        ticks: Int,
        hz: Float,
    ): Boolean {
        val elapsed = nowMs - lastMs
        val delta = ticks - lastTicks
        val valid = elapsed in 500L..2_000L && delta > 0 && hz == lastHz && hz in 45f..65f
        lastMs = nowMs
        lastTicks = ticks
        lastHz = hz
        if (!valid) {
            streakMs = 0L
            return false
        }
        val speed = delta * 1000.0 / elapsed / hz
        val qualifies = if (reduced) speed in 0.97..1.05 else speed < 0.90
        streakMs = if (qualifies) streakMs + elapsed else 0L
        val threshold = if (reduced) recoveryMs else 4_000L
        if (streakMs < threshold) return false

        reduced = !reduced
        streakMs = 0L
        // Back off if going back to full resolution keeps slowing this game down.
        if (!reduced) recoveryMs = (recoveryMs * 2).coerceAtMost(120_000L)
        return true
    }
}
