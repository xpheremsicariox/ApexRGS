package com.pheremsicario.apexrgs.lib.storage.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CacheCleanerTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun trimsOldestCopiesFirstAndLeavesCacheAtLimitAlone() {
        val old = saved("old", 1000)
        val newer = saved("new", 2000)
        val files = sequenceOf(newer, old)
        assertEquals(8L, runBlocking { trimGameCache(files, 8) })
        assertTrue(old.exists())
        assertEquals(4L, runBlocking { trimGameCache(files, 4) })
        assertFalse(old.exists())
        assertTrue(newer.exists())
    }

    @Test
    fun skipsActiveCopiesAndRemovesAbandonedWrites() {
        val now = System.currentTimeMillis()
        val recent = saved(".rom-1.part", now)
        val abandoned = saved(".rom-2.part", 1000)
        runBlocking { trimGameCache(folder.root.walk(), 0, now) }
        assertTrue(recent.exists())
        assertFalse(abandoned.exists())
    }

    @Test
    fun cacheHitDuringCleanupProtectsFileAndDoesNotExhaustList() {
        val game = saved("game", 1000)
        val files =
            sequence {
                yield(game)
                assertTrue(game.setLastModified(2000))
            }
        assertEquals(4L, runBlocking { trimGameCache(files, 0) })
        assertTrue(game.exists())
    }

    private fun saved(
        name: String,
        time: Long,
    ): File =
        folder.newFile(name).apply {
            writeBytes(ByteArray(4))
            assertTrue(setLastModified(time))
        }
}
