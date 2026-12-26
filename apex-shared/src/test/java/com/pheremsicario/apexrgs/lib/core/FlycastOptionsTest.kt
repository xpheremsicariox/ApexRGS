package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlycastOptionsTest {
    @Test
    fun restartKeysNeverLivePushed() {
        assertTrue(FlycastOptions.isRestartRequired(FlycastOptions.HLE_BIOS))
        assertTrue(FlycastOptions.isRestartRequired(FlycastOptions.INTERNAL_RESOLUTION))
        assertTrue(FlycastOptions.isRestartRequired(FlycastOptions.PER_CONTENT_VMUS))
        assertTrue(FlycastOptions.isRestartRequired(FlycastOptions.THREADED_RENDERING))
        assertFalse(FlycastOptions.isRestartRequired(FlycastOptions.ALPHA_SORTING))
        assertFalse(FlycastOptions.isRestartRequired(FlycastOptions.ENABLE_DSP))
        assertFalse(FlycastOptions.isRestartRequired(FlycastOptions.DIGITAL_TRIGGERS))
    }

    @Test
    fun sanitizeDropsImpossibleKnownValuesKeepsUnknown() {
        val clean =
            FlycastOptions.sanitize(
                mapOf(
                    FlycastOptions.HLE_BIOS to "yes",
                    FlycastOptions.INTERNAL_RESOLUTION to "huge",
                    FlycastOptions.PER_CONTENT_VMUS to "VMU A1",
                    FlycastOptions.ALPHA_SORTING to "Per-Triangle",
                    FlycastOptions.DIGITAL_TRIGGERS to "On",
                    FlycastOptions.ENABLE_PURUPURU to "Off",
                    "flycast_future_option" to "whatever",
                ),
                defaults = mapOf(FlycastOptions.HLE_BIOS to "enabled"),
            )
        assertEquals("enabled", clean[FlycastOptions.HLE_BIOS])
        assertEquals(
            FlycastOptions.ALPHA_PER_TRIANGLE,
            clean[FlycastOptions.ALPHA_SORTING],
        )
        assertEquals("enabled", clean[FlycastOptions.DIGITAL_TRIGGERS])
        assertEquals("disabled", clean[FlycastOptions.ENABLE_PURUPURU])
        assertFalse(FlycastOptions.INTERNAL_RESOLUTION in clean)
        assertEquals("VMU A1", clean[FlycastOptions.PER_CONTENT_VMUS])
        assertEquals("whatever", clean["flycast_future_option"])
    }

    @Test
    fun profilesFilterToAdvertisedVariables() {
        val advertised =
            mapOf(
                FlycastOptions.INTERNAL_RESOLUTION to listOf("640x480", "1280x960"),
                FlycastOptions.ALPHA_SORTING to
                    listOf(
                        FlycastOptions.ALPHA_PER_STRIP,
                        FlycastOptions.ALPHA_PER_TRIANGLE,
                    ),
            )
        val speed = FlycastOptions.profileDefaults(FlycastOptions.Profile.SPEED, advertised)
        assertEquals(
            listOf("640x480", FlycastOptions.ALPHA_PER_STRIP),
            speed.map { it.value },
        )
        val quality = FlycastOptions.profileDefaults(FlycastOptions.Profile.QUALITY, advertised)
        assertEquals("1280x960", quality.first().value)
    }

    @Test
    fun normalizeMapsLegacyAndMenuValuesToCoreStrings() {
        assertEquals(
            FlycastOptions.ALPHA_PER_STRIP,
            FlycastOptions.normalizeForCore(FlycastOptions.ALPHA_SORTING, "Per-Strip"),
        )
        assertEquals(
            FlycastOptions.ALPHA_PER_PIXEL,
            FlycastOptions.normalizeForCore(FlycastOptions.ALPHA_SORTING, "Per-Pixel"),
        )
        assertEquals(
            FlycastOptions.ALPHA_PER_TRIANGLE,
            FlycastOptions.normalizeForCore(
                FlycastOptions.ALPHA_SORTING,
                FlycastOptions.ALPHA_PER_TRIANGLE,
            ),
        )
        assertEquals(
            "enabled",
            FlycastOptions.normalizeForCore(FlycastOptions.DIGITAL_TRIGGERS, "On"),
        )
        assertEquals(
            "disabled",
            FlycastOptions.normalizeForCore(FlycastOptions.ENABLE_PURUPURU, "Off"),
        )
        assertEquals(
            "enabled",
            FlycastOptions.normalizeForCore(FlycastOptions.DIGITAL_TRIGGERS, "enabled"),
        )
    }

    @Test
    fun controllerAndVmuScreenKeysClassify() {
        assertTrue(FlycastOptions.isControllerKey(FlycastOptions.ANALOG_DEADZONE))
        assertTrue(FlycastOptions.isControllerKey("flycast_vmu1_screen_display"))
        assertTrue(FlycastOptions.isVmuScreenKey("flycast_vmu4_screen_opacity"))
        assertFalse(FlycastOptions.isVmuScreenKey("flycast_vmu5_screen_display"))
        assertEquals(
            "VMU screen overlay",
            FlycastOptions.curatedTitle("flycast_vmu2_screen_size"),
        )
    }
}
