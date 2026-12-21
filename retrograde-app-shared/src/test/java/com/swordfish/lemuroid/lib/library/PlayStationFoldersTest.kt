package com.swordfish.lemuroid.lib.library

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
        assertEquals(SystemID.PS2, detect("/ROMs/PlayStation 2/Game.cso"))
        assertEquals(SystemID.PS3, detect("/ROMs/PS3/Game.iso"))
        assertEquals(SystemID.PS3, detect("/ROMs/PlayStation/ps3/Game.iso"))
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
    fun onlyPs2AndPs3RequireExternalApps() {
        val external = GameSystem.all().filter { it.usesExternalEmulator }.map { it.id }.toSet()
        assertEquals(setOf(SystemID.PS2, SystemID.PS3), external)
        assertTrue(GameSystem.findSystemForCore(CoreID.PCSX_REARMED).any { it.id == SystemID.PSX })
        assertTrue(GameSystem.findSystemForCore(CoreID.PPSSPP).any { it.id == SystemID.PSP })
        assertFalse(GameSystem.findById("ps2").scanOptions.scanByPathAndSupportedExtensions)
        assertEquals(MetaSystemID.PS3, GameSystem.findById("ps3").metaSystemID())
    }
}
