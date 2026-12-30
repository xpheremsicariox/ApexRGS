package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DolphinCheatsTest {
    private fun catalog(): List<CheatEntry> {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            fun add(
                id: String,
                ini: String,
            ) {
                zip.putNextEntry(ZipEntry("GameSettings/$id.ini"))
                zip.write(ini.toByteArray())
                zip.closeEntry()
            }
            add("GABE01r1", "[Gecko]\n\$Variant\n* note\n04001234 00abcdeF")
            add("GABE01r2", "[ActionReplay]\n\$Wrong rev\n04001234 00000002")
            add("GABJ01", "[ActionReplay]\n\$Wrong region\n04001234 00000003")
            add("GAB", "[Core]\n\$Setting\n04001234 00000004")
            add(
                "GABE01",
                "[ActionReplay]\n\$Group\n04001234 0000000a\n04001238 00000001\n" +
                    "\$Bad\n04001234 00000000\ninvalid\n[Gecko_Enabled]\n\$Ignore",
            )
        }
        return DolphinCheats.catalog("GABE01r1", bytes.toByteArray().inputStream())
    }

    @Test
    fun onlyIncludesCompleteGroupsForThisRelease() {
        val entries = catalog()
        assertEquals(listOf("Group", "Variant"), entries.map { it.name })
        assertTrue(entries.none { it.enabled })
        val active = CheatLibrary(entries = entries).enableIndexes(listOf(0, 1))
        assertEquals(
            listOf("04001234 0000000A+04001238 00000001", "04001234 00abcdeF"),
            active.active(CheatFormat.GAMECUBE),
        )
        assertTrue(active.disableAll().active(CheatFormat.GAMECUBE).isEmpty())
    }

    @Test
    fun preservesSavedSwitchesAndFavoritesByExactCodeOnly() {
        val entries = catalog()
        val saved = CheatLibrary(true, listOf(entries.last().copy(enabled = true, favorite = true)))
        val restored = DolphinCheats.restore(saved, entries)
        assertTrue(restored.entries.last().favorite)
        assertEquals(1, restored.active(CheatFormat.GAMECUBE).size)
        assertTrue(DolphinCheats.restore(saved, entries.take(1)).active(CheatFormat.GAMECUBE).isEmpty())
    }

    @Test
    fun nintendoBrowserAvailabilityMatchesCoreSupport() {
        for (system in listOf("gc", "nes", "snes", "gb", "gbc", "gba", "n64")) {
            assertTrue(system, CheatFormat.hasBrowser(system))
        }
        for (id in listOf("nds", "dsi", "2ds", "3ds")) assertTrue(!CheatFormat.hasBrowser(id))
    }
}
