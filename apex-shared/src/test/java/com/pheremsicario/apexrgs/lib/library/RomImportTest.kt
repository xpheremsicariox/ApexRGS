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
    fun copyIntoWritesCollisionFreeAndRejectsWrongType() {
        val root = Files.createTempDirectory("rom-import").toFile()
        try {
            val lynx = GameSystem.findById("lynx")
            val dir = File(root, "lynx")
            val first =
                RomImport.copyInto(lynx, dir, "../Game.lnx") {
                    ByteArrayInputStream(byteArrayOf(1, 2, 3))
                }
            assertEquals("Game.lnx", first?.name)
            assertEquals(3L, first?.length())
            val second =
                RomImport.copyInto(lynx, dir, "Game.lnx") {
                    ByteArrayInputStream(byteArrayOf(4))
                }
            assertEquals("Game (2).lnx", second?.name)
            assertNull(
                RomImport.copyInto(lynx, dir, "Game.nes") {
                    ByteArrayInputStream(byteArrayOf(5))
                },
            )
            assertFalse(File(dir, "Game.nes").exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
