package com.pheremsicario.apexrgs.app.shared.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DreamcastCheatsTest {
    private fun field(
        index: Int,
        name: String,
        address: Int,
        size: Int,
        value: Long,
    ): String {
        val key = "cheat$index"
        return """
            ${key}_address = "$address"
            ${key}_address_bit_position = "0"
            ${key}_big_endian = "false"
            ${key}_cheat_type = "1"
            ${key}_code = ""
            ${key}_desc = "$name"
            ${key}_handler = "1"
            ${key}_memory_search_size = "$size"
            ${key}_value = "$value"
            ${key}_repeat_count = "1"

            """.trimIndent()
    }

    private fun parse(text: String) = CheatCatalogParser.parse(text, CheatFormat.DREAMCAST, CheatEntry.SOURCE_LIBRETRO)

    @Test
    fun groupsContinuedEntriesAndKeepsFullUnsignedValues() {
        val data =
            field(0, "Lives", 12, 3, 9) +
                field(1, "Items", 16, 4, 999) +
                field(2, "Items (Continued)", 0xFFFFFC, 5, 0xFFFFFFFF)
        val entries = parse(data)
        assertEquals(listOf("Lives", "Items"), entries.map { it.name })
        assertTrue(entries.none { it.enabled })
        val library = CheatLibrary(entries = entries).enableIndexes(listOf(1))
        assertEquals(listOf("2:000010:03E7+4:FFFFFC:FFFFFFFF"), library.active(CheatFormat.DREAMCAST))
        assertTrue(library.disableAll().active(CheatFormat.DREAMCAST).isEmpty())
    }

    @Test
    fun dropsMalformedGroupsAndUnsupportedOperations() {
        val head = field(0, "Items", 4, 3, 1)
        val data =
            head + field(1, "Items (Continued)", 3, 4, 5) +
                field(2, "Outside RAM", 0x1000000, 3, 1) +
                field(3, "Overflow", 2, 3, 256) +
                field(4, "Unsupported width", 0, 7, 123)
        assertTrue(parse(data).isEmpty())
        assertTrue(parse(head.replace("type = \"1\"", "type = \"4\"")).isEmpty())
        assertTrue(parse(head.replace("count = \"1\"", "count = \"4\"")).isEmpty())
        assertTrue(parse(head.replace("false", "true")).isEmpty())
    }
}
