package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.storage.local.GameCache
import com.pheremsicario.apexrgs.lib.storage.local.RomSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import kotlin.io.path.createTempDirectory

class Ps2DiscTest {
    private val iso =
        listOf(File("src/test/resources/ps2"), File("apex-shared/src/test/resources/ps2")).first { it.isDirectory }
            .resolve("StarCatch.iso").readBytes()

    private fun compressed(zso: Boolean): ByteArray {
        val image = ByteBuffer.allocate(iso.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        val frames = iso.size / 2048
        image.put(if (zso) "ZISO".toByteArray() else "CISO".toByteArray())
        image.putInt(24).putLong(iso.size.toLong()).putInt(2048).putInt(1)
        image.position(24 + (frames + 1) * 4)
        val deflater = Deflater(1, true)
        try {
            repeat(frames) { frame ->
                image.putInt(24 + frame * 4, image.position())
                if (zso) {
                    // LZ4 literal-only sequence, length 15 + 7 * 255 + 248.
                    image.put(0xf0.toByte())
                    repeat(7) { image.put(0xff.toByte()) }
                    image.put(248.toByte())
                    image.put(iso, frame * 2048, 2048)
                } else {
                    deflater.reset()
                    deflater.setInput(iso, frame * 2048, 2048)
                    deflater.finish()
                    val block = ByteArray(4096)
                    image.put(block, 0, deflater.deflate(block))
                }
            }
        } finally {
            deflater.end()
        }
        image.putInt(24 + frames * 4, image.position())
        return image.array().copyOf(image.position())
    }

    @Test
    fun readsModeOneRawCueAndRejectsWrongSectorOffsetsAndTruncation() {
        val dir = createTempDirectory().toFile()
        try {
            val track = dir.resolve("game.bin")
            track.outputStream().use { out ->
                repeat(iso.size / 2048) {
                    out.write(ByteArray(16).apply { this[15] = 1 })
                    out.write(iso, it * 2048, 2048)
                    out.write(ByteArray(288))
                }
            }
            val cue = dir.resolve("game.cue")
            val sheet = "FILE \"game.bin\" BINARY\n TRACK 01 MODE1/2352\n INDEX 01 00:00:00"
            val files = listOf(cue, track)
            cue.writeText(sheet)
            assertEquals("STAR CATCH ISO", Ps2Disc.prepare(files).disc.title)
            cue.writeText(sheet.replace("MODE1", "MODE2"))
            assertTrue(runCatching { Ps2Disc.prepare(files) }.exceptionOrNull() is Ps2Iso.Invalid)
            cue.writeText(sheet)
            track.appendBytes(byteArrayOf(0))
            assertTrue(runCatching { Ps2Disc.prepare(files) }.exceptionOrNull() is Ps2Iso.Invalid)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun launchesFullImagesAndRejectsInvalidIndexes() {
        val dir = createTempDirectory().toFile()
        try {
            for (extension in listOf("iso", "cso", "ciso", "zso")) {
                val image = dir.resolve("test.$extension")
                val bytes = if (extension == "iso") iso else compressed(extension == "zso")
                image.writeBytes(bytes)
                val boot = Ps2Disc.prepare(listOf(image))
                assertEquals(image, boot.file)
                assertEquals("STAR CATCH ISO", boot.disc.title)
                if (extension == "iso") continue
                bytes.fill(0, 24 + 16 * 4, 24 + 17 * 4)
                image.writeBytes(bytes)
                assertTrue(runCatching { Ps2Disc.prepare(listOf(image)) }.exceptionOrNull() is Ps2Iso.Invalid)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cisoUsesTheVerifiedImageFormatAtScanAndLaunch() {
        val dir = createTempDirectory().toFile()
        try {
            val cache = GameCache(dir.resolve("cache"))
            val file = dir.resolve("test.CISO")
            for ((suffix, bytes) in listOf("iso" to iso, "cso" to compressed(false), "zso" to compressed(true))) {
                file.writeBytes(bytes)
                val source = RomSource(file.path, file.name, file.length(), file.lastModified())
                val scan = Ps2Iso.inspect(file.inputStream(), "CISO", checksum = true)
                val boot = Ps2Disc.prepare(cache.preparePs2Ciso(source) { file.inputStream() })
                assertEquals("test.$suffix", boot.file.name)
                assertEquals("STAR CATCH ISO", scan.title)
                assertEquals(scan, boot.disc)
                assertTrue(file.readBytes().contentEquals(bytes))
            }
            val ps1 = iso.copyOf().apply { "BOOT ".toByteArray().copyInto(this, 22 * 2048) }
            file.writeBytes(ps1)
            assertThrows(Ps2Iso.Invalid::class.java) { Ps2Iso.inspect(file.inputStream(), "ciso") }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun reportsTheDetectedCisoVariantInsteadOfGuessingFromTheGameTitle() {
        val dir = createTempDirectory().toFile()
        try {
            val file = dir.resolve("test.ciso")

            fun reason(bytes: ByteArray): String {
                file.writeBytes(bytes)
                return assertThrows(Ps2Iso.Invalid::class.java) {
                    Ps2Iso.inspect(file.inputStream(), "ciso")
                }.message.orEmpty()
            }
            val sparse = ByteBuffer.allocate(0x8020).order(ByteOrder.LITTLE_ENDIAN)
            sparse.put("CISO".toByteArray()).putInt(2 shl 20).put(1)
            assertTrue("GameCube" !in reason(sparse.array()))
            sparse.order(ByteOrder.BIG_ENDIAN).putInt(0x801c, 0xC2339F3D.toInt())
            assertTrue("GameCube" in reason(sparse.array()))
            sparse.putInt(0x801c, 0).putInt(0x8018, 0x5D1C9EA3)
            assertTrue("Wii" in reason(sparse.array()))
            assertTrue("CSO v2" in reason(compressed(false).apply { this[20] = 2 }))
            assertTrue("7z" in reason(byteArrayOf(0x37, 0x7a, -68, -81, 0x27, 0x1c) + ByteArray(32)))
            assertTrue("Incomplete" in reason(byteArrayOf(1)))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cueLaunchesOnlyItsVerifiedSibling() {
        val dir = createTempDirectory().toFile()
        try {
            val track = dir.resolve("track 1.bin")
            track.outputStream().use { out ->
                repeat(iso.size / 2048) {
                    out.write(ByteArray(24))
                    out.write(iso, it * 2048, 2048)
                    out.write(ByteArray(280))
                }
            }
            val cue = dir.resolve("game.cue")
            cue.writeText("FILE \"Track 1.BIN\" BINARY\n TRACK 01 MODE2/2352\n INDEX 01 00:00:00")
            assertEquals(track, Ps2Disc.prepare(listOf(cue, track)).file)
            assertTrue(runCatching { Ps2Disc.prepare(listOf(cue)) }.exceptionOrNull() is Ps2Iso.Invalid)
            cue.appendText("\n TRACK 02 AUDIO")
            assertTrue(runCatching { Ps2Disc.prepare(listOf(cue, track)) }.exceptionOrNull() is Ps2Iso.Invalid)
        } finally {
            dir.deleteRecursively()
        }
    }
}
