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
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.bios.Ps2BiosStore
import com.pheremsicario.apexrgs.lib.core.CoreVariable
import com.pheremsicario.apexrgs.lib.core.CoreVariablesManager
import com.pheremsicario.apexrgs.lib.core.Ps2CoreConfig
import com.pheremsicario.apexrgs.lib.core.Ps2Engine
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.ApexLibrary
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.GameCubeRelease
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.Ps2Disc
import com.pheremsicario.apexrgs.lib.library.Ps2Iso
import com.pheremsicario.apexrgs.lib.library.Ps2Playlist
import com.pheremsicario.apexrgs.lib.library.SystemCoreConfig
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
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
import java.io.IOException

class GameLoader(
    private val apexLibrary: ApexLibrary,
    private val statesManager: StatesManager,
    private val savesManager: SavesManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val apexDatabase: ApexDatabase,
    private val savesCoherencyEngine: SavesCoherencyEngine,
    private val directoriesManager: DirectoriesManager,
    private val biosManager: BiosManager,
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
        ps2Codes: (String) -> List<String>,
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

                val armsx2 = systemCoreConfig.coreID == CoreID.ARMSX2
                val optionalEngine =
                    if (armsx2) {
                        Ps2Engine(appContext.noBackupFilesDir).verifiedFile()
                            ?: throw GameLoaderException(
                                GameLoaderError.Ps2Disc("Install the PS2 engine in Settings → ARMSX2."),
                            )
                    } else {
                        null
                    }
                val coreLibrary =
                    runCatching {
                        optionalEngine?.absolutePath ?: findLibrary(appContext, systemCoreConfig.coreID)?.absolutePath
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
                        prepareSave(GameLoaderError.Saves) { savesManager.getSaveRAM(game) }
                    }
                val saveRAMData = storedSave.data

                val quickSaveData =
                    prepareSave(GameLoaderError.AutoState) {
                        if (!armsx2 && systemCoreConfig.statesSupported &&
                            loadSave &&
                            !savesCoherencyEngine.shouldDiscardAutoSaveState(
                                game,
                                systemCoreConfig.coreID,
                            )
                        ) {
                            statesManager.getAutoSave(game, systemCoreConfig.coreID, systemCoreConfig.statesVersion)
                        } else {
                            null
                        }
                    }

                // Prepare game files only after the save is readable.
                fun resolveFiles(): List<File> {
                    val tracks = apexDatabase.dataFileDao().selectDataFilesForGame(game.id)
                    return apexLibrary.getGameFiles(game, tracks)
                }

                val ps2Boot =
                    try {
                        when {
                            !armsx2 -> null
                            game.fileName.endsWith(".m3u", true) ->
                                Ps2Playlist.prepare(resolveFiles(), File(appContext.cacheDir, "ps2-session"))
                            else -> Ps2Disc.prepare(resolveFiles())
                        }
                    } catch (e: Ps2Iso.Invalid) {
                        throw GameLoaderException(GameLoaderError.Ps2Disc(e.message.orEmpty()), e)
                    } catch (e: IOException) {
                        throw GameLoaderException(GameLoaderError.Ps2Disc("Check local file access and free space."), e)
                    } catch (e: SecurityException) {
                        throw GameLoaderException(GameLoaderError.Ps2Disc("Allow access to the PS2 folder."), e)
                    }
                val gameFiles = ps2Boot?.let { listOf(it.file) } ?: resolveFiles()
                val prefs = if (armsx2) SharedPreferencesHelper.getSharedPreferences(appContext) else null
                val region = ps2Boot?.disc?.region?.takeIf { prefs?.getBoolean(Ps2Extras.AUTO_BIOS, true) == true }
                val systemDirectory =
                    if (armsx2) {
                        try {
                            Ps2BiosStore(directoriesManager.getSystemDirectory()).prepareArmsx2(region)
                                ?: throw GameLoaderException(
                                    GameLoaderError.Ps2Disc("Select a PS2 BIOS in Settings → Add ROMs → System BIOS."),
                                )
                        } catch (e: IOException) {
                            throw GameLoaderException(GameLoaderError.Ps2Disc("Cannot stage the selected PS2 BIOS."), e)
                        }
                    } else {
                        directoriesManager.getSystemDirectory()
                    }

                if (armsx2) {
                    // Before the core view exists, under every root
                    // the core is handed; logged so a warning-box
                    // report shows exactly which routes were tried.
                    val written =
                        Ps2CoreConfig.suppressUnsafeWarnings(
                            systemDirectory,
                            directoriesManager.getSavesDirectory(),
                        )
                    Timber.i("PS2 unsafe-settings warnings off via %s", written.joinToString())
                }
                val releases = ps2Boot?.discs.orEmpty().map { requireNotNull(it.crc) }
                val ps2Options =
                    if (prefs != null) {
                        prefs.edit().putString(Ps2Extras.releaseKey(game.fileUri), releases.joinToString(",")).apply()
                        val cheats =
                            releases.distinct().map { crc ->
                                Ps2Extras.stage(systemDirectory, crc, ps2Codes(crc))
                            }.any { it }
                        val gameId = releases.first()
                        listOf(
                            CoreVariable("armsx2_cheats", if (cheats) "enabled" else "disabled"),
                            // Plausible spellings; unknown core
                            // variables are ignored by libretro cores.
                            CoreVariable("armsx2_warn_about_unsafe_settings", "disabled"),
                            CoreVariable("armsx2_unsafe_settings_warning", "disabled"),
                            CoreVariable("armsx2_osd_messages", "disabled"),
                            CoreVariable("armsx2_show_osd_messages", "disabled"),
                        ) +
                            listOf(Ps2Extras.WIDESCREEN, Ps2Extras.DEINTERLACE).map { option ->
                                val enabled = prefs.getBoolean("${option}_$gameId", false)
                                CoreVariable(option, if (enabled) "enabled" else "disabled")
                            }
                    } else {
                        emptyList()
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
                        ).plus(ps2Options).toTypedArray()

                val discSerial =
                    when (systemCoreConfig.coreID) {
                        CoreID.PPSSPP -> gameFiles.firstOrNull()?.let { PspDiscInspector.identify(it) }
                        CoreID.DOLPHIN ->
                            runCatching {
                                GameCubeRelease.identify(gameFiles.first().inputStream())
                            }.getOrNull()
                        else -> null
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
                            discSerial = discSerial,
                            ps2BootDiagnostic =
                                ps2Boot?.let { boot ->
                                    listOfNotNull("ARMSX2", boot.disc.serial, boot.disc.region).joinToString(" · ")
                                },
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

    // This runs in the dedicated :game process before LibretroDroid loads the library.
    private fun prepareCore(
        context: Context,
        core: CoreID,
    ) {
        when (core) {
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
        if (coreID.bundledInApp || coreID.optionalInstall) return null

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
        val ps2BootDiagnostic: String? = null,
    )
}
