package com.pheremsicario.apexrgs.app.mobile.feature.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameFrameSampleTest {
    private val start = GameFrameSample(100, 60, 30, 59.94f)

    @Test
    fun startupAndStallsRemainVisible() {
        assertEquals("— FPS  —%", GameFrameReading().label(null))
        assertEquals("0 FPS  0%  BAT 34%", start.copy(timeMs = 1100).since(start).label(34))
    }

    @Test
    fun ps2CutsceneRateIsIndependentFromCoreSpeed() {
        assertEquals("30 FPS  100%", GameFrameSample(1100, 120, 60, 59.94f).since(start).label(null))
        assertEquals("0 FPS  100%", GameFrameSample(1100, 120, 30, 59.94f).since(start).label(null))
        assertEquals("24 FPS  75%", GameFrameSample(1100, 105, 54, 59.94f).since(start).label(null))
    }

    @Test
    fun modeSwitchAndDelayedSamplesDoNotMisreportSpeed() {
        val pal = GameFrameSample(1100, 115, 55, 50f)
        assertEquals("25 FPS  —%", pal.since(start).label(null))
        assertEquals("25 FPS  100%", GameFrameSample(2300, 175, 85, 50f).since(pal).label(null))
        assertNull(start.copy(timeMs = 1100, targetHz = Float.NaN).since(start).speed)
    }

    @Test
    fun ignoreResetsAndZeroLengthIntervals() {
        assertEquals(GameFrameReading(), start.since(start))
        assertEquals(GameFrameReading(), GameFrameSample(1100, 0, 0, 59.94f).since(start))
    }
}
