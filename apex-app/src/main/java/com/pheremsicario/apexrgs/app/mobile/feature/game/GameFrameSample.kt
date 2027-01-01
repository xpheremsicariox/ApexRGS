package com.pheremsicario.apexrgs.app.mobile.feature.game

import kotlin.math.roundToInt

/** A PS2 cutscene may repeat the same picture while the engine is running at full speed. */
internal data class GameFrameSample(
    val timeMs: Long,
    val ticks: Int,
    val pictures: Int,
    val targetHz: Float,
) {
    fun since(previous: GameFrameSample): GameFrameReading {
        val elapsed = timeMs - previous.timeMs
        if (elapsed <= 0 || ticks < previous.ticks || pictures < previous.pictures) return GameFrameReading()
        val fps = ((pictures - previous.pictures) * 1000.0 / elapsed).roundToInt()
        // A mode switch can span two different rates. Wait for a full interval at the new rate.
        val speed =
            if (targetHz.isFinite() && targetHz > 0 && targetHz == previous.targetHz) {
                ((ticks - previous.ticks) * 100_000.0 / elapsed / targetHz).roundToInt()
            } else {
                null
            }
        return GameFrameReading(fps, speed)
    }
}

internal data class GameFrameReading(
    val fps: Int? = null,
    val speed: Int? = null,
) {
    fun label(battery: Int?): String =
        buildString {
            append(fps ?: "—")
            append(" FPS  ")
            append(speed ?: "—")
            append("%")
            if (battery != null) append("  BAT $battery%")
        }
}
