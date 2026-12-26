package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheatFormatTest {
    @Test
    fun preservesOrderAndNormalizesLineEndingsWhitespaceAndCase() {
        assertEquals(listOf("APZLGI", "TYEOXUKS"), CheatFormat.NES.parse(" apzlgi \r\n\r\n tyeoxuks "))
        assertEquals(emptyList<String>(), CheatFormat.NES.parse(" \n  "))
    }

    @Test
    fun acceptsOnlyRecognizedFormatsForTheConsole() {
        assertEquals(CheatFormat.GB, CheatFormat.forSystem("gbc"))
        assertEquals(2, CheatFormat.GB.parse("abc-123-def\n01234567")?.size)
        assertEquals(2, CheatFormat.SNES.parse("1234-5678\n01234567")?.size)
        assertEquals(2, CheatFormat.GBA.parse("01234567 89ab\n01234567 89abcdef")?.size)
        assertEquals(CheatFormat.PSP, CheatFormat.forSystem("psp"))
        assertNull(CheatFormat.NES.parse("ABCDEF"))
        assertNull(CheatFormat.GBA.parse("1234-5678"))
    }

    @Test
    fun playstationGroupsPreserveConditionalCodesAndIndividualToggles() {
        val entries =
            listOf(
                CheatEntry("Conditional", "D0012345 0001\n80012346 0002", true),
                CheatEntry("Disabled", "80012348 0003", false),
            )
        val library = CheatLibrary(true, entries)
        assertEquals(listOf("D0012345 0001+80012346 0002"), library.active(CheatFormat.PSX))
        assertEquals(emptyList<String>(), library.copy(enabled = false).active(CheatFormat.PSX))
        assertEquals(CheatFormat.PSX, CheatFormat.forSystem("psx"))
        assertNull(CheatFormat.forSystem("ps2"))
    }

    @Test
    fun genesisAndMigrationPreserveExistingCodes() {
        assertEquals(listOf("ABCD-EFGH", "FF1234:0001"), CheatFormat.GENESIS.parse("abcd-efgh\nff1234:0001"))
        assertEquals(CheatFormat.GENESIS, CheatFormat.forSystem("md"))
        val library = CheatLibrary.migrate(CheatFormat.NES, "APZLGI\nTYEOXUKS", true)
        assertEquals(listOf("Cheat 1", "Cheat 2"), library.entries.map { it.name })
        assertEquals(listOf("APZLGI", "TYEOXUKS"), library.active(CheatFormat.NES))
        val disabled = CheatLibrary.migrate(CheatFormat.NES, "APZLGI", false)
        assertEquals(emptyList<String>(), disabled.active(CheatFormat.NES))
    }

    @Test
    fun invalidOrOversizedLibrariesCannotApplyCodes() {
        val invalid = CheatLibrary(true, listOf(CheatEntry("Invalid", "BAD", true)))
        assertEquals(emptyList<String>(), invalid.active(CheatFormat.NES))
        val oversized = CheatLibrary(true, List(33) { CheatEntry("Test", "APZLGI", true) })
        assertEquals(emptyList<String>(), oversized.active(CheatFormat.NES))
    }

    @Test
    fun rejectsTheWholeListIfOneCodeIsInvalidOrLimitsAreExceeded() {
        assertNull(CheatFormat.NES.parse("APZLGI\ninvalid"))
        assertEquals(32, CheatFormat.NES.parse("APZLGI\n".repeat(32))?.size)
        assertNull(CheatFormat.NES.parse("APZLGI\n".repeat(33)))
        assertNull(CheatFormat.GB.parse(" ".repeat(CheatFormat.MAX_LENGTH + 1)))
    }
}
