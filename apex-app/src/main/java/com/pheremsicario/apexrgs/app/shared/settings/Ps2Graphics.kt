package com.pheremsicario.apexrgs.app.shared.settings

import com.pheremsicario.apexrgs.lib.controller.ControllerTypePrefs
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.library.SystemID

/**
 * ARMSX2 choices are resolved once, before the game creates its graphics
 * context. Every field is a per-game launch snapshot: menu changes apply
 * on the next game start, never live. Null means the core default, which
 * matches the behavior before these options were exposed.
 */
data class Ps2Graphics(
    val renderer: String,
    val scale: String?,
    val workers: String?,
    val adaptiveOutput: Boolean = true,
    val aspectRatio: String? = null,
    val deinterlacing: String? = null,
    val textureFiltering: String? = null,
    val trilinearFiltering: String? = null,
    val blendingAccuracy: String? = null,
    val anisotropicFiltering: String? = null,
    val fxaa: Boolean = false,
    val dithering: String? = null,
    val mipmapping: Boolean = true,
    val eeCycleRate: String? = null,
    val eeCycleSkip: String? = null,
    val mtvu: Boolean = true,
    val instantVu1: Boolean = true,
    val hwDownloadMode: String? = null,
) {
    class Keys(gameKey: String) {
        private val id = ControllerTypePrefs.hashKey(gameKey)
        val profile = PerformanceProfile.gamePreferenceKey(SystemID.PS2_DISC, id)
        val renderer = "ps2_renderer_$id"
        val scale = "ps2_scale_$id"
        val workers = "ps2_workers_$id"
        val adaptiveOutput = "ps2_adaptive_output_$id"
        val aspectRatio = "ps2_aspect_ratio_$id"
        val deinterlacing = "ps2_deinterlacing_$id"
        val textureFiltering = "ps2_texture_filtering_$id"
        val trilinearFiltering = "ps2_trilinear_filtering_$id"
        val blendingAccuracy = "ps2_blending_accuracy_$id"
        val anisotropicFiltering = "ps2_anisotropic_filtering_$id"
        val fxaa = "ps2_fxaa_$id"
        val dithering = "ps2_dithering_$id"
        val mipmapping = "ps2_mipmapping_$id"
        val eeCycleRate = "ps2_ee_cycle_rate_$id"
        val eeCycleSkip = "ps2_ee_cycle_skip_$id"
        val mtvu = "ps2_mtvu_$id"
        val instantVu1 = "ps2_instant_vu1_$id"
        val hwDownloadMode = "ps2_hw_download_mode_$id"
        val frameCap = "ps2_frame_cap_$id"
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
            add(CoreVariable(RENDERER, renderer))
            add(CoreVariable("armsx2_upscale", multiplier))
            add(CoreVariable("armsx2_aspect_ratio", aspectRatio.validOr(aspectRatios, aspectRatios.first())))
            add(
                CoreVariable(
                    "armsx2_deinterlacing",
                    deinterlacing.validOr(deinterlacings, deinterlacings.first()),
                ),
            )
            if (software) {
                // Leave CPU time for the GS, emulation and audio threads.
                val available = (processors - 2).coerceIn(1, 4)
                val requested = workers?.toIntOrNull()?.takeIf { it in 1..4 } ?: 2
                add(CoreVariable("armsx2_sw_threads", if (light) "1" else minOf(available, requested).toString()))
            } else {
                // The core expects disabled/2x/4x/8x/16x; the old
                // "2"/"0" values were silently ignored. Auto keeps the
                // preset driving it: Quality 2x, everything else off.
                val anisotropic =
                    when {
                        anisotropicFiltering != null && anisotropicFiltering != "auto" &&
                            anisotropicFiltering in anisotropicLevels ->
                            anisotropicFiltering
                        quality -> "2x"
                        else -> "disabled"
                    }
                add(CoreVariable("armsx2_anisotropic_filtering", anisotropic))
                add(CoreVariable("armsx2_fxaa", if (fxaa) "enabled" else "disabled"))
                add(
                    CoreVariable(
                        "armsx2_blending_accuracy",
                        blendingAccuracy.validOr(blendingLevels, "Basic"),
                    ),
                )
                add(
                    CoreVariable(
                        "armsx2_texture_filtering",
                        textureFiltering.validOr(textureFilters, "Bilinear (PS2)"),
                    ),
                )
                add(
                    CoreVariable(
                        "armsx2_trilinear_filtering",
                        trilinearFiltering.validOr(trilinearFilters, trilinearFilters.first()),
                    ),
                )
                add(CoreVariable("armsx2_dithering", dithering.validOr(ditherings, ditherings.first())))
                add(CoreVariable("armsx2_mipmapping", if (mipmapping) "enabled" else "disabled"))
                add(
                    CoreVariable(
                        "armsx2_hw_download_mode",
                        hwDownloadMode.validOr(hwDownloadModes, hwDownloadModes.first()),
                    ),
                )
            }
            add(CoreVariable("armsx2_ee_cycle_rate", eeCycleRate.validOr(eeCycleRates, "100% (default)")))
            add(CoreVariable("armsx2_ee_cycle_skip", eeCycleSkip.validOr(eeCycleSkips, eeCycleSkips.first())))
            add(CoreVariable("armsx2_mtvu", if (mtvu) "enabled" else "disabled"))
            add(CoreVariable("armsx2_instant_vu1", if (instantVu1) "enabled" else "disabled"))
        }
    }

    private fun String?.validOr(
        options: List<String>,
        fallback: String,
    ): String = takeIf { it != null && it in options } ?: fallback

    companion object {
        const val RENDERER = "armsx2_renderer"
        const val SOFTWARE = "Software"
        const val OPENGL = "OpenGL"
        const val VULKAN = "Vulkan"
        const val BATTERY = "battery"
        val profiles = listOf("inherit", BATTERY, "speed", "balanced", "quality")
        val renderers = listOf("inherit", OPENGL, VULKAN, SOFTWARE)
        val scales = listOf("auto", "1x", "2x", "3x", "4x")
        val threads = listOf("auto", "1", "2", "3", "4")

        // Exact core option values (docs.libretro.com/library/armsx2).
        val aspectRatios = listOf("Auto (4:3 / 3:2 progressive)", "4:3", "16:9", "Stretch")
        val deinterlacings =
            listOf(
                "Automatic",
                "Off",
                "Weave TFF",
                "Weave BFF",
                "Bob TFF",
                "Bob BFF",
                "Blend TFF",
                "Blend BFF",
                "Adaptive TFF",
                "Adaptive BFF",
            )
        val textureFilters =
            listOf("Nearest", "Bilinear (Forced)", "Bilinear (PS2)", "Bilinear (Forced excluding sprites)")
        val trilinearFilters = listOf("Automatic", "Off", "Trilinear (PS2)", "Trilinear (Forced)")
        val blendingLevels = listOf("Minimum", "Basic", "Medium", "High")
        val anisotropicLevels = listOf("auto", "disabled", "2x", "4x")
        val ditherings = listOf("Unscaled", "Off", "Scaled")
        val eeCycleRates = listOf("50%", "60%", "75%", "100% (default)", "130%", "180%", "300%")
        val eeCycleSkips = listOf("disabled", "mild", "moderate", "maximum")
        val hwDownloadModes = listOf("Accurate", "Disable Readbacks", "Unsynchronized", "Disabled")

        // Presentation cap only: emulation and audio keep full speed.
        val frameCaps = listOf("native", "30", "60")

        fun frameCapFps(value: String?): Int = value?.toIntOrNull()?.takeIf { it == 30 || it == 60 } ?: 0

        fun rendererFor(
            game: String?,
            system: String?,
        ): String =
            when (game) {
                OPENGL, VULKAN, SOFTWARE -> game
                else -> if (system == SOFTWARE) SOFTWARE else OPENGL
            }
    }
}
