package com.pheremsicario.apexrgs.lib.bios

import com.pheremsicario.apexrgs.common.kotlin.toHexString
import com.pheremsicario.apexrgs.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class FirmwareImportTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun recognizesRenamedFirmwareAndRejectsUnknownData() {
        val bytes = byteArrayOf(1, 2, 3)
        val hash = MessageDigest.getInstance("MD5").digest(bytes).toHexString()
        val bios = Bios("bios_CD_J.bin", hash, "Test firmware", SystemID.SEGACD)
        val system = folder.newFolder("system")
        assertTrue(importKnownFirmware(system, listOf(bios), bytes.inputStream(), manual = true))
        assertTrue(firmwareMatches(File(system, bios.libretroFileName), bios))
        assertTrue(File(system, ".bios_CD_J.bin.imported").isFile)
        assertFalse(importKnownFirmware(system, listOf(bios), byteArrayOf(0).inputStream(), manual = true))
    }

    @Test
    fun resolvesRegionalAliasesAndMultiRegionTitles() {
        val regions = mapOf("Europe" to "e", "Japan" to "j", "USA" to "u")
        assertEquals(listOf("j"), regionalFirmwareCandidates("Game (Japan)", regions))
        assertEquals(listOf("e"), regionalFirmwareCandidates("Game (PAL)", regions))
        assertEquals(listOf("e", "u"), regionalFirmwareCandidates("Game (USA, Europe)", regions))
        assertEquals(listOf("e", "j", "u"), regionalFirmwareCandidates("Unknown", regions))
    }
}
