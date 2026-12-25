package com.pheremsicario.apexrgs.lib.saves

import com.pheremsicario.apexrgs.common.kotlin.readTextAtomic
import com.pheremsicario.apexrgs.common.kotlin.runCatchingWithRetry
import com.pheremsicario.apexrgs.common.kotlin.writeTextAtomic
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.util.zip.ZipException

class StatesManager(
    private val directoriesManager: DirectoriesManager,
) {
    suspend fun getSlotSave(
        game: Game,
        coreID: CoreID,
        index: Int,
        expectedVersion: Int,
    ): SaveState? =
        withContext(Dispatchers.IO) {
            require(index in 0 until MAX_STATES)
            getSaveState(getSlotSaveFileName(game, index), coreID.coreName, expectedVersion)
        }

    suspend fun setSlotSave(
        game: Game,
        saveState: SaveState,
        coreID: CoreID,
        index: Int,
    ) = withContext(Dispatchers.IO) {
        require(index in 0 until MAX_STATES)
        setSaveState(getSlotSaveFileName(game, index), coreID.coreName, saveState)
    }

    suspend fun getAutoSaveInfo(
        game: Game,
        coreID: CoreID,
    ): SaveInfo =
        withContext(Dispatchers.IO) {
            val autoSaveFile = getStateFile(getAutoSaveFileName(game), coreID.coreName)
            autoSaveFile.stateInfo()
        }

    suspend fun getAutoSave(
        game: Game,
        coreID: CoreID,
        expectedVersion: Int,
    ) = withContext(Dispatchers.IO) {
        getSaveState(getAutoSaveFileName(game), coreID.coreName, expectedVersion)
    }

    suspend fun setAutoSave(
        game: Game,
        coreID: CoreID,
        saveState: SaveState,
    ) = withContext(Dispatchers.IO) {
        setSaveState(getAutoSaveFileName(game), coreID.coreName, saveState, fast = true)
    }

    /** Delete this game's automatic progress (state + metadata). */
    suspend fun deleteAutoSave(
        game: Game,
        coreID: CoreID,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val files =
                listOf(
                    getStateFile(getAutoSaveFileName(game), coreID.coreName),
                    getMetadataStateFile(getAutoSaveFileName(game), coreID.coreName),
                )
            var existed = false
            files.forEach { file ->
                listOf(file, File(file.path + ".bak")).forEach {
                    if (it.isFile) {
                        existed = true
                        it.delete()
                    }
                }
            }
            existed
        }

    suspend fun getSavedSlotsInfo(
        game: Game,
        coreID: CoreID,
    ): List<SaveInfo> =
        withContext(Dispatchers.IO) {
            (0 until MAX_STATES)
                .map { getStateFile(getSlotSaveFileName(game, it), coreID.coreName) }
                .map { it.stateInfo() }
                .toList()
        }

    private suspend fun getSaveState(
        fileName: String,
        coreName: String,
        expectedVersion: Int,
    ): SaveState? {
        val saveFile = getStateFile(fileName, coreName)
        if (!saveFile.committedFile().exists()) return null
        val metadataFile = getMetadataStateFile(fileName, coreName)
        return runCatchingWithRetry(FILE_ACCESS_RETRIES, retryIf = ::isRetryableStateRead) {
            val metadata = if (metadataFile.committedFile().exists()) metadataFile.readTextAtomic() else null
            readCompatibleState(metadata, expectedVersion) { saveFile.readBytesUncompressedAtomic() }
        }.getOrThrow()
    }

    private suspend fun setSaveState(
        fileName: String,
        coreName: String,
        saveState: SaveState,
        fast: Boolean = false,
    ) {
        if (saveState.state.isEmpty()) throw IOException("Core returned an empty state")
        runCatchingWithRetry(FILE_ACCESS_RETRIES) {
            getStateFile(fileName, coreName).writeBytesCompressedAtomic(saveState.state, fast)
            writeMetadataToDisk(fileName, coreName, saveState.metadata)
        }.getOrThrow()
    }

    private fun writeMetadataToDisk(
        fileName: String,
        coreName: String,
        metadata: SaveState.Metadata,
    ) {
        val metadataFile = getMetadataStateFile(fileName, coreName)
        metadataFile.writeTextAtomic(Json.encodeToString(SaveState.Metadata.serializer(), metadata))
    }

    private fun getStateFile(
        fileName: String,
        coreName: String,
    ): File {
        val statesDirectories = File(directoriesManager.getStatesDirectory(), coreName)
        statesDirectories.mkdirs()
        return File(statesDirectories, fileName)
    }

    private fun getMetadataStateFile(
        stateFileName: String,
        coreName: String,
    ): File {
        val statesDirectories = File(directoriesManager.getStatesDirectory(), coreName)
        statesDirectories.mkdirs()
        return File(statesDirectories, "$stateFileName.metadata")
    }

    private fun getAutoSaveFileName(game: Game) = "${game.fileName}.state"

    private fun getSlotSaveFileName(
        game: Game,
        index: Int,
    ) = "${game.fileName}.slot${index + 1}"

    companion object {
        const val MAX_STATES = 7
        private const val FILE_ACCESS_RETRIES = 3
    }
}

// On older Android versions AtomicFile.openRead restores the .bak file after an interrupted write.
internal fun File.committedFile(): File = File(path + ".bak").takeIf { it.isFile } ?: this

internal fun File.stateInfo(): SaveInfo {
    val committed = committedFile()
    return SaveInfo(committed.isFile && committed.length() > 0, committed.lastModified())
}

internal fun isRetryableStateRead(error: Exception): Boolean =
    error is IOException && error !is ZipException && error !is EOFException

internal inline fun readCompatibleState(
    metadataJson: String?,
    expectedVersion: Int,
    readBytes: () -> ByteArray,
): SaveState {
    val metadata =
        metadataJson?.let { Json.decodeFromString(SaveState.Metadata.serializer(), it) } ?: SaveState.Metadata()
    // Avoid inflating a state we already know this core cannot restore.
    if (metadata.version != expectedVersion) throw IncompatibleStateException()
    return SaveState(readBytes(), metadata)
}
