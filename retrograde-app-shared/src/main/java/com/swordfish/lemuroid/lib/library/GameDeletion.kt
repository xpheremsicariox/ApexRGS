package com.swordfish.lemuroid.lib.library

import java.util.Locale

/** One physical file belonging to a library entry. */
data class DeletionCandidate(
    val uri: String,
    val name: String,
    val sizeBytes: Long?,
    val isPrimary: Boolean,
    val sharedWithOtherGame: Boolean = false,
)

/**
 * Everything the delete confirmation needs to show before anything is touched.
 * Shared files are never deleted while another library entry still uses them.
 */
data class GameDeletePlan(
    val gameId: Int,
    val gameName: String,
    val files: List<DeletionCandidate>,
    val needsWritePermission: Boolean = false,
) {
    val filesToDelete: List<DeletionCandidate> get() = files.filterNot { it.sharedWithOtherGame }
    val sharedFilesKept: List<DeletionCandidate> get() = files.filter { it.sharedWithOtherGame }
}

/** Primary file first, linked files after, each physical URI once. */
fun planGameDeletion(
    gameId: Int,
    gameName: String,
    primary: DeletionCandidate,
    linked: List<DeletionCandidate>,
    sharedUris: Set<String>,
    needsWritePermission: Boolean = false,
): GameDeletePlan {
    val files =
        (listOf(primary.copy(isPrimary = true)) + linked.map { it.copy(isPrimary = false) })
            .distinctBy { it.uri }
            .map { it.copy(sharedWithOtherGame = it.uri in sharedUris) }
    return GameDeletePlan(gameId, gameName, files, needsWritePermission)
}

enum class DeletedFileState {
    DELETED,
    ALREADY_ABSENT,
    SHARED_KEPT,
    FAILED,
}

data class GameDeleteOutcome(
    val states: Map<String, DeletedFileState>,
    val primaryUri: String,
) {
    val deletedCount: Int get() = states.values.count { it == DeletedFileState.DELETED }
    val alreadyAbsentCount: Int get() = states.values.count { it == DeletedFileState.ALREADY_ABSENT }
    val failedUris: List<String> get() = states.filterValues { it == DeletedFileState.FAILED }.keys.toList()

    /**
     * The library entry goes away only when its main file is gone (deleted,
     * already absent, or kept solely for another entry). If the main file
     * could not be deleted, the entry stays so the user can retry.
     */
    val shouldRemoveEntry: Boolean
        get() = states[primaryUri] != null && states[primaryUri] != DeletedFileState.FAILED
}

/** What a scan could prove about a file that is no longer in the results. */
enum class ScanPresence {
    /** Seen during the scan. */
    PRESENT,

    /** Its folder was fully listed and the file was not there: truly gone. */
    ABSENT_FROM_COMPLETED_SCAN,

    /** Folder unreadable, permission revoked, storage unmounted, or provider off. */
    INACCESSIBLE,
}

/** Only a demonstrably absent file may auto-remove its library entry. */
fun shouldAutoRemoveMissing(presence: ScanPresence): Boolean = presence == ScanPresence.ABSENT_FROM_COMPLETED_SCAN

/**
 * A missing game may be auto-removed only when a provider that serves its
 * URI scheme finished listing a configured folder. A provider that is off,
 * unconfigured, or failed mid-listing proves nothing about its games.
 */
fun missingGamePresence(
    gameUri: String,
    completedSchemes: Set<String>,
): ScanPresence {
    val scheme = gameUri.substringBefore(':', missingDelimiterValue = "")
    return if (scheme.isNotEmpty() && scheme in completedSchemes) {
        ScanPresence.ABSENT_FROM_COMPLETED_SCAN
    } else {
        ScanPresence.INACCESSIBLE
    }
}

/** Result of one library scan, for the cleanup notice. */
data class LibraryCleanupResult(
    val removedGameNames: List<String> = emptyList(),
    val orphanLinkedFileNames: List<String> = emptyList(),
    val keptMissingCount: Int = 0,
    val incompleteProviderIds: List<String> = emptyList(),
) {
    val hasNotice: Boolean
        get() =
            removedGameNames.isNotEmpty() ||
                orphanLinkedFileNames.isNotEmpty() ||
                incompleteProviderIds.isNotEmpty() ||
                keptMissingCount > 0
}

fun formatFileSize(sizeBytes: Long?): String {
    if (sizeBytes == null || sizeBytes < 0) return "size unknown"
    if (sizeBytes < 1024) return "$sizeBytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = sizeBytes.toDouble()
    var unit = "B"
    for (next in units) {
        if (value < 1024) break
        value /= 1024
        unit = next
    }
    return if (value >= 100) {
        String.format(Locale.US, "%.0f %s", value, unit)
    } else {
        String.format(Locale.US, "%.1f %s", value, unit)
    }
}
