package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.library.db.entity.DataFile
import com.pheremsicario.apexrgs.lib.storage.scanner.SerialScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class LibraryScanTest {
    @Test
    fun onlyMissingOriginalGamesAreRemovedAcrossBatchesAndProviders() {
        val initial = (1..10000).toList()
        val found = initial.filterNot { it == 201 || it == 9999 } + listOf(2, 10001)
        val missing = runBlocking { found.chunked(200).asFlow().missingAfterScan(initial) }
        assertEquals(setOf(201, 9999), missing)
    }

    @Test
    fun successfullyEmptiedDirectoryRemovesItsGames() {
        val missing = runBlocking { emptyFlow<List<Int>>().missingAfterScan(listOf(1, 2)) }
        assertEquals(setOf(1, 2), missing)
    }

    @Test
    fun freshInstallHasNothingToRemove() {
        val missing = runBlocking { flowOf(listOf(1, 2)).missingAfterScan(emptyList()) }
        assertTrue(missing.isEmpty())
    }

    @Test
    fun failedListingNeverReturnsDeletionCandidates() {
        val batches =
            flow {
                emit(listOf(1))
                throw IOException("SD card unavailable")
            }
        assertThrows(IOException::class.java) {
            runBlocking { batches.missingAfterScan(listOf(1, 2)) }
        }
    }

    @Test
    fun cancellationPropagatesEvenAfterACompleteBatch() {
        val batches =
            flow {
                emit(listOf(1, 2))
                throw CancellationException()
            }
        assertThrows(CancellationException::class.java) {
            runBlocking { batches.missingAfterScan(listOf(1, 2, 3)) }
        }
    }

    private val first = DataFile(1, 7, "disc1.bin", "file:///disc1.bin", 100, "/disc1.bin")
    private val second = DataFile(2, 7, "disc2.bin", "file:///disc2.bin", 100, "/disc2.bin")

    @Test
    fun unchangedTracksDoNotTriggerWritesWhenRowIdsAndScanTimesDiffer() {
        val stored = listOf(first, second)
        val scanned = stored.map { it.copy(id = 0, lastIndexedAt = 200) }
        assertTrue(changedDataFiles(listOf(7, 8), stored, scanned).isEmpty())
    }

    @Test
    fun trackReplacementIncludesOnlyAffectedGames() {
        val unchanged = first.copy(gameId = 8)
        val stored = listOf(first, second, unchanged)
        val changes =
            listOf(
                listOf(first),
                listOf(second, first),
                listOf(first, second.copy(path = "/moved")),
                listOf(first, second.copy(fileName = "renamed.bin")),
                listOf(first, second.copy(fileUri = "file:///moved")),
                listOf(first, first, second),
                emptyList(),
            )
        for (change in changes) {
            assertEquals(listOf(7), changedDataFiles(listOf(7, 8), stored, change + unchanged))
        }
    }

    @Test
    fun cartridgeFilesSkipTheExtraSerialRead() {
        for (name in listOf("game.nes", "game.GBA", "game.sfc", "readme.txt", "game.3DS", "game.nds")) {
            val result = SerialScanner.extractInfo(name) { error("Unexpected serial scan") }
            assertEquals(SerialScanner.DiskInfo(null, null), result)
        }
    }

    @Test
    fun discFormatsOpenAndCloseOneStream() {
        for (name in listOf("game.ISO", "game.bin", "game.pbp")) {
            var opened = 0
            var closed = 0
            SerialScanner.extractInfo(name) {
                opened++
                object : ByteArrayInputStream(ByteArray(65536)) {
                    override fun close() {
                        closed++
                        super.close()
                    }
                }
            }
            assertEquals(1, opened)
            assertEquals(1, closed)
        }
    }
}
