package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexMenuCoreOptionsTest {
    private fun option(
        key: String,
        title: String,
        current: String = "enabled",
    ) = ApexMenuCoreOption(
        key = key,
        title = title,
        values = listOf("enabled" to "Enabled", "disabled" to "Disabled"),
        current = current,
    )

    @Test
    fun n64RendererIsInDisplayAndOnlyChangesAtStartup() {
        val renderer = option("mupen64plus-rdp-plugin", "RDP Plugin", "gliden64")
        assertTrue(ApexMenuCoreOptions.isDisplay(renderer))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(renderer))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(option("mupen64plus-rsp-plugin", "RSP Plugin")))
        assertFalse(ApexMenuCoreOptions.isRestartRequired(option("mupen64plus-pak1", "Controller Pak")))
    }

    private val dolphin =
        listOf(
            option("dolphin_efb_scale", "Internal resolution", "1"),
            option("dolphin_cpu_clock_rate", "CPU clock rate", "1.00"),
            option("dolphin_shader_compilation_mode", "Shader compilation", "3"),
            option("dolphin_main_cpu_thread", "Dual core"),
            option("dolphin_sync_gpu", "Sync GPU thread", "disabled"),
        )

    @Test
    fun wiimoteOptionsHiddenUnlessWii() {
        val options =
            dolphin +
                option("dolphin_wiimote_ir_deadzone", "Wiimote IR > Wiimote IR Deadzone", "0") +
                option("dolphin_wiimote_ir_offset", "Wiimote IR Offset", "0") +
                option("dolphin_ir_mode", "IR mode") +
                option("dolphin_wiispeak_enable", "Microphone") +
                option("dolphin_alt_gc_ports_on_wii", "Alternate ports")
        val gameCube =
            ApexMenuCoreOptions.visibleOptions(options, "Nintendo GameCube").map { it.key }
        assertTrue(gameCube.none { "wiimote" in it })
        assertEquals(dolphin.size, gameCube.size)
        val wii = ApexMenuCoreOptions.visibleOptions(options, "Nintendo Wii").map { it.key }
        assertEquals(options.size, wii.size)
    }

    @Test
    fun uselessOptionsAreOutEntirely() {
        val options =
            listOf(
                option("core_gyro_sensitivity", "Gyro sensitivity"),
                option("core_tilt_controls", "Tilt controls"),
                option("core_motion_sensor", "Motion sensor"),
                option("core_texture_dump", "Texture dumping"),
                option("core_pine_server", "PINE server"),
                option("core_dev9_hdd", "DEV9 hard disk"),
                option("core_netplay", "Netplay"),
                option("core_widescreen", "Widescreen"),
            )
        val visible =
            ApexMenuCoreOptions.visibleOptions(options, "PlayStation 2").map { it.key }
        assertEquals(listOf("core_widescreen"), visible)
        val renderer =
            ApexMenuCoreOption(
                key = "armsx2_renderer",
                title = "Renderer",
                values =
                    listOf(
                        "OpenGL" to "OpenGL",
                        "Vulkan" to "Vulkan",
                        "Software" to "Software",
                    ),
                current = "OpenGL",
            )
        assertTrue(
            ApexMenuCoreOptions
                .visibleOptions(listOf(renderer), "PlayStation 2")
                .isEmpty(),
        )
    }

    @Test
    fun dolphinSpeedAndCheatsHaveOneControlEach() {
        val options =
            dolphin +
                option("dolphin_emulation_speed", "Speed") +
                option("dolphin_cheats_import", "Import cheats") +
                option("dolphin_cheats_enabled", "Enable cheats")
        assertEquals(dolphin, ApexMenuCoreOptions.visibleOptions(options, "GameCube"))
    }

    @Test
    fun displayAndPerformanceSplitDolphinOptions() {
        val display = ApexMenuCoreOptions.displayOptions(dolphin).map { it.key }
        val performance = ApexMenuCoreOptions.performanceOptions(dolphin).map { it.key }
        assertTrue("dolphin_efb_scale" in display)
        assertTrue("dolphin_shader_compilation_mode" in display)
        assertTrue("dolphin_cpu_clock_rate" in performance)
        assertTrue("dolphin_main_cpu_thread" in performance)
        assertTrue("dolphin_sync_gpu" in performance)
    }

    @Test
    fun fixesAreCatchAllOnlyNoDuplicatesWithOtherTabs() {
        // Display/Performance/Controller options never repeat under
        // Fixes; only leftovers land there, each in exactly one
        // group, and post-filter counts leave empty groups at zero
        // (the UI hides those).
        val all =
            dolphin +
                listOf(
                    option("pcsx_rearmed_psxclock", "PSX CPU clock"),
                    option("mystery_option", "Mystery"),
                    option("core_software_renderer", "Software renderer"),
                    option("game_specific_hack", "Game hack"),
                    option("ppsspp_analog_axis_scale", "Analog Axis Scale", "1.0"),
                    option("pcsx_rearmed_bios", "BIOS", "auto"),
                    option("pcsx_rearmed_memcard2", "Second memory card", "disabled"),
                )
        val grouped =
            ApexFixGroup.entries.flatMap { ApexMenuCoreOptions.fixOptions(all, it) }
        assertEquals(
            setOf(
                "mystery_option",
                "game_specific_hack",
                "pcsx_rearmed_bios",
                "pcsx_rearmed_memcard2",
            ),
            grouped.map { it.key }.toSet(),
        )
        assertEquals(grouped.size, grouped.map { it.key }.toSet().size)
        val counts =
            ApexFixGroup.entries.associateWith {
                ApexMenuCoreOptions.fixOptions(all, it).size
            }
        assertEquals(grouped.size, counts.values.sum())
        assertEquals(0, counts[ApexFixGroup.DISPLAY])
        assertEquals(0, counts[ApexFixGroup.UPSCALING])
        assertEquals(0, counts[ApexFixGroup.RECOMPILER])
        assertEquals(0, counts[ApexFixGroup.SOFTWARE])
        assertEquals(2, counts[ApexFixGroup.GAMEDB])
        assertEquals(
            ApexFixGroup.GAMEDB,
            ApexMenuCoreOptions.fixGroup(option("mystery_option", "Mystery")),
        )
        assertEquals(
            ApexFixGroup.UPSCALING,
            ApexMenuCoreOptions.fixGroup(dolphin[0]),
        )
        assertEquals(
            ApexFixGroup.RECOMPILER,
            ApexMenuCoreOptions.fixGroup(dolphin[1]),
        )
    }

    @Test
    fun changedCountComparesAgainstDefaults() {
        val defaults =
            mapOf(
                "dolphin_efb_scale" to "1",
                "dolphin_sync_gpu" to "disabled",
                "dolphin_main_cpu_thread" to "disabled",
            )
        assertEquals(1, ApexMenuCoreOptions.changedCount(dolphin, defaults))
        assertEquals(0, ApexMenuCoreOptions.changedCount(dolphin, emptyMap()))
    }

    @Test
    fun booleanDetection() {
        assertTrue(option("x", "X").isBoolean)
        val list =
            ApexMenuCoreOption("y", "Y", listOf("1" to "1x", "2" to "2x"), "1")
        assertEquals(false, list.isBoolean)
    }

    @Test
    fun resolutionClassOptionsAreRestartRequired() {
        // The exact crash: PPSSPP Resolution tapped live.
        assertTrue(
            ApexMenuCoreOptions.isRestartRequired(
                option("ppsspp_internal_resolution", "Resolution", "480x272"),
            ),
        )
        assertTrue(
            ApexMenuCoreOptions.isRestartRequired(
                option("ppsspp_texture_scaling_level", "Texture scaling level", "disabled"),
            ),
        )
        assertTrue(
            ApexMenuCoreOptions.isRestartRequired(
                option("dolphin_efb_scale", "Internal resolution", "1"),
            ),
        )
        assertTrue(
            ApexMenuCoreOptions.isRestartRequired(
                option("beetle_psx_internal_resolution", "Internal resolution", "1x"),
            ),
        )
        // Safe live options stay live.
        assertFalse(
            ApexMenuCoreOptions.isRestartRequired(
                option("ppsspp_frameskip", "Frameskip", "disabled"),
            ),
        )
        assertFalse(
            ApexMenuCoreOptions.isRestartRequired(
                option("ppsspp_locked_cpu_speed", "Locked CPU Speed", "disabled"),
            ),
        )
        assertFalse(
            ApexMenuCoreOptions.isRestartRequired(
                option("ppsspp_analog_axis_scale", "Analog Axis Scale", "1.0"),
            ),
        )
    }

    @Test
    fun clockExtrasLandInPerformanceAndPceOverclockIsRestartOnly() {
        // Clock rows cores surface as extras (not curated exposed
        // settings) still land in Performance, never Display/Fixes.
        val clocks =
            listOf(
                option("ppsspp_locked_cpu_speed", "Locked CPU Speed", "disabled"),
                option("snes9x_overclock", "SuperFX Frequency", "100%"),
                option("snes9x_overclock_cycles", "Reduce Slowdown (Hack, Unsafe)", "disabled"),
                option("genesis_plus_gx_overclock", "CPU Speed", "100%"),
                option("reicast_sh4clock", "SH4 CPU under/overclock", "200MHz"),
                option("mupen64plus-virefresh", "VI Refresh (Overclock)", "auto"),
                option("mame2003-plus_cpu_clock_scale", "CPU Clock Scale", "100"),
                option("fbneo-cpu-speed-adjust", "CPU speed", "100%"),
            )
        for (clock in clocks) {
            assertTrue(clock.key, ApexMenuCoreOptions.isPerformance(clock))
            assertFalse(clock.key, ApexMenuCoreOptions.isDisplay(clock))
        }
        // Beetle PCE Fast overclock is restart-only upstream: it
        // persists and labels next-start instead of live-pushing.
        val pce = option("pce_ocmultiplier", "CPU Overclock Multiplier", "1")
        assertTrue(ApexMenuCoreOptions.isPerformance(pce))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(pce))
    }

    @Test
    fun psxOptionsClassifyAndRestartCorrectly() {
        val drc = option("pcsx_rearmed_drc", "Dynamic recompiler (fast CPU)", "enabled")
        val bios = option("pcsx_rearmed_bios", "BIOS", "auto")
        val frameskipNew = option("pcsx_rearmed_frameskip_type", "Frameskip", "auto")
        val frameskipOld = option("pcsx_rearmed_frameskip", "Frameskip", "0")
        val enhancement =
            option("pcsx_rearmed_neon_enhancement_enable", "Enhanced resolution (slow)", "disabled")
        val memcard = option("pcsx_rearmed_memcard2", "Second memory card", "disabled")
        val multitap = option("pcsx_rearmed_multitap", "Multitap", "disabled")
        // Reload-only PSX options are never live-pushed.
        assertTrue(ApexMenuCoreOptions.isRestartRequired(drc))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(bios))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(enhancement))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(memcard))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(multitap))
        // Both frameskip spellings stay live + Performance.
        assertFalse(ApexMenuCoreOptions.isRestartRequired(frameskipNew))
        assertFalse(ApexMenuCoreOptions.isRestartRequired(frameskipOld))
        assertTrue(ApexMenuCoreOptions.isPerformance(drc))
        assertTrue(ApexMenuCoreOptions.isPerformance(frameskipNew))
        assertTrue(ApexMenuCoreOptions.isPerformance(frameskipOld))
        assertTrue(ApexMenuCoreOptions.isDisplay(enhancement))
        assertEquals(ApexFixGroup.RECOMPILER, ApexMenuCoreOptions.fixGroup(drc))
        assertEquals(ApexFixGroup.HARDWARE, ApexMenuCoreOptions.fixGroup(bios))
        assertEquals(ApexFixGroup.MEMORY, ApexMenuCoreOptions.fixGroup(memcard))
        assertEquals(ApexFixGroup.HARDWARE, ApexMenuCoreOptions.fixGroup(multitap))
        // Catch-all: Performance/Display PSX options stay out of
        // Fixes; BIOS/memcard/multitap leftovers stay in.
        val psx = listOf(drc, bios, frameskipNew, enhancement, memcard, multitap)
        val psxFixes =
            ApexFixGroup.entries
                .flatMap { ApexMenuCoreOptions.fixOptions(psx, it) }
                .map { it.key }
                .toSet()
        assertEquals(
            setOf("pcsx_rearmed_bios", "pcsx_rearmed_memcard2", "pcsx_rearmed_multitap"),
            psxFixes,
        )
    }

    @Test
    fun flycastOptionsClassifyAndRestartCorrectly() {
        val pacing = option("reicast_vblank_pacing", "Vblank pacing", "enabled")
        assertTrue(ApexMenuCoreOptions.isPerformance(pacing))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(pacing))
        val hle = option("reicast_hle_bios", "HLE BIOS", "enabled")
        val res = option("reicast_internal_resolution", "Internal resolution", "640x480")
        val vmu = option("reicast_per_content_vmus", "VMU per game", "VMU A1")
        val alpha = option("reicast_alpha_sorting", "Alpha sorting", "per-strip (fast, least accurate)")
        val deadzone = option("reicast_analog_stick_deadzone", "Analog stick deadzone", "15%")
        val purupuru = option("reicast_device_port1_slot2", "Controller 1 accessory", "Purupuru")
        assertTrue(ApexMenuCoreOptions.isRestartRequired(hle))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(res))
        assertTrue(ApexMenuCoreOptions.isRestartRequired(vmu))
        assertFalse(ApexMenuCoreOptions.isRestartRequired(alpha))
        assertEquals(ApexFixGroup.HARDWARE, ApexMenuCoreOptions.fixGroup(hle))
        assertEquals(ApexFixGroup.MEMORY, ApexMenuCoreOptions.fixGroup(vmu))
        assertEquals(ApexFixGroup.UPSCALING, ApexMenuCoreOptions.fixGroup(res))
        assertEquals(ApexFixGroup.DISPLAY, ApexMenuCoreOptions.fixGroup(alpha))
        assertTrue(ApexMenuCoreOptions.isController(deadzone))
        assertTrue(ApexMenuCoreOptions.isController(purupuru))
        assertFalse(ApexMenuCoreOptions.isDisplay(deadzone))
        // Catch-all: HLE (Performance), resolution (Display) and the
        // controller rows stay out of Fixes; VMU and alpha sorting
        // are leftovers and stay in.
        val flycast = listOf(pacing, hle, res, vmu, alpha, deadzone, purupuru)
        val flycastFixes =
            ApexFixGroup.entries
                .flatMap { ApexMenuCoreOptions.fixOptions(flycast, it) }
                .map { it.key }
                .toSet()
        assertEquals(setOf("reicast_per_content_vmus", "reicast_alpha_sorting"), flycastFixes)
    }

    @Test
    fun psxPadTypeRowsHiddenDuplicateControl() {
        // Pad1/2 type is synced from the Controller tab chips;
        // the duplicate core rows buried in Fixes > GameDB are
        // how DualShock ended up whole-pad-dead. Pad3 stays
        // visible (multitap honesty), pad keys still categorize
        // as controller options.
        val pad1 = option("pcsx_rearmed_pad1type", "Pad 1 Type", "standard")
        val pad2 = option("pcsx_rearmed_pad2type", "Pad 2 Type", "standard")
        val pad3 = option("pcsx_rearmed_pad3type", "Pad 3 Type", "none")
        val visible =
            ApexMenuCoreOptions.visibleOptions(
                listOf(pad1, pad2, pad3),
                "Sony - PlayStation",
            )
        assertEquals(listOf("pcsx_rearmed_pad3type"), visible.map { it.key })
        assertTrue(ApexMenuCoreOptions.isController(pad1))
        assertFalse(ApexMenuCoreOptions.isRestartRequired(pad1))
    }

    @Test
    fun analogOptionsCategorizeToControllerNotDisplay() {
        val analog = option("ppsspp_analog_axis_scale", "Analog Axis Scale", "1.0")
        val all = dolphin + analog
        assertTrue(analog in ApexMenuCoreOptions.controllerOptions(all))
        assertFalse(analog in ApexMenuCoreOptions.displayOptions(all))
        assertFalse(analog in ApexMenuCoreOptions.performanceOptions(all))
        assertEquals(ApexFixGroup.HARDWARE, ApexMenuCoreOptions.fixGroup(analog))
        // Controller options never repeat under Fixes either.
        assertTrue(
            ApexFixGroup.entries.none {
                analog in ApexMenuCoreOptions.fixOptions(all, it)
            },
        )
    }

    @Test
    fun manyValuesUseSelectRowNotChipWall() {
        assertFalse(ApexMenuCoreOptions.usesSelectRow(6))
        assertTrue(ApexMenuCoreOptions.usesSelectRow(7))
        assertTrue(ApexMenuCoreOptions.usesSelectRow(10)) // PPSSPP Resolution
        assertTrue(ApexMenuCoreOptions.usesSelectRow(13)) // Locked CPU Speed
    }

    @Test
    fun controllerSectionsInOneScrollOrder() {
        assertEquals(
            listOf(
                ApexControllerSection.ON_SCREEN,
                ApexControllerSection.EDIT_LAYOUT,
                ApexControllerSection.BUTTON_STYLE_SKIN,
                ApexControllerSection.ANALOG,
                ApexControllerSection.HOTKEYS_MACROS,
                ApexControllerSection.MAPPING,
                ApexControllerSection.RUMBLE,
                ApexControllerSection.PRESETS_RESET,
            ),
            ApexControllerSection.entries,
        )
    }
}
