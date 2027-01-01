package com.pheremsicario.apexrgs.lib.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TransferArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    private val groups = listOf("saves", "save-backups", "roms", "bios", "cards", "states", "settings")

    private fun roots(dir: File) = groups.associateWith { File(dir, it) }

    private fun export(): ByteArray {
        val roots = roots(tmp.newFolder())
        for ((name, dir) in roots) {
            File(dir, "nested").mkdirs()
            File(dir, "nested/data").writeText("saved $name")
        }
        val bytes = ByteArrayOutputStream()
        val writer = TransferArchive(roots)
        val result = writer.write(bytes)
        assertEquals(result, writer.verify(bytes.toByteArray().inputStream()))
        return bytes.toByteArray()
    }

    @Test
    fun roundTripKeepsExistingDataAndSupportsRepeatRestore() {
        val bytes = export()
        val roots = roots(tmp.newFolder())
        val save = File(roots.getValue("saves"), "nested/data")
        save.parentFile!!.mkdirs()
        save.writeText("newer")
        val archive = TransferArchive(roots)
        assertEquals(1, archive.restore(bytes.inputStream()).skipped)
        assertEquals("newer", save.readText())
        for (key in groups.drop(1)) assertEquals("saved $key", File(roots.getValue(key), "nested/data").readText())
        assertEquals(groups.size, archive.restore(bytes.inputStream()).skipped)
    }

    @Test
    fun missingFooterAndCancellationNeverPublishPartialSaves() {
        val destination = tmp.newFolder()
        val bytes = export()
        val cut = bytes.toString(Charsets.ISO_8859_1).indexOf("ApexRGS-complete") - 30
        assertThrows(
            Exception::class.java,
        ) { TransferArchive(roots(destination)).restore(bytes.copyOf(cut).inputStream()) }
        val cancelled = TransferArchive(roots(destination)) { if (it > 18) error("cancel") }
        assertThrows(IllegalStateException::class.java) { cancelled.restore(bytes.inputStream()) }
        assertEquals(0, destination.listFiles()!!.size)
    }

    @Test
    fun refusesEscapesUnknownRootsAndInvalidDigests() {
        for (path in listOf("saves/../../escape", "saves//foo", "cores/bad.so", "saves/good.srm")) {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use {
                it.putNextEntry(ZipEntry("ApexRGS-v1/$path"))
                it.write(1)
                it.putNextEntry(ZipEntry("ApexRGS-complete.sha256"))
                it.write(ByteArray(64))
            }
            val dest = tmp.newFolder()
            assertThrows(IllegalArgumentException::class.java) {
                TransferArchive(roots(dest)).restore(bytes.toByteArray().inputStream())
            }
            assertFalse(File(tmp.root, "escape").exists())
            assertEquals(0, dest.listFiles()!!.size)
        }
    }

    @Test
    fun dataOnlyLeavesImportedRomsOut() {
        val source = roots(tmp.newFolder())
        for (dir in source.values) {
            dir.mkdirs()
            File(dir, "file").writeText("content")
        }
        val sink = ByteArrayOutputStream()
        TransferArchive(source - "roms").write(sink)
        val dest = roots(tmp.newFolder())
        TransferArchive(dest).restore(sink.toByteArray().inputStream())
        assertFalse(dest.getValue("roms").exists())
        assertEquals("content", File(dest.getValue("saves"), "file").readText())
    }

    @Test
    fun fullBackupRestoresSavesFirstThenOnlyMissingGames() {
        val data = export()
        val targets = roots(tmp.newFolder())
        val archive = TransferArchive(targets)
        val first = archive.restore(data.inputStream(), includeGames = false)
        assertEquals(1, first.omittedGames)
        assertFalse(targets.getValue("roms").exists())
        val save = File(targets.getValue("saves"), "nested/data")
        assertEquals("saved saves", save.readText())
        save.writeText("further progress")
        val next = archive.restore(data.inputStream())
        assertEquals(groups.size - 1, next.skipped)
        assertEquals("further progress", save.readText())
        assertEquals("saved roms", File(targets.getValue("roms"), "nested/data").readText())
        archive.availableBytes = { error("Existing files must not consume staging space") }
        assertEquals(groups.size, archive.restore(data.inputStream()).skipped)
    }

    @Test
    fun insufficientSpaceDuringGameExtractionLeavesNoPartialFiles() {
        val data = export()
        val dir = tmp.newFolder()
        val archive = TransferArchive(roots(dir))
        archive.availableBytes = { if (archive.step == "Unpacking roms") 0L else Long.MAX_VALUE }
        assertThrows(TransferArchive.NoSpace::class.java) { archive.restore(data.inputStream()) }
        assertEquals("Unpacking roms", archive.step)
        assertEquals(0, dir.listFiles()!!.size)
        assertEquals(1, archive.restore(data.inputStream(), includeGames = false).omittedGames)
    }

    @Test
    fun omittedGamesAreStillCoveredByVerification() {
        val archive = TransferArchive(roots(tmp.newFolder()))
        val bytes = export()
        val footer = bytes.toString(Charsets.ISO_8859_1).indexOf("ApexRGS-complete")
        assertThrows(Exception::class.java) {
            archive.restore(bytes.copyOf(footer - 30).inputStream(), includeGames = false)
        }
    }
}
