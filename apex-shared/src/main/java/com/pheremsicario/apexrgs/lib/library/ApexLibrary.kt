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

package com.pheremsicario.apexrgs.lib.library

import android.net.Uri
import android.provider.DocumentsContract
import com.pheremsicario.apexrgs.common.coroutines.batchWithSizeAndTime
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.bios.MAX_BIOS_BUNDLE
import com.pheremsicario.apexrgs.lib.bios.MAX_FIRMWARE_BYTES
import com.pheremsicario.apexrgs.lib.game.GameLoaderException
import com.pheremsicario.apexrgs.lib.library.covers.CustomCoverManager
import com.pheremsicario.apexrgs.lib.library.covers.LibretroArtwork
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.DataFile
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.library.metadata.GameMetadata
import com.pheremsicario.apexrgs.lib.library.metadata.GameMetadataProvider
import com.pheremsicario.apexrgs.lib.storage.BaseStorageFile
import com.pheremsicario.apexrgs.lib.storage.GroupedStorageFiles
import com.pheremsicario.apexrgs.lib.storage.StorageFile
import com.pheremsicario.apexrgs.lib.storage.StorageProvider
import com.pheremsicario.apexrgs.lib.storage.StorageProviderRegistry
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.io.File
import java.io.IOException

class ApexLibrary(
    private val apexdb: ApexDatabase,
    private val storageProviderRegistry: Lazy<StorageProviderRegistry>,
    private val gameMetadataProvider: Lazy<GameMetadataProvider>,
    private val biosManager: BiosManager,
    private val customCoverManager: CustomCoverManager,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun indexLibrary(): LibraryCleanupResult {
        val startedAtMs = System.currentTimeMillis()
        val registry = storageProviderRegistry.get()
        val providers = registry.enabledProviders.toList()
        check(providers.any()) { "No storage providers enabled" }
        val metadata = gameMetadataProvider.get()
        val games = apexdb.gameDao()
        val initialIds = games.selectIds()
        val foundIds = mutableSetOf<Int>()
        val scannedFileUris = mutableSetOf<String>()
        val completedProviders = mutableListOf<StorageProvider>()
        val providerReports = mutableListOf<ProviderScanReport>()
        var identificationErrors = 0
        val identificationIssues = mutableListOf<String>()
        val brokenManifests = mutableListOf<String>()
        val unsupportedDiscFiles = mutableListOf<String>()

        // Scan providers one at a time. Listing completion is tracked
        // separately from identification: one unreadable cue, one
        // SecurityException identifying a file, or one bad subfolder used
        // to mark the whole provider incomplete, which kept every ghost
        // entry forever. Now per-file errors are isolated and counted,
        // and only a genuinely incomplete listing keeps entries.
        for (provider in providers) {
            currentCoroutineContext().ensureActive()
            if (!provider.isConfigured) {
                // No folder selected: nothing to list, and not an error to
                // announce on every scan. Its games are simply kept, and
                // the report says so plainly.
                providerReports.add(
                    ProviderScanReport(provider.id, configured = false, completed = false),
                )
                continue
            }
            var providerFiles = 0
            var providerError: String? = null
            try {
                provider
                    .listBaseStorageFiles()
                    .flatMapConcat { files ->
                        val groups =
                            try {
                                val merged = StorageFilesMerger.mergeDataFiles(provider, files)
                                // Broken cue/m3u and lone disc files are
                                // named in the Last scan report instead
                                // of silently vanishing.
                                brokenManifests.addAll(merged.brokenManifests.map { it.describe() })
                                unsupportedDiscFiles.addAll(merged.unsupportedDiscFiles)
                                merged.groups
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // Unreadable manifest: keep files ungrouped
                                // so their entries count as present instead
                                // of poisoning the whole provider scan.
                                identificationErrors++
                                if (identificationIssues.size < MAX_ISSUES) {
                                    identificationIssues.add(
                                        "Could not group disc files. Check CUE, GDI and M3U files.",
                                    )
                                }
                                Timber.w(e, "Could not group disc files; scanning ungrouped")
                                files.map { GroupedStorageFiles(it, emptyList()) }
                            }
                        groups.asFlow()
                    }.batchWithSizeAndTime(MAX_BUFFER_SIZE, MAX_TIME)
                    .map { processBatch(it, provider, startedAtMs, metadata) }
                    .collect { batch ->
                        foundIds.addAll(batch.gameIds)
                        scannedFileUris.addAll(batch.fileUris)
                        providerFiles += batch.fileUris.size
                        identificationErrors += batch.errors
                        identificationIssues.addAll(batch.issues.take(MAX_ISSUES - identificationIssues.size))
                        unsupportedDiscFiles.addAll(batch.discIssues)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                providerError = e.message ?: e.javaClass.simpleName
                Timber.w(e, "Library scan incomplete for provider ${provider.id}; its games are kept")
            }
            val completed = providerError == null && provider.lastListingComplete
            if (completed) completedProviders.add(provider)
            providerReports.add(
                ProviderScanReport(
                    providerId = provider.id,
                    configured = true,
                    completed = completed,
                    filesFound = providerFiles,
                    error = providerError ?: provider.lastListingError,
                ),
            )
        }
        val incompleteProviders =
            providerReports.filter { it.configured && !it.completed }.map { it.providerId }
        if (completedProviders.isEmpty() && providerReports.none { it.configured }) {
            throw IOException("No ROM folder could be read")
        }

        // Missing from scan results is not enough on its own: the entry
        // must belong to a folder that was fully listed, or a direct probe
        // must prove the folder readable and the file gone. This covers
        // scheme/folder mismatches (file:// entry, SAF folder selected,
        // folder moved) without ever removing entries for a revoked
        // grant or unmounted storage.
        val missingIds = initialIds.filterNot { it in foundIds }
        val removed = mutableListOf<Game>()
        val keptReasons = mutableMapOf<MissingKeepReason, Int>()
        for (ids in missingIds.chunked(MAX_BUFFER_SIZE)) {
            currentCoroutineContext().ensureActive()
            for (game in games.selectByIds(ids)) {
                val owned = completedProviders.any { it.ownsUri(game.fileUri) }
                val probe =
                    if (owned) {
                        EntryPresence.MISSING
                    } else {
                        registry.providers
                            .firstOrNull { game.fileUri.substringBefore(':', "") in it.uriSchemes }
                            ?.probeUri(game.fileUri)
                            ?: EntryPresence.UNCHECKABLE
                    }
                val assessment =
                    assessMissingEntry(
                        ownedByCompletedScan = owned,
                        probe = probe,
                        anyListingIncomplete = incompleteProviders.isNotEmpty(),
                    )
                if (assessment.remove) {
                    removed.add(game)
                } else {
                    val reason = assessment.keepReason ?: MissingKeepReason.FOLDER_INACCESSIBLE
                    keptReasons[reason] = (keptReasons[reason] ?: 0) + 1
                }
            }
        }
        val keptMissing = keptReasons.values.sum()

        // Linked files that survived their main disc file are reported, never
        // silently deleted. Files another surviving entry still uses are not orphans.
        val orphanLinked = orphanLinkedFileNames(removed, scannedFileUris)
        for (chunk in removed.chunked(MAX_BUFFER_SIZE)) {
            currentCoroutineContext().ensureActive()
            games.delete(chunk)
            customCoverManager.deleteCoversForGames(chunk)
        }
        currentCoroutineContext().ensureActive()
        // Include previous scans and new rows from every provider. Keep all paths and per-game data.
        val indexed = games.selectAll()
        val context = currentCoroutineContext()
        val copies =
            LibraryDuplicates.find(indexed, scannedFileUris, ::documentKey, { context.ensureActive() }) { game ->
                registry.getProvider(game).getInputStream(Uri.parse(game.fileUri))
            }
        val changed = indexed.filter { it.duplicateOf != copies[it.id] }
        context.ensureActive()
        if (changed.isNotEmpty()) {
            apexdb.runInTransaction {
                for (game in changed) games.markDuplicate(game.id, copies[game.id])
            }
        }
        val grouped = copies.keys + copies.values
        val selectedEntries = indexed.count { it.id in grouped && it.fileUri.startsWith("content:") }
        biosManager.deleteBiosBefore(startedAtMs)
        Timber.i("Library indexing completed in: ${System.currentTimeMillis() - startedAtMs} ms")
        return LibraryCleanupResult(
            removedGameNames = removed.map { it.displayName() },
            orphanLinkedFileNames = orphanLinked,
            keptMissingCount = keptMissing,
            incompleteProviderIds = incompleteProviders,
            duplicateCards = copies.size,
            groupedSelectedEntries = selectedEntries,
            groupedLocalEntries = grouped.size - selectedEntries,
            entriesChecked = initialIds.size,
            filesFound = scannedFileUris.size,
            missingFound = missingIds.size,
            keptReasons = keptReasons,
            providerReports = providerReports,
            identificationErrors = identificationErrors,
            identificationIssues = identificationIssues.distinct(),
            brokenManifests = brokenManifests.distinct(),
            unsupportedDiscFiles = unsupportedDiscFiles.distinct(),
        )
    }

    private fun documentKey(uri: String): String {
        if (!uri.startsWith("content:")) return uri
        val parsed = Uri.parse(uri)
        return try {
            DocumentsContract.buildDocumentUri(
                requireNotNull(parsed.authority),
                DocumentsContract.getDocumentId(parsed),
            )
                .toString()
        } catch (_: IllegalArgumentException) {
            uri
        }
    }

    private fun orphanLinkedFileNames(
        removed: List<Game>,
        scannedFileUris: Set<String>,
    ): List<String> {
        if (removed.isEmpty()) return emptyList()
        val removedIds = removed.map { it.id }
        val linked =
            removedIds.chunked(MAX_BUFFER_SIZE).flatMap { apexdb.dataFileDao().selectForGames(it) }
        val surviving =
            linked
                .filter { it.fileUri in scannedFileUris }
                .distinctBy { it.fileUri }
        if (surviving.isEmpty()) return emptyList()
        val uris = surviving.map { it.fileUri }
        val nowPrimary =
            uris
                .chunked(MAX_BUFFER_SIZE)
                .flatMap { apexdb.gameDao().selectByFileUris(it) }
                .filterNot { it.id in removedIds }
                .mapTo(mutableSetOf()) { it.fileUri }
        val stillReferenced =
            uris
                .chunked(MAX_BUFFER_SIZE)
                .flatMap { apexdb.dataFileDao().selectReferencesExcludingGames(it, removedIds) }
                .mapTo(mutableSetOf()) { it.fileUri }
        return surviving
            .filterNot { it.fileUri in nowPrimary || it.fileUri in stillReferenced }
            .map { it.fileName }
    }

    private data class BatchResult(
        val gameIds: Collection<Int>,
        val fileUris: Collection<String>,
        val errors: Int = 0,
        val discIssues: List<String> = emptyList(),
        val issues: List<String> = emptyList(),
    )

    private suspend fun processBatch(
        batch: List<GroupedStorageFiles>,
        provider: StorageProvider,
        startedAtMs: Long,
        metadata: GameMetadataProvider,
    ): BatchResult {
        val scannedUris =
            batch.flatMap { group ->
                listOf(group.primaryFile.uri.toString()) + group.dataFiles.map { it.uri.toString() }
            }
        val files =
            batch
                .filter { group ->
                    val file = group.primaryFile
                    !PlayStationFolders.isRetiredFolder(file.path) ||
                        Ps2DiscProbe.isCandidate(file.path) ||
                        SystemFolders.isBiosPath(file.path)
                }
                .associateBy { it.primaryFile.uri.toString() }
        if (files.isEmpty()) return BatchResult(emptyList(), scannedUris)
        val games = apexdb.gameDao()
        val known = games.selectIndexedGames(files.keys.toList()).associateBy { it.fileUri }
        val corrections = mutableMapOf<Int, Pair<SystemID, String>>()
        val cubeCorrections = mutableMapOf<Int, Pair<String, String>>()
        val tracks = mutableListOf<DataFile>()
        val additions = mutableListOf<Pair<GroupedStorageFiles, Game>>()
        val discIssues = mutableListOf<String>()
        var errors = 0
        val issues = mutableListOf<String>()

        fun reportIssue(
            name: String,
            reason: String,
        ) {
            errors++
            if (issues.size < MAX_ISSUES) issues.add("$name — $reason")
        }

        for ((uri, group) in files) {
            currentCoroutineContext().ensureActive()
            val file = group.primaryFile
            if (SystemFolders.isRetiredHandheldImage(file.name)) continue
            val extension = file.extension.lowercase()
            if (SystemFolders.isBiosPath(file.path)) {
                // Firmware never enters disc detection or game metadata matching.
                val bundle = extension == "zip" || extension == "7z"
                val limit = if (bundle) MAX_BIOS_BUNDLE else MAX_FIRMWARE_BYTES.toLong()
                if (file.size <= limit) {
                    try {
                        val scan = currentCoroutineContext()
                        val input = provider.getInputStream(file.uri) ?: throw IOException("Cannot read BIOS")
                        val accepted =
                            biosManager.importBiosFolderFile(
                                file.path,
                                startedAtMs,
                                input,
                            ) { scan.ensureActive() }
                        if (bundle && !accepted) reportIssue(file.name, "No supported BIOS found in this archive.")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportIssue(file.name, "Could not check firmware.")
                        Timber.w(e, "BIOS check failed; continuing scan")
                    }
                }
                continue
            }
            if (Ps2DiscProbe.isCandidate(file.path)) {
                // This path is exclusive. Rejected PS2 discs must never reach PS1, PSP or GameCube matching.
                val indexed = known[uri]
                if (indexed != null && indexed.systemId == SystemID.PS2_DISC.dbname) {
                    group.dataFiles.mapTo(tracks) { convertIntoDataFile(indexed.id, it, startedAtMs) }
                    continue
                }
                try {
                    val disc =
                        if (extension == "m3u") {
                            val ordered =
                                Ps2Playlist.order(
                                    Ps2Playlist.names(provider.getInputStream(file.uri)),
                                    group.dataFiles,
                                    BaseStorageFile::name,
                                )
                            ordered.map { image ->
                                Ps2Iso.inspect(provider.getInputStream(image.uri), image.extension.lowercase())
                            }.first().copy(title = file.extensionlessName)
                        } else if (extension == "7z") {
                            storageProviderRegistry.get().ps2Archives.inspect(uri) { provider.getInputStream(file.uri) }
                        } else {
                            Ps2Disc.inspect(
                                file,
                                group.dataFiles,
                                BaseStorageFile::name,
                            ) { provider.getInputStream(it.uri) }.second
                        }
                    if (indexed != null) {
                        corrections[indexed.id] = SystemID.PS2_DISC to (disc.title ?: file.extensionlessName)
                        group.dataFiles.mapTo(tracks) { convertIntoDataFile(indexed.id, it, startedAtMs) }
                        continue
                    }
                    val game = gameFromFolder(file, SystemID.PS2_DISC, startedAtMs)
                    additions.add(group to game.copy(title = disc.title ?: game.title))
                } catch (e: Ps2Iso.Invalid) {
                    discIssues.add("${file.name} — ${e.message}")
                } catch (e: GameLoaderException) {
                    errors++
                    discIssues.add("${file.name} — Free up space to extract the PS2 disc.")
                } catch (e: IOException) {
                    errors++
                    discIssues.add("${file.name} — Cannot read PS2 disc. Use a local file.")
                } catch (e: SecurityException) {
                    errors++
                    discIssues.add("${file.name} — Allow access to the PS2 folder.")
                }
                continue
            }
            val folder = PlayStationFolders.systemForFile(file.path)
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
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // One unreadable disc header must not poison the scan.
                        reportIssue(file.name, "Could not read disc header.")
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

            val game =
                if ((folder?.id == SystemID.GAMECUBE && inspectCube) ||
                    extension in setOf("gcm", "rvz", "tgc") ||
                    cubeName != null
                ) {
                    if (target == null) continue
                    gameFromFolder(file.copy(name = cubeName ?: file.name), target, startedAtMs)
                } else {
                    val before = errors
                    val identified = identifyGame(group, provider, metadata, startedAtMs, target, ::reportIssue)
                    if (identified == null && extension == "7z" && before == errors) {
                        reportIssue(file.name, "Unrecognized 7z. For PS2, put one disc per archive in a PS2 folder.")
                    }
                    identified
                }
            if (game != null) additions.add(group to game)
        }

        // Avoid rewriting every game and triggering a full-text search index rebuild for each row.
        val dataFiles = apexdb.dataFileDao()
        val ids = known.values.map { it.id }
        val stored = if (ids.isEmpty()) emptyList() else dataFiles.selectForGames(ids)
        val changed = changedDataFiles(ids, stored, tracks)
        if (changed.isNotEmpty() ||
            additions.isNotEmpty() ||
            corrections.isNotEmpty() ||
            cubeCorrections.isNotEmpty()
        ) {
            currentCoroutineContext().ensureActive()
            apexdb.runInTransaction {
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
                    val newIds = apexdb.gameDao().insert(additions.map { it.second })
                    additions.forEachIndexed { i, (group, _) ->
                        group.dataFiles.mapTo(pending) { convertIntoDataFile(newIds[i].toInt(), it, startedAtMs) }
                    }
                }
                if (pending.isNotEmpty()) dataFiles.insert(pending)
            }
        }
        return BatchResult(ids, scannedUris, errors, discIssues, issues)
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
            when (system) {
                SystemID.GAMECUBE ->
                    LibretroArtwork.boxArt(
                        "Nintendo - GameCube",
                        file.extensionlessName.substringAfterLast('/'),
                    )
                // Folder-identified PS1 games (ps1/psx/playstation)
                // used to get no cover at all when metadata matching
                // missed; fall back to the libretro box art by title
                // exactly like GameCube.
                SystemID.PSX ->
                    LibretroArtwork.boxArt(
                        "Sony - PlayStation",
                        file.extensionlessName.substringAfterLast('/'),
                    )
                SystemID.DREAMCAST ->
                    LibretroArtwork.boxArt(
                        "Sega - Dreamcast",
                        file.extensionlessName.substringAfterLast('/'),
                    )
                else -> null
            },
        lastIndexedAt = startedAtMs,
    )

    private fun convertIntoDataFile(
        gameId: Int,
        baseStorageFile: BaseStorageFile,
        startedAtMs: Long,
    ): DataFile =
        DataFile(
            gameId = gameId,
            fileUri = baseStorageFile.uri.toString(),
            fileName = baseStorageFile.name,
            lastIndexedAt = startedAtMs,
            path = baseStorageFile.path,
        )

    private suspend fun identifyGame(
        group: GroupedStorageFiles,
        provider: StorageProvider,
        metadata: GameMetadataProvider,
        startedAtMs: Long,
        folderSystem: SystemID?,
        onError: (String, String) -> Unit,
    ): Game? {
        val parsed = mutableListOf<StorageFile>()
        for (file in sortedFilesForScanning(group)) {
            currentCoroutineContext().ensureActive()
            // A single unreadable file (revoked grant for one document,
            // corrupt header, provider hiccup) is skipped and counted.
            // Rethrowing here used to mark the whole provider scan
            // incomplete, which kept every deleted game's entry forever.
            val storageFile =
                try {
                    provider.getStorageFile(file)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason =
                        if (file.extension.equals("7z", true)) {
                            "Cannot read 7z. For PS2, use a PS2 folder with one disc per archive."
                        } else {
                            "Could not read file. Check access and file integrity."
                        }
                    onError(file.name, reason)
                    Timber.w(e, "Skipping unreadable file")
                    null
                } ?: continue
            // A recognized unsupported disc must not fall back to a folder or title match.
            if (storageFile.unsupported || SystemFolders.isRetiredHandheldImage(storageFile.name)) return null
            val gameMetadata =
                try {
                    metadata.retrieveMetadata(storageFile)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onError(file.name, "Could not look up game information.")
                    Timber.w(e, "Metadata lookup failed; skipping file")
                    null
                }
            val game = convertGameMetadataToGame(group, storageFile, gameMetadata, startedAtMs)
            if (game != null) {
                return if (folderSystem != null && game.systemId != folderSystem.dbname) {
                    gameFromFolder(group.primaryFile, folderSystem, startedAtMs)
                } else {
                    game
                }
            }
            parsed.add(storageFile)
        }
        // Reuse the parsed checksum. Only open a stream when a matching BIOS needs copying.
        for (file in parsed) {
            try {
                importScannedBios(file, provider, startedAtMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(file.name, "Could not check firmware.")
                Timber.w(e, "BIOS check failed; continuing scan")
            }
        }
        return folderSystem?.let { gameFromFolder(group.primaryFile, it, startedAtMs) }
    }

    private fun importScannedBios(
        file: StorageFile,
        provider: StorageProvider,
        startedAtMs: Long,
    ) {
        biosManager.tryAddBiosAfter(file, startedAtMs) {
            provider.getInputStream(file.uri) ?: throw IOException("Cannot read BIOS")
        }
    }

    private fun sortedFilesForScanning(groupedStorageFile: GroupedStorageFiles): List<BaseStorageFile> =
        groupedStorageFile.dataFiles.sortedBy {
            it.name
        } + listOf(groupedStorageFile.primaryFile)

    private fun convertGameMetadataToGame(
        groupedStorageFile: GroupedStorageFiles,
        storageFile: StorageFile,
        gameMetadata: GameMetadata?,
        lastIndexedAt: Long,
    ): Game? {
        if (gameMetadata == null || gameMetadata.system == SystemID.PS2_DISC.dbname) {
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
    ): List<File> {
        val registry = storageProviderRegistry.get()
        val provider = registry.getProvider(game)
        if (game.systemId == SystemID.PS2_DISC.dbname && game.fileName.endsWith(".7z", true)) {
            return registry.ps2Archives.prepare(game.fileUri) { provider.getInputStream(Uri.parse(game.fileUri)) }
        }
        return provider.getGameRomFiles(game, dataFiles)
    }

    companion object {
        // We batch database updates to avoid unnecessary UI updates.
        private const val MAX_ISSUES = 20
        const val MAX_BUFFER_SIZE = 200
        const val MAX_TIME = 5000
    }
}
