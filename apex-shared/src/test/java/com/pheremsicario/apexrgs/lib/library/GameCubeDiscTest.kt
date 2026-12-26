package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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
    fun detectsRvzWithoutConsoleFolderAndRejectsWii() {
        val cube = ByteBuffer.allocate(0x78)
        cube.putInt(0, 0x52565a01)
        cube.putInt(0x48, 1)
        cube.putInt(0x74, 0xc2339f3d.toInt())
        assertTrue(GameCubeDisc.matches(cube.array().inputStream(), "RVZ"))
        cube.putInt(0x48, 2)
        assertFalse(GameCubeDisc.matches(cube.array().inputStream(), "rvz"))
        assertFalse(GameCubeDisc.matches(ByteArray(32).inputStream(), "rvz"))
    }

    @Test
    fun findsGameCubeInsideZipWithoutReadingWholeDisc() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("Games/"))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("Games/Game.gcm"))
            zip.write(ByteBuffer.allocate(32).putInt(0x1c, 0xc2339f3d.toInt()).array())
            zip.closeEntry()
        }
        assertEquals("Games/Game.gcm", GameCubeDisc.firstZipGame(output.toByteArray().inputStream()))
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
