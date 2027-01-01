package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.library.SystemID

/** ARMSX2 graphics choices are resolved once, before the game creates its graphics context. */
data class Ps2Graphics(
    val renderer: String,
    val scale: String?,
    val workers: String?,
    val adaptiveOutput: Boolean = true,
) {
    class Keys(gameKey: String) {
        private val id = ControllerTypePrefs.hashKey(gameKey)
        val profile = PerformanceProfile.gamePreferenceKey(SystemID.PS2_DISC, id)
        val renderer = "ps2_renderer_$id"
        val scale = "ps2_scale_$id"
        val workers = "ps2_workers_$id"
        val adaptiveOutput = "ps2_adaptive_output_$id"
    }

    fun variables(
        profile: PerformanceProfile,
        saver: Boolean,
        processors: Int,
    ): List<CoreVariable> {
        val light = saver || profile == PerformanceProfile.SPEED
        val quality = !light && profile == PerformanceProfile.QUALITY
        val software = renderer == SOFTWARE
        val multiplier =
            when {
                software || light -> "1x"
                scale != null && scale != "auto" && scale in scales -> scale
                quality -> "2x"
                else -> "1x"
            }
        return buildList {
            add(CoreVariable(RENDERER, if (software) SOFTWARE else OPENGL))
            add(CoreVariable("armsx2_upscale", multiplier))
            if (software) {
                // Leave CPU time for the GS, emulation and audio threads.
                val available = (processors - 2).coerceIn(1, 4)
                val requested = workers?.toIntOrNull()?.takeIf { it in 1..4 } ?: 2
                add(CoreVariable("armsx2_sw_threads", if (light) "1" else minOf(available, requested).toString()))
            } else {
                add(CoreVariable("armsx2_anisotropic_filtering", if (quality) "2" else "0"))
                add(CoreVariable("armsx2_fxaa", "disabled"))
                add(CoreVariable("armsx2_blending_accuracy", "Basic"))
            }
        }
    }

    companion object {
        const val RENDERER = "armsx2_renderer"
        const val SOFTWARE = "Software"
        const val OPENGL = "OpenGL"
        const val BATTERY = "battery"
        val profiles = listOf("inherit", BATTERY, "speed", "balanced", "quality")
        val renderers = listOf("inherit", OPENGL, SOFTWARE)
        val scales = listOf("auto", "1x", "2x", "3x", "4x")
        val threads = listOf("auto", "1", "2", "3", "4")

        fun rendererFor(
            game: String?,
            system: String?,
        ): String =
            when (game) {
                OPENGL, SOFTWARE -> game
                else -> if (system == SOFTWARE) SOFTWARE else OPENGL
            }
    }
}
