package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Test

class N64OptionsTest {
    @Test
    fun defaultAndUnsupportedVulkanSelectionsUseGles() {
        assertEquals("gliden64", N64Options.forLaunch(emptyMap())[N64Options.RENDERER])
        val saved = mapOf(N64Options.RENDERER to "parallel", "mupen64plus-pak1" to "rumble")
        assertEquals(saved + (N64Options.RENDERER to "gliden64"), N64Options.forLaunch(saved))
    }

    @Test
    fun softwareChoiceSurvivesRelaunch() {
        val saved = mapOf(N64Options.RENDERER to "angrylion", "mupen64plus-43screensize" to "640x480")
        assertEquals(saved, N64Options.forLaunch(saved))
    }
}
