package com.pheremsicario.apexrgs.lib.core

import android.content.SharedPreferences
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CoreVariablesManager(
    private val sharedPreferences: Lazy<SharedPreferences>,
) {
    suspend fun getOptionsForCore(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
        gameKey: String? = null,
    ): List<CoreVariable> {
        // ARMSX2 gets a validated session config, including its staged BIOS.
        // System-wide raw options must never override this snapshot.
        // The session renderer (Auto/OpenGL/Vulkan/Software resolved
        // per game) passes through, with one honest boundary: this
        // frontend cannot negotiate a Vulkan hardware context yet
        // (the LibretroDroid patch rejects RETRO_HW_CONTEXT_VULKAN),
        // so a Vulkan value reaching here launches on OpenGL instead
        // of asking the core for a context nobody can provide. The
        // saved choice stays Vulkan and the launch log names the
        // fallback. Software and sw_threads are real core options
        // and pass through exactly as saved.
        if (systemCoreConfig.coreID == CoreID.ARMSX2) {
            val session =
                systemCoreConfig.defaultSettings.map {
                    if (it.key == "armsx2_renderer" && it.value !in setOf("OpenGL", "Software")) {
                        CoreVariable(it.key, "OpenGL")
                    } else {
                        it
                    }
                }
            return if (session.any { it.key == "armsx2_renderer" }) {
                session
            } else {
                session + CoreVariable("armsx2_renderer", "OpenGL")
            }
        }
        val defaultMap = convertCoreVariablesToMap(systemCoreConfig.defaultSettings)
        val custom = convertCoreVariablesToMap(retrieveCustomCoreVariables(systemID, systemCoreConfig))
        // PPSSPP uses the same number for a fixed skip and the automatic limit. A saved
        // choice in either field must not accidentally enable fixed skipping from the preset.
        val defaults =
            if (systemCoreConfig.coreID == CoreID.PPSSPP &&
                PSP_AUTO in defaultMap &&
                PSP_SKIP in defaultMap &&
                (PSP_AUTO in custom || PSP_SKIP in custom)
            ) {
                defaultMap + mapOf(PSP_AUTO to "disabled", PSP_SKIP to "disabled")
            } else {
                defaultMap
            }
        val merged =
            if (systemCoreConfig.coreID == CoreID.FLYCAST) {
                defaults + FlycastOptions.migrateKeys(custom)
            } else {
                defaults + custom
            }
        val options =
            when (systemCoreConfig.coreID) {
                // Validate known PCSX keys/values; unknown extra keys
                // pass through so menu changes survive relaunch. A
                // saved explicit DRC=disabled is valid and respected:
                // it is indistinguishable from a default persisted by
                // the old options screen, so it is never silently
                // flipped -- the DRC row is first in the menu with
                // help text instead. No saved value = new enabled
                // default from GameSystem.
                CoreID.PCSX_REARMED ->
                    PcsxRearmedOptions.withPadType(
                        PcsxRearmedOptions.sanitize(merged, defaultMap),
                        resolveSelectedPadName(systemID, systemCoreConfig, gameKey),
                    )
                CoreID.FLYCAST -> FlycastOptions.sanitize(merged, defaultMap)
                CoreID.MUPEN64_PLUS_NEXT -> N64Options.forLaunch(merged)
                else -> merged
            }
        if (systemCoreConfig.coreID == CoreID.DOLPHIN) {
            val raw = options[DOLPHIN_SCALE].orEmpty().trim()
            val scale = raw.removePrefix("x").takeWhile { it.isDigit() }.toIntOrNull()
            // Migrate old display-label values and reject invalid or excessively large render targets.
            // Frontend-owned settings must win over stale per-core overrides.
            return convertMapToCoreVariables(
                options +
                    mapOf(
                        DOLPHIN_SCALE to (scale?.coerceIn(1, 3) ?: 1).toString(),
                        "dolphin_emulation_speed" to "0.0",
                        "dolphin_cheats_enabled" to "enabled",
                        "dolphin_cheats_import" to "enabled",
                    ),
            )
        }
        return convertMapToCoreVariables(options)
    }

    /**
     * Port-1 pad selected for this game (per-game choice, then
     * legacy system choice, then the system default), resolved
     * with the identical preference keys the Controller tab
     * writes. PCSX ReARMed's pad1type/pad2type core options win
     * over the frontend device selection, so the selected pad is
     * injected into the load/resume variables by withPadType,
     * overriding any saved system-scoped cv_psx_*pad1type. It is
     * never persisted back: a cv_ value would leak one game's
     * pad into every PS1 game.
     */
    private suspend fun resolveSelectedPadName(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
        gameKey: String?,
    ): String? =
        withContext(Dispatchers.IO) {
            val offered =
                systemCoreConfig.controllerConfigs[0].orEmpty().map { it.name }
            if (offered.isEmpty()) {
                null
            } else {
                val prefs = sharedPreferences.get()
                val perGameName =
                    gameKey?.let {
                        prefs.getString(
                            ControllerTypePrefs.gameSharedPreferencesId(
                                systemID.dbname,
                                systemCoreConfig.coreID.coreName,
                                0,
                                it,
                            ),
                            null,
                        )
                    }
                val legacyName =
                    prefs.getString(
                        ControllerTypePrefs.sharedPreferencesId(
                            systemID.dbname,
                            systemCoreConfig.coreID.coreName,
                            0,
                        ),
                        null,
                    )
                ControllerTypePrefs.pickName(offered, perGameName, legacyName)
            }
        }

    private fun convertMapToCoreVariables(variablesMap: Map<String, String>): List<CoreVariable> =
        variablesMap.entries.map {
            CoreVariable(it.key, it.value)
        }

    private fun convertCoreVariablesToMap(coreVariables: List<CoreVariable>): Map<String, String> =
        coreVariables.associate {
            it.key to it.value
        }

    private suspend fun retrieveCustomCoreVariables(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): List<CoreVariable> =
        withContext(Dispatchers.IO) {
            // Any option saved for this system reloads, not just the
            // whitelisted exposed settings: the rail menu surfaces
            // every option the core exposes, and a change there must
            // survive relaunch. Keys are system-scoped by prefix.
            val prefix = computeSharedPreferencesPrefix(systemID.dbname)
            sharedPreferences
                .get()
                .all
                .filter { it.key.startsWith(prefix) }
                .mapNotNull { (key, value) ->
                    val result =
                        when (value) {
                            is Boolean -> if (value) "enabled" else "disabled"
                            is String -> value
                            else -> return@mapNotNull null
                        }
                    CoreVariable(computeOriginalKey(key, systemID.dbname), result)
                }
        }

    companion object {
        private const val DOLPHIN_SCALE = "dolphin_efb_scale"
        private const val PSP_AUTO = "ppsspp_auto_frameskip"
        private const val PSP_SKIP = "ppsspp_frameskip"
        private const val RETRO_OPTION_PREFIX = "cv"

        fun computeSharedPreferenceKey(
            retroVariableName: String,
            systemID: String,
        ): String = "${computeSharedPreferencesPrefix(systemID)}$retroVariableName"

        fun computeOriginalKey(
            sharedPreferencesKey: String,
            systemID: String,
        ): String = sharedPreferencesKey.replace(computeSharedPreferencesPrefix(systemID), "")

        private fun computeSharedPreferencesPrefix(systemID: String): String = "${RETRO_OPTION_PREFIX}_${systemID}_"
    }
}
