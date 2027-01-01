package com.pheremsicario.apexrgs.app.shared.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps2OutputGuardTest {
    private val guard = Ps2OutputGuard()
    private var now = 0L
    private var ticks = 0

    private fun step(
        count: Int,
        hz: Float = 59.94f,
        duration: Long = 1000L,
    ): Boolean {
        now += duration
        ticks += count
        return guard.sample(now, ticks, hz)
    }

    @Test
    fun onlySustainedSlowdownLowersOutputAndRecoveryBacksOff() {
        repeat(10) { assertFalse(step(60)) }
        repeat(3) { assertFalse(step(48)) }
        assertTrue(step(48))
        assertTrue(guard.reduced)
        repeat(29) { assertFalse(step(60)) }
        assertTrue(step(60))
        assertFalse(guard.reduced)
        repeat(4) { step(45) }
        assertTrue(guard.reduced)
        repeat(59) { assertFalse(step(60)) }
        assertTrue(step(60))
        assertFalse(guard.reduced)
    }

    @Test
    fun stallsModeSwitchesAndPausedSamplingBreakTheStreak() {
        repeat(4) { assertFalse(step(45)) }
        assertFalse(step(0))
        repeat(3) { assertFalse(step(47)) }
        assertFalse(step(45, duration = 4000L))
        repeat(3) { assertFalse(step(45)) }
        guard.resetSamples()
        repeat(4) { assertFalse(step(45)) }
        repeat(10) { assertFalse(step(50, 50f)) }
        repeat(3) { assertFalse(step(40, 50f)) }
        assertTrue(step(40, 50f))
        repeat(35) { assertFalse(step(100, 50f)) }
        assertTrue(guard.reduced)
    }

    @Test
    fun ignoresInvalidTargetsAndUsesElapsedTime() {
        repeat(8) { assertFalse(step(20, Float.NaN)) }
        repeat(8) { assertFalse(step(30, duration = 500L)) }
        repeat(7) { assertFalse(step(25, duration = 500L)) }
        assertTrue(step(25, duration = 500L))
    }
}
