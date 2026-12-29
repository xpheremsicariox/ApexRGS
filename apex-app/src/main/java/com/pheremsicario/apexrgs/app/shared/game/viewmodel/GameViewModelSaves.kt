package com.pheremsicario.apexrgs.app.shared.game.viewmodel

import android.content.Context
import android.graphics.Bitmap
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.settings.SettingsManager
import com.pheremsicario.apexrgs.common.graphics.GraphicsUtils
import com.pheremsicario.apexrgs.common.graphics.takeScreenshot
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.saves.IncompatibleStateException
import com.pheremsicario.apexrgs.lib.saves.SaveState
import com.pheremsicario.apexrgs.lib.saves.SavesManager
import com.pheremsicario.apexrgs.lib.saves.StatesManager
import com.pheremsicario.apexrgs.lib.saves.StatesPreviewManager
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.roundToInt

class GameViewModelSaves(
    private val appContext: Context,
    private val system: GameSystem,
    private val game: Game,
    private val systemCoreConfig: SystemCoreConfig,
    private val retroGameView: GameViewModelRetroGameView,
    private val settingsManager: SettingsManager,
    private val savesManager: SavesManager,
    private val statesManager: StatesManager,
    private val statesPreviewManager: StatesPreviewManager,
    private val sideEffects: GameViewModelSideEffects,
) {
    val hasQuickSave = MutableStateFlow(false)
    private var currentQuickSave: SaveState? = null

    private val progressMutex = Mutex()

    suspend fun saveSlot(index: Int) {
        if (!systemCoreConfig.statesSupported) return
        try {
            val state = checkNotNull(getCurrentSaveState())
            statesManager.setSlotSave(game, state, systemCoreConfig.coreID, index)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showSaveFailure(e)
            return
        }
        runCatching { takeScreenshotPreview(index) }
    }

    /** Slot existence + timestamps for the rail menu save card. */
    suspend fun slotInfo() =
        if (systemCoreConfig.statesSupported) {
            runCatching { statesManager.getSavedSlotsInfo(game, systemCoreConfig.coreID) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }

    /** Automatic-progress existence + timestamp for the rail menu. */
    suspend fun autoSaveInfo() =
        if (systemCoreConfig.statesSupported) {
            runCatching { statesManager.getAutoSaveInfo(game, systemCoreConfig.coreID) }
                .getOrNull()
        } else {
            null
        }

    suspend fun deleteAutoSave(): Boolean =
        systemCoreConfig.statesSupported &&
            runCatching { statesManager.deleteAutoSave(game, systemCoreConfig.coreID) }
                .getOrDefault(false)

    /**
     * Full-frame capture for the rail menu screenshot row. Bounded: if
     * the GL thread is stalled inside the core, PixelCopy
     * may never answer — fail the capture instead of hanging forever.
     */
    suspend fun captureScreenshot(): Bitmap? {
        val size = GraphicsUtils.convertDpToPixel(720f, appContext).roundToInt()
        return withTimeoutOrNull(3_000) {
            runCatching { retroGameView.retroGameView?.takeScreenshot(size, 3) }.getOrNull()
        }
    }

    suspend fun loadSlot(index: Int) {
        if (!systemCoreConfig.statesSupported) return
        try {
            val state =
                statesManager.getSlotSave(game, systemCoreConfig.coreID, index, systemCoreConfig.statesVersion)
            if (state == null || !withContext(Dispatchers.IO) { loadSaveState(state) }) {
                sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showLoadFailure(e)
        }
    }

    // An exit can overlap a queued background save. Serialize both the capture and the disk writes.
    suspend fun saveProgress(useEmulationThread: Boolean) {
        if (systemCoreConfig.coreID.managesOwnSaves) return
        progressMutex.withLock {
            val view = retroGameView.retroGameView ?: return
            val autoSaveEnabled = isAutoSaveEnabled()
            val sram = view.serializeSRAM(useEmulationThread)
            val autoSave = if (autoSaveEnabled) runCatching { getCurrentSaveState(useEmulationThread) } else null
            savesManager.setSaveRAM(game, sram)
            // Even a failed state capture must not prevent writing the game's own save.
            autoSave?.getOrThrow()?.let { statesManager.setAutoSave(game, systemCoreConfig.coreID, it) }
        }
    }

    private fun showSaveFailure(e: Exception) {
        Timber.e(e, "Save failed")
        sideEffects.showToast(appContext.getString(R.string.game_toast_save_failed))
    }

    private fun showLoadFailure(e: Exception) {
        Timber.e(e, "Load failed")
        val message =
            if (e is IncompatibleStateException) {
                R.string.error_message_incompatible_state
            } else {
                R.string.game_toast_load_state_failed
            }
        sideEffects.showToast(appContext.getString(message))
    }

    // On some cores unserialize fails with no reason. So we need to try multiple times.
    suspend fun restoreAutoSaveAsync(saveState: SaveState) {
        // PPSSPP and Mupen64 initialize some state while rendering the first frame, so we have to wait before restoring
        // the autosave. Do not change thread here. Stick to the GL one to avoid issues with PPSSPP.
        if (!isAutoSaveEnabled()) return

        try {
            retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
            restoreQuickSave(saveState)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showLoadFailure(e)
        }
    }

    private fun getCurrentSaveState(useEmulationThread: Boolean = true): SaveState? {
        val retroGameView = retroGameView.retroGameView ?: return null
        val currentDisk =
            if (system.hasMultiDiskSupport) {
                retroGameView.getCurrentDisk(useEmulationThread)
            } else {
                0
            }
        val data = retroGameView.serializeState(useEmulationThread)
        check(data.isNotEmpty()) { "Core returned an empty save state" }
        return SaveState(
            if (systemCoreConfig.coreID == CoreID.ARMSX2) Ps2Extras.compactState(data) else data,
            SaveState.Metadata(currentDisk, systemCoreConfig.statesVersion),
        )
    }

    private suspend fun isAutoSaveEnabled(): Boolean = systemCoreConfig.statesSupported && settingsManager.autoSave()

    private suspend fun takeScreenshotPreview(index: Int) {
        val sizeInDp = StatesPreviewManager.PREVIEW_SIZE_DP
        val previewSize = GraphicsUtils.convertDpToPixel(sizeInDp, appContext).roundToInt()
        val preview = retroGameView.retroGameView?.takeScreenshot(previewSize, 3)
        if (preview != null) {
            statesPreviewManager.setPreviewForSlot(game, preview, systemCoreConfig.coreID, index)
        }
    }

    // Now that we wait for the first rendered frame this is probably no longer needed, but we'll keep it just to be sure
    private suspend fun restoreQuickSave(saveState: SaveState) {
        repeat(11) { attempt ->
            if (attempt > 0) delay(200)
            if (loadSaveState(saveState)) return
        }
        sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
    }

    private fun loadSaveState(saveState: SaveState): Boolean {
        val retroGameView = retroGameView.retroGameView ?: return false

        if (systemCoreConfig.statesVersion != saveState.metadata.version) {
            throw IncompatibleStateException()
        }

        // ARMSX2 schedules a disc change asynchronously. Never restore into the previous disc.
        if (systemCoreConfig.coreID == CoreID.ARMSX2 &&
            retroGameView.getCurrentDisk() != saveState.metadata.diskIndex
        ) {
            sideEffects.showToast("Switch to disc ${saveState.metadata.diskIndex + 1} before loading this state.")
            return false
        }
        if (system.hasMultiDiskSupport &&
            retroGameView.getAvailableDisks() > 1 &&
            retroGameView.getCurrentDisk() != saveState.metadata.diskIndex
        ) {
            retroGameView.changeDisk(saveState.metadata.diskIndex)
        }

        return retroGameView.unserializeState(saveState.state)
    }

    fun saveQuickSave() {
        if (!systemCoreConfig.statesSupported) return
        try {
            currentQuickSave = checkNotNull(getCurrentSaveState())
            hasQuickSave.value = true
            sideEffects.showToast(appContext.getString(R.string.game_toast_quick_save_saved))
        } catch (e: Exception) {
            showSaveFailure(e)
        }
    }

    fun loadQuickSave() {
        if (!systemCoreConfig.statesSupported) return
        try {
            val state = currentQuickSave
            val message =
                if (state != null && loadSaveState(state)) {
                    R.string.game_toast_quick_save_loaded
                } else {
                    R.string.game_toast_load_state_failed
                }
            sideEffects.showToast(appContext.getString(message))
        } catch (e: Exception) {
            showLoadFailure(e)
        }
    }
}
