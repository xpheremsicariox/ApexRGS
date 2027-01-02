package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemID
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FirmwareBundleTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val files = listOf("lynx".toByteArray(), "sega".toByteArray(), "unknown".toByteArray())
    private val catalog =
        listOf(SystemID.LYNX, SystemID.SEGACD).mapIndexed { i, id ->
            Bios("known$i.bin", MessageDigest.getInstance("MD5").digest(files[i]).toHexString(), "Test", id)
        }

    private fun zip(count: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        ZipOutputStream(stream).use { zip ->
            repeat(count) { i ->
                zip.putNextEntry(ZipEntry("folder/random$i"))
                zip.write(files.getOrElse(i) { byteArrayOf(0) })
                zip.closeEntry()
            }
        }
        return stream.toByteArray()
    }

    @Test
    fun mixedArchivesAndLooseFilesUseCatalogDestinationsOnly() {
        val seven = temp.newFile("test.7z")
        SevenZOutputFile(seven).use { archive ->
            files.forEachIndexed { index, bytes ->
                archive.putArchiveEntry(SevenZArchiveEntry().apply { name = "folder/name$index" })
                archive.write(bytes)
                archive.closeArchiveEntry()
            }
        }
        for (bytes in listOf(zip(3), seven.readBytes())) {
            val root = temp.newFolder()
            assertTrue(importFirmwareBundle(root, catalog, bytes.inputStream(), true))
            catalog.forEach { assertTrue(firmwareMatches(File(root, it.libretroFileName), it)) }
            assertFalse(File(root, "folder").exists())
            assertFalse(root.listFiles()!!.any { it.extension == "7z" })
        }
        val scan = temp.newFolder()
        assertTrue(importFirmwareBundle(scan, catalog.take(1), zip(3).inputStream(), false))
        assertFalse(File(scan, "known1.bin").exists())
        assertTrue(importFirmwareBundle(scan, catalog, files[1].inputStream(), true))
        assertFalse(importFirmwareBundle(scan, catalog, files[2].inputStream(), true))
    }

    @Test
    fun reportCountsKeptRemovedAndBlocked() {
        val stream = ByteArrayOutputStream()
        ZipOutputStream(stream).use { zip ->
            fun entry(
                name: String,
                bytes: ByteArray,
            ) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry("folder/known.bin", files[0])
            entry("evil.exe", files[1])
            entry("../escape.bin", files[1])
            entry("Readme.txt", files[2])
            entry("big.bin", ByteArray(MAX_FIRMWARE_BYTES + 1))
        }
        val root = temp.newFolder()
        val progress = mutableListOf<Long>()
        val report =
            importFirmwareBundleReport(
                root,
                catalog,
                stream.toByteArray().inputStream(),
                true,
                onProgress = { progress += it },
            )
        assertEquals(listOf("folder/known.bin"), report.kept)
        assertEquals(listOf("Readme.txt", "big.bin"), report.removedUnnecessary)
        assertEquals(listOf("evil.exe", "../escape.bin"), report.blockedHarmful)
        assertTrue(firmwareMatches(File(root, catalog[0].libretroFileName), catalog[0]))
        assertFalse(File(root, catalog[1].libretroFileName).exists())
        assertFalse(File(temp.root, "escape.bin").exists())
        assertTrue(progress.isNotEmpty() && progress == progress.sorted())
        // A bundle with only blocked entries accepts nothing.
        val blockedOnly = temp.newFolder()
        assertFalse(
            importFirmwareBundle(
                blockedOnly,
                catalog,
                zipOf("../known.bin" to files[0]).inputStream(),
                true,
            ),
        )
        assertTrue(blockedOnly.listFiles()!!.isEmpty())
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val stream = ByteArrayOutputStream()
        ZipOutputStream(stream).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return stream.toByteArray()
    }

    @Test
    fun cancellingDuringSevenZipCopyStopsImport() {
        val archive = temp.newFile("big.7z")
        SevenZOutputFile(archive).use {
            it.setContentCompression(org.apache.commons.compress.archivers.sevenz.SevenZMethod.COPY)
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "random.bin" })
            it.write(kotlin.random.Random(4).nextBytes(256 * 1024))
            it.closeArchiveEntry()
        }
        val root = temp.newFolder()
        var checks = 0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            importFirmwareBundleReport(
                root,
                catalog,
                archive.inputStream(),
                true,
                checkActive = {
                    if (++checks > 1) throw java.util.concurrent.CancellationException()
                },
            )
        }
        assertTrue(root.listFiles()!!.isEmpty())
    }

    @Test
    fun limitsEntriesAndRefusesUnrecognizedArchives() {
        val root = temp.newFolder()
        assertFalse(importFirmwareBundle(root, emptyList(), zip(3).inputStream(), true))
        assertThrows(IllegalArgumentException::class.java) {
            importFirmwareBundle(root, emptyList(), zip(257).inputStream(), true)
        }
        assertTrue(root.listFiles()!!.isEmpty())
    }
}
