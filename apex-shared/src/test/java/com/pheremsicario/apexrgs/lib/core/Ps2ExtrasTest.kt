package com.pheremsicario.apexrgs.lib.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Ps2ExtrasTest {
    private val one = "patch=1,EE,00000000,word,00000000"
    private val two = "patch=0,EE,00000004,byte,00"
    private val text = "[A]\n$one // first\n[B]\n$two"

    @Test
    fun stagesEnabledGroupsAndRemovesOnlyManagedFileWhenDisabled() {
        val root = Files.createTempDirectory("codes").toFile()
        try {
            val file = File(root, "pcsx2/cheats/11223344_ApexRGS.pnach")
            assertEquals(listOf("A", "B"), Ps2Extras.parse(text).map { it.name })
            assertTrue(Ps2Extras.stage(root, "11223344", listOf(two)))
            assertEquals(two, file.readText().trim())
            assertThrows(IllegalArgumentException::class.java) {
                Ps2Extras.stage(root, "11223344", listOf("$one\n[unselected]"))
            }
            assertEquals(two, file.readText().trim())
            val other = File(file.parentFile, "11223344.pnach").apply { writeText("untouched") }
            assertFalse(Ps2Extras.stage(root, "11223344", emptyList()))
            assertFalse(file.exists())
            assertEquals("untouched", other.readText())
            assertThrows(IllegalArgumentException::class.java) { Ps2Extras.stage(root, "../tmp", listOf(one)) }
            assertThrows(IllegalArgumentException::class.java) { Ps2Extras.parse("$text\npatch=bad") }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun stateLengthIsBoundedAndPaddingDiscarded() {
        val data = byteArrayOf(4, 0, 0, 0, 0, 0, 0, 0, 80, 75, 3, 4, 1)
        assertEquals(12, Ps2Extras.compactState(data).size)
        data[0] = 9
        assertThrows(IllegalArgumentException::class.java) { Ps2Extras.compactState(data) }
    }

    @Test
    fun memoryCardImportRejectsCorruptionAndNeverOverwrites() {
        val root = Files.createTempDirectory("cards").toFile()
        try {
            val cards = Ps2MemoryCards(root)
            val raw = ByteArray(8 * 2048 * 528)
            assertThrows(IllegalArgumentException::class.java) { cards.install(1, raw.inputStream()) }
            assertEquals(0L, cards.size(1))
            "Sony PS2 Memory Card Format ".toByteArray().copyInto(raw)
            cards.install(1, raw.inputStream())
            assertEquals(raw.size.toLong(), cards.size(1))
            assertEquals(0L, cards.size(2))
            raw[raw.lastIndex] = 2
            cards.install(2, raw.inputStream())
            val reopened = Ps2MemoryCards(root)
            for (slot in 1..2) {
                assertThrows(IllegalArgumentException::class.java) { reopened.install(slot, raw.inputStream()) }
                val output = java.io.ByteArrayOutputStream()
                reopened.export(slot, output)
                raw[raw.lastIndex] = if (slot == 1) 0 else 2
                assertTrue(raw.contentEquals(output.toByteArray()))
            }
        } finally {
            root.deleteRecursively()
        }
    }
}
