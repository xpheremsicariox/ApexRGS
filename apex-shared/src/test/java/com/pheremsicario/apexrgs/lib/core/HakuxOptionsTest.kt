package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HakuxOptionsTest {
    @Test
    fun restartKeysNeverLivePushedLiveKeysDo() {
        assertTrue(HakuxOptions.isRestartRequired(HakuxOptions.RENDER_SCALE))
        assertTrue(HakuxOptions.isRestartRequired(HakuxOptions.ACCURACY_LEVEL))
        assertTrue(HakuxOptions.isRestartRequired(HakuxOptions.NETWORK))
        assertTrue(HakuxOptions.isRestartRequired(HakuxOptions.CONSOLE_RAM))
        assertTrue(HakuxOptions.isRestartRequired(HakuxOptions.COMMUNICATOR))
        assertFalse(HakuxOptions.isRestartRequired(HakuxOptions.CROP_OVERSCAN))
        assertFalse(HakuxOptions.isRestartRequired(HakuxOptions.RUMBLE))
        assertFalse(HakuxOptions.isRestartRequired(HakuxOptions.FRAME_PACE))
        assertFalse(HakuxOptions.isRestartRequired(HakuxOptions.REPEAT_FRAMES))
        assertFalse(HakuxOptions.isRestartRequired("reicast_hle_bios"))
    }

    @Test
    fun profilesPinSmoothDefaultsAndNetworkOff() {
        val fast =
            HakuxOptions.profileDefaults(HakuxOptions.Profile.PERFORMANCE)
                .associate { it.key to it.value }
        assertEquals("1", fast[HakuxOptions.RENDER_SCALE])
        assertEquals("potato", fast[HakuxOptions.ACCURACY_LEVEL])
        assertEquals("fast", fast[HakuxOptions.AUDIO_PROCESSING])
        assertEquals("disabled", fast[HakuxOptions.NETWORK])
        assertEquals("64", fast[HakuxOptions.CONSOLE_RAM])
        val balanced =
            HakuxOptions.profileDefaults(HakuxOptions.Profile.BALANCED)
                .associate { it.key to it.value }
        assertEquals("1", balanced[HakuxOptions.RENDER_SCALE])
        assertEquals("medium", balanced[HakuxOptions.ACCURACY_LEVEL])
        assertEquals("fast", balanced[HakuxOptions.AUDIO_PROCESSING])
        val quality =
            HakuxOptions.profileDefaults(HakuxOptions.Profile.QUALITY)
                .associate { it.key to it.value }
        assertEquals("2", quality[HakuxOptions.RENDER_SCALE])
        assertEquals("high", quality[HakuxOptions.ACCURACY_LEVEL])
        assertEquals("disabled", quality[HakuxOptions.NETWORK])
    }

    @Test
    fun controllerKeysClassified() {
        assertTrue(HakuxOptions.isControllerKey(HakuxOptions.RUMBLE))
        assertTrue(HakuxOptions.isControllerKey(HakuxOptions.COMMUNICATOR))
        assertTrue(HakuxOptions.isControllerKey(HakuxOptions.MIC_SENSITIVITY))
        assertFalse(HakuxOptions.isControllerKey(HakuxOptions.RENDER_SCALE))
    }
}
