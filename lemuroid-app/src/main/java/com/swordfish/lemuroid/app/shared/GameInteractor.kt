package com.swordfish.lemuroid.app.shared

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
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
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

    fun supportShortcuts(): Boolean {
        return shortcutsGenerator.supportShortcuts()
    }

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

    fun onDeleteGame(game: Game) {
        if (!ensureNotBusy()) return
        val context = activity.activity().applicationContext
        activity.lifecycleScope.launch {
            val message =
                withContext(Dispatchers.IO) {
                    try {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            return@withContext R.string.library_delete_busy
                        }
                        val current =
                            retrogradeDb.gameDao().selectById(game.id)
                                ?: return@withContext R.string.library_delete_failed
                        val dataFiles = retrogradeDb.dataFileDao()
                        if (dataFiles.selectDataFilesForGame(current.id).isNotEmpty() ||
                            dataFiles.countReferences(current.fileUri) > 0
                        ) {
                            return@withContext R.string.library_delete_grouped
                        }
                        val uri = Uri.parse(current.fileUri)
                        val deleted =
                            when (uri.scheme) {
                                "file" -> {
                                    val file = File(uri.path ?: return@withContext R.string.library_delete_failed)
                                    file.name == current.fileName && file.isFile && file.delete()
                                }
                                "content" -> {
                                    // Refuse archives and descriptors whose related files may be shared.
                                    val name =
                                        context.contentResolver.query(
                                            uri,
                                            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                                            null,
                                            null,
                                            null,
                                        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                                    name == current.fileName &&
                                        DocumentsContract.isDocumentUri(context, uri) &&
                                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                                }
                                else -> false
                            }
                        if (!deleted) return@withContext R.string.library_delete_failed
                        retrogradeDb.gameDao().delete(listOf(current))
                        customCoverManager.deleteCoversForGames(listOf(current))
                        R.string.library_deleted
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        R.string.library_delete_failed
                    }
                }
            activity.activity().displayToast(message)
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
