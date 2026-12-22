/*
 * GameLibrary.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.common.coroutines.batchWithSizeAndTime
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.covers.LibretroArtwork
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.metadata.GameMetadata
import com.swordfish.lemuroid.lib.library.metadata.GameMetadataProvider
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import com.swordfish.lemuroid.lib.storage.StorageProviderRegistry
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.io.IOException

class LemuroidLibrary(
    private val retrogradedb: RetrogradeDatabase,
    private val storageProviderRegistry: Lazy<StorageProviderRegistry>,
    private val gameMetadataProvider: Lazy<GameMetadataProvider>,
    private val biosManager: BiosManager,
    private val customCoverManager: CustomCoverManager,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun indexLibrary() {
        val startedAtMs = System.currentTimeMillis()
        val providers = storageProviderRegistry.get().enabledProviders
        check(providers.any()) { "No storage providers enabled" }
        val metadata = gameMetadataProvider.get()
        val games = retrogradedb.gameDao()
        val missing =
            providers.asFlow()
                .flatMapConcat { provider ->
                    provider.listBaseStorageFiles()
                        .flatMapConcat { StorageFilesMerger.mergeDataFiles(provider, it).asFlow() }
                        .batchWithSizeAndTime(MAX_BUFFER_SIZE, MAX_TIME)
                        .map { processBatch(it, provider, startedAtMs, metadata) }
                }
                .missingAfterScan(games.selectIds())

        // A failed or cancelled scan must never treat an unread directory as a deletion.
        for (ids in missing.chunked(MAX_BUFFER_SIZE)) {
            currentCoroutineContext().ensureActive()
            val removed = games.selectByIds(ids)
            games.delete(removed)
            customCoverManager.deleteCoversForGames(removed)
        }
        currentCoroutineContext().ensureActive()
        biosManager.deleteBiosBefore(startedAtMs)
        Timber.i("Library indexing completed in: ${System.currentTimeMillis() - startedAtMs} ms")
    }

    private suspend fun processBatch(
        batch: List<GroupedStorageFiles>,
        provider: StorageProvider,
        startedAtMs: Long,
        metadata: GameMetadataProvider,
    ): Collection<Int> {
        val files =
            batch.filterNot { PlayStationFolders.isRetiredFolder(it.primaryFile.path) }
                .associateBy { it.primaryFile.uri.toString() }
        if (files.isEmpty()) return emptyList()
        val games = retrogradedb.gameDao()
        val known = games.selectIndexedGames(files.keys.toList()).associateBy { it.fileUri }
        val corrections = mutableMapOf<Int, Pair<SystemID, String>>()
        val cubeCorrections = mutableMapOf<Int, Pair<String, String>>()
        val tracks = mutableListOf<DataFile>()
        val additions = mutableListOf<Pair<GroupedStorageFiles, Game>>()
        for ((uri, group) in files) {
            currentCoroutineContext().ensureActive()
            val file = group.primaryFile
            val folder = PlayStationFolders.systemForFile(file.path)
            val extension = file.extension.lowercase()
            val inspectCube = extension in setOf("iso", "gcm", "rvz", "tgc", "zip")
            val cubeCandidate = inspectCube && (folder == null || folder.id == SystemID.GAMECUBE)
            val cubeName =
                if (cubeCandidate) {
                    try {
                        provider.getInputStream(file.uri)?.let { input ->
                            if (extension == "zip") {
                                GameCubeDisc.firstZipGame(input)
                            } else {
                                file.name.takeIf { GameCubeDisc.matches(input, extension) }
                            }
                        }
                    } catch (e: IOException) {
                        Timber.w(e, "Cannot inspect GameCube disc header")
                        null
                    }
                } else {
                    null
                }
            val requiresCubeHeader = extension in setOf("gcm", "rvz", "tgc") || folder?.id == SystemID.GAMECUBE
            val target =
                if (cubeName != null) {
                    SystemID.GAMECUBE
                } else if (cubeCandidate && requiresCubeHeader) {
                    null
                } else {
                    PlayStationFolders.supportedSystem(folder, extension)
                }
            val previous = known[uri]
            if (previous != null) {
                group.dataFiles.mapTo(tracks) { convertIntoDataFile(previous.id, it, startedAtMs) }
                if (cubeName != null) {
                    cubeCorrections[previous.id] = cubeName to cubeName.substringAfterLast('/').substringBeforeLast('.')
                } else if (target != null && target.dbname != previous.systemId) {
                    corrections[previous.id] = target to file.extensionlessName
                }
                continue
            }

            // Keep PS2 disc images out of the PS1 serial scanner and avoid reading large files.
            val game =
                if (folder?.id == SystemID.PS2 || (folder?.id == SystemID.GAMECUBE && inspectCube) ||
                    extension in setOf("gcm", "rvz", "tgc") || cubeName != null
                ) {
                    if (target == null) continue
                    gameFromFolder(file.copy(name = cubeName ?: file.name), target, startedAtMs)
                } else {
                    val detected = identifyGame(group, provider, metadata, startedAtMs)
                    if (target != null && detected?.systemId != target.dbname) {
                        gameFromFolder(file, target, startedAtMs)
                    } else {
                        detected
                    }
                }
            if (game != null) additions.add(group to game)
        }

        // Avoid rewriting every game and triggering a full-text search index rebuild for each row.
        val dataFiles = retrogradedb.dataFileDao()
        val ids = known.values.map { it.id }
        val stored = if (ids.isEmpty()) emptyList() else dataFiles.selectForGames(ids)
        val changed = changedDataFiles(ids, stored, tracks)
        if (changed.isNotEmpty() || additions.isNotEmpty() ||
            corrections.isNotEmpty() || cubeCorrections.isNotEmpty()
        ) {
            currentCoroutineContext().ensureActive()
            retrogradedb.runInTransaction {
                corrections.forEach { (id, correction) ->
                    games.correctSystem(id, correction.first.dbname, correction.second)
                }
                cubeCorrections.forEach { (id, correction) ->
                    games.correctGameCube(
                        id,
                        correction.first,
                        correction.second,
                        LibretroArtwork.boxArt("Nintendo - GameCube", correction.second),
                    )
                }
                val pending = tracks.filterTo(mutableListOf()) { it.gameId in changed }
                if (changed.isNotEmpty()) dataFiles.deleteForGames(changed)
                if (additions.isNotEmpty()) {
                    val newIds = retrogradedb.gameDao().insert(additions.map { it.second })
                    additions.forEachIndexed { i, (group, _) ->
                        group.dataFiles.mapTo(pending) { convertIntoDataFile(newIds[i].toInt(), it, startedAtMs) }
                    }
                }
                if (pending.isNotEmpty()) dataFiles.insert(pending)
            }
        }
        return ids
    }

    private fun gameFromFolder(
        file: BaseStorageFile,
        system: SystemID,
        startedAtMs: Long,
    ) = Game(
        fileName = file.name,
        fileUri = file.uri.toString(),
        title = file.extensionlessName.substringAfterLast('/'),
        systemId = system.dbname,
        developer = null,
        coverFrontUrl =
            if (system == SystemID.GAMECUBE) {
                LibretroArtwork.boxArt("Nintendo - GameCube", file.extensionlessName.substringAfterLast('/'))
            } else {
                null
            },
        lastIndexedAt = startedAtMs,
    )

    private fun convertIntoDataFile(
        gameId: Int,
        baseStorageFile: BaseStorageFile,
        startedAtMs: Long,
    ): DataFile {
        return DataFile(
            gameId = gameId,
            fileUri = baseStorageFile.uri.toString(),
            fileName = baseStorageFile.name,
            lastIndexedAt = startedAtMs,
            path = baseStorageFile.path,
        )
    }

    private suspend fun identifyGame(
        group: GroupedStorageFiles,
        provider: StorageProvider,
        metadata: GameMetadataProvider,
        startedAtMs: Long,
    ): Game? {
        val parsed = mutableListOf<StorageFile>()
        for (file in sortedFilesForScanning(group)) {
            currentCoroutineContext().ensureActive()
            val storageFile =
                try {
                    provider.getStorageFile(file)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Skipping unreadable file")
                    null
                } ?: continue
            val gameMetadata = metadata.retrieveMetadata(storageFile)
            val game = convertGameMetadataToGame(group, storageFile, gameMetadata, startedAtMs)
            if (game != null) return game
            parsed.add(storageFile)
        }
        // Reuse the parsed checksum. Only open a stream when a matching BIOS needs copying.
        for (file in parsed) {
            biosManager.tryAddBiosAfter(file, startedAtMs) {
                provider.getInputStream(file.uri) ?: throw IOException("Cannot read BIOS")
            }
        }
        return null
    }

    private fun sortedFilesForScanning(groupedStorageFile: GroupedStorageFiles): List<BaseStorageFile> {
        return groupedStorageFile.dataFiles.sortedBy { it.name } + listOf(groupedStorageFile.primaryFile)
    }

    private fun convertGameMetadataToGame(
        groupedStorageFile: GroupedStorageFiles,
        storageFile: StorageFile,
        gameMetadata: GameMetadata?,
        lastIndexedAt: Long,
    ): Game? {
        if (gameMetadata == null) {
            return null
        }

        val gameSystem = GameSystem.all().firstOrNull { it.id.dbname == gameMetadata.system } ?: return null

        // If the databased matched a data file (as with bin/cue) we force link the primary filename
        val fileName =
            if (groupedStorageFile.dataFiles.isNotEmpty()) {
                groupedStorageFile.primaryFile.name
            } else {
                storageFile.name
            }

        return Game(
            fileName = fileName,
            fileUri = groupedStorageFile.primaryFile.uri.toString(),
            title = gameMetadata.name ?: groupedStorageFile.primaryFile.name,
            systemId = gameSystem.id.dbname,
            developer = gameMetadata.developer,
            coverFrontUrl = gameMetadata.thumbnail,
            lastIndexedAt = lastIndexedAt,
        )
    }

    fun getGameFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        val provider = storageProviderRegistry.get()
        return provider.getProvider(game).getGameRomFiles(game, dataFiles, allowVirtualFiles)
    }

    companion object {
        // We batch database updates to avoid unnecessary UI updates.
        const val MAX_BUFFER_SIZE = 200
        const val MAX_TIME = 5000
    }
}
