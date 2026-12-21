package com.swordfish.lemuroid.lib.bios

import com.swordfish.lemuroid.common.kotlin.toHexString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.CancellationException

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
    fun checksDigestBeforeReplacingUpdateAndReportsProgress() {
        val bytes = update()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        val progress = mutableListOf<Int>()
        assertEquals(Ps3FirmwareStatus.MISSING, firmware.status())
        assertTrue(firmware.stage(128, hash, { progress.add(it) }) { bytes.inputStream() })
        assertEquals(100, progress.last())
        assertEquals(Ps3FirmwareStatus.STAGED, firmware.status())
        val corrupt = bytes.copyOf().apply { this[lastIndex] = 1 }
        assertFalse(firmware.stage(128, hash) { corrupt.inputStream() })
        assertArrayEquals(bytes, File(folder.root, "rpcs3").listFiles()!!.single().readBytes())
    }

    @Test
    fun cancellationAndShortHeadersLeaveNoPartialFiles() {
        assertFalse(firmware.stage(0) { ByteArray(8).inputStream() })
        assertThrows(CancellationException::class.java) {
            firmware.stage(128, progress = { throw CancellationException() }) { update().inputStream() }
        }
        assertFalse(firmware.available())
        assertTrue(File(folder.root, "rpcs3").listFiles()!!.isEmpty())
    }

    @Test
    fun installedFirmwareWorksWithoutTheUpdateFile() {
        val marker = File(folder.root, "rpcs3/dev_flash/sys/external/liblv2.sprx")
        marker.parentFile!!.mkdirs()
        marker.writeBytes(byteArrayOf(1))
        assertTrue(firmware.available())
        assertEquals(Ps3FirmwareStatus.INSTALLED, firmware.status())
        assertTrue(firmware.stage(128) { error("Already installed") })
        assertTrue(firmware.download { error("Already installed") })
    }
}
