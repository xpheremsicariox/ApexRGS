package com.pheremsicario.apexrgs.app.mobile.feature.settings.general

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.app.shared.library.PendingOperationsMonitor
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.lib.backup.DeviceBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class BackupTransfer(private val context: Context, private val scope: CoroutineScope) {
    val legacy = context.packageName == "com.swordfish.lemuroid.debug"
    val status = MutableStateFlow<String?>(null)
    val running = MutableStateFlow(false)
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
    }

    fun start(
        uri: Uri,
        restore: Boolean,
        includeGames: Boolean,
    ) {
        if (running.value || (legacy && restore)) return
        running.value = true
        status.value = "Checking for running games and scans…"
        job =
            scope.launch {
                try {
                    val result =
                        withContext(Dispatchers.IO) {
                            if (GameProcessLock.isHeldByAnotherProcess(context) ||
                                PendingOperationsMonitor(context).anyOperationInProgress().first()
                            ) {
                                return@withContext null
                            }
                            DeviceBackup(context).run(uri, restore, includeGames) { phase, bytes ->
                                ensureActive()
                                status.value = "$phase · ${bytes / 1048576} MiB"
                            }
                        }
                    status.value =
                        when {
                            result == null -> "Quit your game and wait for scans and sync to finish, then try again."
                            restore -> {
                                LibraryIndexScheduler.scheduleLibrarySync(context)
                                "Restore finished. Kept ${result.skipped} existing files or settings. " +
                                    "Reopen ApexRGS. Check your saves before removing the old app."
                            }
                            else -> "Backup verified · ${result.files} files. Restore in the new app."
                        }
                } catch (e: CancellationException) {
                    status.value = "Transfer stopped. Keep the original app and discard any incomplete backup."
                    throw e
                } catch (_: Exception) {
                    status.value = "Transfer could not finish. Keep the old app. Check storage and file access. " +
                        "Use a verified ApexRGS backup. Some files may already have transferred."
                } finally {
                    running.value = false
                }
            }
    }
}

@Composable
internal fun BackupMenu(transfer: BackupTransfer) {
    var open by rememberSaveable { mutableStateOf(false) }
    var games by rememberSaveable { mutableStateOf(true) }
    val status by transfer.status.collectAsState()
    val busy by transfer.running.collectAsState()
    val title = if (transfer.legacy) "Back up old ApexRGS" else "Backup and restore"
    val create =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
            if (it != null) transfer.start(it, false, games)
        }
    val restore =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) transfer.start(it, true, true)
        }
    ApexCardSettingsGroup(title = { Text("Data transfer") }) {
        ApexSettingsMenuLink(
            title = { Text(title) },
            subtitle = { Text("Saves, cards, BIOS, controls and imported games") },
            onClick = { open = true },
        )
    }
    if (open || status != null) {
        val close = {
            if (!busy) {
                open = false
                transfer.status.value = null
            }
        }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        status ?: "Quit games first. Save the ZIP to Documents and keep this screen open. " +
                            "Shared folders like XGames stay in place. Choose them again in the new app.",
                    )
                    if (status == null) {
                        TextButton(onClick = {
                            games = true
                            create.launch("ApexRGS-full.zip")
                        }) { Text("Back up with imported games") }
                        TextButton(onClick = {
                            games = false
                            create.launch("ApexRGS-data.zip")
                        }) { Text("Back up without games") }
                        if (!transfer.legacy) {
                            Text("Restore only your own ZIP. Existing files and settings are kept.")
                            TextButton(onClick = { restore.launch(arrayOf("*/*")) }) { Text("Restore backup") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (busy) transfer.cancel() else close() }) {
                    Text(if (busy) "Cancel" else "Close")
                }
            },
        )
    }
}
