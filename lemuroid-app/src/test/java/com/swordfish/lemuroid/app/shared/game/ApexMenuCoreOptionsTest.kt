package com.swordfish.lemuroid.app.shared.game

import org.junit.Assert.assertEquals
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

    private val dolphin =
        listOf(
            option("dolphin_efb_scale", "Internal resolution", "1"),
            option("dolphin_cpu_clock_rate", "CPU clock rate", "1.00"),
            option("dolphin_shader_compilation_mode", "Shader compilation", "3"),
            option("dolphin_main_cpu_thread", "Dual core"),
            option("dolphin_sync_gpu", "Sync GPU thread", "disabled"),
        )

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
    fun everyOptionLandsInExactlyOneFixGroup() {
        val all =
            dolphin +
                listOf(
                    option("pcsx_rearmed_psxclock", "PSX CPU clock"),
                    option("mystery_option", "Mystery"),
                    option("core_software_renderer", "Software renderer"),
                    option("game_specific_hack", "Game hack"),
                )
        val grouped =
            ApexFixGroup.entries.flatMap { ApexMenuCoreOptions.fixOptions(all, it) }
        assertEquals(all.size, grouped.size)
        assertEquals(all.map { it.key }.toSet(), grouped.map { it.key }.toSet())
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
}
