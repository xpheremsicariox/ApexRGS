package com.pheremsicario.apexrgs.lib.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

class PspDiscInspectorTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun buffer(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    private fun sfo(serial: String) =
        buffer(64).apply {
            putInt(0, 0x46535000)
            putInt(8, 36)
            putInt(12, 44)
            putInt(16, 1)
            putInt(24, 10)
            "DISC_ID".toByteArray().copyInto(array(), 36)
            serial.toByteArray().copyInto(array(), 44)
        }.array()

    private fun iso(): ByteArray {
        val image = buffer(20 * 2048)

        fun record(
            sector: Int,
            name: String,
        ) {
            val offset = sector * 2048 + if (sector == 16) 156 else 0
            image.putInt(offset + 2, sector + 1)
            image.putInt(offset + 10, 2048)
            image.put(offset, (33 + name.length).toByte())
            image.put(offset + 32, name.length.toByte())
            name.toByteArray().copyInto(image.array(), offset + 33)
        }
        "\u0001CD001".toByteArray().copyInto(image.array(), 16 * 2048)
        record(16, "X")
        record(17, "PSP_GAME")
        record(18, "PARAM.SFO;1")
        sfo("ULUS10466").copyInto(image.array(), 19 * 2048)
        return image.array()
    }

    private fun identify(bytes: ByteArray): String? {
        val file = folder.newFile().apply { writeBytes(bytes) }
        return RandomAccessFile(file, "r").use {
            it.seek(5)
            val result = PspDiscInspector.identify(it.channel)
            assertEquals(5L, it.filePointer)
            result
        }
    }

    @Test
    fun readsIsoAndRejectsTruncatedOrDamagedDirectories() {
        val bytes = iso()
        assertEquals("ULUS10466", identify(bytes))
        assertNull(identify(bytes.copyOf(bytes.size - 1)))
        bytes[17 * 2048] = 2
        assertNull(identify(bytes))
    }

    @Test
    fun readsMixedRawAndCompressedCsoSectors() {
        val source = iso()
        val header = buffer(24 + 21 * 4)
        header.putInt(0x4F534943).putInt(24).putLong(source.size.toLong()).putInt(2048)
        header.put(20, 1)
        val body = ByteArrayOutputStream()
        for (index in 0 until 20) {
            val pos = header.capacity() + body.size()
            if (index == 17) {
                header.putInt(24 + index * 4, pos or Int.MIN_VALUE)
                body.write(source, index * 2048, 2048)
            } else {
                header.putInt(24 + index * 4, pos)
                val deflater = Deflater(6, true)
                DeflaterOutputStream(body, deflater).use { it.write(source, index * 2048, 2048) }
                deflater.end()
            }
        }
        header.putInt(24 + 20 * 4, header.capacity() + body.size())
        assertEquals("ULUS10466", identify(header.array() + body.toByteArray()))
        header.put(21, 32)
        assertNull(identify(header.array() + body.toByteArray()))
    }

    @Test
    fun readsPbpAndRejectsMissingOrInvalidDiscIds() {
        val header = buffer(40).putInt(0x50425000).putInt(0).putInt(40).putInt(104).array()
        assertEquals("UCUS98653", identify(header + sfo("UCUS98653")))
        assertNull(identify(header + sfo("")))
        assertNull(identify(header + sfo("../unsafe")))
        assertNull(identify(header + ByteArray(64)))
    }
}
