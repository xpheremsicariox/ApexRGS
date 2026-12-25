package com.pheremsicario.apexrgs.touchinput.radial.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorDefaultTest {
    @Test
    fun freshSettingsMirrorDefaultsOff() {
        assertFalse(TouchControllerSettingsManager.Settings().mirrorStickToDpad)
    }

    @Test
    fun legacySavedTrueMigratesOffOnce() {
        // Written while mirror defaulted ON: saved true is
        // indistinguishable from the old forced default.
        val legacy =
            TouchControllerSettingsManager
                .Settings(
                    mirrorStickToDpad = true,
                    mirrorDefaultVersion = 0,
                ).normalized()
        assertFalse(legacy.mirrorStickToDpad)
        assertEquals(
            TouchControllerSettingsManager.MIRROR_DEFAULT_VERSION,
            legacy.mirrorDefaultVersion,
        )
    }

    @Test
    fun explicitReEnableAfterUpgradeSticks() {
        val explicit =
            TouchControllerSettingsManager
                .Settings(
                    mirrorStickToDpad = true,
                    mirrorDefaultVersion = TouchControllerSettingsManager.MIRROR_DEFAULT_VERSION,
                ).normalized()
        assertTrue(explicit.mirrorStickToDpad)
        // Feel round-trip (orientation-independent entry) keeps it.
        val roundTrip =
            TouchControllerSettingsManager.Settings().withFeel(explicit.feelOnly()).normalized()
        assertTrue(roundTrip.mirrorStickToDpad)
    }
}
