package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameplaySmoothnessTest {
    @Test
    fun lowLatencyAudioRespectsTheExplicitSetting() {
        // No silent overrides: on means on for every system/profile,
        // off (the default) means the stable buffer.
        assertTrue(GameplaySmoothness.resolveLowLatencyAudio(userEnabled = true))
        assertFalse(GameplaySmoothness.resolveLowLatencyAudio(userEnabled = false))
    }
}
