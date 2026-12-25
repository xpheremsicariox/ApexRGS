package com.pheremsicario.apexrgs.lib.library.covers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CustomCoverManagerTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val manager = CustomCoverManager { folder.root }
    private val old by lazy { folder.newFile("cover_1.jpg").apply { writeText("old") } }

    @Test
    fun oldFileSurvivesUntilNewFileIsPublishedAndCacheKeyChanges() {
        val other = folder.newFile("cover_10.png")
        val original = old
        var current = original
        for (text in listOf("first", "second")) {
            val previous = current
            runBlocking {
                manager.update(1, { it.writeText(text) }) { file ->
                    assertTrue(previous.exists())
                    current = checkNotNull(file)
                    assertEquals(text, current.readText())
                    assertNotEquals(previous, current)
                    true
                }
            }
            assertFalse(previous.exists())
        }
        assertTrue(other.exists())
        assertEquals(2, folder.root.listFiles()!!.size)
    }

    @Test
    fun unsuccessfulDatabaseUpdateKeepsOriginalAndRemovesPendingFile() {
        val original = old
        assertThrows(IOException::class.java) {
            runBlocking { manager.update(1, { it.writeText("new") }) { false } }
        }
        assertEquals("old", original.readText())
        assertEquals(listOf(original), folder.root.listFiles()!!.toList())
    }

    @Test
    fun interruptedCopyAndEmptyImageNeverReachTheDatabase() {
        val original = old
        assertThrows(CancellationException::class.java) {
            runBlocking {
                manager.update(1, { file ->
                    file.writeText("partial")
                    throw CancellationException()
                }) { error("Unexpected update") }
            }
        }
        assertThrows(IOException::class.java) {
            runBlocking { manager.update(1, {}) { error("Unexpected update") } }
        }
        assertEquals(listOf(original), folder.root.listFiles()!!.toList())
    }

    @Test
    fun removalClearsPointerBeforeDeletingLocalFile() {
        val original = old
        runBlocking {
            manager.update(1, null) { file ->
                assertNull(file)
                assertTrue(original.exists())
                true
            }
        }
        assertFalse(original.exists())
    }
}
