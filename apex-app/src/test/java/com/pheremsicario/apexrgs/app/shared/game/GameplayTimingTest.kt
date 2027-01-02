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
                playback.fastForwardSpeed.value = speed
                assertEquals(1, playback.frameSpeed)
                playback.fastForward.value = true
                assertEquals(speed, playback.frameSpeed)
                assertEquals(!mute, playback.outputEnabled)
                playback.fastForward.value = false
                assertEquals(1, playback.frameSpeed)
                assertTrue(playback.outputEnabled)
            }
        }
    }

    @Test
    fun togglingKeepsTheSelectedSpeedAndNewGamesStartAtNormalSpeed() {
        val playback = GamePlayback(muteOnFastForward = false, savedMultiplier = 3)
        assertEquals(1, playback.frameSpeed)
        playback.fastForward.value = true
        assertEquals(3, playback.frameSpeed)
        playback.fastForwardSpeed.value = 4
        assertEquals(4, playback.frameSpeed)
        repeat(3) {
            playback.fastForward.value = false
            assertEquals(1, playback.frameSpeed)
            assertEquals(4, playback.fastForwardSpeed.value)
            playback.fastForward.value = true
            assertEquals(4, playback.frameSpeed)
        }
        val next = GamePlayback(false, playback.fastForwardSpeed.value)
        assertFalse(next.fastForward.value)
        assertEquals(1, next.frameSpeed)
        assertEquals(4, next.fastForwardSpeed.value)
    }

    @Test
    fun invalidSavedSpeedFallsBackToTheFirstMenuChoice() {
        val playback = GamePlayback(false, savedMultiplier = 7)
        playback.fastForward.value = true
        assertEquals(2, playback.frameSpeed)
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
    fun savedMuteChoiceStartsTheSessionMuted() {
        val playback = GamePlayback(false, savedSoundEnabled = false)
        assertFalse(playback.soundEnabled)
        assertFalse(playback.outputEnabled)
        playback.soundEnabled = true
        assertTrue(playback.outputEnabled)
    }

    @Test
    fun audioFocusMuteIsTemporaryAndNeverOverwritesThePlayerChoice() {
        for (enabled in listOf(true, false)) {
            val playback = GamePlayback(false, savedSoundEnabled = enabled)
            playback.focusMuted = true
            assertFalse(playback.outputEnabled)
            assertEquals(enabled, playback.soundEnabled)
            playback.focusMuted = false
            assertEquals(enabled, playback.outputEnabled)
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

    @Test
    fun volumeClampsAndStaysIndependentOfMute() {
        assertEquals(100, GamePlayback(false).volumePercent)
        assertEquals(0, GamePlayback(false, savedVolumePercent = -5).volumePercent)
        assertEquals(100, GamePlayback(false, savedVolumePercent = 250).volumePercent)
        val playback = GamePlayback(false, savedSoundEnabled = false, savedVolumePercent = 40)
        assertEquals(40, playback.volumePercent)
        assertFalse(playback.outputEnabled)
        playback.soundEnabled = true
        assertTrue(playback.outputEnabled)
        assertEquals(40, playback.volumePercent)
    }
}
