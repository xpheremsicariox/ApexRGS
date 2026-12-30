package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Ps2EngineTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val payload = "test engine".toByteArray()
    private val hash = MessageDigest.getInstance("SHA-256").digest(payload).toHexString()
    private val target by lazy { folder.root.resolve("ps2/core.so") }
    private val engine by lazy { VerifiedEngine(target, "core.so", setOf(EngineBuild(payload.size.toLong(), hash))) }

    private fun archive(
        bytes: ByteArray = payload,
        name: String = "core.so",
        extra: Boolean = false,
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        ZipOutputStream(stream).use { zip ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
            if (extra) zip.putNextEntry(ZipEntry("second.so"))
        }
        return stream.toByteArray()
    }

    @Test
    fun releaseArchiveInstallsAndPassesLaunchVerification() {
        val path = System.getenv("APEXRGS_PS2_ZIP")
        assumeTrue("Set APEXRGS_PS2_ZIP to test a real Libretro download", !path.isNullOrBlank())
        var progress = 0
        File(requireNotNull(path)).inputStream().use { input ->
            Ps2Engine(folder.root).install(input) { progress = it }
        }
        assertEquals(100, progress)
        assertEquals(folder.root.resolve("ps2/libarmsx2_libretro_android.so"), Ps2Engine(folder.root).verifiedFile())
    }

    @Test
    fun importsVerifiedLibraryOrZipButRejectsModifiedLibrariesAndRawDownloads() {
        val elf = byteArrayOf(0x7f, 0x45, 0x4c, 0x46) + payload
        val checksum = MessageDigest.getInstance("SHA-256").digest(elf).toHexString()
        val importer = VerifiedEngine(target, "core.so", setOf(EngineBuild(elf.size.toLong(), checksum)))
        for (data in listOf(elf, archive(elf))) {
            importer.importFile(data.inputStream()) {}
            assertEquals(target, importer.verifiedFile())
        }
        for (invalid in listOf(
            elf + 0,
            elf.copyOf(8),
            elf.copyOf().apply { this[5] = 0 },
            archive(elf, extra = true),
        )) {
            assertThrows(Ps2Engine.WrongVersion::class.java) { importer.importFile(invalid.inputStream()) {} }
            assertEquals(target, importer.verifiedFile())
        }
        assertThrows(Ps2Engine.WrongVersion::class.java) { importer.install(elf.inputStream()) {} }
        assertEquals(listOf(target), folder.root.walk().filter { it.isFile }.toList())
    }

    @Test
    fun acceptsBothApprovedBuildsAndPreservesTheInstalledCopyOnMismatch() {
        val newer = "new engine build".toByteArray()
        val newHash = MessageDigest.getInstance("SHA-256").digest(newer).toHexString()
        val updated =
            VerifiedEngine(
                target,
                "core.so",
                setOf(EngineBuild(payload.size.toLong(), hash), EngineBuild(newer.size.toLong(), newHash)),
            )
        engine.install(archive().inputStream()) {}
        assertEquals(target, updated.verifiedFile())
        for (bytes in listOf(newer, payload)) {
            val progress = mutableListOf<Int>()
            updated.install(archive(bytes).inputStream()) { progress += it }
            assertEquals(100, progress.last())
            assertEquals(target, updated.verifiedFile())
            for (bad in listOf(bytes.reversedArray(), newer.copyOf(newer.size + 1))) {
                assertThrows(Ps2Engine.WrongVersion::class.java) {
                    updated.install(archive(bad).inputStream()) { assertTrue(it < 100) }
                }
                assertTrue(bytes.contentEquals(updated.verifiedFile()!!.readBytes()))
            }
        }
    }

    @Test
    fun installsOfflineRechecksAndRemovesOnlyTheEngine() {
        val bios = folder.newFile("bios.bin")
        assertNull(engine.verifiedFile())
        engine.install(archive().inputStream()) {}
        assertEquals(target, engine.verifiedFile())
        assertTrue(target.setWritable(true))
        target.writeBytes(payload.reversedArray())
        assertNull(engine.verifiedFile())
        assertTrue(engine.remove())
        assertTrue(bios.exists())
    }

    @Test
    fun rejectsUnexpectedFilesAndPreservesExistingEngineOnFailure() {
        engine.install(archive().inputStream()) {}
        for (zip in listOf(
            archive(payload.reversedArray()),
            archive(payload + 1.toByte()),
            archive(name = "../core.so"),
            archive(extra = true),
        )) {
            assertThrows(Ps2Engine.WrongVersion::class.java) { engine.install(zip.inputStream()) {} }
            assertEquals(target, engine.verifiedFile())
        }
        assertThrows(InterruptedException::class.java) {
            engine.install(archive().inputStream()) { throw InterruptedException() }
        }
        assertEquals(listOf(target), folder.root.walk().filter { it.isFile }.toList())
        assertEquals(target, engine.verifiedFile())
    }
}
