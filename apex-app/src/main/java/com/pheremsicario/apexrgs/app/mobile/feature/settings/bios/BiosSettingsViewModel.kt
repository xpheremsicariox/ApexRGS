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
    private var worker: Job? = null
    private val romInfo = MutableStateFlow<List<RomSection>>(emptyList())
    val romSections = romInfo.asStateFlow()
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
    private val installed = MutableStateFlow<Boolean?>(null)
    val engineInstalled = installed.asStateFlow()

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
                        engine.download(update)
                    } else {
                        val input =
                            context.contentResolver.openInputStream(uri)
                                ?: return@withContext R.string.firmware_failed
                        engine.install(input, update)
                    }
                    R.string.ps2_engine_installed
                } catch (_: Ps2Engine.WrongVersion) {
                    if (uri == null) R.string.ps2_engine_download_changed else R.string.ps2_engine_wrong_version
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
                    installed.value = supported &&
                        withContext(Dispatchers.IO) {
                            val engine = Ps2Engine(context.noBackupFilesDir)
                            runCatching { engine.verifiedFile() != null }.getOrDefault(false)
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

    fun importFirmware(
        context: Context,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty()) return
        transfer(context) { progress ->
            var accepted = 0
            var failed = false
            uris.forEachIndexed { index, uri ->
                try {
                    if (biosManager.importOtherFirmware { context.contentResolver.openInputStream(uri) }) accepted++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                    Timber.w(e, "Could not import firmware")
                }
                progress((index + 1) * 100 / uris.size)
            }
            when {
                accepted == uris.size -> R.string.firmware_saved
                accepted > 0 -> R.string.firmware_partial
                failed -> R.string.firmware_failed
                else -> R.string.firmware_invalid_any
            }
        }
    }

    /** Per-system BIOS sections (Lynx, Sega CD, PS2), PS2-style. */
    fun requiredSections(): List<BiosManager.RequiredBiosSection> = biosManager.requiredBiosSections()

    fun importFirmwareForSystem(
        context: Context,
        systemID: SystemID,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty()) return
        transfer(context) { progress ->
            var accepted = 0
            uris.forEachIndexed { index, uri ->
                try {
                    if (biosManager.importFirmwareForSystem(systemID) {
                            context.contentResolver.openInputStream(uri)
                        }
                    ) {
                        accepted++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not import system firmware")
                }
                progress((index + 1) * 100 / uris.size)
            }
            when {
                accepted == uris.size -> R.string.firmware_saved
                accepted > 0 -> R.string.firmware_partial
                systemID == SystemID.PSX -> R.string.firmware_invalid_ps1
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
        romResult.value = null
        percent.value = 0
        worker =
            viewModelScope.launch {
                var accepted = 0
                val rejected = mutableListOf<String>()
                try {
                    withContext(Dispatchers.IO) {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            romResult.value = context.getString(R.string.rom_import_busy)
                            return@withContext
                        }
                        val appRoms = DirectoriesManager(context).getInternalRomsDirectory()
                        RomImportBatch(system, appRoms) { ensureActive() }.use { batch ->
                            uris.forEachIndexed { index, uri ->
                                ensureActive()
                                val name = displayName(context, uri) ?: "game"
                                if (RomImport.isAllowed(system, name)) {
                                    requireNotNull(context.contentResolver.openInputStream(uri)).use {
                                        batch.add(name, it)
                                    }
                                    accepted++
                                } else {
                                    rejected += name
                                }
                                percent.value = (index + 1) * 100 / uris.size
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
                        }
                } catch (e: CancellationException) {
                    romResult.value = context.getString(R.string.firmware_cancelled)
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not import ROMs")
                    romResult.value = context.getString(R.string.rom_import_failed)
                } finally {
                    percent.value = null
                    worker = null
                    refresh(context)
                }
            }
    }

    private fun displayName(
        context: Context,
        uri: Uri,
    ): String? =
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: uri.lastPathSegment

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
