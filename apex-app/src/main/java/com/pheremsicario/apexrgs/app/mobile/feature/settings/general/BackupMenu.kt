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
import com.pheremsicario.apexrgs.lib.backup.TransferArchive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.io.FileNotFoundException
import java.io.IOException
import java.util.zip.ZipException

internal class BackupTransfer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val legacy = context.packageName == "com.swordfish.lemuroid.debug"
    val status = MutableStateFlow<String?>(null)
    val running = MutableStateFlow(false)
    private var job: Job? = null

    private fun describeFailure(
        step: String,
        error: Exception,
        fullRestore: Boolean,
    ): String {
        val detail =
            when {
                error is TransferArchive.NoSpace ||
                    generateSequence<Throwable>(error) { it.cause }.any {
                        it.message?.contains("ENOSPC") == true || it.message?.contains("No space left") == true
                    } -> {
                    if (fullRestore) {
                        "Storage is low. Use Restore without games with the same ZIP, or free space and retry."
                    } else {
                        "Storage is low. Free space and try again."
                    }
                }
                error is SecurityException || error is FileNotFoundException ->
                    "File access failed. Select the ZIP in local Documents and try again."
                error is TransferArchive.InvalidBackup || error is ZipException || error is EOFException ->
                    "Select the complete, original ApexRGS backup ZIP. A damaged or incomplete ZIP cannot be restored."
                step == "Starting library scan" -> "Data was restored. Tap Rescan in Settings."
                error is IOException -> "Could not read or write data. Check local storage and file access."
                else -> "Could not complete this step (${error.javaClass.simpleName})."
            }
        return "$step failed. $detail Keep the old app and backup."
    }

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
                var backup: DeviceBackup? = null
                var stage = "Opening storage"
                try {
                    val result =
                        withContext(Dispatchers.IO) {
                            if (GameProcessLock.isHeldByAnotherProcess(context) ||
                                PendingOperationsMonitor(context).anyOperationInProgress().first()
                            ) {
                                return@withContext null
                            }
                            val task = DeviceBackup(context)
                            backup = task
                            task.run(uri, restore, includeGames, checkActive = { ensureActive() }) { phase, bytes ->
                                ensureActive()
                                status.value = "$phase · ${bytes / 1048576} MiB"
                            }
                        }
                    status.value =
                        when {
                            result == null -> "Quit your game and wait for scans and sync to finish, then try again."
                            restore -> {
                                backup = null
                                stage = "Starting library scan"
                                LibraryIndexScheduler.scheduleLibrarySync(context)
                                val games =
                                    if (result.omittedGames > 0) {
                                        "Left ${result.omittedGames} game files in the ZIP. "
                                    } else {
                                        ""
                                    }
                                "Restore finished. ${result.files} files in backup, " +
                                    "${result.skipped} existing kept, ${result.blocked} harmful blocked. " +
                                    games +
                                    "Reopen ApexRGS. Check your saves before removing the old app."
                            }
                            else ->
                                "Backup verified · ${result.files} files, ${result.blocked} harmful blocked. " +
                                    "Restore in the new app."
                        }
                } catch (e: CancellationException) {
                    status.value = "Transfer stopped. Keep the original app and discard any incomplete backup."
                    throw e
                } catch (error: Exception) {
                    status.value = describeFailure(backup?.step ?: stage, error, restore && includeGames)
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
            if (it != null) transfer.start(it, true, games)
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
                            TextButton(onClick = {
                                games = true
                                restore.launch(arrayOf("*/*"))
                            }) { Text("Restore backup") }
                            TextButton(onClick = {
                                games = false
                                restore.launch(arrayOf("*/*"))
                            }) { Text("Restore without games") }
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
