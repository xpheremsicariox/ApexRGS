package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheatBrowserTest {
    @Test
    fun indexedMatchesRespectRegionsAndRevisions() {
        val us = "Spider-Man (USA) (GameShark)"
        val eu = "Spider-Man (Europe) (GameShark)"
        val index = listOf(us, eu, "Spider-Man 2 (USA)", "Spider-Man (USA) (Rev 1)")
        assertEquals(listOf(us), CheatMatcher.matches(index, "Spider Man", "Spider_Man (U).bin"))
        assertEquals(listOf(eu), CheatMatcher.matches(index, "Spider Man", "Spider-Man (Europe).cue"))
        assertTrue(CheatMatcher.matches(index, "Spider Man", "Spider-Man (Japan).cue").isEmpty())
        assertEquals(listOf(us, eu), CheatMatcher.matches(index, "Spider Man", "Spider-Man.chd"))
        assertTrue(CheatMatcher.catalogUrl("gb", "Pokémon")!!.endsWith("Pok%C3%A9mon.cht"))
        assertNull(CheatMatcher.catalogUrl("ps2", "Game"))
    }

    @Test
    fun rejectsOversizedImportsAndUnrecognizedPresets() {
        assertNull(CheatCatalogParser.read(ByteArray(2097153).inputStream()))
        val release = "SLES-53702_6BA2F6B9"
        val selected = setOf("health", "orbs", "anything")
        assertEquals(listOf("$release/health"), PlayCheats.commands(release, selected))
        assertTrue(PlayCheats.commands("SLES-53702_464C457F", selected).isEmpty())
        assertTrue(PlayCheats.commands(null, selected).isEmpty())
        assertTrue(PlayCheats.commands(release, emptySet()).isEmpty())
    }

    @Test
    fun parsesCatalogFilesAndSkipsPlaceholders() {
        val text =
            """
            cheats = 3
            cheat0_desc = "Infinite Health"
            cheat0_code = "80012345 0001+80012346 0002"
            cheat0_enable = false
            cheat1_desc = "Money\ATM"
            cheat1_code = "80012347+03E7"
            cheat1_enable = false
            cheat2_desc = "Fill In Value"
            cheat2_code = "80012348 ????"

            """.trimIndent()
        val entries = CheatCatalogParser.parse(text, CheatFormat.PSX, CheatEntry.SOURCE_LIBRETRO)
        assertEquals(2, entries.size)
        assertEquals("Infinite Health", entries[0].name)
        assertEquals("80012345 0001\n80012346 0002", entries[0].code)
        assertEquals("Money › ATM", entries[1].name)
        assertEquals("80012347 03E7", entries[1].code)
        assertTrue(entries.none { it.enabled })
    }

    @Test
    fun normalizesTokenStyleCatalogCodesPerSystem() {
        assertEquals(
            listOf("000093DD 000A", "100008B0 0007"),
            CheatFormat.GBA.normalizeCatalogCode("000093DD+000A+100008B0+0007"),
        )
        assertEquals(
            listOf("B4336FA9 4DFEFB79"),
            CheatFormat.GBA.normalizeCatalogCode("B4336FA9+4DFEFB79"),
        )
        assertEquals(
            listOf("02012345 00000001", "D2000000 00000000"),
            CheatFormat.NDS.normalizeCatalogCode("02012345+00000001+D2000000+00000000"),
        )
        assertEquals(
            listOf("8004FC80 0000", "8004FC81 0000"),
            CheatFormat.N64.normalizeCatalogCode("8004FC80 0000;8004FC81 0000"),
        )
        assertEquals(listOf("00C3-181F"), CheatFormat.SMS.normalizeCatalogCode("00C3-181F"))
        assertEquals(listOf("FE2-7FB-190"), CheatFormat.SMS.normalizeCatalogCode("FE2-7FB-190"))
        assertEquals(listOf("7E983100", "7E9832E1"), CheatFormat.SNES.normalizeCatalogCode("7E983100+7E9832E1"))
        assertNull(CheatFormat.GBA.normalizeCatalogCode("000093DD+000A+100008B0"))
        assertNull(CheatFormat.PSX.normalizeCatalogCode("not-a-code"))
    }

    @Test
    fun expandedSystemsResolveFormatsAndFolders() {
        assertEquals(CheatFormat.SMS, CheatFormat.forSystem("sms"))
        assertEquals(CheatFormat.SMS, CheatFormat.forSystem("gg"))
        assertEquals(CheatFormat.GENESIS, CheatFormat.forSystem("scd"))
        assertEquals(CheatFormat.N64, CheatFormat.forSystem("n64"))
        assertEquals(CheatFormat.NDS, CheatFormat.forSystem("nds"))
        assertEquals(CheatFormat.PSP, CheatFormat.forSystem("psp"))
        assertNull(CheatFormat.forSystem("ps2"))
        assertNull(CheatFormat.forSystem("gc"))
        assertEquals("Sony - PlayStation", CheatMatcher.folderForSystem("psx"))
        assertEquals("Sega - Mega-CD - Sega CD", CheatMatcher.folderForSystem("scd"))
        assertEquals("Sony - PlayStation Portable", CheatMatcher.folderForSystem("psp"))
    }

    @Test
    fun matcherPrefersExactNamesThenRegionVariants() {
        val candidates =
            CheatMatcher.candidateNames("EarthBound", "EarthBound (USA).sfc", "EarthBound")
        assertEquals("EarthBound (USA)", candidates.first())
        assertTrue("EarthBound (USA) (Action Replay)" in candidates)
        assertTrue("EarthBound (World)" in candidates)
        assertTrue(candidates.size <= 80)
        val urls = CheatMatcher.candidateUrls("snes", "EarthBound", "EarthBound (USA).sfc")
        assertTrue(urls.first().endsWith("EarthBound%20%28USA%29.cht"))
        assertTrue(urls.all { it.startsWith("https://raw.githubusercontent.com/libretro/libretro-database/") })
        assertEquals(emptyList<String>(), CheatMatcher.candidateUrls("gc", "Game", "game.iso"))
    }

    @Test
    fun mergeKeepsExistingStateAndEnableAllRespectsCap() {
        val existing =
            CheatLibrary(
                enabled = true,
                entries =
                    listOf(
                        CheatEntry("Infinite Health", "80012345 0001", enabled = true, favorite = true),
                    ),
            )
        val incoming =
            listOf(
                CheatEntry("Infinite Health", "80012345 0001", source = CheatEntry.SOURCE_LIBRETRO),
                CheatEntry("Max Money", "80012346 03E7", source = CheatEntry.SOURCE_LIBRETRO),
            )
        val merged = existing.merge(incoming)
        assertEquals(2, merged.entries.size)
        assertTrue(merged.entries[0].enabled)
        assertTrue(merged.entries[0].favorite)
        assertEquals(CheatEntry.SOURCE_LIBRETRO, merged.entries[1].source)

        val many =
            CheatLibrary(
                entries = (1..40).map { CheatEntry("Cheat $it", "80012345 0001") },
            )
        val enabled = many.enableIndexes(many.entries.indices)
        assertTrue(enabled.enabled)
        assertEquals(CheatLibrary.MAX_ENABLED, enabled.entries.count { it.enabled })
        assertTrue(enabled.isValid(CheatFormat.PSX))
        assertEquals(0, enabled.disableAll().entries.count { it.enabled })
    }

    @Test
    fun catalogEntriesCanExceedOldManualLimitsButActiveStayBounded() {
        val longCode = (1..40).joinToString("\n") { "80012345 0001" }
        val library =
            CheatLibrary(
                enabled = true,
                entries = listOf(CheatEntry("Long", longCode, enabled = true)),
            )
        assertTrue(library.isValid(CheatFormat.PSX))
        assertEquals(1, library.active(CheatFormat.PSX).size)
        assertTrue(library.active(CheatFormat.PSX).first().contains("+"))
        val invalid =
            CheatLibrary(
                enabled = true,
                entries = listOf(CheatEntry("Bad", "80012345 ????", enabled = true)),
            )
        assertEquals(emptyList<String>(), invalid.active(CheatFormat.PSX))
    }
}
