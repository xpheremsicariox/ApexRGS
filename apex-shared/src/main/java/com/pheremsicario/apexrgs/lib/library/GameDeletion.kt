package com.pheremsicario.apexrgs.lib.library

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

/** Direct existence check for one library entry's main file. */
enum class EntryPresence {
    /** The file is there. A cache copy never counts; only the entry URI. */
    EXISTS,

    /** Folder is readable and the file is demonstrably gone. */
    MISSING,

    /** Permission revoked, folder unmounted/unreadable, or provider error. */
    UNCHECKABLE,
}

/** Why a missing-from-scan entry was kept, for the scan report. */
enum class MissingKeepReason {
    FOLDER_INACCESSIBLE,
    LISTING_INCOMPLETE,
    FILE_STILL_EXISTS,
}

data class MissingAssessment(
    val remove: Boolean,
    val keepReason: MissingKeepReason? = null,
)

/**
 * Decide a missing-from-scan entry. Removal needs proof: either a completed
 * listing of the folder that owns the entry did not contain it, or a direct
 * probe found the folder readable and the file gone. Scheme alone is not
 * proof: a completed listing of some other folder (internal ROMs vs the
 * selected SAF folder, file:// vs content://) says nothing about this entry,
 * and one unreadable file must not keep every ghost entry forever.
 */
fun assessMissingEntry(
    ownedByCompletedScan: Boolean,
    probe: EntryPresence,
    anyListingIncomplete: Boolean,
): MissingAssessment =
    when {
        ownedByCompletedScan -> MissingAssessment(remove = true)
        probe == EntryPresence.MISSING -> MissingAssessment(remove = true)
        probe == EntryPresence.EXISTS ->
            MissingAssessment(remove = false, keepReason = MissingKeepReason.FILE_STILL_EXISTS)
        anyListingIncomplete ->
            MissingAssessment(remove = false, keepReason = MissingKeepReason.LISTING_INCOMPLETE)
        else ->
            MissingAssessment(remove = false, keepReason = MissingKeepReason.FOLDER_INACCESSIBLE)
    }

/** file:// probe: absent only counts when the parent folder can be listed. */
fun classifyFileProbe(
    exists: Boolean,
    parentReadable: Boolean,
): EntryPresence =
    when {
        exists -> EntryPresence.EXISTS
        parentReadable -> EntryPresence.MISSING
        else -> EntryPresence.UNCHECKABLE
    }

/**
 * content:// probe: [documentFound] null means the query itself failed.
 * An empty result only proves deletion when the folder root still answers;
 * an unmounted card or revoked grant must keep entries.
 */
fun classifyDocumentProbe(
    documentFound: Boolean?,
    folderAccessible: Boolean,
): EntryPresence =
    when {
        documentFound == true -> EntryPresence.EXISTS
        documentFound == false && folderAccessible -> EntryPresence.MISSING
        else -> EntryPresence.UNCHECKABLE
    }

/** True when [path] is [root] itself or inside it. Segment-aware. */
fun isPathUnderRoot(
    path: String,
    root: String,
): Boolean {
    val cleanRoot = root.trimEnd('/')
    if (cleanRoot.isEmpty()) return false
    return path == cleanRoot || path.startsWith("$cleanRoot/")
}

/** True when a SAF document ID belongs to the selected tree. */
fun isDocumentUnderTree(
    documentId: String,
    treeDocumentId: String,
): Boolean {
    val cleanTree = treeDocumentId.trimEnd('/')
    if (cleanTree.isEmpty()) return false
    return documentId == cleanTree || documentId.startsWith("$cleanTree/")
}

/** One library entry whose file could not be found, for manual cleanup. */
data class MissingGameEntry(
    val gameId: Int,
    val name: String,
    val systemId: String,
    val fileName: String,
    val presence: EntryPresence,
)

/** Partition probed entries into removable-missing and couldn't-check. */
fun partitionMissingEntries(entries: List<MissingGameEntry>): Pair<List<MissingGameEntry>, List<MissingGameEntry>> =
    entries.filter { it.presence == EntryPresence.MISSING } to
        entries.filter { it.presence == EntryPresence.UNCHECKABLE }

/**
 * What "Reset library index" clears and preserves. The reset only drops the
 * index; it must never touch game files, saves, settings, or layouts, so a
 * factory reset is never the way to clear ghost entries.
 */
object LibraryResetScope {
    val cleared =
        listOf(
            "game entries",
            "linked disc file records",
            "custom covers",
            "favorites",
            "recents",
            "search index",
        )
    val preserved =
        listOf(
            "game files",
            "saves",
            "save states",
            "memory cards",
            "settings",
            "controller layouts",
            "skins",
            "BIOS files",
        )
}

/** Per-folder scan outcome, for the in-app scan report. */
data class ProviderScanReport(
    val providerId: String,
    val configured: Boolean,
    val completed: Boolean,
    val filesFound: Int = 0,
    val error: String? = null,
)

/** Result of one library scan, for the cleanup notice and scan report. */
data class LibraryCleanupResult(
    val removedGameNames: List<String> = emptyList(),
    val orphanLinkedFileNames: List<String> = emptyList(),
    val keptMissingCount: Int = 0,
    val incompleteProviderIds: List<String> = emptyList(),
    val duplicateCards: Int = 0,
    val groupedSelectedEntries: Int = 0,
    val groupedLocalEntries: Int = 0,
    val entriesChecked: Int = 0,
    val filesFound: Int = 0,
    val missingFound: Int = 0,
    val keptReasons: Map<MissingKeepReason, Int> = emptyMap(),
    val providerReports: List<ProviderScanReport> = emptyList(),
    val identificationErrors: Int = 0,
    val identificationIssues: List<String> = emptyList(),
    /** "game.cue → missing GAME.BIN" lines for the scan report. */
    val brokenManifests: List<String> = emptyList(),
    /** Unsupported PS1 files and rejected PS2 images, with the reason. */
    val unsupportedDiscFiles: List<String> = emptyList(),
) {
    val hasNotice: Boolean
        get() =
            removedGameNames.isNotEmpty() ||
                orphanLinkedFileNames.isNotEmpty() ||
                incompleteProviderIds.isNotEmpty() ||
                brokenManifests.isNotEmpty() ||
                unsupportedDiscFiles.isNotEmpty() ||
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
