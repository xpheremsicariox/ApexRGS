package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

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
        // PS2 single-disc 7z stays PS2-only.
        assertTrue(RomImport.isAllowed(GameSystem.findById("ps2_disc"), "Game.7z"))
        assertFalse(RomImport.isAllowed(nes, "Game.7z"))
    }

    @Test
    fun importsOnlyCreateTheRequestedAppFolderAndProtectExternalFiles() {
        val root = Files.createTempDirectory("roms").toFile()
        try {
            val app = File(root, "app/roms")
            val game = File(root, "XGames/PSP/Game.iso")
            game.parentFile.mkdirs()
            game.writeText("original")
            val psp = GameSystem.findById("psp")
            assertNull(RomImport.copyToAppRoms(psp, app, "Wrong.nes") { error("Must not open") })
            assertFalse(app.exists())
            val imported = RomImport.copyToAppRoms(psp, app, game.name) { game.inputStream() }
            assertEquals(File(app, "psp/Game.iso"), imported)
            assertEquals("original", imported?.readText())
            assertEquals("original", game.readText())
            assertEquals(listOf("PSP"), File(root, "XGames").list()?.toList())
            assertEquals(listOf("psp"), app.list()?.toList())
            assertTrue(RomImport.ownsFile(app, requireNotNull(imported)))
            assertFalse(RomImport.ownsFile(app, game))
            assertFalse(RomImport.ownsFile(app, File(app, "../roms-other/Game.iso")))
            assertFalse(RomImport.ownsFile(app, File(app, "../../XGames/PSP/Game.iso")))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun repeatedImportsReuseIdenticalCopiesAndKeepDifferentRevisions() {
        val root = Files.createTempDirectory("repeat-import").toFile()
        try {
            val system = GameSystem.findById("n64")

            fun add(revision: Byte) =
                requireNotNull(
                    RomImport.copyToAppRoms(system, root, "Test.z64") {
                        ByteArray(65537).also { it[it.lastIndex] = revision }.inputStream()
                    },
                )
            val original = add(1)
            val revision = add(2)
            assertEquals("Test (2).z64", revision.name)
            assertEquals(original, add(1))
            assertEquals(revision, add(2))
            assertEquals(2, original.parentFile.listFiles()!!.size)
            assertEquals(1.toByte(), original.readBytes().last())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun copyIntoWritesCollisionFreeAndRejectsWrongType() {
        val root = Files.createTempDirectory("rom-import").toFile()
        try {
            val lynx = GameSystem.findById("lynx")
            val dir = File(root, "lynx")
            val first =
                RomImport.copyToAppRoms(lynx, root, "../Game.lnx") {
                    ByteArrayInputStream(byteArrayOf(1, 2, 3))
                }
            assertEquals("Game.lnx", first?.name)
            assertEquals(3L, first?.length())
            val second =
                RomImport.copyToAppRoms(lynx, root, "Game.lnx") {
                    ByteArrayInputStream(byteArrayOf(4))
                }
            assertEquals("Game (2).lnx", second?.name)
            assertNull(
                RomImport.copyToAppRoms(lynx, root, "Game.nes") {
                    ByteArrayInputStream(byteArrayOf(5))
                },
            )
            assertFalse(File(dir, "Game.nes").exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
