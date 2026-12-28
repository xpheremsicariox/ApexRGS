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
        assertNull(detect("/ROMs/PS2/USA/Game.ISO"))
        assertNull(detect("/ROMs/PS2/Game.chd"))
        assertNull(detect("/ROMs/PS2/Game.cue"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/GameCube/USA/Game.iso"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/gc/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/NGC/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/Nintendo GameCube (GC)/Game.rvz"))
        assertEquals(SystemID.GAMECUBE, detect("/ROMs/Nintendo GameCube/Game.gcm"))
        assertNull(detect("/ROMs/GameCube/Game.wbfs"))
        assertNull(detect("/ROMs/PS3/PS3UPDAT.PUP"))
        assertNull(detect("/ROMs/PlayStation 2/Game.cso"))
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
        assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/PS2/Game.iso"))
        assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/PlayStation 2/USA/Game.iso"))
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
        assertTrue(GameSystem.findSystemForCore(CoreID.PCSX_REARMED).any { it.id == SystemID.PSX })
        assertTrue(GameSystem.findSystemForCore(CoreID.PPSSPP).any { it.id == SystemID.PSP })
        // Legacy rows of the removed system resolve to null, never PSX.
        assertNull(GameSystem.findByIdOrNull("ps2"))
        assertEquals(SystemID.PSX, GameSystem.findByIdOrNull("psx")?.id)
    }
}
