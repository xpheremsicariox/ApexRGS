package com.pheremsicario.apexrgs.app.mobile.feature.main

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.app.shared.library.PendingOperationsMonitor
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.saves.SavesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SaveTransferActions(
    game: Game,
    saves: SavesManager,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable(game) { mutableStateOf<Uri?>(null) }
    var busy by remember(game) { mutableStateOf(false) }

    fun notify(message: Int) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    suspend fun canTransfer() =
        withContext(Dispatchers.IO) {
            !PendingOperationsMonitor(context).anySaveOperationInProgress().first() &&
                !GameProcessLock.isHeldByAnotherProcess(context)
        }

    fun transfer(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (!canTransfer()) {
                    notify(R.string.save_transfer_busy)
                } else if (!saves.getSaveRAMInfo(game).exists) {
                    notify(R.string.save_transfer_missing)
                } else {
                    action()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                notify(R.string.save_transfer_mismatch)
            } catch (e: Exception) {
                notify(R.string.save_transfer_failed)
            } finally {
                busy = false
            }
        }
    }

    val importPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            pending = uri
        }
    val exportPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) {
                transfer {
                    val data = saves.exportSave(game)
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(data) }
                    }
                    notify(R.string.save_exported)
                }
            }
        }

    ContextActionEntry(
        label = stringResource(R.string.export_save),
        icon = Icons.Default.FileUpload,
        onClick = { transfer { exportPicker.launch(game.fileName.substringBeforeLast(".") + ".srm") } },
    )
    ContextActionEntry(
        label = stringResource(R.string.import_save),
        icon = Icons.Default.FileDownload,
        onClick = { transfer { importPicker.launch(arrayOf("*/*")) } },
    )
    pending?.let { uri ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.import_save)) },
            text = { Text(stringResource(R.string.save_transfer_confirm, game.displayName())) },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pending = null
                        transfer {
                            val imported =
                                withContext(Dispatchers.IO) {
                                    checkNotNull(context.contentResolver.openInputStream(uri)).use {
                                        saves.importSave(game, it, ::canTransfer)
                                    }
                                }
                            notify(if (imported) R.string.save_imported else R.string.save_transfer_busy)
                        }
                    },
                ) { Text(stringResource(R.string.import_save)) }
            },
        )
    }
    if (busy) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.save_transfer_working)) },
            confirmButton = {},
        )
    }
}
