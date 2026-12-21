package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    fun refresh() {
        if (worker != null) return
        viewModelScope.launch { info.value = biosManager.getBiosInfoAsync() }
    }

    fun cancel() {
        worker?.cancel()
    }

    fun importPs1(
        context: Context,
        uri: Uri,
    ) {
        transfer(context, R.string.firmware_invalid_ps1) {
            biosManager.importPs1Bios { context.contentResolver.openInputStream(uri) }
        }
    }

    fun importPs2(
        context: Context,
        uri: Uri,
    ) {
        transfer(context, R.string.firmware_invalid_ps2) {
            biosManager.importPs2Bios { context.contentResolver.openInputStream(uri) }
        }
    }

    fun importPs3(
        context: Context,
        uri: Uri,
    ) {
        transfer(context, R.string.firmware_invalid_ps3) { report ->
            biosManager.preparePs3Firmware(report) { context.contentResolver.openInputStream(uri) }
        }
    }

    fun downloadPs3(context: Context) {
        transfer(context, R.string.firmware_download_failed) { report ->
            biosManager.preparePs3Firmware(report)
        }
    }

    fun deleteBios(
        context: Context,
        bios: Bios,
    ) {
        transfer(context, R.string.firmware_delete_failed, success = R.string.firmware_deleted) {
            biosManager.deleteBios(bios)
        }
    }

    private fun transfer(
        context: Context,
        invalid: Int,
        success: Int = R.string.firmware_saved,
        action: suspend ((Int) -> Unit) -> Boolean,
    ) {
        if (worker != null) return
        result.value = null
        percent.value = 0
        worker =
            viewModelScope.launch {
                try {
                    val busy = withContext(Dispatchers.IO) { GameProcessLock.isHeldByAnotherProcess(context) }
                    result.value =
                        when {
                            busy -> R.string.firmware_close_game
                            action { percent.value = it } -> success
                            else -> invalid
                        }
                } catch (e: CancellationException) {
                    result.value = R.string.firmware_cancelled
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Firmware setup failed")
                    result.value = R.string.firmware_failed
                } finally {
                    percent.value = null
                    worker = null
                    refresh()
                }
            }
    }
}
