package com.pheremsicario.apexrgs.lib.library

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
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RomImportTest {
    @Test
    fun everySystemAcceptsItsOwnRomExtensions() {
        for (system in GameSystem.all()) {
            val allowed = RomImport.allowedExtensions(system)
            assertTrue(system.id.name, allowed.isNotEmpty())
            for (extension in system.supportedExtensions + system.uniqueExtensions) {
                assertTrue(
                    "${system.id} .$extension",
                    RomImport.isAllowed(system, "Game.$extension"),
                )
            }
        }
    }

    @Test
    fun wrongSystemExtensionIsRejected() {
        val lynx = GameSystem.findById("lynx")
        assertTrue(RomImport.isAllowed(lynx, "Game.lnx"))
        assertFalse(RomImport.isAllowed(lynx, "Game.nes"))
        assertFalse(RomImport.isAllowed(lynx, "lynxboot.img"))
        assertFalse(RomImport.isAllowed(lynx, "noextension"))
        val nes = GameSystem.findById("nes")
        assertFalse(RomImport.isAllowed(nes, "Game.lnx"))
        // Disc companions travel with their cue sheet.
        val segacd = GameSystem.findById("scd")
        assertTrue(RomImport.isAllowed(segacd, "Game.cue"))
        assertTrue(RomImport.isAllowed(segacd, "Game.bin"))
        for (system in GameSystem.all()) {
            assertTrue(RomImport.isAllowed(system, "Game.7Z"))
            assertTrue(RomImport.isAllowed(system, "Game.ZIP"))
        }
    }

    @get:Rule
    val temp = TemporaryFolder()
    private val app by lazy { temp.newFolder("app") }

    private fun batch(system: String) = RomImportBatch(GameSystem.findById(system), app)

    private fun zip(vararg paths: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { output ->
            for (path in paths) {
                output.putNextEntry(ZipEntry(path))
                output.write("image".toByteArray())
                output.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test
    fun familiesIncludeEveryConsoleAndKeepSegaSeparate() {
        assertEquals(RomFamily.NINTENDO, RomFamily.forSystem(SystemID.N64))
        assertEquals(RomFamily.NINTENDO, RomFamily.forSystem(SystemID.GAMECUBE))
        assertEquals(RomFamily.OTHER, RomFamily.forSystem(SystemID.DREAMCAST))
        val systems = GameSystem.all().groupBy { RomFamily.forSystem(it.id) }
        assertEquals(7, systems.getValue(RomFamily.NINTENDO).size)
        assertEquals(3, systems.getValue(RomFamily.PLAYSTATION).size)
        assertEquals(
            SystemID.entries.toSet(),
            systems.values
                .flatten()
                .map { it.id }
                .toSet(),
        )
    }

    @Test
    fun importedFilesStayInAppAndWrongExtensionsAreRejected() {
        val game = File(temp.newFolder("XGames"), "Game.iso").apply { writeText("original") }
        batch("psp").use {
            assertThrows(IllegalArgumentException::class.java) { it.add("Wrong.nes", "wrong".byteInputStream()) }
            game.inputStream().use { stream -> it.add("../Game.iso", stream) }
            it.install()
        }
        val imported = File(app, "psp/Game.iso")
        assertEquals("original", imported.readText())
        assertEquals("original", game.readText())
        assertEquals(listOf("psp"), app.list()?.toList())
        assertTrue(RomImport.ownsFile(app, imported))
        assertFalse(RomImport.ownsFile(app, game))
        assertFalse(RomImport.ownsFile(app, File(app, "../app-other/Game.iso")))
    }

    @Test
    fun replacementNeedsApprovalAndNeverMakesNumberedCopies() {
        val installed = File(app, "n64/Test.z64")
        batch("n64").use {
            it.add("Test.z64", "first".byteInputStream())
            it.install()
        }
        batch("n64").use {
            it.add("Test.z64", "second".byteInputStream())
            assertEquals(listOf("Test.z64"), it.conflicts)
            assertThrows(IllegalArgumentException::class.java) { it.install() }
        }
        assertEquals("first", installed.readText())
        batch("n64").use {
            it.add("Test.z64", "second".byteInputStream())
            it.install(setOf("Test.z64"))
        }
        assertEquals("second", installed.readText())
        assertEquals(listOf("Test.z64"), installed.parentFile.list()?.toList())
    }

    @Test
    fun archivedCartridgesExtractAndArcadeSetsStayTogether() {
        val archive = temp.newFile("multi.7z")
        SevenZOutputFile(archive).use {
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "games/Seven.nes" })
            it.write("game".toByteArray())
            it.closeArchiveEntry()
        }
        batch("nes").use { batch ->
            batch.add("game.zip", zip("games/Zip.nes").inputStream())
            archive.inputStream().use { batch.add("game.7z", it) }
            batch.install()
        }
        assertEquals("game", File(app, "nes/Seven.nes").readText())
        assertEquals("image", File(app, "nes/Zip.nes").readText())
        val original = zip("part.bin")
        batch("fbneo").use { batch ->
            batch.add("set.zip", original.inputStream())
            archive.inputStream().use { batch.add("other.7z", it) }
            batch.install()
        }
        assertTrue(original.contentEquals(File(app, "fbneo/set.zip").readBytes()))
        java.util.zip.ZipFile(File(app, "fbneo/other.zip")).use {
            assertEquals("game", it.getInputStream(it.getEntry("games/Seven.nes")).reader().readText())
        }
    }

    @Test
    fun zipAndSevenZipExtractForAllPlayStationSystems() {
        val archive = temp.newFile("demo.7z")
        SevenZOutputFile(archive).use {
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "game/Seven.iso" })
            it.write("seven".toByteArray())
            it.closeArchiveEntry()
        }
        for (folder in listOf("ps1", "ps2", "psp")) {
            val system =
                when (folder) {
                    "ps1" -> "psx"
                    "ps2" -> "ps2_disc"
                    else -> "psp"
                }
            batch(system).use { batch ->
                batch.add("game.ZIP", zip("Readme.txt", "game/Zip.iso").inputStream())
                archive.inputStream().use { batch.add("demo.7Z", it) }
                batch.install()
            }
            assertEquals("image", File(app, "$folder/Zip.iso").readText())
            assertEquals("seven", File(app, "$folder/Seven.iso").readText())
            assertEquals(2, File(app, folder).listFiles()!!.size)
        }
    }

    @Test
    fun singleLargeArchiveReportsProgressBeforeItFinishes() {
        val image = ByteArray(4 * 1024 * 1024) { it.toByte() }
        val zip = temp.newFile("Disc.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("folder/Game.iso"))
            it.write(image)
            it.closeEntry()
        }
        val seven = temp.newFile("Disc.7z")
        SevenZOutputFile(seven).use {
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "folder/Readme.txt" })
            it.write(1)
            it.closeArchiveEntry()
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "folder/Game.iso" })
            it.write(image)
            it.closeArchiveEntry()
        }
        for ((index, archive) in listOf(zip, seven, seven).withIndex()) {
            val direct = index == 1
            val updates = mutableListOf<RomImportBatch.Progress>()
            val root = temp.newFolder("import$index")
            RomImportBatch(GameSystem.findById("psp"), root, onProgress = { update ->
                updates += update
                if (update.bytes > 0 && update.phase == RomImportBatch.Phase.EXTRACTING_7Z) {
                    assertEquals(!direct, root.walk().any { it.extension == "7z" })
                }
            }).use { batch ->
                archive.inputStream().use { batch.add(archive.name, it, if (direct) archive.length() else null) }
                batch.install()
            }
            val expected = if (index == 0) RomImportBatch.Phase.EXTRACTING_ZIP else RomImportBatch.Phase.EXTRACTING_7Z
            val extracted = updates.filter { it.phase == expected }
            assertTrue(extracted.any { it.bytes in 1L until image.size.toLong() })
            assertTrue(extracted.zipWithNext().all { (a, b) -> a.bytes < b.bytes })
            assertEquals(if (index == 0) image.size.toLong() else image.size + 1L, extracted.last().bytes)
            if (index > 0) assertEquals(image.size + 1L, extracted.last().total)
            assertTrue(image.contentEquals(File(root, "psp/Game.iso").readBytes()))
            assertEquals(listOf("Game.iso"), File(root, "psp").list()?.toList())
        }
    }

    @Test
    fun cancellingDuringCopyOrExtractionKeepsOriginalAndRemovesStaging() {
        val original = File(app, "psp/Game.iso")
        original.parentFile.mkdirs()
        original.writeText("original")
        val image = kotlin.random.Random(8).nextBytes(1024 * 1024)
        val zip = temp.newFile("Game.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("Game.iso"))
            it.write(image)
            it.closeEntry()
        }
        val seven = temp.newFile("Game.7z")
        SevenZOutputFile(seven).use {
            it.setContentCompression(org.apache.commons.compress.archivers.sevenz.SevenZMethod.COPY)
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "Game.iso" })
            it.write(image)
            it.closeArchiveEntry()
        }
        for (phase in RomImportBatch.Phase.entries) {
            val file =
                when (phase) {
                    RomImportBatch.Phase.COPYING -> temp.newFile("Game.iso").apply { writeBytes(image) }
                    RomImportBatch.Phase.EXTRACTING_ZIP -> zip
                    else -> seven
                }
            var cancelled = false
            assertThrows(CancellationException::class.java) {
                RomImportBatch(
                    GameSystem.findById("psp"),
                    app,
                    onProgress = {
                        if (it.phase == phase && it.bytes in 1L until image.size.toLong()) cancelled = true
                    },
                    checkActive = { if (cancelled) throw CancellationException() },
                ).use { batch ->
                    file.inputStream().use { batch.add(file.name, it) }
                }
            }
            assertEquals("original", original.readText())
            assertEquals(listOf("Game.iso"), original.parentFile.list()?.toList())
        }
    }

    @Test
    fun archivePathsAndDuplicateFilenamesCannotOverwriteFiles() {
        // An archive with only a blocked/unnecessary entry still fails,
        // and the escaping entry never lands anywhere.
        for (archive in listOf(zip("../escape.iso"), zip("a/Game.iso", "b/game.ISO"), zip("other.nes"))) {
            batch("psx").use {
                assertThrows(IllegalArgumentException::class.java) { it.add("Bad.zip", archive.inputStream()) }
            }
        }
        assertTrue(File(app, "ps1").listFiles()!!.isEmpty())
        assertFalse(File(app, "escape.iso").exists())
    }

    @Test
    fun harmfulAndUnnecessaryEntriesAreReportedNotFatal() {
        batch("psx").use { batch ->
            batch.add(
                "Mixed.zip",
                zip(
                    "../escape.iso",
                    "evil.exe",
                    "script.sh",
                    "Readme.txt",
                    "game/Game.iso",
                    "game/Game.cue",
                    "game/Game.sbi",
                ).inputStream(),
            )
            val report = batch.report
            assertEquals(listOf("Game.iso", "Game.cue", "Game.sbi"), report.kept)
            assertEquals(listOf("Readme.txt"), report.removedUnnecessary)
            assertEquals(3, report.blockedCount)
            batch.install()
        }
        assertEquals(
            setOf("Game.iso", "Game.cue", "Game.sbi"),
            File(app, "ps1").list()?.toSet(),
        )
        assertFalse(File(app, "escape.iso").exists())
    }

    @Test
    fun arcadeRepackExcludesHarmfulEntries() {
        val archive = temp.newFile("set.7z")
        SevenZOutputFile(archive).use {
            for (name in listOf("part.bin", "evil.exe", "../escape.bin")) {
                it.putArchiveEntry(SevenZArchiveEntry().apply { this.name = name })
                it.write("chip".toByteArray())
                it.closeArchiveEntry()
            }
        }
        batch("fbneo").use { batch ->
            archive.inputStream().use { batch.add("set.7z", it) }
            assertEquals(2, batch.report.blockedCount)
            batch.install()
        }
        java.util.zip.ZipFile(File(app, "fbneo/set.zip")).use { zip ->
            assertEquals(listOf("part.bin"), zip.entries().toList().map { it.name })
        }
        // A packaged arcade ZIP is cleaned the same way.
        batch("fbneo").use { batch ->
            batch.add("pack.zip", zip("part.bin", "evil.sh").inputStream())
            assertEquals(listOf("evil.sh"), batch.report.blockedHarmful)
            batch.install()
        }
        java.util.zip.ZipFile(File(app, "fbneo/pack.zip")).use { zip ->
            assertEquals(listOf("part.bin"), zip.entries().toList().map { it.name })
        }
    }

    @Test
    fun sevenZipBombRatioIsRefused() {
        val archive = temp.newFile("bomb.7z")
        SevenZOutputFile(archive).use {
            it.putArchiveEntry(SevenZArchiveEntry().apply { name = "Game.iso" })
            val zeros = ByteArray(1024 * 1024)
            repeat(101) { _ -> it.write(zeros) }
            it.closeArchiveEntry()
        }
        batch("psp").use { batch ->
            assertThrows(IllegalArgumentException::class.java) {
                archive.inputStream().use { batch.add("bomb.7z", it, archive.length()) }
            }
        }
        assertTrue(File(app, "psp").listFiles()!!.isEmpty())
    }

    @Test
    fun rawDiscHeadersChooseIsoOrCueAndRejectUnknownLayouts() {
        fun image(
            sector: Int,
            offset: Int,
        ) = ByteArray(sector * 17).also {
            byteArrayOf(1, 67, 68, 48, 48, 49, 1).copyInto(it, 16 * sector + offset)
        }
        batch("psx").use {
            it.add("Track.raw", image(2352, 24).inputStream())
            it.install()
        }
        assertTrue(File(app, "ps1/Track.cue").readText().contains("MODE2/2352"))
        assertEquals(2352L * 17, File(app, "ps1/Track.bin").length())
        batch("ps2_disc").use {
            it.add("Disc.raw", image(2048, 0).inputStream())
            it.install()
        }
        assertEquals(2048L * 17, File(app, "ps2/Disc.iso").length())
        batch("psp").use {
            assertThrows(IOException::class.java) { it.add("bad.raw", "bogus".byteInputStream()) }
        }
        assertTrue(File(app, "psp").listFiles()!!.isEmpty())
    }

    @Test
    fun failedMultiFileInstallRollsBackOriginal() {
        val dir = File(app, "ps1").apply { mkdirs() }
        File(dir, "Track.bin").writeText("original")
        File(dir, "Track.cue").mkdir()
        batch("psx").use {
            it.add("Track.zip", zip("Track.bin", "Track.cue").inputStream())
            assertThrows(IllegalArgumentException::class.java) { it.install(it.conflicts.toSet()) }
        }
        assertEquals("original", File(dir, "Track.bin").readText())
    }
}
