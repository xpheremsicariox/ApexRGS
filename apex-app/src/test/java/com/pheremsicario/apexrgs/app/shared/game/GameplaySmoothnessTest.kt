package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameplaySmoothnessTest {
    @Test
    fun lowLatencyAudioRespectsTheSettingOnCapableDevices() {
        assertTrue(
            GameplaySmoothness.resolveLowLatencyAudio(
                userEnabled = true,
                lowRamDevice = false,
                speedProfile = false,
            ),
        )
        assertFalse(
            GameplaySmoothness.resolveLowLatencyAudio(
                userEnabled = false,
                lowRamDevice = false,
                speedProfile = false,
            ),
        )
    }

    @Test
    fun crackleProneSessionsKeepTheStableAudioBuffer() {
        assertFalse(
            GameplaySmoothness.resolveLowLatencyAudio(
                userEnabled = true,
                lowRamDevice = true,
                speedProfile = false,
            ),
        )
        assertFalse(
            GameplaySmoothness.resolveLowLatencyAudio(
                userEnabled = true,
                lowRamDevice = false,
                speedProfile = true,
            ),
        )
    }
}
