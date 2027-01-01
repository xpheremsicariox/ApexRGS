package com.pheremsicario.apexrgs.lib.core

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // Official Android buildbot proof for d248e5ad. This contains no library or private key.
    private val signature =
        (
            "5241435349473031d28989b6af403a92000000006b35f11c9474f2db834dee030c18606536d118a5" +
                "1e9adc5d99a18c84350027fb42fc5c7e1a61726d7378325f6c6962726574726f5f616e64726f6964" +
                "2e736f00768fece7af1bd97a8d7cfec76938e6d40ed09902f69a810254057210be68cb44d105a150" +
                "f03d45820d9674793995752c4d08cb5051f2556d183f74b142d3ae"
        ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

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
        val loader = Ps2Engine(folder.root)
        assertEquals(folder.root.resolve("ps2/libarmsx2_libretro_android.so"), loader.verifiedFile())
        assertTrue(!loader.status().installed.isNullOrBlank())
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
    fun checksRealLibretroProofAndRejectsAlteredFields() {
        val proof = LibretroSignature.read(signature.inputStream())
        assertEquals(1798697244L, proof.timestamp)
        assertEquals("9474f2db834dee030c18606536d118a51e9adc5d99a18c84350027fb42fc5c7e", proof.sha256)
        for (offset in listOf(0, 8, 23, 24, 56, 57, 83, 146)) {
            val bad = signature.clone().apply { this[offset] = (this[offset].toInt() xor 1).toByte() }
            assertThrows(Ps2Engine.WrongVersion::class.java) { LibretroSignature.read(bad.inputStream()) }
        }
        for (bad in listOf(signature + 1, signature.copyOf(146))) {
            assertThrows(Ps2Engine.WrongVersion::class.java) { LibretroSignature.read(bad.inputStream()) }
        }
        val installer = VerifiedEngine(target, ARMSX2_CORE, setOf(EngineBuild(payload.size.toLong(), hash)))
        installer.install(archive(name = ARMSX2_CORE).inputStream()) {}
        assertThrows(Ps2Engine.WrongVersion::class.java) {
            installer.updateSigned(proof, {}) { accept -> accept(archive(name = ARMSX2_CORE).inputStream()) }
        }
        assertTrue(target.readBytes().contentEquals(payload))
    }

    @Test
    fun signedNightlyOutsideTheApkListInstallsAndVerifiesOffline() {
        val path = System.getenv("APEXRGS_SIGNED_PS2_ZIP")
        assumeTrue(!path.isNullOrBlank())
        val file = File(requireNotNull(path))
        val record = System.getenv("APEXRGS_PS2_SIG")?.let { File(it).readBytes() } ?: signature
        val proof = LibretroSignature.read(record.inputStream())

        fun loader() = VerifiedEngine(target, ARMSX2_CORE, setOf(EngineBuild(payload.size.toLong(), hash)))
        val installer = loader()
        assertTrue(installer.updateSigned(proof, {}) { file.inputStream().use(it) })
        assertEquals(proof.sha256, loader().verifiedBuild()?.sha256)
        assertFalse(loader().updateSigned(proof, {}) { error("Should not download an unchanged core") })
        val saved = File(target.parentFile, "${proof.sha256}.sig")
        saved.writeBytes(record.copyOf(146))
        assertNull(loader().verifiedFile())
        saved.writeBytes(record)
        assertEquals(target, loader().verifiedFile())
        assertTrue(target.setWritable(true))
        target.appendBytes(byteArrayOf(0))
        assertNull(loader().verifiedFile())
        assertTrue(loader().remove())
        assertFalse(saved.exists())
    }

    @Test
    fun matchingSignedUpdateDoesNotReplaceAnotherCoreOrAcceptExtraFiles() {
        val proof = LibretroSignature.read(signature.inputStream())
        assertThrows(Ps2Engine.WrongVersion::class.java) {
            engine.updateSigned(proof, {}) { error("Wrong core must be rejected before download") }
        }
        val installer = VerifiedEngine(target, ARMSX2_CORE, setOf(EngineBuild(payload.size.toLong(), hash)))
        installer.install(archive(name = ARMSX2_CORE).inputStream()) {}
        for (zip in listOf(archive(name = ARMSX2_CORE, extra = true), archive(name = "../$ARMSX2_CORE"))) {
            assertThrows(Ps2Engine.WrongVersion::class.java) {
                installer.updateSigned(proof, {}) { accept -> accept(zip.inputStream()) }
            }
        }
        assertTrue(target.readBytes().contentEquals(payload))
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
