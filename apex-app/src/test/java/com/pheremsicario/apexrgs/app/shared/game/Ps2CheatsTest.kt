package com.pheremsicario.apexrgs.app.shared.game

import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class Ps2CheatsTest {
    private val first = "patch=1,EE,00000000,word,00000000"
    private val second = "patch=0,EE,00000004,byte,00"
    private val pack = "[A]\n$first\n$second\n[B]\n$second"

    @Test
    fun matchesOnlyExactPs2DiscRevisions() {
        assertEquals(CheatFormat.PS2, CheatFormat.forSystem("ps2_disc"))
        assertNull(CheatFormat.forSystem("ps2"))
        val main = "SLUS-20389_BA7C4436"
        val eu = "0197EBD0 (Europe)"
        val names = listOf(main, eu, "../BA7C4436", "SLUS-20389_BA7C4435")
        assertEquals(listOf(main), CheatMatcher.ps2Matches(names, "BA7C4436"))
        assertEquals(listOf(eu), CheatMatcher.ps2Matches(names, "0197EBD0"))
        assertTrue(CheatMatcher.ps2Matches(names, "SLUS-20389").isEmpty())
        assertNull(CheatMatcher.catalogUrl("ps2_disc", "../BA7C4436"))
        val url = requireNotNull(CheatMatcher.catalogUrl("ps2_disc", main))
        assertTrue(url.endsWith("/cheats/$main.pnach"))
        val europe = requireNotNull(CheatMatcher.catalogUrl("ps2_disc", eu))
        assertTrue(europe.contains("/pcsx2_europe_cheats_collection/"))
        assertTrue(europe.endsWith("/cheats/0197EBD0.pnach"))
        assertEquals(listOf("BA7C4436", "0197EBD0"), Ps2Extras.releases("BA7C4436,0197EBD0"))
        assertTrue(Ps2Extras.releases("invalid,0197EBD0").isEmpty())
    }

    @Test
    fun migratedSwitchesSurviveLookupAndOnlySelectedGroupsReachTheEngine() {
        val old = CheatLibrary.migratePs2(pack, setOf("A"))
        val fresh = CheatCatalogParser.parse("\uFEFF$pack\n[C]\n$first", CheatFormat.PS2, CheatEntry.SOURCE_PCSX2)
        assertEquals(3, fresh.size)
        assertTrue(fresh.none { it.enabled })
        val merged = old.merge(fresh)
        assertEquals(listOf(true, false, false), merged.entries.map { it.enabled })
        assertEquals(listOf("$first\n$second"), merged.active(CheatFormat.PS2))
        val root = Files.createTempDirectory("apex-ps2").toFile()
        try {
            val file = root.resolve("pcsx2/cheats/ABCD1234_ApexRGS.pnach")
            assertTrue(Ps2Extras.stage(root, "ABCD1234", merged.active(CheatFormat.PS2)))
            assertEquals(listOf(first, second), file.readLines())
            val off = merged.copy(enabled = false)
            assertFalse(Ps2Extras.stage(root, "ABCD1234", off.active(CheatFormat.PS2)))
            assertFalse(file.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun duplicateNamesRemainIndependentUnlessMigratingAnExistingGroup() {
        val repeated = "[A]\n$first\n[A]\n$second"
        val incoming = CheatCatalogParser.parse(repeated, CheatFormat.PS2, CheatEntry.SOURCE_PCSX2)
        assertEquals(listOf("A", "A (2)"), incoming.map { it.name })
        val old = CheatLibrary.migratePs2(repeated, setOf("A"))
        assertEquals(listOf("$first\n$second"), old.active(CheatFormat.PS2))
        val large = (1..33).joinToString("\n") { "[Group $it]\n$first" }
        val migrated = CheatLibrary.migratePs2(large, (1..33).map { "Group $it" }.toSet())
        assertEquals(33, migrated.active(CheatFormat.PS2).size)
    }

    @Test
    fun malformedGroupsCannotBePartiallyActivated() {
        val bad = "$pack\npatch=broken"
        assertTrue(CheatCatalogParser.parse(bad, CheatFormat.PS2, CheatEntry.SOURCE_IMPORT).isEmpty())
        assertTrue(CheatLibrary.migratePs2(bad, setOf("B")).entries.isEmpty())
        assertNull(CheatFormat.PS2.parse("80012345 0001"))
    }
}
