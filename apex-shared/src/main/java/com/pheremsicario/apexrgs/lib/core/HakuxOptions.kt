package com.pheremsicario.apexrgs.lib.core

/**
 * Curated hakuX-lr (Original Xbox) core-option knowledge.
 *
 * Keys/values verified against hakuX-lr 0.39.1 source
 * (portare-ch/hakuX-lr, native/libretro/options.c at the pinned
 * release commit). Consumers must render/push only variables the
 * running core actually returned. Most options apply at boot;
 * crop, rumble, frame pacing and repeat frames update live.
 */
object HakuxOptions {
    const val RENDER_SCALE = "hakux_render_scale"
    const val ACCURACY_LEVEL = "hakux_accuracy_level"
    const val CROP_OVERSCAN = "hakux_crop_overscan"
    const val SCREEN_FORMAT = "hakux_screen_format"
    const val VIDEO_480P = "hakux_video_480p"
    const val VIDEO_720P = "hakux_video_720p"
    const val RENDER_SCALE_720P = "hakux_render_scale_720p"
    const val LANGUAGE = "hakux_language"
    const val VIDEO_REGION = "hakux_video_region"
    const val RUMBLE = "hakux_rumble"
    const val NETWORK = "hakux_network"
    const val AUDIO_RESAMPLER = "hakux_audio_resampler"
    const val AUDIO_PROCESSING = "hakux_audio_processing"
    const val COMBINER_PRECISION = "hakux_combiner_precision"
    const val FRAME_PACE = "hakux_frame_pace"
    const val REPEAT_FRAMES = "hakux_repeat_frames"
    const val CHEATS = "hakux_cheats"
    const val CONSOLE_RAM = "hakux_console_ram"
    const val RAM_PATCH = "hakux_ram_patch"
    const val COMMUNICATOR = "hakux_communicator"
    const val MIC_SENSITIVITY = "hakux_mic_sensitivity"

    private val liveKeys = setOf(CROP_OVERSCAN, RUMBLE, FRAME_PACE, REPEAT_FRAMES)

    fun isControllerKey(key: String): Boolean = key == RUMBLE || key == COMMUNICATOR || key == MIC_SENSITIVITY

    fun isRestartRequired(key: String): Boolean = key.startsWith("hakux_") && key !in liveKeys

    private val curatedTitles =
        mapOf(
            RENDER_SCALE to "Render scale (1x = Xbox native)",
            ACCURACY_LEVEL to "Accuracy level (Medium recommended)",
            AUDIO_PROCESSING to "Audio processing",
            SCREEN_FORMAT to "Screen format",
            CROP_OVERSCAN to "Crop overscan",
            VIDEO_REGION to "Video region",
            LANGUAGE to "Language",
            VIDEO_480P to "480p",
            VIDEO_720P to "720p",
            RENDER_SCALE_720P to "Render scale (720p)",
            FRAME_PACE to "Frame pacing",
            AUDIO_RESAMPLER to "Audio resampler",
            COMBINER_PRECISION to "Combiner precision (Custom accuracy)",
            RUMBLE to "Rumble",
            NETWORK to "Network (Insignia / system link)",
            CONSOLE_RAM to "Console memory",
            RAM_PATCH to "Patch games for console memory",
            CHEATS to "Cheats / XBE patches",
            COMMUNICATOR to "Xbox Live Communicator (headset)",
            MIC_SENSITIVITY to "Communicator microphone sensitivity",
            REPEAT_FRAMES to "Repeat frames",
        )

    fun curatedTitle(key: String): String? = curatedTitles[key]

    fun helpText(key: String): String? =
        when (key) {
            RENDER_SCALE ->
                "1x is the Xbox native resolution and fastest on this phone. " +
                    "Higher is sharper and heavier. Applies next start."
            ACCURACY_LEVEL ->
                "Medium is the recommended default. Potato is fastest but can " +
                    "break 3D geometry into shattered polygons in some games. " +
                    "Applies next start."
            NETWORK ->
                "Off by default. On plugs in the network cable for Insignia " +
                    "Xbox Live and system link. Applies next start."
            CONSOLE_RAM ->
                "64 MB matches a retail Xbox. More memory is for homebrew. " +
                    "Applies next start."
            AUDIO_PROCESSING ->
                "Fast is the dry mix and lightest. Full DSP adds Xbox reverb " +
                    "and costs more CPU. Applies next start."
            else -> if (isRestartRequired(key)) "Applies next start." else null
        }

    enum class Profile { PERFORMANCE, BALANCED, QUALITY }

    /**
     * Smoothness first on a 4 GB phone: the core defaults to 2x
     * render scale and Custom accuracy, so every profile pins 1x
     * except Quality. Phone proof (007, 2026-12-27): Potato
     * accuracy shattered gameplay geometry while HUD stayed
     * readable, so the default profile is BALANCED (Medium +
     * fast dry audio); Potato survives only as the explicit
     * Speed/battery choice. Network stays off by default (also
     * keeps the core's save-state restriction satisfied).
     */
    fun profileDefaults(profile: Profile): List<CoreVariable> =
        when (profile) {
            Profile.PERFORMANCE ->
                listOf(
                    CoreVariable(RENDER_SCALE, "1"),
                    CoreVariable(ACCURACY_LEVEL, "potato"),
                    CoreVariable(AUDIO_PROCESSING, "fast"),
                    CoreVariable(NETWORK, "disabled"),
                    CoreVariable(CONSOLE_RAM, "64"),
                )
            Profile.BALANCED ->
                listOf(
                    CoreVariable(RENDER_SCALE, "1"),
                    CoreVariable(ACCURACY_LEVEL, "medium"),
                    // Fast dry mix, not auto/DSP: audio lag was part
                    // of the phone verdict and DSP costs CPU.
                    CoreVariable(AUDIO_PROCESSING, "fast"),
                    CoreVariable(NETWORK, "disabled"),
                    CoreVariable(CONSOLE_RAM, "64"),
                )
            Profile.QUALITY ->
                listOf(
                    CoreVariable(RENDER_SCALE, "2"),
                    CoreVariable(ACCURACY_LEVEL, "high"),
                    CoreVariable(AUDIO_PROCESSING, "auto"),
                    CoreVariable(NETWORK, "disabled"),
                    CoreVariable(CONSOLE_RAM, "64"),
                )
        }
}
