package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStationFoldersTest {
    private fun detect(path: String) =
        PlayStationFolders.supportedSystem(PlayStationFolders.systemForFile(path), path.substringAfterLast('.'))

    @Test
    fun sharedImageFormatsFollowTheNearestConsoleFolder() {
        assertEquals(SystemID.PSX, detect("primary:PS1/Game.ISO"))
        assertEquals(SystemID.PSX, detect("/ROMs/psx/title/disc.chd"))
        assertEquals(SystemID.PSP, detect("/ROMs/PSP/Game.iso"))
        assertEquals(SystemID.PSP, detect("/ROMs/psp/Game.cso"))
        assertEquals(SystemID.PS2, detect("/ROMs/PS2/USA/Game.ISO"))
        assertEquals(SystemID.PS2, detect("/ROMs/PS2/Game.chd"))
        assertEquals(SystemID.PS2, detect("/ROMs/PS2/Game.cue"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/GameCube/USA/Game.iso"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/gc/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/NGC/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/Nintendo GameCube (GC)/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/Nintendo GameCube/Game.gcm"))
        assertNull(detect("/ROMs/GameCube/Game.wbfs"))
        assertNull(detect("/ROMs/PS3/PS3UPDAT.PUP"))
        assertEquals(SystemID.PS2, detect("/ROMs/PlayStation 2/Game.cso"))
        // Dreamcast exact aliases; sdc is Dreamcast, scd Sega CD.
        assertEquals(SystemID.DREAMCAST, detect("/ROMs/dreamcast/Game.chd"))
        assertEquals(SystemID.DREAMCAST, detect("/ROMs/Sega Dreamcast/Game.cue"))
        assertEquals(SystemID.DREAMCAST, detect("/ROMs/sdc/Game.m3u"))
        assertEquals(SystemID.DREAMCAST, detect("/ROMs/dc/Game.gdi"))
        assertEquals(SystemID.SEGACD, detect("/ROMs/scd/Game.cue"))
        // Shared containers stay folder-gated; ISO/BIN never DC.
        assertNull(detect("/ROMs/Game.chd"))
        assertNull(detect("/ROMs/dreamcast/Game.iso"))
        assertNull(detect("/ROMs/dreamcast/Game.bin"))
        assertNull(detect("/ROMs/dc backups/Game.chd"))
        // Xbox exact aliases, iso/chd only.
        assertEquals(SystemID.XBOX, detect("/ROMs/xbox/Game.iso"))
        assertEquals(SystemID.XBOX, detect("/ROMs/OG Xbox/Game.chd"))
        assertEquals(SystemID.XBOX, detect("/ROMs/Microsoft Xbox/USA/Game.ISO"))
        assertEquals(SystemID.XBOX, detect("/ROMs/Microsoft - Xbox/Game.chd"))
        assertEquals(SystemID.XBOX, detect("/XGames/Original Xbox/Game.iso"))
        assertEquals(SystemID.XBOX, detect("/XGames/xbox_original/USA/Game.chd"))
        assertEquals(SystemID.XBOX, detect("/XGames/OG-XBOX/Game.xiso"))
        assertEquals(SystemID.XBOX, detect("/XGames/XBOX/Game.XISO"))
        assertNull(detect("/ROMs/xbox 360/Game.xiso"))
        assertNull(detect("/ROMs/Xbox-One/Game.iso"))
        assertNull(detect("/ROMs/xbox series x/Game.chd"))
        assertNull(detect("/ROMs/xbox/Game.cue"))
        assertNull(detect("/ROMs/xbox/Game.bin"))
        assertNull(detect("/ROMs/xbox/Game.zip"))
        assertNull(detect("/ROMs/xbox backups/Game.iso"))
        assertNull(detect("/ROMs/xbox/xbox 360/Game.iso"))
        assertNull(detect("/ROMs/Game.iso"))
    }

    @Test
    fun xboxSystemConfigIsHakuxArm64FolderGated() {
        val system = GameSystem.findById("xbox")
        val config = system.systemCoreConfigs.single()
        assertEquals(CoreID.HAKUX, config.coreID)
        assertTrue(CoreID.HAKUX.bundledInApp)
        assertTrue(CoreID.HAKUX.managesOwnSaves)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertEquals(listOf("xiso"), system.uniqueExtensions)
        assertEquals(listOf("iso", "chd", "xiso"), system.supportedExtensions)
        assertFalse(system.scanOptions.scanByFilename)
        assertTrue(system.scanOptions.scanByUniqueExtension)
        assertFalse(system.scanOptions.scanByPathAndFilename)
        assertFalse(system.scanOptions.scanByPathAndSupportedExtensions)
        assertFalse(system.hasMultiDiskSupport)
        assertFalse(system.fastForwardSupport)
        assertFalse(system.resetSupport)
        assertFalse(config.statesSupported)
        assertEquals(4, config.controllerConfigs.size)
        assertEquals(
            "1",
            config.defaultSettings.single { it.key == "hakux_render_scale" }.value,
        )
        assertEquals(
            "potato",
            config.defaultSettings.single { it.key == "hakux_accuracy_level" }.value,
        )
        assertEquals(
            "disabled",
            config.defaultSettings.single { it.key == "hakux_network" }.value,
        )
    }

    @Test
    fun xisoIdentifiesAnywhereAndMissesAreExplained() {
        assertTrue(PlayStationFolders.isXboxImage("007 - Everything or Nothing.xiso"))
        assertTrue(PlayStationFolders.isXboxImage("007 - Everything or Nothing.xiso.iso"))
        assertTrue(PlayStationFolders.isXboxImage("Game.XISO"))
        assertFalse(PlayStationFolders.isXboxImage("Game.iso"))
        assertFalse(PlayStationFolders.isXboxImage("xiso-game.chd"))
        assertNull(PlayStationFolders.xboxScanNotice("/XGames/xbox/Game.iso", "Game.iso"))
        assertNull(PlayStationFolders.xboxScanNotice("/XGames/Game.xiso", "Game.xiso"))
        assertTrue(
            PlayStationFolders
                .xboxScanNotice("/XGames/xbox games/Game.iso", "Game.iso")!!
                .contains("rename it to xbox"),
        )
        assertTrue(
            PlayStationFolders
                .xboxScanNotice("/XGames/xbox/Game.cue", "Game.cue")!!
                .contains(".iso, .xiso or .chd"),
        )
        assertTrue(
            PlayStationFolders
                .xboxScanNotice("/XGames/xbox 360/Game.iso", "Game.iso")!!
                .contains("not supported"),
        )
        assertNull(PlayStationFolders.xboxScanNotice("/XGames/ps2/Game.iso", "Game.iso"))
    }

    @Test
    fun dreamcastSystemConfigIsFlycastArm64() {
        val system = GameSystem.findById("dreamcast")
        val config = system.systemCoreConfigs.single()
        assertEquals(CoreID.FLYCAST, config.coreID)
        assertTrue(CoreID.FLYCAST.bundledInApp)
        assertTrue(CoreID.FLYCAST.managesOwnSaves)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertEquals(listOf("gdi", "cdi"), system.uniqueExtensions)
        assertEquals(listOf("gdi", "cdi", "chd", "cue", "m3u"), system.supportedExtensions)
        assertFalse(system.scanOptions.scanByFilename)
        assertFalse(system.hasMultiDiskSupport)
        assertEquals(4, config.controllerConfigs.size)
        assertEquals("enabled", config.defaultSettings.single { it.key == "reicast_vblank_pacing" }.value)
        assertEquals(
            "enabled",
            config.defaultSettings.single { it.key == "reicast_hle_bios" }.value,
        )
        assertEquals(
            "VMU A1",
            config.defaultSettings.single { it.key == "reicast_per_content_vmus" }.value,
        )
    }

    @Test
    fun retiredConsoleFoldersAreIgnored() {
        assertNull(detect("/ROMs/PS3/Game.iso"))
        assertNull(detect("/ROMs/PS4/Game.iso"))
        assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/PlayStation 3/Game.iso"))
        assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/PS4/USA/Game.iso"))
        assertFalse(PlayStationFolders.isRetiredFolder("/ROMs/PS2/Game.iso"))
        assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/xbox 360/Game.iso"))
        assertFalse(PlayStationFolders.isRetiredFolder("/ROMs/xbox/Game.iso"))
    }

    @Test
    fun unsupportedFilesAndPartialFolderMatchesDoNotSelectAnEmulator() {
        assertNull(detect("/ROMs/PS3/Game.pkg"))
        assertNull(detect("/ROMs/PS3/Game.cso"))
        assertNull(detect("/ROMs/PS2/Game.zip"))
        assertNull(detect("/ROMs/PS2 backups/Game.iso"))
        assertNull(detect("/ROMs/PS3.iso"))
        assertNull(detect("/ROMs/Game.iso"))
        assertNull(PlayStationFolders.systemForFile(null))
    }

    @Test
    fun playStationGamesHaveBuiltInCores() {
        for ((id, core) in mapOf("ps2" to CoreID.PLAY)) {
            val config = GameSystem.findById(id).systemCoreConfigs.single()
            assertEquals(core, config.coreID)
            assertTrue(core.bundledInApp)
            assertTrue(core.managesOwnSaves)
            assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
            assertFalse(config.statesSupported)
            assertTrue(config.controllerConfigs.getValue(0).isNotEmpty())
        }
        assertTrue(GameSystem.findSystemForCore(CoreID.PCSX_REARMED).any { it.id == SystemID.PSX })
        assertTrue(GameSystem.findSystemForCore(CoreID.PPSSPP).any { it.id == SystemID.PSP })
        assertFalse(GameSystem.findById("ps2").scanOptions.scanByPathAndSupportedExtensions)
    }
}
