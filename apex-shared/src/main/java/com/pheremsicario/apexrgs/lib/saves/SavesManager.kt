package com.pheremsicario.apexrgs.lib.saves

import com.pheremsicario.apexrgs.common.kotlin.runCatchingWithRetry
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.saves.migrators.getSavesMigrator
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

class SavesManager(private val directoriesManager: DirectoriesManager) {
    data class SaveRam(val data: ByteArray?, val recovered: Boolean)

    suspend fun getSaveRAM(
        game: Game,
        systemCoreConfig: SystemCoreConfig,
    ): SaveRam =
        withContext(Dispatchers.IO) {
            runCatchingWithRetry(FILE_ACCESS_RETRIES) {
                val saved = getSaveFile(game).read()
                if (saved != null) {
                    SaveRam(saved.data, saved.recovered)
                } else {
                    val migrator = systemCoreConfig.getSavesMigrator()
                    SaveRam(migrator?.loadPreviousSaveForGame(game, directoriesManager), false)
                }
            }.getOrThrow()
        }

    suspend fun setSaveRAM(
        game: Game,
        data: ByteArray,
    ) {
        withContext(Dispatchers.IO) {
            runCatchingWithRetry(FILE_ACCESS_RETRIES) {
                getSaveFile(game).write(data)
            }.getOrThrow()
        }
    }

    suspend fun exportSave(game: Game): ByteArray = withContext(Dispatchers.IO) { getSaveFile(game).exportData() }

    suspend fun importSave(
        game: Game,
        input: InputStream,
        canReplace: suspend () -> Boolean,
    ): Boolean = withContext(Dispatchers.IO) { getSaveFile(game).importData(input, canReplace) }

    suspend fun importedAfter(
        game: Game,
        stateTime: Long,
    ): Boolean = withContext(Dispatchers.IO) { getSaveFile(game).importedAfter(stateTime) }

    suspend fun getSaveRAMInfo(game: Game): SaveInfo =
        withContext(Dispatchers.IO) {
            val file = getPrimaryFile(game)
            SaveInfo(file.isFile && file.length() > 0, file.lastModified())
        }

    private fun getSaveFile(game: Game): SaveRamFile {
        val primary = getPrimaryFile(game)
        return SaveRamFile(primary, File(directoriesManager.getSaveBackupsDirectory(), primary.name))
    }

    // Preserve the RetroArch-compatible filename.
    private fun getPrimaryFile(game: Game) =
        File(directoriesManager.getSavesDirectory(), "${game.fileName.substringBeforeLast(".")}.srm")

    companion object {
        private const val FILE_ACCESS_RETRIES = 3
    }
}
