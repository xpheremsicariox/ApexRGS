package com.pheremsicario.apexrgs.lib.storage.scanner

import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SerialScannerTest {
    @Test
    fun boot2DiscIsNotDetectedAsPs1() {
        val result = SerialScanner.extractInfo("game.iso") { ByteArrayInputStream(disc("BOOT2", 2048, 0)) }
        assertEquals(null, result.systemID)
        assertEquals(null, result.serial)
    }

    @Test
    fun ps1DiscStaysPs1() {
        val result = SerialScanner.extractInfo("game.iso") { ByteArrayInputStream(disc("BOOT", 2048, 0)) }
        assertEquals(SystemID.PSX, result.systemID)
        assertEquals("SLUS-12345", result.serial)
    }

    @Test
    fun rawCdBoot2DiscIsNotDetectedFromBin() {
        val result = SerialScanner.extractInfo("game.bin") { ByteArrayInputStream(disc("BOOT2", 2352, 24)) }
        assertEquals(null, result.systemID)
        assertEquals(null, result.serial)
    }

    @Test
    fun unreadablePlayStationDiscFallsBackToPs1() {
        val image = ByteArray(65536)
        "PLAYSTATION".toByteArray().copyInto(image, 0x8008)
        val result = SerialScanner.extractInfo("game.iso") { ByteArrayInputStream(image) }
        assertEquals(SystemID.PSX, result.systemID)
    }

    private fun disc(
        bootKey: String,
        stride: Int,
        offset: Int,
    ): ByteArray {
        val image = ByteArray(stride * 40)
        val pvd = 16 * stride + offset
        val root = 20 * stride + offset
        val config = 21 * stride + offset
        val data = "$bootKey = cdrom0:\\\\SLUS_123.45;1\n".toByteArray()
        val fields = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN)
        image[pvd] = 1
        "CD001".toByteArray().copyInto(image, pvd + 1)
        "PLAYSTATION".toByteArray().copyInto(image, pvd + 8)
        fields.putInt(pvd + 158, 20)
        fields.putInt(pvd + 166, 2048)
        val name = "SYSTEM.CNF;1".toByteArray()
        image[root] = (33 + name.size).toByte()
        fields.putInt(root + 2, 21)
        fields.putInt(root + 10, data.size)
        image[root + 32] = name.size.toByte()
        name.copyInto(image, root + 33)
        data.copyInto(image, config)
        return image
    }
}
