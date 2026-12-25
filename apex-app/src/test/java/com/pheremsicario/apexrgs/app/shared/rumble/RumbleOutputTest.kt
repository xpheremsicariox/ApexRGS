package com.pheremsicario.apexrgs.app.shared.rumble

import com.swordfish.libretrodroid.RumbleEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RumbleOutputTest {
    private val amplitudes = mutableListOf<Int>()
    private var stops = 0

    private fun output(adjustable: Boolean) = RumbleOutput(adjustable, { stops++ }) { amplitudes.add(it) }

    @Test
    fun legacyMotorHonorsEitherStrongSignal() {
        val output = output(false)
        output.applyEvent(RumbleEvent(0, 0f, 1f))
        output.applyEvent(RumbleEvent(0, 1f, 0f))
        assertEquals(2, amplitudes.size)
        assertEquals(0, stops)
    }

    @Test
    fun legacyMotorIgnoresWeakEventsAndStopsOnce() {
        val output = output(false)
        output.applyEvent(RumbleEvent(0, 0.2f, 0.7f))
        assertTrue(amplitudes.isEmpty())
        assertEquals(0, stops)
        output.applyEvent(RumbleEvent(0, 0f, 1f))
        output.applyEvent(RumbleEvent(0, 0f, 0.4f))
        output.stop()
        assertEquals(1, stops)
    }

    @Test
    fun adjustableMotorKeepsTheWeightedMixAndReleasesOnZero() {
        val output = output(true)
        output.applyEvent(RumbleEvent(0, 0f, 0.5f))
        output.applyEvent(RumbleEvent(0, 1f, 1f))
        assertEquals(listOf(42, 126), amplitudes)
        assertEquals(0, stops)
        output.applyEvent(RumbleEvent(0, 0f, 0f))
        output.stop()
        assertEquals(1, stops)
    }

    @Test
    fun unpluggedMotorDoesNotAbortPlayback() {
        val output = RumbleOutput(true, { stops++ }) { throw IllegalStateException("Controller gone") }
        output.applyEvent(RumbleEvent(0, 1f, 1f))
        output.stop()
        assertEquals(0, stops)
    }
}
