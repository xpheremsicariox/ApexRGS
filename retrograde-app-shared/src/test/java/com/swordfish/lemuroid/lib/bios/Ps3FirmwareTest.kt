package com.swordfish.lemuroid.lib.bios

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer

class Ps3FirmwareTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val firmware by lazy { Ps3Firmware(folder.root) }

    private fun update(): ByteArray =
        ByteBuffer.allocate(128)
            .put("SCEUF".toByteArray())
            .putLong(24, 1)
            .putLong(32, 112)
            .putLong(40, 16)
            .array()

    @Test
    fun rejectsInvalidOrTruncatedUpdatesAndKeepsTheLastCompleteFile() {
        val bytes = update()
        assertFalse(firmware.available())
        assertFalse(firmware.stage(Long.MAX_VALUE) { error("Oversized update opened") })
        assertFalse(firmware.stage(0) { ByteArray(128).inputStream() })
        assertFalse(firmware.available())
        assertTrue(firmware.stage(0) { bytes.inputStream() })
        assertTrue(firmware.available())
        assertFalse(firmware.stage(128) { bytes.copyOf(127).inputStream() })
        val file = File(folder.root, "rpcs3").listFiles()!!.single()
        assertTrue(file.name == Ps3Firmware.FILE_NAME)
        assertArrayEquals(bytes, file.readBytes())
    }

    @Test
    fun installedFirmwareWorksWithoutTheUpdateFile() {
        val marker = File(folder.root, "rpcs3/dev_flash/sys/external/liblv2.sprx")
        marker.parentFile!!.mkdirs()
        marker.writeBytes(byteArrayOf(1))
        assertTrue(firmware.available())
        assertTrue(firmware.stage(128) { error("Already installed") })
    }
}
