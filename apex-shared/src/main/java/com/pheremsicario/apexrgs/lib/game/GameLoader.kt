/*
 * GameLoader.kt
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

package com.pheremsicario.apexrgs.lib.game

import android.content.Context
import android.os.Build
import android.os.Process
import android.system.Os
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.library.ApexLibrary
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.migration.DesmumeMigrationHandler
import com.pheremsicario.apexrgs.lib.saves.SaveState
import com.pheremsicario.apexrgs.lib.saves.SavesCoherencyEngine
import com.pheremsicario.apexrgs.lib.saves.SavesManager
import com.pheremsicario.apexrgs.lib.saves.StatesManager
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.io.File

private const val MAX_CUE_BYTES = 64 * 1024

class GameLoader(
    private val apexLibrary: ApexLibrary,
    private val statesManager: StatesManager,
    private val savesManager: SavesManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val apexDatabase: ApexDatabase,
    private val savesCoherencyEngine: SavesCoherencyEngine,
    private val directoriesManager: DirectoriesManager,
    private val biosManager: BiosManager,
    private val desmumeMigrationHandler: DesmumeMigrationHandler,
) {
    sealed class LoadingState {
        object LoadingCore : LoadingState()

        object LoadingGame : LoadingState()

        class Ready(
            val gameData: GameData,
        ) : LoadingState()
    }

    fun load(
        appContext: Context,
        game: Game,
        loadSave: Boolean,
        systemCoreConfig: SystemCoreConfig,
    ): Flow<LoadingState> =
        flow {
            try {
                emit(LoadingState.LoadingCore)

                val system = GameSystem.findById(game.systemId)

                if (system.systemCoreConfigs.none { it.coreID == systemCoreConfig.coreID }) {
                    throw GameLoaderException(GameLoaderError.LoadCore)
                }
                if (!isArchitectureSupported(systemCoreConfig)) {
                    throw GameLoaderException(GameLoaderError.UnsupportedArchitecture)
                }

                val systemDirectory = directoriesManager.getSystemDirectory()

                val coreLibrary =
                    runCatching {
                        findLibrary(appContext, systemCoreConfig.coreID)?.absolutePath
                            ?: throw GameLoaderException(GameLoaderError.LoadCore)
                    }.getOrElse { throw GameLoaderException(GameLoaderError.LoadCore) }

                prepareCore(appContext, systemCoreConfig.coreID)
                emit(LoadingState.LoadingGame)

                val missingBiosFiles = biosManager.getMissingBiosFiles(systemCoreConfig, game)
                if (missingBiosFiles.isNotEmpty()) {
                    throw GameLoaderException(GameLoaderError.MissingBiosFiles(missingBiosFiles))
                }

                val storedSave =
                    if (systemCoreConfig.coreID.managesOwnSaves) {
                        SavesManager.SaveRam(null, false)
                    } else {
                        prepareSave(GameLoaderError.Saves) { savesManager.getSaveRAM(game, systemCoreConfig) }
                    }
                val saveRAM =
                    prepareSave(GameLoaderError.Saves) {
                        desmumeMigrationHandler.resolveSaveData(game, systemCoreConfig.coreID, storedSave.data)
                    }
                val saveRAMData = saveRAM.data

                val quickSaveData =
                    prepareSave(GameLoaderError.AutoState) {
                        if (systemCoreConfig.statesSupported &&
                            loadSave &&
                            !savesCoherencyEngine.shouldDiscardAutoSaveState(
                                game,
                                systemCoreConfig.coreID,
                                saveRAM.timestampOverride,
                            )
                        ) {
                            statesManager.getAutoSave(game, systemCoreConfig.coreID, systemCoreConfig.statesVersion)
                        } else {
                            null
                        }
                    }

                // Prepare game files only after the save is readable.
                val dataFiles = apexDatabase.dataFileDao().selectDataFilesForGame(game.id)
                val originalFiles = apexLibrary.getGameFiles(game, dataFiles)
                rejectPs2DiscOnPs1Core(game, systemCoreConfig.coreID, originalFiles)
                val gameFiles =
                    if (systemCoreConfig.coreID == CoreID.PLAY) {
                        preparePlayDisc(appContext, originalFiles)
                    } else {
                        originalFiles
                    }

                if (systemCoreConfig.coreID == CoreID.HAKUX) {
                    val primary = gameFiles.firstOrNull()
                    Timber.i(
                        "ApexXbox content ext=%s exists=%s size=%d path=%s",
                        primary?.extension?.lowercase() ?: "none",
                        primary?.isFile ?: false,
                        primary?.length() ?: -1L,
                        primary?.absolutePath ?: "none",
                    )
                    if (primary == null || !primary.isFile) {
                        throw GameLoaderException(GameLoaderError.LoadGame)
                    }
                }

                val coreVariables =
                    coreVariablesManager
                        .getOptionsForCore(
                            system.id,
                            systemCoreConfig,
                            // Same game key the Controller tab writes
                            // the per-game pad choice under, so the
                            // PCSX pad-type injection matches it.
                            gameKey = "${game.systemId}|${game.fileUri}",
                        ).toTypedArray()

                val disc =
                    if (systemCoreConfig.coreID == CoreID.PLAY) {
                        Ps2DiscInspector.loadedIdentity(gameFiles)
                    } else {
                        null
                    }

                val pspId =
                    if (systemCoreConfig.coreID == CoreID.PPSSPP) {
                        gameFiles.firstOrNull()?.let { PspDiscInspector.identify(it) }
                    } else {
                        null
                    }
                val savesDirectory = directoriesManager.getSavesDirectory()

                emit(
                    LoadingState.Ready(
                        GameData(
                            game,
                            coreLibrary,
                            gameFiles,
                            quickSaveData,
                            saveRAMData,
                            coreVariables,
                            systemDirectory,
                            savesDirectory,
                            storedSave.recovered,
                            discSerial = disc?.serial ?: pspId,
                            discRelease = disc?.releaseKey,
                        ),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: GameLoaderException) {
                Timber.e(e, "Error while preparing game")
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error while preparing game")
                throw GameLoaderException(GameLoaderError.Generic)
            }
        }

    private fun readCueText(file: File): String =
        runCatching {
            file.inputStream().use { input ->
                val bytes = ByteArray(MAX_CUE_BYTES)
                var total = 0
                while (total < bytes.size) {
                    val read = input.read(bytes, total, bytes.size - total)
                    if (read <= 0) break
                    total += read
                }
                String(bytes, 0, total, Charsets.US_ASCII)
            }
        }.getOrDefault("")

    // Correct PS2 discs indexed as PS1 before handing them to PCSX ReARMed.
    private fun rejectPs2DiscOnPs1Core(
        game: Game,
        coreID: CoreID,
        files: List<File>,
    ) {
        if (coreID != CoreID.PCSX_REARMED) return
        val primary = files.firstOrNull() ?: return
        val extension = primary.extension.lowercase()
        val isPs2Disc =
            when (extension) {
                "iso", "bin" -> Ps2DiscInspector.inspect(primary) == Ps2DiscInspector.Result.PS2
                "cue" -> {
                    val referenced = Ps2DiscInspector.referencedFileNames(readCueText(primary))
                    val dataFiles =
                        files
                            .drop(1)
                            .filter { candidate ->
                                referenced.any { it.equals(candidate.name, ignoreCase = true) }
                            }.ifEmpty {
                                files.drop(1).filter {
                                    it.extension.lowercase() in setOf("bin", "iso")
                                }
                            }
                    dataFiles.any { Ps2DiscInspector.inspect(it) == Ps2DiscInspector.Result.PS2 }
                }
                // PS1 cannot use these containers; in this library they are PS2 images.
                // CHD is deliberately excluded: PS1 CHDs are legitimate and a
                // compressed CHD cannot be BOOT2-inspected here.
                "cso", "isz", "elf" -> true
                else -> false
            }
        if (!isPs2Disc) return
        runCatching {
            apexDatabase.gameDao().correctSystem(game.id, "ps2", game.title)
        }.onFailure { Timber.w(it, "Could not correct PS2 game system") }
        throw GameLoaderException(GameLoaderError.Ps2DiscIndexedAsPs1)
    }

    private fun preparePlayDisc(
        context: Context,
        files: List<File>,
    ): List<File> {
        val primary = files.firstOrNull() ?: throw GameLoaderException(GameLoaderError.LoadGame)
        val extension = primary.extension.lowercase()
        if (extension !in Ps2DiscInspector.supportedExtensions) {
            throw GameLoaderException(GameLoaderError.InvalidPs2Disc)
        }
        if (extension == "iso" || extension == "bin") {
            val result = Ps2DiscInspector.inspect(primary)
            if (result != Ps2DiscInspector.Result.PS2) {
                throw GameLoaderException(GameLoaderError.InvalidPs2Disc)
            }
        }
        if (extension != "bin") return files

        // Play! dispatches disc loading by extension and does not accept a standalone BIN.
        // An app-private alias lets its automatic sector detection read the original bytes.
        val directory = File(context.cacheDir, "play-disc")
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw GameLoaderException(GameLoaderError.LoadGame)
        }
        val alias = File(directory, "disc.iso")
        alias.delete()
        Os.symlink(primary.absolutePath, alias.absolutePath)
        return listOf(alias) + files.drop(1)
    }

    // This runs in the dedicated :game process before LibretroDroid loads the library.
    private fun prepareCore(
        context: Context,
        core: CoreID,
    ) {
        when (core) {
            CoreID.PLAY -> {
                // Play! uses EXTERNAL_STORAGE for configuration and memory cards on Android.
                val storage = File(context.filesDir, "play")
                if (!storage.mkdirs() && !storage.isDirectory) throw GameLoaderException(GameLoaderError.Saves)
                // Match Play!'s DefaultAppConfig and preserve its directory-based cards.
                val data = File(storage, "Play Data Files")
                for (name in listOf("vfs/mc0", "vfs/mc1", "vfs/rom0", "vfs/host", "vfs/hdd", "logs")) {
                    val directory = File(data, name)
                    if (!directory.mkdirs() && !directory.isDirectory) {
                        throw GameLoaderException(GameLoaderError.Saves)
                    }
                }
                Os.setenv("EXTERNAL_STORAGE", storage.absolutePath, true)
            }
            CoreID.ARMSX2 -> {
                val system = directoriesManager.getSystemDirectory()
                val root = File(system, "pcsx2")
                if (!biosManager.prepareArmsx2Bios()) {
                    throw GameLoaderException(GameLoaderError.MissingBiosFiles(listOf("PS2 BIOS")))
                }
                if (!File(root, "resources/GameIndex.yaml").isFile) {
                    throw GameLoaderException(GameLoaderError.LoadCore)
                }
            }
            CoreID.FLYCAST -> {
                // Stage user BIOS into system/dc; absent = HLE
                // reios boot, never a load gate.
                runCatching { biosManager.prepareDreamcastBios() }
                    .onFailure { Timber.w(it, "Dreamcast BIOS staging failed; HLE boot") }
                Unit
            }
            CoreID.DOLPHIN -> {
                try {
                    DolphinSystemFiles.prepare(context, directoriesManager.getSystemDirectory())
                } catch (e: Exception) {
                    throw GameLoaderException(GameLoaderError.LoadCore, e)
                }
            }
            CoreID.HAKUX -> {
                // No BIOS/MCPX/HDD image gate: hakuX-lr boots HLE and
                // owns its emulated HDD/EEPROM under the saves dir.
                // It renders on its own Vulkan 1.1 device and reads
                // frames back to this EGL frontend (no frontend
                // device negotiation), so log the exact handoff for
                // phone-test evidence if the picture stays black.
                val saves = directoriesManager.getSavesDirectory()
                val system = directoriesManager.getSystemDirectory()
                Timber.i(
                    "ApexXbox core=hakuX-lr saves=%s system=%s abi=%s",
                    saves.absolutePath,
                    system.absolutePath,
                    Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
                )
                Unit
            }
            else -> Unit
        }
    }

    private inline fun <T> prepareSave(
        error: GameLoaderError,
        read: () -> T,
    ): T =
        try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GameLoaderException(error, e)
        }

    private fun isArchitectureSupported(systemCoreConfig: SystemCoreConfig): Boolean {
        val supportedOnlyArchitectures = systemCoreConfig.supportedOnlyArchitectures ?: return true
        val abi = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        return abi.firstOrNull()?.let { it in supportedOnlyArchitectures } ?: false
    }

    private fun findLibrary(
        context: Context,
        coreID: CoreID,
    ): File? {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val fileName = coreID.libretroFileName
        val bundled = File(nativeDir, fileName)
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        val abi = abis.firstOrNull() ?: return null
        if (NativeCoreHeader.matches(bundled, abi)) return bundled
        if (coreID.bundledInApp) return null

        // Preserve bundled-core priority and restrict fallback to engine directories.
        val coresDirectory = directoriesManager.getCoresDirectory()
        val matching = File(coresDirectory, "1.17.0/$abi/$fileName")
        if (NativeCoreHeader.matches(matching, abi)) return matching
        return nativeDir.walkBottomUp().firstOrNull { it.name == fileName && NativeCoreHeader.matches(it, abi) }
            ?: coresDirectory.walkTopDown().firstOrNull { it.name == fileName && NativeCoreHeader.matches(it, abi) }
    }

    @Suppress("ArrayInDataClass")
    data class GameData(
        val game: Game,
        val coreLibrary: String,
        val gameFiles: List<File>,
        val quickSaveData: SaveState?,
        val saveRAMData: ByteArray?,
        val coreVariables: Array<CoreVariable>,
        val systemDirectory: File,
        val savesDirectory: File,
        val recoveredSave: Boolean,
        val discSerial: String? = null,
        val discRelease: String? = null,
    )
}
