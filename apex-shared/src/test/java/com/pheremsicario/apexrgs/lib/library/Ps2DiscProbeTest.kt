package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Ps2DiscProbeTest {
    @Test
    fun biosFoldersNeverTriggerDiscProbesOrMissingCueWarnings() {
        assertNull(Ps2DiscProbe.skippedReason("primary:XGames/BIOS/PS2/scph39001.bin"))
        assertNull(Ps2DiscProbe.skippedReason("/PS2/bios/firmware.img"))
        assertFalse(Ps2DiscProbe.isCandidate("primary:XGames/bios/ps2/Game.iso"))
    }

    @Test
    fun onlyReportsUnsupportedDiscFilesInDedicatedPs2Folders() {
        for (name in listOf("Disc.BIN", "Disc.img", "Disc.zip", "Disc.RAR", "Disc.7Z.001")) {
            assertTrue(Ps2DiscProbe.skippedReason("primary:PS2/USA/$name") != null)
            assertNull(Ps2DiscProbe.skippedReason("primary:PSP/PS2/$name"))
            assertNull(Ps2DiscProbe.skippedReason("primary:PS1/$name"))
            assertNull(Ps2DiscProbe.skippedReason("primary:ROMs/$name"))
        }
        assertNull(Ps2DiscProbe.skippedReason("primary:PS2/Disc.7z"))
        assertNull(Ps2DiscProbe.skippedReason("primary:PS2/Disc.001"))
    }

    @Test
    fun requiresAnExplicitPs2FolderBeforeReadingAnything() {
        assertFalse(Ps2DiscProbe.isCandidate("primary:PS2/Star.ELF"))
        assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PlayStation 2/Homebrew/Star.elf"))
        assertTrue(Ps2DiscProbe.isCandidate("primary:PS2/Star.ISO"))
        assertTrue(Ps2DiscProbe.isCandidate("/ROMs/PlayStation 2/Homebrew/Star.iso"))
        for (dir in listOf("PS2 Games", "PlayStation 2 Games", "Sony - PlayStation 2", "PS2 ROMs")) {
            assertTrue(Ps2DiscProbe.isCandidate("primary:$dir/USA/Game.7Z"))
            assertTrue(PlayStationFolders.isRetiredFolder("/ROMs/$dir/Game.7Z"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/$dir/PS1/Game.7z"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PSP/$dir/Game.7z"))
        }
        assertFalse(Ps2DiscProbe.isCandidate("/ROMs/Star.iso"))
        assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2 backups/Star.iso"))
        assertFalse(Ps2DiscProbe.isCandidate(null))
        assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2 backup/Star.elf"))
        assertFalse(Ps2DiscProbe.isCandidate("/ROMs/Star.elf"))
        for (dir in listOf("PS1", "PSX", "PlayStation", "PlayStation 1", "PSP", "PlayStation Portable", "PS3", "PS4")) {
            assertFalse(Ps2DiscProbe.isCandidate("primary:$dir/Star.elf"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/$dir/Star.iso"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/$dir/PS2/Star.iso"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2/$dir/Star.iso"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/$dir/PS2/Star.elf"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2/$dir/Star.elf"))
        }
        for (ext in listOf("iso", "cue", "ciso", "cso", "chd", "zso", "7z")) {
            assertTrue(Ps2DiscProbe.isCandidate("/ROMs/PS2/Game.$ext"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS1/PS2/Game.$ext"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2/PSP/Game.$ext"))
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/Game.$ext"))
        }
        for (ext in listOf("bin", "inf", "ifo", "pbp", "zip", "iso.zip")) {
            assertFalse(Ps2DiscProbe.isCandidate("/ROMs/PS2/Game.$ext"))
        }
    }

    @Test
    fun onlyLittleEndianR5900ExecutablesPassTheProbe() {
        val header = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0, 0x464c457f)
        header.putInt(4, 0x010101)
        header.putInt(16, 0x00080002)
        header.putInt(20, 1)
        header.putInt(24, 0x100000)
        header.putInt(28, 52)
        header.putInt(36, 0x20920001)
        header.putInt(40, 0x00200034)
        header.putInt(44, 1)
        val bytes = header.array()
        assertTrue(Ps2DiscProbe.matches(bytes.inputStream(), 256))
        assertTrue(Ps2DiscProbe.matches(bytes.inputStream(), 0))
        assertFalse(Ps2DiscProbe.matches(bytes.inputStream(), 83))
        assertFalse(Ps2DiscProbe.matches(bytes.inputStream(), Long.MAX_VALUE))
        assertFalse(Ps2DiscProbe.matches(bytes.take(51).toByteArray().inputStream(), 256))
        assertFalse(Ps2DiscProbe.matches("PS-X EXE".toByteArray().copyOf(52).inputStream(), 256))
        header.putInt(36, 0x10a23001) // PSP Allegrex
        assertFalse(Ps2DiscProbe.matches(bytes.inputStream(), 256))
    }

    @Test
    fun hasAnIndependentCoreAndNoLegacyDiscRoutes() {
        val system = GameSystem.findById("ps2_disc")
        assertEquals(SystemID.PS2_DISC, system.id)
        assertEquals(listOf("iso", "ciso", "cso", "zso", "chd", "cue", "7z", "m3u"), system.supportedExtensions)
        assertNull(GameSystem.findByUniqueFileExtension("elf"))
        assertFalse(GameSystem.findByUniqueFileExtension("iso")?.id == system.id)
        assertNull(GameSystem.findByIdOrNull("ps2"))
        val config = system.systemCoreConfigs.first()
        assertEquals(CoreID.ARMSX2, config.coreID)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertEquals("OpenGL", config.defaultSettings.single { it.key == "armsx2_renderer" }.value)
        assertEquals("selected.bin", config.defaultSettings.single { it.key == "armsx2_bios" }.value)
        // OpenGL only: no renderer setting is exposed anywhere.
        assertTrue(config.exposedSettings.isEmpty())
        assertTrue(config.exposedAdvancedSettings.isEmpty())
        assertEquals(1, system.systemCoreConfigs.size)
        assertTrue(system.managesOwnSaves)
        assertFalse(config.coreID.bundledInApp)
        assertTrue(config.coreID.optionalInstall)
        assertTrue(config.statesSupported)
        assertTrue(system.fastForwardSupport)
        assertTrue(system.hasMultiDiskSupport)
        val pad = config.controllerConfigs.getValue(0).single()
        assertFalse(pad.touchControllerID == ControllerConfigs.PSX_STANDARD.touchControllerID)
        assertFalse(pad.touchControllerID == ControllerConfigs.PSP.touchControllerID)
        assertFalse(pad.touchControllerID == ControllerConfigs.PSX_DUALSHOCK.touchControllerID)
        assertFalse(pad.mergeDPADAndLeftStickEvents)
        assertEquals(1, pad.libretroId)
    }
}
