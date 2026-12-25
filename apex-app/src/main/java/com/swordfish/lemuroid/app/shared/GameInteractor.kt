package com.swordfish.lemuroid.app.shared

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.lifecycleScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.library.DeletedFileState
import com.swordfish.lemuroid.lib.library.DeletionCandidate
import com.swordfish.lemuroid.lib.library.GameDeleteOutcome
import com.swordfish.lemuroid.lib.library.GameDeletePlan
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.planGameDeletion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GameInteractor(
    private val activity: BusyActivity,
    private val retrogradeDb: RetrogradeDatabase,
    private val useLeanback: Boolean,
    private val shortcutsGenerator: ShortcutsGenerator,
    private val gameLauncher: GameLauncher,
    private val customCoverManager: CustomCoverManager,
) {
    fun onGamePlay(game: Game) {
        if (!ensureNotBusy()) {
            return
        }
        gameLauncher.launchGameAsync(activity.activity(), game, true, useLeanback)
    }

    fun onGameRestart(game: Game) {
        if (!ensureNotBusy()) {
            return
        }
        gameLauncher.launchGameAsync(activity.activity(), game, false, useLeanback)
    }

    fun onFavoriteToggle(
        game: Game,
        isFavorite: Boolean,
    ) {
        GlobalScope.launch {
            retrogradeDb.gameDao().setFavorite(game.id, isFavorite)
        }
    }

    fun onCreateShortcut(game: Game) {
        GlobalScope.launch {
            shortcutsGenerator.pinShortcutForGame(game)
        }
    }

    fun supportShortcuts(): Boolean = shortcutsGenerator.supportShortcuts()

    fun onSetCustomName(
        game: Game,
        customName: String,
    ) {
        GlobalScope.launch {
            retrogradeDb.gameDao().setCustomName(game.id, customName)
        }
    }

    fun onClearCustomName(game: Game) {
        GlobalScope.launch {
            retrogradeDb.gameDao().setCustomName(game.id, null)
        }
    }

    fun onSetCustomCoverUri(
        game: Game,
        sourceUri: String,
    ) {
        val context = activity.activity().applicationContext
        updateCover(game) { file -> CoverUtils.writeCover(context, Uri.parse(sourceUri), file) }
    }

    fun onClearCustomCoverUri(game: Game) {
        updateCover(game, null)
    }

    /** Files the delete confirmation must list, with shared files marked. */
    suspend fun loadDeletePlan(game: Game): GameDeletePlan? {
        val context = activity.activity().applicationContext
        return withContext(Dispatchers.IO) {
            val current = retrogradeDb.gameDao().selectById(game.id) ?: return@withContext null
            val linked = retrogradeDb.dataFileDao().selectDataFilesForGame(current.id)
            val primary =
                DeletionCandidate(
                    uri = current.fileUri,
                    name = current.fileName,
                    sizeBytes = fileSize(context, current.fileUri),
                    isPrimary = true,
                )
            val linkedCandidates =
                linked.map {
                    DeletionCandidate(
                        uri = it.fileUri,
                        name = it.fileName,
                        sizeBytes = fileSize(context, it.fileUri),
                        isPrimary = false,
                    )
                }
            val uris = (listOf(primary) + linkedCandidates).map { it.uri }.distinct()
            val shared = mutableSetOf<String>()
            for (chunk in uris.chunked(200)) {
                retrogradeDb
                    .gameDao()
                    .selectByFileUris(chunk)
                    .filterNot { it.id == current.id }
                    .forEach { shared.add(it.fileUri) }
                retrogradeDb
                    .dataFileDao()
                    .selectReferences(chunk, current.id)
                    .forEach { shared.add(it.fileUri) }
            }
            val plan =
                planGameDeletion(
                    gameId = current.id,
                    gameName = current.displayName(),
                    primary = primary,
                    linked = linkedCandidates,
                    sharedUris = shared,
                )
            plan.copy(
                needsWritePermission =
                    plan.filesToDelete.any { candidate ->
                        Uri.parse(candidate.uri).scheme == "content" &&
                            !hasWritePermission(context, Uri.parse(candidate.uri))
                    },
            )
        }
    }

    /**
     * Two-way delete: [deleteFiles] removes the actual disc files from the
     * phone directory as well as the library entry. Without it, only the
     * library entry goes and the files stay. Saves are always kept.
     */
    fun onDeleteGame(
        game: Game,
        deleteFiles: Boolean,
    ) {
        if (!ensureNotBusy()) return
        val context = activity.activity().applicationContext
        activity.lifecycleScope.launch {
            val message =
                withContext(Dispatchers.IO) {
                    try {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            return@withContext context.getString(R.string.library_delete_busy)
                        }
                        val current =
                            retrogradeDb.gameDao().selectById(game.id)
                                ?: return@withContext context.getString(R.string.library_delete_failed)
                        if (!deleteFiles) {
                            retrogradeDb.gameDao().delete(listOf(current))
                            customCoverManager.deleteCoversForGames(listOf(current))
                            return@withContext context.getString(
                                R.string.library_removed_only,
                                current.displayName(),
                            )
                        }
                        val plan =
                            loadDeletePlan(current)
                                ?: return@withContext context.getString(R.string.library_delete_failed)
                        val states = mutableMapOf<String, DeletedFileState>()
                        val failures = mutableListOf<String>()
                        for (candidate in plan.files) {
                            if (candidate.sharedWithOtherGame) {
                                states[candidate.uri] = DeletedFileState.SHARED_KEPT
                                continue
                            }
                            val (state, reason) = deletePhysicalFile(context, candidate)
                            states[candidate.uri] = state
                            if (state == DeletedFileState.FAILED) {
                                failures.add("${candidate.name}: $reason")
                            }
                        }
                        val outcome = GameDeleteOutcome(states, current.fileUri)
                        if (outcome.shouldRemoveEntry) {
                            retrogradeDb.gameDao().delete(listOf(current))
                            customCoverManager.deleteCoversForGames(listOf(current))
                        }
                        buildDeleteResultMessage(context, plan, outcome, failures)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        context.getString(R.string.library_delete_failed)
                    }
                }
            showDeleteResult(message)
        }
    }

    private fun buildDeleteResultMessage(
        context: Context,
        plan: GameDeletePlan,
        outcome: GameDeleteOutcome,
        failures: List<String>,
    ): String {
        val lines = mutableListOf<String>()
        if (outcome.shouldRemoveEntry) {
            lines.add(
                context.getString(
                    R.string.library_deleted_files,
                    plan.gameName,
                    outcome.deletedCount,
                ),
            )
        } else {
            lines.add(context.getString(R.string.library_delete_entry_kept, plan.gameName))
        }
        if (outcome.alreadyAbsentCount > 0) {
            lines.add(
                context.getString(R.string.library_delete_already_gone, outcome.alreadyAbsentCount),
            )
        }
        if (plan.sharedFilesKept.isNotEmpty()) {
            lines.add(
                context.getString(
                    R.string.library_delete_shared_kept,
                    plan.sharedFilesKept.joinToString(", ") { it.name },
                ),
            )
        }
        if (failures.isNotEmpty()) {
            lines.add(context.getString(R.string.library_delete_some_failed))
            lines.addAll(failures.map { "• $it" })
        }
        lines.add(context.getString(R.string.library_delete_saves_kept))
        return lines.joinToString("\n\n")
    }

    /** Full text in a dialog: a toast truncates long delete results. */
    private fun showDeleteResult(message: String) {
        val host = activity.activity()
        if (host.isFinishing || host.isDestroyed) {
            host.displayToast(message, android.widget.Toast.LENGTH_LONG)
            return
        }
        AlertDialog
            .Builder(host)
            .setTitle(R.string.library_delete_result_title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun deletePhysicalFile(
        context: Context,
        candidate: DeletionCandidate,
    ): Pair<DeletedFileState, String> {
        val uri = Uri.parse(candidate.uri)
        return try {
            when (uri.scheme) {
                "file" -> {
                    val path =
                        uri.path
                            ?: return DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_bad_path)
                    val file = File(path)
                    when {
                        !file.exists() -> DeletedFileState.ALREADY_ABSENT to ""
                        file.name != candidate.name ->
                            DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_name_mismatch)
                        !file.isFile ->
                            DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_not_file)
                        file.delete() -> DeletedFileState.DELETED to ""
                        !file.exists() -> DeletedFileState.ALREADY_ABSENT to ""
                        else ->
                            DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_no_access)
                    }
                }
                "content" -> {
                    if (!DocumentsContract.isDocumentUri(context, uri)) {
                        return DeletedFileState.FAILED to
                            context.getString(R.string.library_delete_reason_bad_path)
                    }
                    val name = documentDisplayName(context, uri)
                    when {
                        name == null -> DeletedFileState.ALREADY_ABSENT to ""
                        name != candidate.name ->
                            DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_name_mismatch)
                        DocumentsContract.deleteDocument(context.contentResolver, uri) ->
                            DeletedFileState.DELETED to ""
                        documentDisplayName(context, uri) == null ->
                            DeletedFileState.ALREADY_ABSENT to ""
                        else ->
                            DeletedFileState.FAILED to
                                context.getString(R.string.library_delete_reason_no_access)
                    }
                }
                else ->
                    DeletedFileState.FAILED to
                        context.getString(R.string.library_delete_reason_bad_path)
            }
        } catch (_: SecurityException) {
            DeletedFileState.FAILED to context.getString(R.string.library_delete_reason_no_write)
        } catch (_: Exception) {
            DeletedFileState.FAILED to context.getString(R.string.library_delete_reason_no_access)
        }
    }

    private fun documentDisplayName(
        context: Context,
        uri: Uri,
    ): String? =
        context.contentResolver
            .query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun fileSize(
        context: Context,
        uriString: String,
    ): Long? {
        val uri = Uri.parse(uriString)
        return try {
            when (uri.scheme) {
                "file" ->
                    uri.path
                        ?.let { File(it) }
                        ?.takeIf { it.isFile }
                        ?.length()
                "content" ->
                    context.contentResolver
                        .query(
                            uri,
                            arrayOf(DocumentsContract.Document.COLUMN_SIZE),
                            null,
                            null,
                            null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                        }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasWritePermission(
        context: Context,
        uri: Uri,
    ): Boolean {
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any { permission ->
            permission.isWritePermission &&
                permission.uri.authority == uri.authority &&
                runCatching { DocumentsContract.getTreeDocumentId(permission.uri) }
                    .getOrNull()
                    ?.let { treeId -> documentId == treeId || documentId.startsWith("$treeId/") } == true
        }
    }

    private fun updateCover(
        game: Game,
        write: (suspend (File) -> Unit)?,
    ) {
        activity.lifecycleScope.launch {
            try {
                customCoverManager.update(game.id, write) { file ->
                    val uri = file?.let { Uri.fromFile(it).toString() }
                    retrogradeDb.gameDao().setCustomCover(game.id, uri) == 1
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                activity.activity().displayToast(R.string.cover_update_failed)
            }
        }
    }

    private fun ensureNotBusy(): Boolean {
        if (activity.isBusy()) {
            activity.activity().displayToast(R.string.game_interactory_busy)
            return false
        }
        return true
    }
}
