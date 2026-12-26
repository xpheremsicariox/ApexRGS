package com.pheremsicario.apexrgs.lib.library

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
    fun missingRemovedByCompletedOwningScanIncludingEmptyFolder() {
        // Folder emptied in the file manager, listing completed, entry
        // owned by that folder: remove.
        val assessment =
            assessMissingEntry(
                ownedByCompletedScan = true,
                probe = EntryPresence.MISSING,
                anyListingIncomplete = false,
            )
        assertTrue(assessment.remove)
    }

    @Test
    fun schemeMismatchMissingProvedByProbe() {
        // file:// entry while the selected SAF folder scanned (or the
        // reverse): scheme completion proves nothing, but a direct probe
        // with a readable folder and absent file does.
        val assessment =
            assessMissingEntry(
                ownedByCompletedScan = false,
                probe = EntryPresence.MISSING,
                anyListingIncomplete = false,
            )
        assertTrue(assessment.remove)
    }

    @Test
    fun inaccessibleFolderKeepsEntryWithReason() {
        val incomplete =
            assessMissingEntry(
                ownedByCompletedScan = false,
                probe = EntryPresence.UNCHECKABLE,
                anyListingIncomplete = true,
            )
        assertFalse(incomplete.remove)
        assertEquals(MissingKeepReason.LISTING_INCOMPLETE, incomplete.keepReason)

        val inaccessible =
            assessMissingEntry(
                ownedByCompletedScan = false,
                probe = EntryPresence.UNCHECKABLE,
                anyListingIncomplete = false,
            )
        assertFalse(inaccessible.remove)
        assertEquals(MissingKeepReason.FOLDER_INACCESSIBLE, inaccessible.keepReason)
    }

    @Test
    fun fileStillExistsElsewhereKeepsEntry() {
        // Duplicate copy outside the scanned folder: entry file exists, so
        // it is kept and the report says why. A cache copy never probes as
        // the entry URI, so it cannot keep a ghost alive.
        val assessment =
            assessMissingEntry(
                ownedByCompletedScan = false,
                probe = EntryPresence.EXISTS,
                anyListingIncomplete = false,
            )
        assertFalse(assessment.remove)
        assertEquals(MissingKeepReason.FILE_STILL_EXISTS, assessment.keepReason)
    }

    @Test
    fun probeClassificationGuards() {
        assertEquals(EntryPresence.EXISTS, classifyFileProbe(exists = true, parentReadable = false))
        assertEquals(EntryPresence.MISSING, classifyFileProbe(exists = false, parentReadable = true))
        // Scoped storage hiding a shared-storage file is not proof.
        assertEquals(EntryPresence.UNCHECKABLE, classifyFileProbe(exists = false, parentReadable = false))

        assertEquals(
            EntryPresence.EXISTS,
            classifyDocumentProbe(documentFound = true, folderAccessible = false),
        )
        assertEquals(
            EntryPresence.MISSING,
            classifyDocumentProbe(documentFound = false, folderAccessible = true),
        )
        // Unmounted card / revoked grant: empty result proves nothing.
        assertEquals(
            EntryPresence.UNCHECKABLE,
            classifyDocumentProbe(documentFound = false, folderAccessible = false),
        )
        assertEquals(
            EntryPresence.UNCHECKABLE,
            classifyDocumentProbe(documentFound = null, folderAccessible = true),
        )
    }

    @Test
    fun ownershipIsSegmentAware() {
        assertTrue(isPathUnderRoot("/storage/emulated/0/ROMs/ps2/game.iso", "/storage/emulated/0/ROMs"))
        assertTrue(isPathUnderRoot("/storage/emulated/0/ROMs", "/storage/emulated/0/ROMs/"))
        assertFalse(isPathUnderRoot("/storage/emulated/0/ROMs2/game.iso", "/storage/emulated/0/ROMs"))
        assertFalse(isPathUnderRoot("/storage/emulated/0/Download/game.iso", "/storage/emulated/0/ROMs"))

        assertTrue(isDocumentUnderTree("primary:ROMs/ps2/game.iso", "primary:ROMs"))
        assertFalse(isDocumentUnderTree("primary:ROMs2/game.iso", "primary:ROMs"))
        assertFalse(isDocumentUnderTree("primary:Download/game.iso", "primary:ROMs"))
    }

    @Test
    fun manualCleanupPartitionsMissingAndUncheckable() {
        val entries =
            listOf(
                MissingGameEntry(1, "Ghost", "ps2", "ghost.iso", EntryPresence.MISSING),
                MissingGameEntry(2, "Locked", "ps2", "locked.iso", EntryPresence.UNCHECKABLE),
                MissingGameEntry(3, "Gone", "gc", "gone.iso", EntryPresence.MISSING),
            )
        val (missing, uncheckable) = partitionMissingEntries(entries)
        assertEquals(listOf(1, 3), missing.map { it.gameId })
        assertEquals(listOf(2), uncheckable.map { it.gameId })
    }

    @Test
    fun resetIndexPreservesSavesSettingsAndLayouts() {
        assertTrue(LibraryResetScope.cleared.contains("game entries"))
        assertTrue(LibraryResetScope.cleared.contains("favorites"))
        assertTrue(LibraryResetScope.preserved.contains("game files"))
        assertTrue(LibraryResetScope.preserved.contains("saves"))
        assertTrue(LibraryResetScope.preserved.contains("settings"))
        assertTrue(LibraryResetScope.preserved.contains("controller layouts"))
        assertTrue(LibraryResetScope.cleared.intersect(LibraryResetScope.preserved.toSet()).isEmpty())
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
