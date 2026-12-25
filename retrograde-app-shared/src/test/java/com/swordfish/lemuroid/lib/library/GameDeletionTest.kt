package com.swordfish.lemuroid.lib.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDeletionTest {
    private fun candidate(
        uri: String,
        name: String = uri.substringAfterLast('/'),
        primary: Boolean = false,
    ) = DeletionCandidate(uri, name, 1024, primary)

    @Test
    fun groupedPlanListsPrimaryAndLinkedOnce() {
        val plan =
            planGameDeletion(
                gameId = 7,
                gameName = "Resident Evil",
                primary = candidate("content://roms/re.cue"),
                linked =
                    listOf(
                        candidate("content://roms/re.bin"),
                        candidate("content://roms/re.bin"),
                        candidate("content://roms/track2.bin"),
                    ),
                sharedUris = emptySet(),
            )
        assertEquals(
            listOf("re.cue", "re.bin", "track2.bin"),
            plan.files.map { it.name },
        )
        assertTrue(plan.files.first().isPrimary)
        assertEquals(3, plan.filesToDelete.size)
        assertTrue(plan.sharedFilesKept.isEmpty())
    }

    @Test
    fun sharedFilesAreKeptNotDeleted() {
        val plan =
            planGameDeletion(
                gameId = 7,
                gameName = "Disc 1",
                primary = candidate("file:///roms/disc1.m3u"),
                linked = listOf(candidate("file:///roms/shared.bin")),
                sharedUris = setOf("file:///roms/shared.bin"),
            )
        assertEquals(listOf("disc1.m3u"), plan.filesToDelete.map { it.name })
        assertEquals(listOf("shared.bin"), plan.sharedFilesKept.map { it.name })
    }

    @Test
    fun entryRemovedWhenPrimaryGoneEvenIfLinkedDeleteFails() {
        val outcome =
            GameDeleteOutcome(
                states =
                    mapOf(
                        "file:///re.cue" to DeletedFileState.DELETED,
                        "file:///re.bin" to DeletedFileState.FAILED,
                    ),
                primaryUri = "file:///re.cue",
            )
        assertTrue(outcome.shouldRemoveEntry)
        assertEquals(listOf("file:///re.bin"), outcome.failedUris)
        assertEquals(1, outcome.deletedCount)
    }

    @Test
    fun entryKeptWhenPrimaryDeleteFails() {
        val outcome =
            GameDeleteOutcome(
                states =
                    mapOf(
                        "file:///re.cue" to DeletedFileState.FAILED,
                        "file:///re.bin" to DeletedFileState.DELETED,
                    ),
                primaryUri = "file:///re.cue",
            )
        assertFalse(outcome.shouldRemoveEntry)
    }

    @Test
    fun entryRemovedWhenPrimaryAlreadyAbsentOrSharedKept() {
        assertTrue(
            GameDeleteOutcome(
                mapOf("file:///re.cue" to DeletedFileState.ALREADY_ABSENT),
                "file:///re.cue",
            ).shouldRemoveEntry,
        )
        assertTrue(
            GameDeleteOutcome(
                mapOf("file:///shared.bin" to DeletedFileState.SHARED_KEPT),
                "file:///shared.bin",
            ).shouldRemoveEntry,
        )
    }

    @Test
    fun orphanRemovalOnlyWhenFolderListedCompletely() {
        // Deleted in the file manager, folder still readable: clean up.
        assertTrue(
            shouldAutoRemoveMissing(
                missingGamePresence("content://roms/re.cue", setOf("content")),
            ),
        )
        assertTrue(
            shouldAutoRemoveMissing(
                missingGamePresence("file:///roms/re.cue", setOf("file")),
            ),
        )
        // Permission revoked / folder unmounted / provider off: nothing
        // completed for that scheme, so the entry must be kept.
        assertFalse(
            shouldAutoRemoveMissing(
                missingGamePresence("content://roms/re.cue", setOf("file")),
            ),
        )
        assertFalse(
            shouldAutoRemoveMissing(
                missingGamePresence("content://roms/re.cue", emptySet()),
            ),
        )
        assertFalse(shouldAutoRemoveMissing(ScanPresence.INACCESSIBLE))
        assertFalse(shouldAutoRemoveMissing(ScanPresence.PRESENT))
    }

    @Test
    fun cleanupNoticeOnlyWhenSomethingHappened() {
        assertFalse(LibraryCleanupResult().hasNotice)
        assertTrue(LibraryCleanupResult(removedGameNames = listOf("Resident Evil")).hasNotice)
        assertTrue(LibraryCleanupResult(orphanLinkedFileNames = listOf("re.bin")).hasNotice)
        assertTrue(LibraryCleanupResult(incompleteProviderIds = listOf("access_framework")).hasNotice)
    }

    @Test
    fun fileSizesAreReadable() {
        assertEquals("size unknown", formatFileSize(null))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("1.0 KB", formatFileSize(1024))
        assertEquals("700 MB", formatFileSize(700L * 1024 * 1024))
        assertEquals("1.5 GB", formatFileSize(1536L * 1024 * 1024))
    }
}
