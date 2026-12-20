package com.swordfish.lemuroid.app.shared.game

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
        assertNull(CheatFormat.forSystem("psp"))
        assertNull(CheatFormat.NES.parse("ABCDEF"))
        assertNull(CheatFormat.GBA.parse("1234-5678"))
    }

    @Test
    fun rejectsTheWholeListIfOneCodeIsInvalidOrLimitsAreExceeded() {
        assertNull(CheatFormat.NES.parse("APZLGI\ninvalid"))
        assertEquals(32, CheatFormat.NES.parse("APZLGI\n".repeat(32))?.size)
        assertNull(CheatFormat.NES.parse("APZLGI\n".repeat(33)))
        assertNull(CheatFormat.GB.parse(" ".repeat(CheatFormat.MAX_LENGTH + 1)))
    }
}
