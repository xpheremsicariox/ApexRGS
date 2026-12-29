package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory

class Ps2IsoTest {
    private val examples =
        listOf(File("src/test/resources/ps2"), File("apex-shared/src/test/resources/ps2")).first {
            it.isDirectory
        }
    private val disc = File(examples, "StarCatch.iso")

    private fun withImage(
        bytes: ByteArray,
        check: (File) -> Unit,
    ) {
        val folder = createTempDirectory("ps2-iso-").toFile()
        try {
            val image = File(folder, "test.iso")
            image.writeBytes(bytes)
            check(image)
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun changedConfig(line: String): ByteArray {
        val data = disc.readBytes()
        data.fill(0, 22 * 2048, 23 * 2048)
        line.toByteArray().copyInto(data, 22 * 2048)
        return data
    }

    private fun reject(data: ByteArray) {
        withImage(data) { file ->
            val failure = runCatching { Ps2Disc.prepare(listOf(file)) }.exceptionOrNull()
            assertTrue(failure is Ps2Iso.Invalid)
            assertEquals(listOf("test.iso"), file.parentFile!!.list()!!.toList())
        }
    }

    @Test
    fun acceptsBootPathVariantsAndFallsBackToFilenameForGenericLabels() {
        for (path in listOf("GAME/STAR.ELF", """\\GAME\STAR.ELF""", "/GAME/STAR.ELF")) {
            val data = changedConfig("\uFEFFBOOT2 = cdrom0:$path;1\r\n")
            for (label in listOf("PLAYSTATION 2", "PS2_DVD", "SLUS_123.45", "NO_NAME")) {
                label.padEnd(32).toByteArray().copyInto(data, 16 * 2048 + 40)
                withImage(data) { assertNull(Ps2Iso.inspect(it.inputStream()).title) }
            }
        }
        reject(changedConfig("BOOT2=cdrom0:../GAME/STAR.ELF;1"))
        reject(changedConfig("BOOT2=cdrom0:GAME/STAR.ELF;1\nBOOT2=cdrom0:GAME/STAR.ELF;1"))
    }

    @Test
    fun followsBoot2IntoSubdirectoryAndPassesTheWholeDisc() {
        val original = disc.readBytes()
        withImage(original) { file ->
            val info = Ps2Iso.inspect(file.inputStream())
            assertEquals("STAR CATCH ISO", info.title)
            assertNull(info.serial)
            assertNull(info.region)
            val boot = Ps2Disc.prepare(listOf(file))
            assertEquals(info.copy(crc = "3D2284C8"), boot.disc)
            assertEquals(boot.disc.crc, Ps2CheatDiscInspector.identify(file.inputStream(), "iso"))
            assertEquals(file, boot.file)
            assertTrue(file.readBytes().contentEquals(original))
            assertEquals(1, file.parentFile!!.list()!!.size)
        }
    }

    @Test
    fun bootAndVolumeParsingAreCaseInsensitive() {
        val data = changedConfig(" boot2 = CDROM0:/game/star.elf;1")
        data.fill(32, 16 * 2048 + 40, 16 * 2048 + 72)
        withImage(data) { assertNull(Ps2Iso.inspect(it.inputStream()).title) }
        assertEquals("SLUS-12345", Ps2Iso.serialFrom("slus_123.45"))
        assertEquals("North America", Ps2Iso.regionOf("SLUS-12345"))
        assertEquals("Europe", Ps2Iso.regionOf("SCES-12345"))
        assertEquals("Japan", Ps2Iso.regionOf("SLPM-12345"))
        assertNull(Ps2Iso.regionOf("DEMO-00000"))
    }

    @Test
    fun derivesSerialAndRegionFromTheResolvedFile() {
        val data = changedConfig("BOOT2=cdrom0:/GAME/SLUS_123.45;1")
        val entry = 21 * 2048 + 68
        val name = "SLUS_123.45;1".toByteArray()
        data[entry] = (33 + name.size).toByte()
        data[entry + 32] = name.size.toByte()
        name.copyInto(data, entry + 33)
        withImage(data) { file ->
            val info = Ps2Iso.inspect(file.inputStream())
            assertEquals("SLUS-12345", info.serial)
            assertEquals("North America", info.region)
            assertTrue(info.diagnostic.contains("SLUS-12345"))
        }
    }

    @Test
    fun rejectsPs1MissingOrAmbiguousBootAndUnsafePaths() {
        for (line in listOf(
            "BOOT = cdrom:/GAME/STAR.ELF;1",
            "BOOT2=cdrom0:/../STAR.ELF",
            "BOOT2=cdrom0:/NOFILE.ELF",
            "BOOT2=host:/GAME/STAR.ELF",
            "BOOT2=cdrom0:/GAME/STAR.ELF;2",
            "BOOT2=cdrom0:/GAME/STAR.ELF\nBOOT2=X",
        )) {
            reject(changedConfig(line))
        }
        reject(disc.readBytes().apply { this[23 * 2048 + 38] = 0 })
    }

    @Test
    fun rejectsTruncatedAndOutOfBoundsDiscsWithoutStagingFiles() {
        reject(disc.readBytes().copyOf(512))
        reject(disc.readBytes().copyOf(24 * 2048))
        reject(disc.readBytes().apply { this[16 * 2048 + 1] = 0 })
        reject(disc.readBytes().apply { this[20 * 2048] = 2 })
        reject(
            disc.readBytes().apply {
                ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).putInt(16 * 2048 + 158, -1)
            },
        )
    }
}
