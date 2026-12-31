package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemFoldersTest {
    private fun detect(path: String) =
        PlayStationFolders.supportedSystem(PlayStationFolders.systemForFile(path), path.substringAfterLast('.'))

    @Test
    fun requiredBiosSystemsHaveOwnRomAndBiosFolders() {
        // ROMs in the system's own folder.
        assertEquals(SystemID.LYNX, detect("/ROMs/lynx/Game.lnx"))
        assertEquals(SystemID.LYNX, detect("/ROMs/Atari Lynx/Game.lnx"))
        assertEquals(SystemID.SEGACD, detect("/ROMs/segacd/Game.cue"))
        assertEquals(SystemID.SEGACD, detect("/ROMs/sega cd/Game.chd"))
        // BIOS in its own place, never indexed as a game.
        assertEquals(SystemID.LYNX, SystemFolders.biosSystemForPath("/ROMs/bios/lynx/lynxboot.img"))
        assertEquals(SystemID.SEGACD, SystemFolders.biosSystemForPath("/ROMs/bios/segacd/bios_CD_U.bin"))
        assertEquals(SystemID.SEGACD, SystemFolders.biosSystemForPath("/ROMs/bios/scd/bios_CD_E.bin"))
        assertEquals(SystemID.PS2_DISC, SystemFolders.biosSystemForPath("/ROMs/bios/ps2/scph39001.bin"))
        assertNull(detect("/ROMs/bios/lynx/lynxboot.img"))
        assertNull(detect("/ROMs/bios/segacd/bios_CD_U.bin"))
        assertTrue(SystemFolders.isBiosPath("/ROMs/bios/lynx/lynxboot.img"))
        assertFalse(SystemFolders.isBiosPath("/ROMs/lynx/Game.lnx"))
    }

    @Test
    fun onlyRequiredSystemsGetBiosFolders() {
        assertEquals(
            setOf(SystemID.LYNX, SystemID.SEGACD, SystemID.PS2_DISC),
            SystemFolders.BIOS_REQUIRED_SYSTEMS,
        )
        // Optional/HLE firmware: no BIOS folder, no gate.
        assertNull(SystemFolders.biosSystemForPath("/ROMs/bios/ps1/scph5501.bin"))
        assertNull(SystemFolders.biosSystemForPath("/ROMs/bios/gba/gba_bios.bin"))
        assertNull(SystemFolders.biosSystemForPath("/ROMs/bios/dreamcast/dc_boot.bin"))
        assertNull(SystemFolders.biosSystemForPath("/ROMs/bios/nds/bios7.bin"))
        // Preflight hints name the exact folder + file.
        assertEquals("bios/lynx/lynxboot.img", SystemFolders.biosHint(SystemID.LYNX, "lynxboot.img"))
        assertEquals("bios/segacd/bios_CD_U.bin", SystemFolders.biosHint(SystemID.SEGACD, "bios_CD_U.bin"))
    }

    @Test
    fun everySystemHasOwnRomFolder() {
        assertEquals(SystemID.NES, detect("/ROMs/nes/Game.nes"))
        assertEquals(SystemID.SNES, detect("/ROMs/snes/Game.sfc"))
        assertEquals(SystemID.GENESIS, detect("/ROMs/genesis/Game.md"))
        assertEquals(SystemID.GB, detect("/ROMs/gb/Game.gb"))
        assertEquals(SystemID.GBC, detect("/ROMs/gbc/Game.gbc"))
        assertEquals(SystemID.GBA, detect("/ROMs/gba/Game.gba"))
        assertEquals(SystemID.N64, detect("/ROMs/n64/Game.z64"))
        assertEquals(SystemID.SMS, detect("/ROMs/sms/Game.sms"))
        assertEquals(SystemID.GG, detect("/ROMs/gg/Game.gg"))
        assertEquals(SystemID.ATARI2600, detect("/ROMs/atari2600/Game.a26"))
        assertEquals(SystemID.ATARI7800, detect("/ROMs/atari7800/Game.bin"))
        assertEquals(SystemID.PC_ENGINE, detect("/ROMs/pce/Game.pce"))
        assertEquals(SystemID.NGP, detect("/ROMs/ngp/Game.ngp"))
        assertEquals(SystemID.NGC, detect("/ROMs/ngpc/Game.ngc"))
        assertEquals(SystemID.WS, detect("/ROMs/ws/Game.ws"))
        assertEquals(SystemID.WSC, detect("/ROMs/wsc/Game.wsc"))
        assertEquals(SystemID.DOS, detect("/ROMs/dos/Game.dosz"))
        assertEquals(SystemID.FBNEO, detect("/ROMs/arcade/Game.zip"))
        // Nearest folder wins; partial names never match.
        assertEquals(SystemID.LYNX, detect("/ROMs/nes/lynx/Game.lnx"))
        assertNull(detect("/ROMs/lynx backups/Game.lnx"))
        assertNull(detect("/ROMs/Game.lnx"))
    }

    @Test
    fun retiredHandheldsCannotBeSelectedOrScanned() {
        for (id in listOf("nds", "dsi", "2ds", "3ds")) {
            assertNull(GameSystem.findByIdOrNull(id))
            assertNull(GameSystem.findByUniqueFileExtension(id))
            assertNull(SystemFolders.systemForPath("/ROMs/$id/Game.zip"))
        }
        for (ext in listOf("NDS", "dsi", "3DS", "3dsx", "2ds", "cia", "cci", "cxi", "srl")) {
            assertTrue(SystemFolders.isRetiredHandheldImage("folder/Game.$ext"))
        }
        for (ext in listOf("nes", "fds", "sfc", "gb", "gbc", "gba", "z64", "gcm", "rvz")) {
            assertFalse(SystemFolders.isRetiredHandheldImage("Game.$ext"))
        }
    }

    @Test
    fun everyRemainingConsoleHasOneEngineAndNintendoSystemsArePreserved() {
        for (system in GameSystem.all()) {
            assertEquals(system.id.name, 1, system.systemCoreConfigs.size)
        }
        for (id in listOf("nes", "snes", "gb", "gbc", "gba", "n64", "gc")) {
            assertEquals(id, GameSystem.findById(id).id.dbname)
        }
    }

    @Test
    fun requiredBiosGateOnlyOnLynxAndSegaCdConfigs() {
        val lynx = GameSystem.findById("lynx").systemCoreConfigs.single()
        assertEquals(listOf("lynxboot.img"), lynx.requiredBIOSFiles)
        val segacd = GameSystem.findById("scd").systemCoreConfigs.single()
        assertEquals(
            mapOf("Europe" to "bios_CD_E.bin", "Japan" to "bios_CD_J.bin", "USA" to "bios_CD_U.bin"),
            segacd.regionalBIOSFiles,
        )
        // No other core config gates on BIOS.
        val gated =
            GameSystem
                .all()
                .flatMap { system ->
                    system.systemCoreConfigs
                        .filter { it.requiredBIOSFiles.isNotEmpty() || it.regionalBIOSFiles.isNotEmpty() }
                        .map { system.id }
                }.toSet()
        assertEquals(setOf(SystemID.LYNX, SystemID.SEGACD), gated)
    }

    @Test
    fun resolvingExistingFoldersDoesNotPopulateTheSelectedTree() {
        val root = java.nio.file.Files.createTempDirectory("XGames").toFile()
        try {
            val psp = root.resolve("PSP").apply { mkdir() }
            val game = psp.resolve("Game.iso").apply { writeText("existing game") }
            repeat(2) {
                assertEquals(SystemID.PSP, detect(game.path))
                assertEquals(SystemID.PS2_DISC, SystemFolders.biosSystemForPath(root.resolve("BIOS/PS2/a.bin").path))
            }
            assertEquals(listOf("PSP"), root.list()?.toList())
            assertEquals("existing game", game.readText())
        } finally {
            root.deleteRecursively()
        }
    }
}
