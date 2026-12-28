package com.pheremsicario.apexrgs.lib.storage.local

import com.pheremsicario.apexrgs.lib.library.Ps2Disc
import com.pheremsicario.apexrgs.lib.library.Ps2Iso
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Ps2SevenZipTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val iso =
        listOf(File("src/test/resources/ps2"), File("apex-shared/src/test/resources/ps2")).first { it.isDirectory }
            .resolve("StarCatch.iso").readBytes()
    private val cache by lazy { folder.root.resolve("cache") }
    private val reader by lazy { Ps2SevenZip(cache) }
    private val file by lazy { folder.newFile("disc.7Z") }

    private fun archive(vararg entries: Pair<String, ByteArray>) {
        SevenZOutputFile(file).use { output ->
            for ((path, bytes) in entries) {
                output.putArchiveEntry(SevenZArchiveEntry().apply { name = path })
                output.write(bytes)
                output.closeArchiveEntry()
            }
        }
    }

    private fun scan() = reader.inspect(file.path) { file.inputStream() }

    private fun prepare() = reader.prepare(file.path) { file.inputStream() }

    @Test
    fun scansIsoWithoutCachingAndExtractsOnlyTheDiscOnLaunch() {
        archive("readme.txt" to byteArrayOf(1), "set/Disc.ISO" to iso)
        assertEquals("STAR CATCH ISO", scan().title)
        assertFalse(cache.exists())
        val disc = Ps2Disc.prepare(prepare()).file
        assertEquals("Disc.ISO", disc.name)
        assertArrayEquals(iso, disc.readBytes())
        assertEquals(listOf(disc), cache.walk().filter { it.isFile }.toList())
        assertEquals(disc, prepare().single())
        archive("set/Disc.ISO" to iso.copyOf().apply { fill(0, 22 * 2048, 23 * 2048) })
        assertThrows(Ps2Iso.Invalid::class.java) { Ps2Disc.prepare(prepare()) }
    }

    @Test
    fun keepsCueAndMatchingBinaryTogetherInEitherOrder() {
        val cue = "FILE \"DISC.BIN\" BINARY\nTRACK 01 MODE1/2048\nINDEX 01 00:00:00".toByteArray()
        val entries = listOf("set/disc.bin" to iso, "set/disc.cue" to cue)
        for (pair in listOf(entries, entries.reversed())) {
            archive(*pair.toTypedArray())
            assertEquals("STAR CATCH ISO", scan().title)
            assertEquals("disc.bin", Ps2Disc.prepare(prepare()).file.name)
            cache.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonPs2ImagesAmbiguousArchivesAndUnsafePaths() {
        val ps1 = iso.copyOf().apply { "BOOT ".toByteArray().copyInto(this, 22 * 2048) }
        for (entries in listOf(
            listOf("ps1.iso" to ps1),
            listOf("a.iso" to iso, "b.iso" to iso),
            listOf("../escape.iso" to iso),
            listOf("disc.cue" to byteArrayOf(1)),
            listOf("disc.bin" to iso),
            listOf("disc.zip" to iso),
        )) {
            archive(*entries.toTypedArray())
            assertThrows(Ps2Iso.Invalid::class.java) { scan() }
        }
        file.writeText("broken archive")
        assertThrows(Ps2Iso.Invalid::class.java) { scan() }
        assertFalse(cache.exists())
    }
}
