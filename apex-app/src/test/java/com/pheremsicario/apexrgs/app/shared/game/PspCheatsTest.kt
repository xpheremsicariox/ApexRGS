package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PspCheatsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun exactIdSeparatesDemoRegionAndStoreVersions() {
        val names = listOf("Game [US] [ULUS-10466]", "Game [EU] [ULES-01376]", "Game (Demo) [US] [UCUS-98713]")
        assertEquals(listOf(names.first()), CheatMatcher.pspMatches(names, "ULUS10466"))
        assertTrue(CheatMatcher.pspMatches(names, "ULUS10467").isEmpty())
        assertTrue(CheatMatcher.pspMatches(names, "").isEmpty())
    }

    @Test
    fun parsesCwCheatGroupsAndSkipsHeadings() {
        val text =
            """
            cheat0_desc = "Heading"
            cheat0_code = "_L 0x00000000 0x00000000"
            cheat1_desc = "Health"
            cheat1_code = "_L 0xE0011234 0x00001234 _L 0x20001234 0x0000ABCD"
            cheat2_desc = "Incomplete"
            cheat2_code = "_L 0x20001234"
            """.trimIndent()
        val format = CheatFormat.PSP
        val entries = CheatCatalogParser.parse(text, format, CheatEntry.SOURCE_LIBRETRO)
        assertEquals(listOf("Health"), entries.map { it.name })
        assertNull(format.normalizeCatalogCode("_M 0x00000001 0x00000002"))
        val library = CheatLibrary(entries = entries)
        assertTrue(library.active(format).isEmpty())
        val codes = library.enableIndexes(listOf(0)).active(format)
        assertEquals(listOf("0xE0011234 0x00001234+0x20001234 0x0000ABCD"), codes)
        val file = File(folder.root, "PSP/Cheats/ULUS10466.ini")
        assertTrue(PspCheats.update(folder.root, "ULUS10466", codes) {})
        val expected = "_S ULUS10466\n_C1 ApexRGS 1\n_L 0xE0011234 0x00001234\n_L 0x20001234 0x0000ABCD\n"
        assertTrue(file.readText().endsWith(expected))
        assertTrue(PspCheats.update(folder.root, "ULUS10466", emptyList()) { file.writeText("_S ULUS10466\n") })
        assertFalse(file.readText().contains("_C1"))
    }

    @Test
    fun neverResetsAnExistingPersonalFile() {
        val file = File(folder.root, "PSP/Cheats/ULUS10466.ini")
        file.parentFile!!.mkdirs()
        val original = "_S ULUS10466\n_C0 My own codes\n"
        file.writeText(original)
        assertFalse(PspCheats.update(folder.root, "ULUS10466", emptyList()) { error("Must not reset") })
        assertEquals(original, file.readText())
    }
}
