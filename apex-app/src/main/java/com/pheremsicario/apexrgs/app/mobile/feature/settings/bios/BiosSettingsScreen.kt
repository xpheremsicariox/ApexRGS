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
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
    onOpenPs2: () -> Unit,
) {
    FirmwarePage(modifier, viewModel) { state ->
        val ps1 = state.detected.filter { it.systemID == SystemID.PSX }
        FirmwareGroup(viewModel, stringResource(R.string.firmware_title)) { enabled, pickFiles ->
            Text(stringResource(R.string.firmware_ps1), style = MaterialTheme.typography.titleMedium)
            Text(
                if (ps1.isEmpty()) {
                    stringResource(R.string.firmware_ps1_default)
                } else {
                    stringResource(R.string.firmware_ps1_detected, ps1.joinToString { it.libretroFileName })
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.firmware_builtin), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.firmware_pick_any))
            }
            Text(stringResource(R.string.firmware_catalog_hint), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(enabled = enabled, onClick = onOpenPs2, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.firmware_open_ps2))
            }
        }
        // Built-in per-system BIOS setup like PS2, only for systems
        // that cannot boot without BIOS: Lynx, Sega CD, PS2. The app
        // creates each system/bios/<system>/ folder itself; the user
        // only picks their own BIOS file here.
        viewModel.requiredSections().forEach { section ->
            RequiredBiosSectionCard(section, state, viewModel, onOpenPs2)
        }
        RomFoldersGroup(viewModel)
        if (state.detected.isNotEmpty()) {
            DetectedEntries(state.detected, viewModel)
        }
        if (state.notDetected.isNotEmpty()) {
            SupportedEntries(state.notDetected)
        }
    }
}

@Composable
private fun RomFoldersGroup(viewModel: BiosSettingsViewModel) {
    val context = LocalContext.current.applicationContext
    val sections by viewModel.romSections.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val romMessage by viewModel.romMessage.collectAsState()
    var target by remember { mutableStateOf<SystemID?>(null) }
    val romPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            target?.let { viewModel.importRomsForSystem(context, it, uris) }
            target = null
        }
    ApexCardSettingsGroup(title = { Text(stringResource(R.string.rom_folders_title)) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.rom_folders_hint), style = MaterialTheme.typography.bodyMedium)
            progress?.let {
                LinearProgressIndicator(progress = it / 100f, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = viewModel::cancel) {
                    Text(stringResource(R.string.firmware_cancel, it))
                }
            }
            romMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            sections.forEach { section ->
                val systemTitle =
                    stringResource(GameSystem.findById(section.systemID.dbname).titleResId)
                Text(systemTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.rom_folder_destination,
                        section.destination,
                        section.extensions,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    enabled = progress == null,
                    onClick = {
                        target = section.systemID
                        romPicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.rom_add, systemTitle))
                }
            }
        }
    }
}

@Composable
fun Ps2SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
) {
    val context = LocalContext.current.applicationContext
    val engineInstalled by viewModel.engineInstalled.collectAsState()
    val enginePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.installEngine(context, uri)
        }
    FirmwarePage(modifier, viewModel) { state ->
        val ps2 = state.detected.filter { it.systemID == SystemID.PS2_DISC }
        FirmwareGroup(viewModel, stringResource(R.string.ps2_dashboard_title)) { enabled, pickFiles ->
            if (engineInstalled == true && state.activePs2 != null) {
                Text(stringResource(R.string.ps2_ready), color = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(R.string.ps2_engine), style = MaterialTheme.typography.titleMedium)
            when {
                !viewModel.supported -> Text(stringResource(R.string.ps2_engine_arm64))
                engineInstalled == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                engineInstalled == true -> {
                    Text(stringResource(R.string.ps2_engine_ready))
                    TextButton(enabled = enabled, onClick = { viewModel.removeEngine(context) }) {
                        Text(stringResource(R.string.ps2_engine_remove))
                    }
                }
                else -> {
                    Text(stringResource(R.string.ps2_engine_description))
                    OutlinedButton(
                        enabled = enabled,
                        onClick = { viewModel.installEngine(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.ps2_engine_install)) }
                    TextButton(enabled = enabled, onClick = { enginePicker.launch(arrayOf("*/*")) }) {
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
                    val selected = state.activePs2 == bios
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    enabled = enabled,
                                    role = Role.RadioButton,
                                    onClick = { if (!selected) viewModel.selectPs2Bios(context, bios) },
                                ).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = enabled)
                        Text(bios.description)
                    }
                }
            }
            OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.firmware_pick_ps2))
            }
            Ps2Dashboard()
        }
    }
}

@Composable
private fun FirmwarePage(
    modifier: Modifier,
    viewModel: BiosSettingsViewModel,
    content: @Composable (BiosManager.BiosInfo) -> Unit,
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
        content(state)
    }
}

@Composable
private fun FirmwareGroup(
    viewModel: BiosSettingsViewModel,
    title: String,
    importer: ((android.content.Context, List<android.net.Uri>) -> Unit)? = null,
    content: @Composable (enabled: Boolean, pickFiles: () -> Unit) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val firmwarePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (importer != null) importer(context, uris) else viewModel.importFirmware(context, uris)
        }
    val progress by viewModel.progress.collectAsState()
    val message by viewModel.message.collectAsState()
    ApexCardSettingsGroup(title = { Text(title) }) {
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
            content(progress == null) { firmwarePicker.launch(arrayOf("*/*")) }
        }
    }
}

@Composable
private fun RequiredBiosSectionCard(
    section: BiosManager.RequiredBiosSection,
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
    onOpenPs2: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val detected = state.detected.filter { it.systemID == section.systemID }
    val systemTitle = stringResource(GameSystem.findById(section.systemID.dbname).titleResId)
    FirmwareGroup(
        viewModel,
        stringResource(R.string.firmware_required_title, systemTitle),
        importer = { ctx, uris -> viewModel.importFirmwareForSystem(ctx, section.systemID, uris) },
    ) { enabled, pickFiles ->
        Text(
            if (detected.isEmpty()) {
                stringResource(R.string.firmware_required_missing)
            } else {
                stringResource(R.string.firmware_required_ready, detected.size)
            },
            color =
                if (detected.isEmpty()) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.firmware_required_files,
                section.requiredFileNames.joinToString(),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.firmware_required_folder, section.folderPath, section.romFolder),
            style = MaterialTheme.typography.bodyMedium,
        )
        detected.forEach { bios ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(bios.description, style = MaterialTheme.typography.bodyMedium)
                    Text(bios.libretroFileName, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(enabled = enabled, onClick = { viewModel.deleteBios(context, bios) }) {
                    Text(stringResource(R.string.firmware_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (section.systemID == SystemID.PS2_DISC) {
            OutlinedButton(enabled = enabled, onClick = onOpenPs2, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.firmware_open_ps2))
            }
        } else {
            OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.firmware_required_import, systemTitle))
            }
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
