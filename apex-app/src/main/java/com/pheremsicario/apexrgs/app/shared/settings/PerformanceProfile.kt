package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.FlycastOptions
import com.pheremsicario.apexrgs.lib.core.PcsxRearmedOptions
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.SystemID

enum class PerformanceProfile(
    val key: String,
    val label: Int,
    val maxHeight: Int? = null,
) {
    INHERIT("inherit", R.string.performance_profile_inherit),
    SPEED("speed", R.string.performance_profile_speed, 540),
    BALANCED("balanced", R.string.performance_profile_balanced, 720),
    QUALITY("quality", R.string.performance_profile_quality),
    ;

    // CoreVariablesManager applies the player's explicit options after these session defaults.
    fun configure(
        config: SystemCoreConfig,
        batterySaver: Boolean = false,
    ): SystemCoreConfig {
        val preset =
            when (this) {
                SPEED -> speedDefaults(config.coreID)
                BALANCED -> balancedDefaults(config.coreID)
                QUALITY -> qualityDefaults(config.coreID)
                else -> emptyList()
            }
        val defaults = if (batterySaver) lightGraphics(config.coreID) + preset else preset
        if (defaults.isEmpty()) return config
        return config.copy(defaultSettings = (defaults + config.defaultSettings).distinctBy { it.key })
    }

    // Non-PS2 profiles only seed launch defaults; they do not rewrite
    // the player's rows. Saved core options always win over these in
    // CoreVariablesManager, and the menu copy says so plainly.
    private fun balancedDefaults(core: CoreID): List<CoreVariable> =
        when (core) {
            // PSX profile row used to do nothing core-side. Balanced
            // keeps DRC on and enhancement off; explicit player
            // options still win in CoreVariablesManager.
            CoreID.PCSX_REARMED ->
                PcsxRearmedOptions.profileDefaults(PcsxRearmedOptions.Profile.BALANCED)
            CoreID.FLYCAST ->
                FlycastOptions.profileDefaults(FlycastOptions.Profile.BALANCED)
            // 1.5x internal resolution: above native Speed, below
            // 2x Quality, for the cores that expose a scale row.
            CoreID.PPSSPP -> listOf(CoreVariable("ppsspp_internal_resolution", "720x408"))
            CoreID.DOLPHIN -> listOf(CoreVariable("dolphin_efb_scale", "1.5"))
            CoreID.MUPEN64_PLUS_NEXT ->
                listOf(
                    CoreVariable("mupen64plus-43screensize", "640x480"),
                    CoreVariable("mupen64plus-HybridFilter", "True"),
                )
            else -> emptyList()
        }

    // Only graphics defaults are shared with Battery saver. Clock, sound and frame
    // skipping stay under the selected profile and the player's explicit options.
    private fun lightGraphics(core: CoreID): List<CoreVariable> =
        when (core) {
            CoreID.FLYCAST ->
                listOf(
                    CoreVariable(FlycastOptions.INTERNAL_RESOLUTION, "640x480"),
                    CoreVariable(FlycastOptions.ANISOTROPIC, "off"),
                )
            CoreID.MUPEN64_PLUS_NEXT ->
                listOf(
                    CoreVariable("mupen64plus-43screensize", "320x240"),
                    CoreVariable("mupen64plus-HybridFilter", "False"),
                )
            CoreID.PPSSPP ->
                listOf(
                    CoreVariable("ppsspp_internal_resolution", "480x272"),
                    CoreVariable("ppsspp_texture_anisotropic_filtering", "disabled"),
                )
            CoreID.DOLPHIN ->
                listOf(
                    CoreVariable("dolphin_efb_scale", "1"),
                    CoreVariable("dolphin_anti_aliasing", "0"),
                    CoreVariable("dolphin_max_anisotropy", "0"),
                )
            else -> emptyList()
        }

    private fun speedDefaults(core: CoreID): List<CoreVariable> =
        when (core) {
            CoreID.PCSX_REARMED ->
                PcsxRearmedOptions.profileDefaults(PcsxRearmedOptions.Profile.SPEED)
            CoreID.FLYCAST ->
                FlycastOptions.profileDefaults(FlycastOptions.Profile.SPEED)
            CoreID.PPSSPP -> lightGraphics(core) + CoreVariable("ppsspp_frame_duplication", "disabled")
            CoreID.DOLPHIN ->
                lightGraphics(core) +
                    listOf(
                        CoreVariable("dolphin_cpu_clock_rate", "0.80"),
                        CoreVariable("dolphin_shader_compilation_mode", "3"),
                    )
            else -> lightGraphics(core)
        }

    private fun qualityDefaults(core: CoreID): List<CoreVariable> =
        when (core) {
            CoreID.PCSX_REARMED ->
                PcsxRearmedOptions.profileDefaults(PcsxRearmedOptions.Profile.QUALITY)
            CoreID.FLYCAST ->
                FlycastOptions.profileDefaults(FlycastOptions.Profile.QUALITY)
            CoreID.MUPEN64_PLUS_NEXT -> listOf(CoreVariable("mupen64plus-43screensize", "640x480"))
            CoreID.PPSSPP -> listOf(CoreVariable("ppsspp_internal_resolution", "960x544"))
            CoreID.DOLPHIN -> listOf(CoreVariable("dolphin_efb_scale", "2"))
            else -> emptyList()
        }

    companion object {
        val systems =
            listOf(
                SystemID.PSX,
                SystemID.PS2_DISC,
                SystemID.N64,
                SystemID.PSP,
                SystemID.GAMECUBE,
                SystemID.DREAMCAST,
            )

        fun preferenceKey(system: SystemID) = "performance_profile_${system.dbname}"

        // Match the existing PS2 profile keys. Preserve case and punctuation in the file identity.
        fun forGameKey(
            system: SystemID,
            gameKey: String,
        ): String = gamePreferenceKey(system, ControllerTypePrefs.hashKey(gameKey))

        fun gamePreferenceKey(
            system: SystemID,
            gameId: String,
        ) = "performance_profile_${system.dbname}_game_${gameId.trim().lowercase().replace(
            Regex("[^a-z0-9]+"),
            "_",
        ).trim('_')}"

        // Per-game choice wins; inherit/unknown falls back to the per-system choice.
        fun resolveForGame(
            gameSaved: String?,
            systemSaved: String?,
            performanceMode: Boolean,
            lowEndDefault: Boolean = false,
            recommendation: PerformanceProfile? = null,
        ): PerformanceProfile {
            val game = entries.find { it.key == gameSaved }
            if (game != null && game != INHERIT) return game
            val console = resolve(systemSaved, false)
            if (console != INHERIT) return console
            if (lowEndDefault) return SPEED
            if (recommendation != null && recommendation != INHERIT) {
                return if (performanceMode && recommendation == QUALITY) BALANCED else recommendation
            }
            return resolve(null, performanceMode)
        }

        fun resolve(
            saved: String?,
            performanceMode: Boolean,
        ): PerformanceProfile {
            val selection = entries.find { it.key == saved } ?: INHERIT
            return if (selection == INHERIT && performanceMode) BALANCED else selection
        }
    }
}
