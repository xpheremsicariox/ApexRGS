package com.swordfish.lemuroid.lib.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CoreVariablesManagerTest {
    @Test
    fun playVariablesKeepOnlyAdvertisedKeysAndValues() {
        val clean =
            CoreVariablesManager.sanitizePlayVariables(
                mapOf(
                    "play_res_multi" to "1x",
                    "play_presentation_mode" to "Fit Screen",
                    "play_bilinear_filtering" to "false",
                    "play_ee_cycle_rate" to "3",
                    "unknown_key" to "whatever",
                ),
            )
        assertEquals(
            mapOf(
                "play_res_multi" to "1x",
                "play_presentation_mode" to "Fit Screen",
                "play_bilinear_filtering" to "false",
            ),
            clean,
        )
    }

    @Test
    fun playVariablesDropInvalidValuesAndMapLegacyBooleans() {
        val clean =
            CoreVariablesManager.sanitizePlayVariables(
                mapOf(
                    "play_res_multi" to "3x",
                    "play_presentation_mode" to "Stretch",
                    "play_bilinear_filtering" to "disabled",
                ),
            )
        // Invalid res/presentation dropped (core uses its own
        // defaults); legacy boolean spelling maps to true/false.
        assertEquals(mapOf("play_bilinear_filtering" to "false"), clean)
        assertEquals(
            mapOf("play_bilinear_filtering" to "true"),
            CoreVariablesManager.sanitizePlayVariables(
                mapOf("play_bilinear_filtering" to "enabled"),
            ),
        )
    }
}
