package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.core.Ps2Engine
import com.pheremsicario.apexrgs.lib.library.SystemID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

class BiosSettingsViewModel(private val biosManager: BiosManager) : ViewModel() {
    class Factory
        @Inject
        constructor(private val biosManager: BiosManager) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BiosSettingsViewModel(biosManager) as T
            }
        }

    private val info = MutableStateFlow<BiosManager.BiosInfo?>(null)
    val uiState = info.asStateFlow()
    private val percent = MutableStateFlow<Int?>(null)
    val progress = percent.asStateFlow()
    private val result = MutableStateFlow<Int?>(null)
    val message = result.asStateFlow()
    private var worker: Job? = null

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
