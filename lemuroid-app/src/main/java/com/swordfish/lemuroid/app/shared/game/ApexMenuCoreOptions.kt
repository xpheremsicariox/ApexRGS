package com.swordfish.lemuroid.app.shared.game

/** One real libretro core option surfaced inline in the rail menu. */
data class ApexMenuCoreOption(
    val key: String,
    val title: String,
    /** value -> display label, in the core's own order. */
    val values: List<Pair<String, String>>,
    val current: String,
    val advanced: Boolean = false,
    /** Core default for the changed-from-default marker, if known. */
    val defaultValue: String? = null,
) {
    val isBoolean: Boolean
        get() = values.map { it.first }.toSet() == setOf("enabled", "disabled")
}

/** Fixes submenu groups, mirroring the reference menu structure. */
enum class ApexFixGroup {
    DISPLAY,
    UPSCALING,
    HARDWARE,
    SOFTWARE,
    GAMEDB,
    RECOMPILER,
    MEMORY,
    PINE,
}

/**
 * Pure grouping heuristics for core options. Display/Performance tabs
 * take their primary group; every option also lands in exactly one
 * Fixes submenu so nothing a core exposes is hidden. Uncategorized
 * options go to GameDB Fixes rather than being dropped.
 */
object ApexMenuCoreOptions {
    private val displayWords =
        listOf(
            "resolution",
            "renderer",
            "video",
            "aspect",
            "filter",
            "shader",
            "texture",
            "anisotrop",
            "anti_alias",
            "antialias",
            "efb",
            "pixel",
            "overscan",
            "crop",
            "screen",
            "display",
            "widescreen",
            "bilinear",
            "deinterlac",
            "mipmap",
            "gamma",
            "brightness",
            "palette",
            "color",
            "colour",
            "scaling",
            "scale",
            "upscal",
            "hd_",
            "_hd",
            "dithering",
            "scanline",
            "blending",
            "transparency",
            "lighting",
            "shadow",
        )
    private val performanceWords =
        listOf(
            "cpu",
            "clock",
            "thread",
            "sync",
            "frameskip",
            "frame_skip",
            "speed",
            "overclock",
            "jit",
            "recompiler",
            "dynarec",
            "cached",
            "dual",
            "mtvu",
            "clamp",
            "round",
            "compiler",
            "dsp",
            "latency",
            "skip",
            "accuracy",
            "timing",
            "wait",
            "loop",
            "hle",
            "lle",
        )
    private val recompilerWords =
        listOf(
            "jit",
            "recompiler",
            "dynarec",
            "clamp",
            "round",
            "mtvu",
            "compiler",
            "ee_",
            "_ee",
            "iop",
            "vu0",
            "vu1",
            "cpu_core",
            "cpu_clock",
            "overclock",
        )
    private val upscalingWords =
        listOf(
            "resolution",
            "scale",
            "upscal",
            "efb",
            "texture",
            "anisotrop",
            "anti_alias",
            "antialias",
            "internal",
            "render_size",
            "screensize",
        )
    private val hardwareWords =
        listOf(
            "thread",
            "sync",
            "dsp",
            "audio",
            "hle",
            "lle",
            "bios",
            "memory",
            "cache",
            "dma",
            "interrupt",
            "hardware",
            "device",
            "port",
            "controller",
            "input",
            "rumble",
            "mic",
            "camera",
            "sensor",
        )
    private val softwareWords =
        listOf("software", "renderer", "pixel", "blending", "dithering", "scanline")
    private val memoryWords =
        listOf("memory_card", "memcard", "sram", "save_ram", "eeprom", "flash_ram")
    private val gamedbWords =
        listOf("hack", "fix", "compat", "game", "per_game", "database")

    private fun haystack(option: ApexMenuCoreOption): String = (option.key + " " + option.title).lowercase()

    private fun matches(
        option: ApexMenuCoreOption,
        words: List<String>,
    ): Boolean {
        val text = haystack(option)
        return words.any { it in text }
    }

    fun isDisplay(option: ApexMenuCoreOption): Boolean = matches(option, displayWords)

    fun isPerformance(option: ApexMenuCoreOption): Boolean = matches(option, performanceWords) && !isDisplay(option)

    fun fixGroup(option: ApexMenuCoreOption): ApexFixGroup =
        when {
            matches(option, recompilerWords) -> ApexFixGroup.RECOMPILER
            matches(option, upscalingWords) -> ApexFixGroup.UPSCALING
            matches(option, softwareWords) -> ApexFixGroup.SOFTWARE
            matches(option, displayWords) -> ApexFixGroup.DISPLAY
            matches(option, memoryWords) -> ApexFixGroup.MEMORY
            matches(option, hardwareWords) -> ApexFixGroup.HARDWARE
            matches(option, gamedbWords) -> ApexFixGroup.GAMEDB
            else -> ApexFixGroup.GAMEDB
        }

    fun displayOptions(options: List<ApexMenuCoreOption>): List<ApexMenuCoreOption> = options.filter { isDisplay(it) }

    fun performanceOptions(options: List<ApexMenuCoreOption>): List<ApexMenuCoreOption> =
        options.filter { isPerformance(it) }

    fun fixOptions(
        options: List<ApexMenuCoreOption>,
        group: ApexFixGroup,
    ): List<ApexMenuCoreOption> = options.filter { fixGroup(it) == group }

    /** Options changed away from the core default, for the header dot. */
    fun changedCount(
        options: List<ApexMenuCoreOption>,
        defaults: Map<String, String>,
    ): Int =
        options.count { option ->
            val default = defaults[option.key]
            default != null && default != option.current
        }
}
