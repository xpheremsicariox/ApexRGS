package com.pheremsicario.apexrgs.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Ps2HomebrewTest {
    @Test
    fun requiresAnExplicitPs2HomebrewFolderBeforeReadingAnything() {
        assertTrue(Ps2Homebrew.isCandidate("primary:PS2/Star.ELF"))
        assertTrue(Ps2Homebrew.isCandidate("/ROMs/PlayStation 2/Homebrew/Star.elf"))
        assertTrue(Ps2Homebrew.isCandidate("primary:PS2/Star.ISO"))
        assertTrue(Ps2Homebrew.isCandidate("/ROMs/PlayStation 2/Homebrew/Star.iso"))
        assertFalse(Ps2Homebrew.isCandidate("/ROMs/Star.iso"))
        assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2 backups/Star.iso"))
        assertFalse(Ps2Homebrew.isCandidate(null))
        assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2 backup/Star.elf"))
        assertFalse(Ps2Homebrew.isCandidate("/ROMs/Star.elf"))
        for (dir in listOf("PS1", "PSX", "PlayStation", "PlayStation 1", "PSP", "PlayStation Portable", "PS3", "PS4")) {
            assertFalse(Ps2Homebrew.isCandidate("primary:$dir/Star.elf"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/$dir/Star.iso"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/$dir/PS2/Star.iso"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2/$dir/Star.iso"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/$dir/PS2/Star.elf"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2/$dir/Star.elf"))
        }
        for (ext in listOf("iso", "cue", "ciso", "cso", "chd", "zso", "7z")) {
            assertTrue(Ps2Homebrew.isCandidate("/ROMs/PS2/Game.$ext"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS1/PS2/Game.$ext"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2/PSP/Game.$ext"))
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/Game.$ext"))
        }
        for (ext in listOf("bin", "inf", "ifo", "pbp", "zip", "iso.zip")) {
            assertFalse(Ps2Homebrew.isCandidate("/ROMs/PS2/Game.$ext"))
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
        assertTrue(Ps2Homebrew.matches(bytes.inputStream(), 256))
        assertTrue(Ps2Homebrew.matches(bytes.inputStream(), 0))
        assertFalse(Ps2Homebrew.matches(bytes.inputStream(), 83))
        assertFalse(Ps2Homebrew.matches(bytes.inputStream(), Long.MAX_VALUE))
        assertFalse(Ps2Homebrew.matches(bytes.take(51).toByteArray().inputStream(), 256))
        assertFalse(Ps2Homebrew.matches("PS-X EXE".toByteArray().copyOf(52).inputStream(), 256))
        header.putInt(36, 0x10a23001) // PSP Allegrex
        assertFalse(Ps2Homebrew.matches(bytes.inputStream(), 256))
    }

    @Test
    fun hasAnIndependentCoreAndNoLegacyDiscRoutes() {
        val system = GameSystem.findById("ps2_homebrew")
        assertEquals(SystemID.PS2_HOMEBREW, system.id)
        assertEquals(listOf("elf", "iso", "ciso", "cso", "zso", "chd", "cue", "7z"), system.supportedExtensions)
        assertNull(GameSystem.findByUniqueFileExtension("elf"))
        assertFalse(GameSystem.findByUniqueFileExtension("iso")?.id == system.id)
        assertNull(GameSystem.findByIdOrNull("ps2"))
        val config = system.systemCoreConfigs.first()
        assertEquals(CoreID.LRPS2, config.coreID)
        assertEquals(setOf("arm64-v8a"), config.supportedOnlyArchitectures)
        assertEquals("Software (SW)", config.defaultSettings.single { it.key == "pcsx2_renderer" }.value)
        assertEquals("selected.bin", config.defaultSettings.single { it.key == "pcsx2_bios" }.value)
        assertEquals(CoreID.APEX_PS2, system.systemCoreConfigs.last().coreID)
        assertTrue(system.managesOwnSaves)
        assertTrue(config.coreID.bundledInApp)
        assertFalse(config.statesSupported)
        assertFalse(system.fastForwardSupport)
        val pad = config.controllerConfigs.getValue(0).single()
        assertFalse(pad.touchControllerID == ControllerConfigs.PSX_STANDARD.touchControllerID)
        assertFalse(pad.touchControllerID == ControllerConfigs.PSP.touchControllerID)
        assertFalse(pad.touchControllerID == ControllerConfigs.PSX_DUALSHOCK.touchControllerID)
        assertFalse(pad.mergeDPADAndLeftStickEvents)
        assertEquals(1, pad.libretroId)
        val homebrewPad = system.systemCoreConfigs.last().controllerConfigs.getValue(0).single()
        assertEquals(5, homebrewPad.libretroId)
        assertEquals(homebrewPad.touchControllerID, pad.touchControllerID)
    }
}
