package com.pheremsicario.apexrgs.lib.library.covers

import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Serialize cover changes so two edits cannot clean up each other's files. */
class CustomCoverManager(private val directory: () -> File) {
    private val edits = Mutex()

    suspend fun update(
        gameId: Int,
        write: (suspend (File) -> Unit)?,
        publish: suspend (File?) -> Boolean,
    ) = withContext(Dispatchers.IO) {
        edits.withLock {
            val folder = directory()
            if (write != null && !folder.isDirectory && !folder.mkdirs()) {
                throw IOException(
                    "Cannot create cover folder",
                )
            }
            // A new URI also prevents Coil from returning a cached copy of the old image.
            val pending = if (write == null) null else File.createTempFile("cover_$gameId.", ".png", folder)
            var committed = false
            try {
                if (pending != null && write != null) {
                    write(pending)
                    if (pending.length() == 0L) throw IOException("Empty cover")
                }
                currentCoroutineContext().ensureActive()
                // Once Room has committed the pointer, cancellation must not discard the new file.
                withContext(NonCancellable) {
                    if (!publish(pending)) throw IOException("Game no longer in library")
                    committed = true
                    prune(folder, setOf(gameId), pending)
                }
            } finally {
                if (!committed) pending?.delete()
            }
        }
    }

    suspend fun deleteCoversForGames(games: List<Game>) {
        if (games.isEmpty()) return
        edits.withLock { prune(directory(), games.mapTo(mutableSetOf()) { it.id }, null) }
    }

    private fun prune(
        folder: File,
        ids: Set<Int>,
        keep: File?,
    ) {
        // Also recognize older cover_ID.jpg and cover_ID.webp names.
        folder.listFiles()?.forEach { file ->
            if (file == keep || !file.name.startsWith("cover_")) return@forEach
            val id = file.name.substringAfter("cover_").substringBefore('.').toIntOrNull()
            if (id != null && id in ids && file.isFile) file.delete()
        }
    }
}
