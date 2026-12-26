package com.pheremsicario.apexrgs.app.shared.library

import com.pheremsicario.apexrgs.lib.library.EntryPresence
import com.pheremsicario.apexrgs.lib.library.MissingGameEntry
import com.pheremsicario.apexrgs.lib.library.covers.CustomCoverManager
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.partitionMissingEntries
import com.pheremsicario.apexrgs.lib.storage.StorageProviderRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manual escape hatches for ghost library entries, so clearing them never
 * requires clearing app data or a factory reset. Everything here removes
 * library entries only: game files, saves, states, settings, controller
 * layouts and skins are never touched.
 */
class LibraryMaintenanceManager(
    private val apexDb: ApexDatabase,
    private val storageProviderRegistry: StorageProviderRegistry,
    private val customCoverManager: CustomCoverManager,
) {
    data class MissingReport(
        val missing: List<MissingGameEntry>,
        val uncheckable: List<MissingGameEntry>,
        val presentCount: Int,
        val entriesChecked: Int,
    )

    /**
     * Probe every entry's main file directly. MISSING means the folder is
     * readable and the file is gone; UNCHECKABLE means permission revoked,
     * storage unmounted, or the provider would not answer. Cache copies
     * never count as existence, and a duplicate copy elsewhere does not
     * keep a stale entry alive.
     */
    suspend fun scanMissing(): MissingReport =
        withContext(Dispatchers.IO) {
            val games = apexDb.gameDao().selectAll()
            val probed = mutableListOf<MissingGameEntry>()
            var present = 0
            for (game in games) {
                val scheme = game.fileUri.substringBefore(':', "")
                val presence =
                    storageProviderRegistry.providers
                        .firstOrNull { scheme in it.uriSchemes }
                        ?.probeUri(game.fileUri)
                        ?: EntryPresence.UNCHECKABLE
                if (presence == EntryPresence.EXISTS) {
                    present++
                } else {
                    probed.add(
                        MissingGameEntry(
                            gameId = game.id,
                            name = game.displayName(),
                            systemId = game.systemId,
                            fileName = game.fileName,
                            presence = presence,
                        ),
                    )
                }
            }
            val (missing, uncheckable) = partitionMissingEntries(probed)
            MissingReport(
                missing = missing,
                uncheckable = uncheckable,
                presentCount = present,
                entriesChecked = games.size,
            )
        }

    /** Remove entries by id. Favorites/recents/search rows go with the row. */
    suspend fun removeEntries(gameIds: Collection<Int>): Int =
        withContext(Dispatchers.IO) {
            if (gameIds.isEmpty()) return@withContext 0
            var removed = 0
            for (chunk in gameIds.chunked(200)) {
                val games = apexDb.gameDao().selectByIds(chunk.toList())
                if (games.isEmpty()) continue
                apexDb.gameDao().delete(games)
                customCoverManager.deleteCoversForGames(games)
                removed += games.size
            }
            removed
        }

    /**
     * Clear the whole library index (entries, linked-file records via
     * cascade, custom covers, favorites, recents, search) so the next scan
     * rebuilds it from the configured folders. Files, saves, states,
     * settings, layouts and skins are preserved by construction: only the
     * games table and custom cover images are touched.
     */
    suspend fun resetLibraryIndex(): Int =
        withContext(Dispatchers.IO) {
            val games = apexDb.gameDao().selectAll()
            var removed = 0
            for (chunk in games.chunked(200)) {
                apexDb.gameDao().delete(chunk)
                customCoverManager.deleteCoversForGames(chunk)
                removed += chunk.size
            }
            removed
        }
}
