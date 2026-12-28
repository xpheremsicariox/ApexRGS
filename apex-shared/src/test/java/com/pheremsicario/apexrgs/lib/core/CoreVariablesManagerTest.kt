package com.pheremsicario.apexrgs.lib.core

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.controller.ControllerConfig
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.touchinput.radial.settings.TouchControllerID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class CoreVariablesManagerTest {
    private val psxConfig =
        SystemCoreConfig(
            coreID = CoreID.PCSX_REARMED,
            controllerConfigs =
                hashMapOf(
                    0 to
                        arrayListOf(
                            ControllerConfig(
                                "dualshock",
                                0,
                                TouchControllerID.PSX_DUALSHOCK,
                                libretroDescriptor = "dualshock",
                            ),
                            ControllerConfig(
                                "standard",
                                0,
                                TouchControllerID.PSX,
                                libretroDescriptor = "standard",
                            ),
                        ),
                ),
        )

    private fun managerWith(saved: MutableMap<String, Any?>): CoreVariablesManager {
        val prefs =
            Proxy.newProxyInstance(
                javaClass.classLoader,
                arrayOf(SharedPreferences::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getAll" -> saved.toMap()
                    "getString" -> saved[args[0] as String] as String? ?: args[1]
                    // Any write attempt fails the test: the pad-type
                    // override must never persist a cv_ preference.
                    else -> error("Unexpected SharedPreferences call: ${method.name}")
                }
            } as SharedPreferences
        return CoreVariablesManager { prefs }
    }

    @Test
    fun psxPadTypeInjectedFromPerGameSelectionOverSavedValue() =
        runBlocking {
            val gameKey = "psx|content://roms/game.cue"
            val saved =
                mutableMapOf<String, Any?>(
                    // Stale system-scoped core option that used to
                    // override the frontend DualShock selection.
                    CoreVariablesManager.computeSharedPreferenceKey(
                        PcsxRearmedOptions.PAD1TYPE,
                        SystemID.PSX.dbname,
                    ) to "standard",
                    ControllerTypePrefs.gameSharedPreferencesId(
                        SystemID.PSX.dbname,
                        CoreID.PCSX_REARMED.coreName,
                        0,
                        gameKey,
                    ) to "dualshock",
                )
            val before = saved.toMap()
            val options =
                managerWith(saved)
                    .getOptionsForCore(SystemID.PSX, psxConfig, gameKey)
                    .associate { it.key to it.value }
            assertEquals("dualshock", options[PcsxRearmedOptions.PAD1TYPE])
            assertEquals("dualshock", options[PcsxRearmedOptions.PAD2TYPE])
            // Nothing persisted back into preferences.
            assertEquals(before, saved)
        }

    @Test
    fun psxPadTypeStandardPerGameLegacyAndFreshDefault() =
        runBlocking {
            val gameKey = "psx|content://roms/early.cue"
            val perGameStandard =
                mutableMapOf<String, Any?>(
                    ControllerTypePrefs.gameSharedPreferencesId(
                        SystemID.PSX.dbname,
                        CoreID.PCSX_REARMED.coreName,
                        0,
                        gameKey,
                    ) to "standard",
                    ControllerTypePrefs.sharedPreferencesId(
                        SystemID.PSX.dbname,
                        CoreID.PCSX_REARMED.coreName,
                        0,
                    ) to "dualshock",
                )
            val standardOptions =
                managerWith(perGameStandard)
                    .getOptionsForCore(SystemID.PSX, psxConfig, gameKey)
                    .associate { it.key to it.value }
            assertEquals("standard", standardOptions[PcsxRearmedOptions.PAD1TYPE])
            assertEquals("standard", standardOptions[PcsxRearmedOptions.PAD2TYPE])

            // No per-game value: legacy system choice is fallback.
            val legacyOnly =
                mutableMapOf<String, Any?>(
                    ControllerTypePrefs.sharedPreferencesId(
                        SystemID.PSX.dbname,
                        CoreID.PCSX_REARMED.coreName,
                        0,
                    ) to "standard",
                )
            val legacyOptions =
                managerWith(legacyOnly)
                    .getOptionsForCore(SystemID.PSX, psxConfig, gameKey)
                    .associate { it.key to it.value }
            assertEquals("standard", legacyOptions[PcsxRearmedOptions.PAD1TYPE])

            // Fresh install: DualShock first config is the default.
            val freshOptions =
                managerWith(mutableMapOf())
                    .getOptionsForCore(SystemID.PSX, psxConfig, gameKey)
                    .associate { it.key to it.value }
            assertEquals("dualshock", freshOptions[PcsxRearmedOptions.PAD1TYPE])
            assertEquals("dualshock", freshOptions[PcsxRearmedOptions.PAD2TYPE])
        }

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
    fun lockedPlaySettingsWinOverSavedValues() =
        runBlocking {
            val config =
                SystemCoreConfig(
                    coreID = CoreID.PLAY,
                    controllerConfigs = hashMapOf(),
                    defaultSettings = listOf(CoreVariable("play_res_multi", "1x")),
                    lockedSettings =
                        listOf(
                            CoreVariable("play_res_multi", "1x"),
                            CoreVariable("play_bilinear_filtering", "false"),
                        ),
                )
            val saved =
                mutableMapOf<String, Any?>(
                    "cv_ps2_play_res_multi" to "4x",
                    "cv_ps2_play_bilinear_filtering" to "true",
                )
            val options =
                managerWith(saved)
                    .getOptionsForCore(SystemID.PS2, config)
                    .associate { it.key to it.value }
            assertEquals("1x", options["play_res_multi"])
            assertEquals("false", options["play_bilinear_filtering"])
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
