package com.pheremsicario.apexrgs.touchinput.radial.sensors

import com.pheremsicario.apexrgs.common.math.linearInterpolation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sign

/** Calibrate in display coordinates and only publish a new sample when the controls change. */
internal class TiltMotion(sensitivity: Float) {
    private val maxRotation = linearInterpolation(sensitivity.coerceIn(0f, 1f), MAX_ANGLE, MIN_ANGLE)
    private val deadZone = maxRotation * 0.1f
    private var rotation = -1
    private var samples = 0
    private var restX = 0f
    private var restY = 0f
    private var previousX = 0f
    private var previousY = 0f

    fun update(
        displayRotation: Int,
        roll: Float,
        pitch: Float,
    ): FloatArray? {
        if (rotation != displayRotation) {
            rotation = displayRotation
            samples = 0
            restX = 0f
            restY = 0f
        }
        if (!roll.isFinite() || !pitch.isFinite()) return publish(0f, 0f)
        val x = nearestAngle(roll)
        val y = nearestAngle(pitch)
        if (samples < CALIBRATION_SAMPLES) {
            // Discard the first reading after registration or rotation, then average four readings.
            if (samples > 0) {
                restX += x
                restY += y
            }
            samples++
            if (samples == CALIBRATION_SAMPLES) {
                restX /= (CALIBRATION_SAMPLES - 1)
                restY /= (CALIBRATION_SAMPLES - 1)
            }
            return publish(0f, 0f)
        }
        return publish(axis(x - restX), axis(restY - y))
    }

    private fun publish(
        x: Float,
        y: Float,
    ): FloatArray? {
        if (x == previousX && y == previousY) return null
        previousX = x
        previousY = y
        return floatArrayOf(x, y)
    }

    private fun axis(delta: Float): Float {
        if (abs(delta) <= deadZone) return 0f
        return ((delta - sign(delta) * deadZone) / maxRotation).coerceIn(-1f, 1f)
    }

    private fun nearestAngle(angle: Float): Float =
        when {
            angle > HALF_PI -> angle - PI.toFloat()
            angle < -HALF_PI -> angle + PI.toFloat()
            else -> angle
        }

    private companion object {
        const val CALIBRATION_SAMPLES = 5
        val HALF_PI = (PI / 2).toFloat()
        val MAX_ANGLE = Math.toRadians(20.0).toFloat()
        val MIN_ANGLE = Math.toRadians(2.5).toFloat()
    }
}
