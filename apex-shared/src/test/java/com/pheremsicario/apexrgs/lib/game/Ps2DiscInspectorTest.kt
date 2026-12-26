package com.pheremsicario.apexrgs.lib.game

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Ps2DiscInspectorTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun distinguishesPs2AndPs1Discs() {
        assertEquals(Ps2DiscInspector.Result.PS2, Ps2DiscInspector.inspect(disc("BOOT2", 2048, 0)))
        assertEquals(Ps2DiscInspector.Result.NOT_PS2, Ps2DiscInspector.inspect(disc("BOOT", 2048, 0)))
    }

    @Test
    fun recognizesRawCdSectors() {
        assertEquals(Ps2DiscInspector.Result.PS2, Ps2DiscInspector.inspect(disc("BOOT2", 2352, 24)))
        assertEquals(Ps2DiscInspector.Result.PS2, Ps2DiscInspector.inspect(disc("BOOT2", 2352, 16)))
    }

    @Test
    fun inspectsThroughOpenChannelWithoutMovingOffset() {
        val file = disc("BOOT2", 2048, 0)
        RandomAccessFile(file, "r").use { input ->
            input.seek(1234)
            assertEquals(Ps2DiscInspector.Result.PS2, Ps2DiscInspector.inspect(input.channel))
            assertEquals(1234L, input.filePointer)
        }
    }

    @Test
    fun parsesCueReferencedFiles() {
        val cue =
            """
            FILE "Game Disc.bin" BINARY
              TRACK 01 MODE2/2352
            FILE second.iso BINARY
            """.trimIndent()
        assertEquals(listOf("Game Disc.bin", "second.iso"), Ps2DiscInspector.referencedFileNames(cue))
    }

    @Test
    fun rejectsTruncatedDiscs() {
        val file = folder.newFile()
        file.writeBytes(ByteArray(32))
        assertEquals(Ps2DiscInspector.Result.UNREADABLE, Ps2DiscInspector.inspect(file))
    }

    @Test
    fun extractsSerialFromBoot2Path() {
        // Synthetic disc boots SLUS_123.45 -> SLUS-12345.
        assertEquals("SLUS-12345", Ps2DiscInspector.serial(disc("BOOT2", 2048, 0)))
        assertEquals("SLUS-12345", Ps2DiscInspector.serial(disc("BOOT2", 2352, 24)))
    }

    @Test
    fun checksBootExecutableAcrossSectorsAndDetectsDifferentRevisions() {
        for ((stride, offset) in listOf(2048 to 0, 2352 to 16, 2352 to 24)) {
            val file = disc("BOOT2", stride, offset, "SLES_537.02")
            assertEquals("SLES-53702_6BA2F6B9", Ps2DiscInspector.identity(file)?.releaseKey)
            RandomAccessFile(file, "rw").use { input ->
                input.seek(23L * stride + offset)
                input.writeInt(0)
                assertEquals("SLES-53702_464C457F", Ps2DiscInspector.identity(input.channel)?.releaseKey)
                input.setLength(22L * stride)
                assertEquals(null, Ps2DiscInspector.identity(input.channel)?.releaseKey)
            }
        }
    }

    @Test
    fun cueUsesOnlyItsFirstReferencedFile() {
        val file = disc("BOOT2", 2048, 0, "SLES_537.02")
        val cue = folder.newFile("disc.cue")
        cue.writeText("FILE missing.bin BINARY\nFILE ${file.name} BINARY")
        assertEquals(null, Ps2DiscInspector.loadedIdentity(listOf(cue, file)))
        cue.writeText("FILE ${file.name} BINARY")
        assertEquals("SLES-53702_6BA2F6B9", Ps2DiscInspector.loadedIdentity(listOf(cue, file))?.releaseKey)
    }

    private fun disc(
        bootKey: String,
        stride: Int,
        offset: Int,
        boot: String = "SLUS_123.45",
    ): File {
        val image = ByteArray(stride * 24)
        val pvd = 16 * stride + offset
        val root = 20 * stride + offset
        val config = 21 * stride + offset
        val data = "$bootKey = cdrom0:\\\\$boot;1\n".toByteArray()
        val fields = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN)
        image[pvd] = 1
        "CD001".toByteArray().copyInto(image, pvd + 1)
        fields.putInt(pvd + 158, 20)
        fields.putInt(pvd + 166, 2048)
        val name = "SYSTEM.CNF;1".toByteArray()
        image[root] = (33 + name.size).toByte()
        fields.putInt(root + 2, 21)
        fields.putInt(root + 10, data.size)
        image[root + 32] = name.size.toByte()
        name.copyInto(image, root + 33)
        data.copyInto(image, config)
        val executable = "$boot;1".toByteArray()
        val record = root + 33 + name.size
        image[record] = (33 + executable.size).toByte()
        fields.putInt(record + 2, 22)
        fields.putInt(record + 10, 2052)
        image[record + 32] = executable.size.toByte()
        executable.copyInto(image, record + 33)
        fields.putInt(22 * stride + offset, 0x464C457F)
        fields.putInt(23 * stride + offset, 0x6BA2F6B9 xor 0x464C457F)
        return folder.newFile().apply { writeBytes(image) }
    }
}
