package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.bios.BiosScope
import com.pheremsicario.apexrgs.lib.core.Ps2Engine
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.RomImport
import com.pheremsicario.apexrgs.lib.library.RomImportBatch
import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import com.pheremsicario.apexrgs.lib.storage.ImportReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException

class BiosSettingsViewModel(
    private val biosManager: BiosManager,
    private val scope: BiosScope,
) : ViewModel() {
    class Factory(
        private val biosManager: BiosManager,
        private val scope: BiosScope,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BiosSettingsViewModel(biosManager, scope) as T
    }

    private val info = MutableStateFlow<BiosManager.BiosInfo?>(null)
    val uiState = info.asStateFlow()
    private val percent = MutableStateFlow<Int?>(null)
    val progress = percent.asStateFlow()
    private val result = MutableStateFlow<Int?>(null)
    val message = result.asStateFlow()
    private val detail = MutableStateFlow<String?>(null)
    val detailMessage = detail.asStateFlow()
    private var worker: Job? = null
    private val romInfo = MutableStateFlow<List<RomSection>>(emptyList())
    val romSections = romInfo.asStateFlow()

    data class RomStatus(
        val index: Int,
        val count: Int,
        val name: String? = null,
        val transfer: RomImportBatch.Progress? = null,
    )

    private val romStatus = MutableStateFlow<RomStatus?>(null)
    val romProgress = romStatus.asStateFlow()
    private val romResult = MutableStateFlow<String?>(null)
    val romMessage = romResult.asStateFlow()
    private val pendingReplacement = MutableStateFlow<String?>(null)
    val replacement = pendingReplacement.asStateFlow()
    private var decision: CompletableDeferred<Boolean>? = null

    fun resolveReplacement(replace: Boolean) {
        decision?.complete(replace)
    }

    private suspend fun approveReplacement(names: Set<String>): Boolean =
        withContext(Dispatchers.Main.immediate) {
            val reply = CompletableDeferred<Boolean>()
            decision = reply
            pendingReplacement.value = names.joinToString("\n")
            try {
                reply.await()
            } finally {
                pendingReplacement.value = null
                decision = null
            }
        }

    data class RomSection(
        val systemID: SystemID,
        val extensions: String,
    )

    val supported = Process.is64Bit() && Build.SUPPORTED_64_BIT_ABIS.firstOrNull() == "arm64-v8a"
    private val installed = MutableStateFlow<Ps2Engine.Status?>(null)
    val engineStatus = installed.asStateFlow()

    fun installEngine(
        context: Context,
        uri: Uri? = null,
    ) {
        if (!supported) return
        transfer(context) { progress ->
            withContext(Dispatchers.IO) {
                val engine = Ps2Engine(context.noBackupFilesDir)
                val update: (Int) -> Unit = {
                    ensureActive()
                    progress(it)
                }
                try {
                    if (uri == null) {
                        if (!engine.download(update)) return@withContext R.string.ps2_no_update
                    } else {
                        val input =
                            context.contentResolver.openInputStream(uri)
                                ?: return@withContext R.string.firmware_failed
                        engine.install(input, update)
                    }
                    R.string.ps2_engine_installed
                } catch (_: Ps2Engine.WrongVersion) {
                    if (uri == null) R.string.ps2_engine_download_changed else R.string.ps2_engine_wrong_version
                } catch (_: IOException) {
                    R.string.ps2_engine_unavailable
                }
            }
        }
    }

    fun removeEngine(context: Context) {
        transfer(context) {
            withContext(Dispatchers.IO) {
                val engine = Ps2Engine(context.noBackupFilesDir)
                if (engine.remove()) {
                    R.string.ps2_engine_removed
                } else {
                    R.string.firmware_failed
                }
            }
        }
    }

    private var refreshJob: Job? = null

    fun refresh(context: Context) {
        if (worker != null) return
        refreshJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                if (scope == BiosScope.PS2) {
                    if (supported) {
                        installed.value =
                            withContext(Dispatchers.IO) {
                                Ps2Engine(context.noBackupFilesDir).status()
                            }
                    }
                } else {
                    info.value = biosManager.getBiosInfoAsync(scope)
                    romInfo.value = withContext(Dispatchers.IO) { buildRomSections() }
                }
            }
    }

    fun cancel() {
        worker?.cancel()
    }

    // Keep Android's temporary read permission until extraction and any replacement prompt finish.
    fun importDrop(
        context: Context,
        system: SystemID?,
        uris: List<Uri>,
        release: () -> Unit,
    ): Boolean {
        if (worker != null || uris.isEmpty()) {
            release()
            return false
        }
        if (system == null) importFirmware(context, uris) else importRomsForSystem(context, system, uris)
        worker?.invokeOnCompletion { release() } ?: release()
        return true
    }

    fun importFirmware(
        context: Context,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty()) return
        transfer(context) { progress ->
            var accepted = 0
            var failed = false
            var report = ImportReport()
            uris.forEachIndexed { index, uri ->
                try {
                    val imported =
                        biosManager.importFirmware { context.contentResolver.openInputStream(uri) }
                    report += imported
                    if (imported.keptCount > 0) accepted++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                    Timber.w(e, "Could not import firmware")
                }
                progress((index + 1) * 100 / uris.size)
            }
            detail.value = "BIOS import: " + report.summary()
            when {
                accepted == uris.size -> R.string.firmware_saved
                accepted > 0 -> R.string.firmware_partial
                failed -> R.string.firmware_failed
                else -> R.string.firmware_invalid_any
            }
        }
    }

    private fun buildRomSections(): List<RomSection> =
        GameSystem.all().map { system ->
            RomSection(
                systemID = system.id,
                extensions =
                    RomImport
                        .allowedExtensions(system)
                        .sorted()
                        .joinToString(" ") { ".$it" },
            )
        }

    fun importRomsForSystem(
        context: Context,
        systemID: SystemID,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty() || worker != null) return
        val system = GameSystem.findById(systemID.dbname)
        refreshJob?.cancel()
        result.value = null
        detail.value = null
        romResult.value = null
        romStatus.value = RomStatus(1, uris.size)
        worker =
            viewModelScope.launch {
                var accepted = 0
                var archiveReport = ImportReport()
                val rejected = mutableListOf<String>()
                try {
                    withContext(Dispatchers.IO) {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            romResult.value = context.getString(R.string.rom_import_busy)
                            return@withContext
                        }
                        val appRoms = DirectoriesManager(context).getInternalRomsDirectory()
                        val batch =
                            RomImportBatch(
                                system,
                                appRoms,
                                onProgress = { update -> romStatus.value = romStatus.value?.copy(transfer = update) },
                                checkActive = { ensureActive() },
                            )
                        batch.use {
                            uris.forEachIndexed { index, uri ->
                                ensureActive()
                                val status = RomStatus(index + 1, uris.size)
                                romStatus.value = status
                                val (name, size) = documentInfo(context, uri)
                                romStatus.value = status.copy(name = RomImport.safeFileName(name))
                                if (RomImport.isAllowed(system, name)) {
                                    requireNotNull(context.contentResolver.openInputStream(uri)).use {
                                        batch.add(name, it, size)
                                    }
                                    accepted++
                                } else {
                                    rejected += name
                                }
                            }
                            if (accepted > 0) {
                                val existing = batch.conflicts.toSet()
                                if (existing.isNotEmpty() && !approveReplacement(existing)) {
                                    romResult.value = context.getString(R.string.rom_kept)
                                    return@withContext
                                }
                                ensureActive()
                                if (GameProcessLock.isHeldByAnotherProcess(context)) {
                                    romResult.value = context.getString(R.string.rom_import_busy)
                                    return@withContext
                                }
                                batch.install(existing)
                                archiveReport = batch.report
                                LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
                            }
                        }
                    }
                    if (romResult.value != null) return@launch
                    romResult.value =
                        when {
                            accepted > 0 && rejected.isEmpty() ->
                                context.getString(
                                    R.string.rom_import_done,
                                    accepted,
                                    SystemFolders.folderName(systemID),
                                )
                            accepted > 0 ->
                                context.getString(
                                    R.string.rom_import_partial,
                                    accepted,
                                    rejected.joinToString(),
                                    RomImport.allowedExtensions(system).sorted().joinToString(" ") { ".$it" },
                                )
                            else ->
                                context.getString(
                                    R.string.rom_import_rejected,
                                    rejected.joinToString(),
                                    RomImport.allowedExtensions(system).sorted().joinToString(" ") { ".$it" },
                                )
                        } +
                        if (archiveReport.removedCount + archiveReport.blockedCount > 0) {
                            " " + archiveReport.summary()
                        } else {
                            ""
                        }
                } catch (e: CancellationException) {
                    romResult.value = context.getString(R.string.firmware_cancelled)
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not import ROMs")
                    romResult.value = context.getString(R.string.rom_import_failed)
                } finally {
                    romStatus.value = null
                    worker = null
                    refresh(context)
                }
            }
    }

    private fun documentInfo(
        context: Context,
        uri: Uri,
    ): Pair<String, Long?> {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor =
            try {
                context.contentResolver.query(uri, columns, null, null, null)
            } catch (_: IllegalArgumentException) {
                // Some document providers only support the display name.
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            }
        cursor?.use {
            if (it.moveToFirst()) {
                val name = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val size = it.getColumnIndex(OpenableColumns.SIZE)
                val bytes = if (size >= 0 && !it.isNull(size)) it.getLong(size) else null
                if (name >= 0 && !it.isNull(name)) return it.getString(name) to bytes
            }
        }
        return (uri.lastPathSegment ?: "game") to null
    }

    fun selectPs2Bios(
        context: Context,
        bios: Bios,
    ) {
        transfer(context) {
            if (biosManager.selectPs2Bios(bios)) R.string.firmware_ps2_selected else R.string.firmware_failed
        }
    }

    fun deleteBios(
        context: Context,
        bios: Bios,
    ) {
        transfer(context) {
            if (biosManager.deleteBios(bios)) R.string.firmware_deleted else R.string.firmware_delete_failed
        }
    }

    private fun transfer(
        context: Context,
        action: suspend ((Int) -> Unit) -> Int,
    ) {
        if (worker != null) return
        refreshJob?.cancel()
        romResult.value = null
        result.value = null
        detail.value = null
        percent.value = 0
        worker =
            viewModelScope.launch {
                try {
                    val busy = withContext(Dispatchers.IO) { GameProcessLock.isHeldByAnotherProcess(context) }
                    result.value = if (busy) R.string.firmware_close_game else action { percent.value = it }
                } catch (e: CancellationException) {
                    result.value = R.string.firmware_cancelled
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Firmware setup failed")
                    result.value = R.string.firmware_failed
                } finally {
                    percent.value = null
                    worker = null
                    refresh(context)
                }
            }
    }
}
