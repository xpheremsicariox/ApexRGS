package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameplayTimingTest {
    @Test
    fun usesAnAdvertisedRateNearSixtyOnHighRefreshPanels() {
        assertEquals(60f, preferredGameRefreshRate(90f, listOf(59.94f, 90f, 60f)))
        assertEquals(59.94f, preferredGameRefreshRate(120f, listOf(120f, 59.94f)))
        // Adaptive panels can start at 60 Hz during loading and ramp up once play starts.
        assertEquals(60f, preferredGameRefreshRate(60f, listOf(60f, 144f)))
    }

    @Test
    fun leavesFixedUnsupportedAndLowerRefreshDisplaysAlone() {
        assertNull(preferredGameRefreshRate(60f, listOf(60f)))
        assertNull(preferredGameRefreshRate(50f, listOf(50f, 60f, 120f)))
        assertNull(preferredGameRefreshRate(120f, listOf(50f, 90f, 120f)))
        assertNull(preferredGameRefreshRate(90f, emptyList()))
        assertNull(preferredGameRefreshRate(Float.NaN, listOf(60f, 90f)))
        assertNull(preferredGameRefreshRate(60f, listOf(60f, Float.POSITIVE_INFINITY)))
    }

    @Test
    fun fastForwardOffAlwaysRestoresNormalSpeedEvenAfterChangingTheMultiplier() {
        for (mute in listOf(false, true)) {
            val playback = GamePlayback(mute)
            for (speed in listOf(2, 3, 4, 8)) {
                assertEquals(1, playback.frameSpeed(speed))
                playback.fastForward.value = true
                assertEquals(speed, playback.frameSpeed(speed))
                assertEquals(!mute, playback.outputEnabled)
                playback.fastForward.value = false
                assertEquals(1, playback.frameSpeed(speed))
                assertTrue(playback.outputEnabled)
            }
        }
    }

    @Test
    fun fastForwardKeepsSoundByDefault() {
        val playback = GamePlayback(false)
        playback.fastForward.value = true
        assertTrue(playback.outputEnabled)
        playback.soundEnabled = false
        playback.fastForward.value = false
        assertFalse(playback.outputEnabled)
    }

    @Test
    fun temporaryMuteRestoresOnlyPreviouslyEnabledSound() {
        for (enabled in listOf(true, false)) {
            val playback = GamePlayback(true)
            playback.soundEnabled = enabled
            repeat(5) {
                playback.fastForward.value = true
                assertFalse(playback.outputEnabled)
                assertEquals(enabled, playback.soundEnabled)
                playback.fastForward.value = false
                assertEquals(enabled, playback.outputEnabled)
            }
        }
    }

    @Test
    fun soundChangedInTheMenuDuringFastForwardAppliesWhenSpeedReturnsToNormal() {
        val playback = GamePlayback(true)
        for (enabled in listOf(false, true)) {
            playback.fastForward.value = true
            playback.soundEnabled = enabled
            assertFalse(playback.outputEnabled)
            playback.fastForward.value = false
            assertEquals(enabled, playback.outputEnabled)
        }
    }
}
