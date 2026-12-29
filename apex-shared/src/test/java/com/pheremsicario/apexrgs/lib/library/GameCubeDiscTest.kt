package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.DeflaterOutputStream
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
    fun separatesDiscRegionsAndRevisionsAcrossContainers() {
        val header =
            ByteBuffer.allocate(32).put("GABC01".toByteArray()).put(0).put(2)
                .putInt(28, 0xC2339F3D.toInt()).array()
        val rvz = ByteBuffer.allocate(0x58).putInt(0, 0x52565A01).putInt(0x48, 1).array()
        val ciso = ByteBuffer.allocate(0x8000).put("CISO".toByteArray()).put(8, 1).array()
        val tgc = ByteBuffer.allocate(64).putInt(0, 0xAE0F38A2.toInt()).putInt(8, 64).array()
        val zipped = ByteArrayOutputStream()
        ZipOutputStream(zipped).use {
            it.putNextEntry(ZipEntry("test.gcm"))
            it.write(header)
            it.closeEntry()
        }
        for (bytes in listOf(header, rvz + header, ciso + header, tgc + header, zipped.toByteArray())) {
            assertEquals("GABC01r2", GameCubeRelease.identify(bytes.inputStream()))
        }
        assertNull(GameCubeRelease.identify(header.copyOf(28).inputStream()))
        assertNull(GameCubeRelease.identify(header.copyOf().apply { this[28] = 0 }.inputStream()))
        assertNull(GameCubeRelease.identify(header.copyOf().apply { this[0] = 47 }.inputStream()))
        assertEquals("GABC01r255", GameCubeRelease.identify(header.apply { this[7] = -1 }.inputStream()))
    }

    @Test
    fun readsBothGczBlockTypes() {
        val disc = ByteBuffer.allocate(32).put("GABC01".toByteArray()).putInt(28, 0xC2339F3D.toInt()).array()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0xB10BC001.toInt()).putInt(28, 1)
        val compressed = ByteArrayOutputStream()
        DeflaterOutputStream(compressed).use { it.write(disc) }
        assertEquals("GABC01r0", GameCubeRelease.identify((header.array() + compressed.toByteArray()).inputStream()))
        header.putLong(32, Long.MIN_VALUE)
        assertEquals("GABC01r0", GameCubeRelease.identify((header.array() + disc).inputStream()))
    }

    @Test
    fun nintendoSystemsExposeFrontendSpeedControls() {
        for (system in listOf("gc", "nes", "snes", "gb", "gbc", "gba", "n64", "nds", "3ds")) {
            assertTrue(system, GameSystem.findById(system).fastForwardSupport)
        }
    }

    @Test
    fun registersDolphinWithoutReusingNeoGeoPocketColorId() {
        val config = GameSystem.findById("gc").systemCoreConfigs.single()
        assertEquals(CoreID.DOLPHIN, config.coreID)
        val options = config.defaultSettings.associate { it.key to it.value }
        assertEquals("enabled", options["dolphin_cheats_import"])
        assertEquals("enabled", options["dolphin_cheats_enabled"])
        assertEquals("0.0", options["dolphin_emulation_speed"])
        assertEquals(SystemID.NGC, GameSystem.findById("ngc").id)
        assertTrue(config.coreID.bundledInApp)
        assertTrue(config.coreID.managesOwnSaves)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertFalse(config.statesSupported)
    }
}
