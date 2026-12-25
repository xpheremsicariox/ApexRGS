package com.pheremsicario.apexrgs.lib.library

import com.pheremsicario.apexrgs.lib.library.db.entity.DataFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow

/** Only a completely enumerated library can tell us which games disappeared. */
internal suspend fun Flow<Collection<Int>>.missingAfterScan(initialIds: Collection<Int>): Set<Int> {
    val remaining = initialIds.toMutableSet()
    collect { found ->
        for (id in found) remaining.remove(id)
    }
    currentCoroutineContext().ensureActive()
    return remaining
}

/** Row IDs and indexing timestamps are bookkeeping. Keep the order of disc and track files. */
internal fun changedDataFiles(
    games: Collection<Int>,
    stored: List<DataFile>,
    scanned: List<DataFile>,
): List<Int> {
    val previous = stored.groupBy { it.gameId }
    val current = scanned.groupBy { it.gameId }
    return games.filter { id ->
        val before = previous[id].orEmpty()
        val after = current[id].orEmpty()
        before.size != after.size ||
            before.indices.any { index ->
                val a = before[index]
                val b = after[index]
                a.fileUri != b.fileUri || a.fileName != b.fileName || a.path != b.path
            }
    }
}
