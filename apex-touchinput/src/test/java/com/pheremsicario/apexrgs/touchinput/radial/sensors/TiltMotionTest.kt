package com.pheremsicario.apexrgs.touchinput.radial.sensors

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class TiltMotionTest {
    private fun calibrated(sensitivity: Float = 0f): TiltMotion {
        val motion = TiltMotion(sensitivity)
        assertNull(motion.update(0, 1.2f, -1.4f))
        repeat(4) { assertNull(motion.update(0, 0f, 0f)) }
        return motion
    }

    @Test
    fun skipsFirstReadingAndAveragesFourMeasurements() {
        val motion = TiltMotion(0f)
        motion.update(0, -1f, 1f)
        for (value in listOf(0.1f, 0.2f, 0.3f, 0.4f)) {
            assertNull(motion.update(0, value, -value))
        }
        assertNull(motion.update(0, 0.25f, -0.25f))
    }

    @Test
    fun stationaryAndSaturatedReadingsDoNotRepeat() {
        val motion = calibrated()
        repeat(10000) { assertNull(motion.update(0, 0.01f, -0.01f)) }
        assertArrayEquals(floatArrayOf(1f, -1f), motion.update(0, 0.8f, 0.8f), 0f)
        repeat(10000) { assertNull(motion.update(0, 0.9f, 0.9f)) }
        assertArrayEquals(floatArrayOf(0f, 0f), motion.update(0, 0f, 0f), 0f)
        assertNull(motion.update(0, 0f, 0f))
    }

    @Test
    fun sensitivityAndDirectionPreserveAnalogMotion() {
        val tenDegrees = Math.toRadians(10.0).toFloat()
        val normal = calibrated().update(0, -tenDegrees, -tenDegrees)
        assertArrayEquals(floatArrayOf(-0.4f, 0.4f), normal, 0.0001f)
        val sensitive = calibrated(1f).update(0, -tenDegrees, -tenDegrees)
        assertArrayEquals(floatArrayOf(-1f, 1f), sensitive, 0f)
    }

    @Test
    fun rotationReleasesHeldInputAndRecalibrates() {
        val motion = calibrated()
        motion.update(0, 0.5f, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f), motion.update(1, 0.5f, 0f), 0f)
        repeat(5) { assertNull(motion.update(1, 0.5f, 0f)) }
        assertEquals(-1f, motion.update(1, 0f, 0f)!![0], 0f)
    }

    @Test
    fun wrappedAnglesUseTheNearestRepresentation() {
        val motion = calibrated()
        val reading = motion.update(0, PI.toFloat() - 0.2f, -PI.toFloat() + 0.2f)
        assertArrayEquals(calibrated().update(0, -0.2f, 0.2f), reading, 0.0001f)
    }

    @Test
    fun invalidReadingsReleaseWithoutPoisoningCalibration() {
        val motion = calibrated()
        motion.update(0, 0.8f, 0.1f)
        assertArrayEquals(floatArrayOf(0f, 0f), motion.update(0, Float.NaN, Float.POSITIVE_INFINITY), 0f)
        assertArrayEquals(floatArrayOf(1f, 0f), motion.update(0, 0.8f, 0f), 0f)
    }
}
