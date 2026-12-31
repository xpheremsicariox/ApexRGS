package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LibraryDuplicatesTest {
    private fun game(id: Int) =
        Game(
            id = id,
            title = "Kart (Europe)",
            fileName = "Kart (Europe).z64",
            fileUri = "content://selected/$id",
            systemId = "n64",
            developer = null,
            coverFrontUrl = null,
            lastIndexedAt = 1L,
        )

    private fun archive(vararg entries: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEachIndexed { index, data ->
                zip.putNextEntry(ZipEntry("$index.z64"))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test
    fun fourCardsIncludeZipNumberedImportAndAlternateGrant() {
        val rows =
            listOf(
                game(1).copy(fileUri = "content://old/2"),
                game(2).copy(isFavorite = true),
                game(3).copy(fileUri = "file:///Kart.zip"),
                game(4).copy(title = "Kart (Europe) (2)", fileName = "Kart (Europe) (2).z64"),
            )
        val copies =
            LibraryDuplicates.find(rows, rows.drop(1).map { it.fileUri }.toSet(), { it.substringAfterLast('/') }, {}) {
                when (it.id) {
                    1 -> error("Stale grant")
                    3 -> archive("data").inputStream()
                    else -> "data".byteInputStream()
                }
            }
        assertEquals(mapOf(1 to 2, 3 to 2, 4 to 2), copies)
    }

    @Test
    fun onePrimaryEvenForMultipleGrantsToTheSecondary() {
        val rows = listOf(game(1), game(2), game(3).copy(lastPlayedAt = 100))
        val copies =
            LibraryDuplicates.find(rows, emptySet(), { it.replace("/2", "/1") }, {}) {
                "data".byteInputStream()
            }
        assertEquals(mapOf(1 to 3, 2 to 3), copies)
    }

    @Test
    fun sameNameAloneNeverHidesRevisionsUnreadableFilesOrOtherSystems() {
        val rows = (1..6).map(::game) + game(7).copy(systemId = "gba")
        val copies =
            LibraryDuplicates.find(rows, emptySet(), { it }, {}) {
                when (it.id) {
                    1 -> "data".byteInputStream()
                    2 -> "diff".byteInputStream()
                    3 -> archive("data", "second").inputStream()
                    4 -> null
                    5 -> throw SecurityException()
                    6 -> "".byteInputStream()
                    else -> "data".byteInputStream()
                }
            }
        assertTrue(copies.isEmpty())
    }

    @Test
    fun skipUniqueRomsAndDiscSetsAndPropagateCancellation() {
        var reads = 0
        val rows = listOf(game(1), game(2).copy(systemId = "psx"), game(3).copy(systemId = "psx"))
        LibraryDuplicates.find(rows, emptySet(), { it }, {}) {
            reads++
            null
        }
        assertEquals(0, reads)
        assertThrows(CancellationException::class.java) {
            LibraryDuplicates.find(listOf(game(1), game(2)), emptySet(), { it }, {}) {
                throw CancellationException()
            }
        }
    }
}
