package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.core.Ps2Engine
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.RomImport
import com.pheremsicario.apexrgs.lib.library.SystemFolders
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject

class BiosSettingsViewModel(
    private val biosManager: BiosManager,
) : ViewModel() {
    class Factory
        @Inject
        constructor(
            private val biosManager: BiosManager,
        ) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T = BiosSettingsViewModel(biosManager) as T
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

    data class RomSection(
        val systemID: SystemID,
        val folderName: String,
        val extensions: String,
        val destination: String,
        val writable: Boolean,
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
                info.value = biosManager.getBiosInfoAsync()
                romInfo.value = withContext(Dispatchers.IO) { buildRomSections(context) }
                installed.value = supported &&
                    withContext(Dispatchers.IO) {
                        runCatching { Ps2Engine(context.noBackupFilesDir).verifiedFile() != null }.getOrDefault(false)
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
                    if (biosManager.importFirmware { context.contentResolver.openInputStream(uri) }) accepted++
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
            if (accepted > 0) R.string.firmware_saved else R.string.firmware_invalid_any
        }
    }

    /**
     * In-app per-system ROM setup for every system (all need ROMs),
     * like the PS2/BIOS sections: app creates each system's folder
     * in the chosen ROM root where writable; a read-only SAF grant
     * falls back to the app ROM folder and says so, never claims
     * the granted folder was written.
     */
    private fun safRoot(context: Context): DocumentFile? {
        val pref = context.getString(com.pheremsicario.apexrgs.lib.R.string.pref_key_extenral_folder)

        @Suppress("DEPRECATION")
        val uri =
            SharedPreferencesHelper.getLegacySharedPreferences(context).getString(pref, null)
                ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, Uri.parse(uri)) }.getOrNull()
    }

    private fun internalRoms(context: Context): File =
        File(context.getExternalFilesDir(null), "roms").apply { mkdirs() }

    private fun buildRomSections(context: Context): List<RomSection> {
        val saf = safRoot(context)
        val safWritable = saf?.canWrite() == true
        if (safWritable && saf != null) {
            for (name in SystemFolders.AUTO_ROM_FOLDERS) {
                if (saf.findFile(name) == null) saf.createDirectory(name)
            }
        } else {
            SystemFolders.ensureRomFolders(internalRoms(context))
        }
        val rootLabel =
            when {
                safWritable -> saf?.name ?: "ROM folder"
                saf != null -> "app ROM folder (granted folder is read-only)"
                else -> "app ROM folder"
            }
        return GameSystem.all().map { system ->
            RomSection(
                systemID = system.id,
                folderName = SystemFolders.folderName(system.id),
                extensions =
                    RomImport
                        .allowedExtensions(system)
                        .sorted()
                        .joinToString(" ") { ".$it" },
                destination = "$rootLabel/${SystemFolders.folderName(system.id)}/",
                writable = true,
            )
        }
    }

    fun importRomsForSystem(
        context: Context,
        systemID: SystemID,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty() || worker != null) return
        val system = GameSystem.findById(systemID.dbname)
        refreshJob?.cancel()
        romResult.value = null
        percent.value = 0
        worker =
            viewModelScope.launch {
                var accepted = 0
                val rejected = mutableListOf<String>()
                try {
                    withContext(Dispatchers.IO) {
                        val saf = safRoot(context)
                        val folderName = SystemFolders.folderName(systemID)
                        val safDir =
                            if (saf?.canWrite() == true) {
                                saf.findFile(folderName) ?: saf.createDirectory(folderName)
                            } else {
                                null
                            }
                        uris.forEachIndexed { index, uri ->
                            val name = displayName(context, uri) ?: "game"
                            val ok =
                                when {
                                    !RomImport.isAllowed(system, name) -> false
                                    safDir != null -> copyToSaf(context, safDir, name, uri)
                                    else ->
                                        RomImport.copyInto(
                                            system,
                                            File(internalRoms(context), folderName),
                                            name,
                                        ) { context.contentResolver.openInputStream(uri) } != null
                                }
                            if (ok) accepted++ else rejected += name
                            percent.value = (index + 1) * 100 / uris.size
                        }
                    }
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
                    if (accepted > 0) {
                        LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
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

    private fun copyToSaf(
        context: Context,
        directory: DocumentFile,
        name: String,
        uri: Uri,
    ): Boolean {
        val safeName = RomImport.safeFileName(name)
        var candidate = safeName
        var index = 2
        while (directory.findFile(candidate) != null) {
            val stem = safeName.substringBeforeLast('.', safeName)
            val extension = safeName.substringAfterLast('.', "")
            candidate = if (extension.isEmpty()) "$stem ($index)" else "$stem ($index).$extension"
            index++
        }
        val target =
            directory.createFile("application/octet-stream", candidate) ?: return false
        val input = context.contentResolver.openInputStream(uri) ?: return false
        val output = context.contentResolver.openOutputStream(target.uri) ?: return false
        input.use { source -> output.use { sink -> source.copyTo(sink) } }
        return true
    }

    fun selectPs2Bios(
        context: Context,
        bios: Bios,
    ) {
        transfer(context) {
            if (biosManager.selectPs2Bios(bios)) R.string.firmware_ps2_selected else R.string.firmware_failed
        }
    }

    fun importPs1(
        context: Context,
        uri: Uri,
    ) {
        transfer(context) {
            val saved = biosManager.importPs1Bios { context.contentResolver.openInputStream(uri) }
            if (saved) R.string.firmware_saved else R.string.firmware_invalid_ps1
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
