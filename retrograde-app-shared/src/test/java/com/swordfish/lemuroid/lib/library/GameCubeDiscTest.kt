package com.swordfish.lemuroid.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class GameCubeDiscTest {
    @Test
    fun recognizesGameCubeHeaderButNotWiiOrTruncatedFiles() {
        val cube = ByteBuffer.allocate(32).putInt(0x1c, 0xc2339f3d.toInt()).array()
        val wii = ByteBuffer.allocate(32).putInt(0x18, 0x5d1c9ea3).array()
        assertTrue(GameCubeDisc.matches(cube.inputStream()))
        assertFalse(GameCubeDisc.matches(wii.inputStream()))
        assertFalse(GameCubeDisc.matches(byteArrayOf(1, 2).inputStream()))
    }

    @Test
    fun registersDolphinWithoutReusingNeoGeoPocketColorId() {
        val config = GameSystem.findById("gc").systemCoreConfigs.single()
        assertEquals(CoreID.DOLPHIN, config.coreID)
        assertEquals(SystemID.NGC, GameSystem.findById("ngc").id)
        assertTrue(config.coreID.bundledInApp)
        assertTrue(config.coreID.managesOwnSaves)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertFalse(config.statesSupported)
    }
}
