package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.utils.android.ComposableLifecycle
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsPage
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
    ps2Only: Boolean = false,
) {
    val context = LocalContext.current.applicationContext
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh(context)
    }
    val info by viewModel.uiState.collectAsState()
    ApexSettingsPage(modifier = modifier.fillMaxSize()) {
        val state = info
        if (state == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            return@ApexSettingsPage
        }
        PlayStationSetup(
            viewModel,
            state.detected.filter { it.systemID == SystemID.PSX },
            state.detected.filter { it.systemID == SystemID.PS2_DISC },
            state.activePs2,
            ps2Only,
        )
        if (ps2Only) return@ApexSettingsPage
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
    ps1: List<Bios>,
    ps2: List<Bios>,
    activePs2: Bios?,
    ps2Only: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val firmwarePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            viewModel.importFirmware(context, uris)
        }
    val engineInstalled by viewModel.engineInstalled.collectAsState()
    val enginePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.installEngine(context, uri)
        }
    val progress by viewModel.progress.collectAsState()
    val message by viewModel.message.collectAsState()
    val title = if (ps2Only) R.string.ps2_dashboard_title else R.string.firmware_title
    ApexCardSettingsGroup(title = { Text(stringResource(title)) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            progress?.let {
                LinearProgressIndicator(progress = it / 100f, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = viewModel::cancel) {
                    Text(stringResource(R.string.firmware_cancel, it))
                }
            }
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) }
            if (ps2Only) {
                Ps2Dashboard(engineInstalled, ps2.size)
            } else {
                Text(stringResource(R.string.firmware_ps1), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (ps1.isEmpty()) {
                        stringResource(R.string.firmware_ps1_default)
                    } else {
                        stringResource(R.string.firmware_ps1_detected, ps1.joinToString { it.libretroFileName })
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(stringResource(R.string.ps2_engine), style = MaterialTheme.typography.titleMedium)
            when {
                !viewModel.supported -> Text(stringResource(R.string.ps2_engine_arm64))
                engineInstalled == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                engineInstalled == true -> {
                    Text(stringResource(R.string.ps2_engine_ready))
                    TextButton(enabled = progress == null, onClick = { viewModel.removeEngine(context) }) {
                        Text(stringResource(R.string.ps2_engine_remove))
                    }
                }
                else -> {
                    Text(stringResource(R.string.ps2_engine_description))
                    OutlinedButton(
                        enabled = progress == null,
                        onClick = { viewModel.installEngine(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.ps2_engine_install)) }
                    TextButton(enabled = progress == null, onClick = { enginePicker.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.ps2_engine_import))
                    }
                }
            }
            Text(stringResource(R.string.firmware_ps2), style = MaterialTheme.typography.titleMedium)
            Text(
                if (ps2.isEmpty()) {
                    stringResource(R.string.firmware_ps2_default)
                } else {
                    stringResource(R.string.firmware_ps2_detected, ps2.size)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Column(Modifier.selectableGroup()) {
                ps2.forEach { bios ->
                    val selected = activePs2 == bios
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    enabled = progress == null,
                                    role = Role.RadioButton,
                                    onClick = { if (!selected) viewModel.selectPs2Bios(context, bios) },
                                )
                                .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = progress == null)
                        Text(bios.description)
                    }
                }
            }
            OutlinedButton(
                enabled = progress == null,
                onClick = { firmwarePicker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.firmware_pick_any))
            }
            if (ps2Only) return@Column
            Text(stringResource(R.string.firmware_builtin), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.firmware_catalog_hint), style = MaterialTheme.typography.bodyMedium)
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
    ApexCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_detected)) },
    ) {
        detected.groupBy { it.systemID }.forEach { (system, entries) ->
            Text(
                stringResource(GameSystem.findById(system.dbname).titleResId),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            entries.forEach { bios ->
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
    ApexCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_not_detected)) },
    ) {
        supported.groupBy { it.systemID }.forEach { (system, entries) ->
            Text(
                stringResource(GameSystem.findById(system.dbname).titleResId),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            entries.forEach { BiosEntry(it, false) }
        }
    }
}

@Composable
fun BiosEntry(
    bios: Bios,
    detected: Boolean,
) {
    ApexSettingsMenuLink(
        title = { Text(text = bios.description) },
        subtitle = { Text(text = bios.displayName()) },
        enabled = detected,
        onClick = { },
    )
}
