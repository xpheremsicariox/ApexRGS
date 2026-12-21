package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.Ps3FirmwareStatus
import com.swordfish.lemuroid.lib.library.SystemID

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
) {
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
    }
    val info by viewModel.uiState.collectAsState()
    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        val state = info
        if (state == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            return@LemuroidSettingsPage
        }
        PlayStationSetup(
            viewModel,
            state.ps3Status,
            state.detected.filter { it.systemID == SystemID.PSX },
            state.detected.filter { it.systemID == SystemID.PS2 },
        )
        if (state.detected.isNotEmpty()) {
            DetectedEntries(state.detected, viewModel)
        }
        if (state.notDetected.isNotEmpty()) {
            SupportedEntries(state.notDetected)
        }
    }
}

@Composable
private fun PlayStationSetup(
    viewModel: BiosSettingsViewModel,
    status: Ps3FirmwareStatus,
    ps1: List<Bios>,
    ps2: List<Bios>,
) {
    val context = LocalContext.current.applicationContext
    val ps1Picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importPs1(context, uri)
        }
    val ps2Picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importPs2(context, uri)
        }
    val ps3Picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importPs3(context, uri)
        }
    val progress by viewModel.progress.collectAsState()
    val message by viewModel.message.collectAsState()
    LemuroidCardSettingsGroup(title = { Text(stringResource(R.string.firmware_title)) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.firmware_ps3), style = MaterialTheme.typography.titleMedium)
            val description =
                when (status) {
                    Ps3FirmwareStatus.MISSING -> R.string.firmware_missing
                    Ps3FirmwareStatus.STAGED -> R.string.firmware_staged
                    Ps3FirmwareStatus.INSTALLED -> R.string.firmware_installed
                }
            Text(stringResource(description), style = MaterialTheme.typography.bodyMedium)
            progress?.let {
                LinearProgressIndicator(progress = it / 100f, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = viewModel::cancel) {
                    Text(stringResource(R.string.firmware_cancel, it))
                }
            }
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) }
            if (status != Ps3FirmwareStatus.INSTALLED && progress == null) {
                Button(onClick = { viewModel.downloadPs3(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.firmware_download))
                }
                OutlinedButton(onClick = { ps3Picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.firmware_pick_ps3))
                }
            }

            Text(stringResource(R.string.firmware_ps1), style = MaterialTheme.typography.titleMedium)
            Text(
                if (ps1.isEmpty()) {
                    stringResource(R.string.firmware_ps1_default)
                } else {
                    stringResource(R.string.firmware_ps1_detected, ps1.joinToString { it.libretroFileName })
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                enabled = progress == null,
                onClick = { ps1Picker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.firmware_pick_ps1))
            }
            Text(stringResource(R.string.firmware_ps2), style = MaterialTheme.typography.titleMedium)
            Text(
                if (ps2.isEmpty()) {
                    stringResource(R.string.firmware_ps2_default)
                } else {
                    stringResource(R.string.firmware_ps2_detected, ps2.joinToString { it.libretroFileName })
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                enabled = progress == null,
                onClick = { ps2Picker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.firmware_pick_ps2))
            }
            Text(stringResource(R.string.firmware_builtin), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DetectedEntries(
    detected: List<Bios>,
    viewModel: BiosSettingsViewModel,
) {
    val context = LocalContext.current.applicationContext
    val progress by viewModel.progress.collectAsState()
    var pendingDelete by remember { mutableStateOf<Bios?>(null) }
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_detected)) },
    ) {
        detected.forEach { bios ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BiosEntry(bios, true)
                }
                TextButton(
                    enabled = progress == null,
                    onClick = { pendingDelete = bios },
                ) {
                    Text(stringResource(R.string.firmware_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    pendingDelete?.let { bios ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.firmware_delete_title)) },
            text = { Text(stringResource(R.string.firmware_delete_confirm, bios.libretroFileName)) },
            confirmButton = {
                TextButton(
                    enabled = progress == null,
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteBios(context, bios)
                    },
                ) {
                    Text(stringResource(R.string.firmware_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SupportedEntries(supported: List<Bios>) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_not_detected)) },
    ) {
        supported.forEach {
            BiosEntry(it, false)
        }
    }
}

@Composable
fun BiosEntry(
    bios: Bios,
    detected: Boolean,
) {
    LemuroidSettingsMenuLink(
        title = { Text(text = bios.description) },
        subtitle = { Text(text = bios.displayName()) },
        enabled = detected,
        onClick = { },
    )
}
