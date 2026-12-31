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
    fun groupsEachSystemOnceWithRequiredSystemsFirst() {
        val ps2 = apexPs2Bios.first()
        val lynx = Bios("lynxboot.img", "", "", SystemID.LYNX)
        val sega = Bios("bios_CD_U.bin", "", "", SystemID.SEGACD)
        val gba = Bios("gba_bios.bin", "", "", SystemID.GBA)
        val sections = biosSections(listOf(gba, ps2), listOf(lynx, sega, apexPs2Bios.last()))
        assertEquals(4, sections.size)
        assertTrue(sections.take(3).all { it.required })
        assertFalse(sections.last().required)
        assertEquals(listOf(gba), sections.last().installed)
        val ps2Section = sections.single { it.system == SystemID.PS2_DISC }
        assertEquals(listOf(ps2), ps2Section.installed)
        assertEquals(listOf(apexPs2Bios.last()), ps2Section.available)
    }

    @Test
    fun oneCatalogRoutesMixedSystemsAndKeepsThePs2Default() {
        val system = folder.newFolder("mixed")
        val ps2Data = ByteArray(MAX_FIRMWARE_BYTES)
        val ps2 = variant(0, ps2Data)
        val segaData = byteArrayOf(21, 33)
        val ps1Data = ByteArray(512 * 1024) { 7 }
        val gbaData = byteArrayOf(1, 2, 3)

        fun hash(data: ByteArray) = MessageDigest.getInstance("MD5").digest(data).toHexString()
        val sega = Bios("bios_CD_U.bin", hash(segaData), "US", SystemID.SEGACD)
        val ps1 = Bios("scph5500.bin", hash(ps1Data), "Japan", SystemID.PSX)
        val gba = Bios("gba_bios.bin", hash(gbaData), "GBA", SystemID.GBA)
        val catalog = listOf(ps1, gba, ps2, sega)
        for (data in listOf(ps2Data, segaData, ps1Data, gbaData)) {
            assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        }
        assertEquals(ps2, Ps2BiosStore(system, listOf(ps2)).active())
        assertTrue(firmwareMatches(File(system, "bios/ps2/${ps2.libretroFileName}"), ps2))
        assertTrue(firmwareMatches(File(system, "bios/segacd/bios_CD_U.bin"), sega))
        assertFalse(File(system, "bios/ps1").exists())
        assertFalse(File(system, "bios/gba").exists())
        catalog.forEach { assertTrue(firmwareMatches(File(system, it.libretroFileName), it)) }
    }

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
    fun perSystemImportMirrorsIntoAppManagedBiosFolder() {
        val bytes = byteArrayOf(4, 5, 6)
        val hash = MessageDigest.getInstance("MD5").digest(bytes).toHexString()
        val bios = Bios("lynxboot.img", hash, "Lynx Boot Image", SystemID.LYNX)
        val system = folder.newFolder("system2")
        val mirror = File(system, "bios/lynx")
        assertTrue(
            importKnownFirmware(
                system,
                listOf(bios),
                bytes.inputStream(),
                manual = true,
            ),
        )
        // Core reads system/lynxboot.img; settings shows bios/lynx/.
        assertTrue(firmwareMatches(File(system, "lynxboot.img"), bios))
        assertTrue(firmwareMatches(File(mirror, "lynxboot.img"), bios))
        // Wrong-system catalog rejects the same file.
        val sega = Bios("bios_CD_U.bin", hash, "Sega CD U", SystemID.SEGACD)
        assertFalse(
            importKnownFirmware(system, listOf(sega), byteArrayOf(9).inputStream(), manual = true),
        )
    }

    private fun variant(
        index: Int,
        data: ByteArray,
    ) = apexPs2Bios[index].copy(md5 = MessageDigest.getInstance("MD5").digest(data).toHexString())

    @Test
    fun regionMatchStagesWithoutChangingFallbackAndSkipsDamagedRoms() {
        val system = folder.newFolder("region")
        val data = ByteArray(MAX_FIRMWARE_BYTES)
        val us = variant(0, data)
        val europe = variant(2, data.copyOf().also { it[0] = 1 })
        val catalog = listOf(us, europe)
        val store = Ps2BiosStore(system, catalog)
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        data[0] = 1
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        val staged = File(store.prepareArmsx2("Europe")!!, "pcsx2/bios/selected.bin")
        assertTrue(firmwareMatches(staged, europe))
        assertEquals(us, store.active())
        store.prepareArmsx2("Japan")
        assertTrue(firmwareMatches(staged, us))
        File(system, europe.libretroFileName).writeText("broken")
        store.prepareArmsx2("Europe")
        assertTrue(firmwareMatches(staged, us))
    }

    @Test
    fun ps2ImportsCoexistAndSelectionSurvivesDuplicateImportsAndDeletion() {
        assertTrue(apexPs2Bios.all { it.systemID == SystemID.PS2_DISC })
        assertEquals(apexPs2Bios.size, apexPs2Bios.distinctBy { it.libretroFileName }.size)
        assertEquals(apexPs2Bios.size, apexPs2Bios.distinctBy { it.md5 }.size)
        val system = folder.newFolder("ps2")
        val data = ByteArray(4 * 1024 * 1024)
        assertFalse(importKnownFirmware(system, apexPs2Bios, data.inputStream(), manual = true))
        val first = variant(0, data)
        assertTrue(importKnownFirmware(system, listOf(first), data.inputStream(), manual = true))
        data[0] = 1
        val second = variant(1, data)
        val catalog = listOf(first, second)
        val store = Ps2BiosStore(system, catalog)
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        assertEquals(first, store.active())
        val staged = File(store.prepareArmsx2()!!, "pcsx2/bios/selected.bin")
        assertTrue(firmwareMatches(staged, first))
        assertTrue(store.select(second))
        store.prepareArmsx2()
        assertTrue(firmwareMatches(staged, second))
        assertEquals(second, Ps2BiosStore(system, catalog).active())
        assertFalse(importKnownFirmware(system, catalog, (data + 0.toByte()).inputStream(), manual = true))
        data[0] = 0
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = false))
        assertEquals(second, store.active())
        assertTrue(store.delete(second))
        assertFalse(File(system, second.libretroFileName).exists())
        assertFalse(File(system, ".${second.libretroFileName}.imported").exists())
        assertEquals(first, store.active())
        assertTrue(store.delete(first))
        assertTrue(store.prepareArmsx2() == null)
        assertFalse(staged.exists())
        assertFalse(File(system, "apexps2.bin").exists())
    }

    @Test
    fun ps2PreservesLegacyImportAndRejectsDamagedAlternatives() {
        val system = folder.newFolder("legacy")
        val data = ByteArray(MAX_FIRMWARE_BYTES)
        File(system, "apexps2.bin").writeBytes(data)
        File(system, ".apexps2.bin.imported").createNewFile()
        val legacy = variant(0, data)
        data[0] = 2
        val newer = variant(1, data)
        val catalog = listOf(legacy, newer)
        val store = Ps2BiosStore(system, catalog)
        assertTrue(importKnownFirmware(system, catalog, data.inputStream(), manual = true))
        assertEquals(legacy, store.active())
        assertTrue(store.select(newer))
        assertTrue(File(system, ".${legacy.libretroFileName}.imported").isFile)
        assertTrue(store.select(legacy))
        data[1] = 1
        File(system, newer.libretroFileName).writeBytes(data)
        assertFalse(store.select(newer))
        assertFalse(store.select(apexPs2Bios.last()))
        assertTrue(store.delete(newer))
        assertEquals(legacy, store.active())
        assertTrue(store.delete(legacy))
        assertFalse(File(system, ".apexps2.bin.imported").exists())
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
