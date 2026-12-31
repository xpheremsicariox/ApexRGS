package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.utils.android.ComposableLifecycle
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsPage
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.RomFamily
import com.pheremsicario.apexrgs.lib.library.SystemID

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
) {
    var page by rememberSaveable { mutableStateOf(0) }
    var family by rememberSaveable { mutableStateOf(RomFamily.NINTENDO) }
    Column(modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = page) {
            listOf(R.string.rom_tab_games, R.string.rom_tab_bios).forEachIndexed { index, label ->
                Tab(selected = page == index, onClick = { page = index }, text = { Text(stringResource(label)) })
            }
        }
        if (page == 0) {
            TabRow(selectedTabIndex = family.ordinal) {
                RomFamily.entries.forEach { group ->
                    val label =
                        when (group) {
                            RomFamily.NINTENDO -> R.string.rom_group_nintendo
                            RomFamily.PLAYSTATION -> R.string.rom_group_playstation
                            RomFamily.OTHER -> R.string.rom_group_other
                        }
                    Tab(selected = family == group, onClick = { family = group }) {
                        Text(
                            stringResource(label),
                            modifier = Modifier.padding(vertical = 14.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
        FirmwarePage(Modifier.weight(1f), viewModel, pageKey = page to family) {
            val info by viewModel.uiState.collectAsState()
            val state = info
            when {
                state == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                page == 0 -> RomFoldersGroup(viewModel, family)
                else -> SystemBios(state, viewModel)
            }
        }
    }
}

@Composable
private fun SystemBios(
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
) {
    Ps2BiosCard(state, viewModel)
    viewModel.requiredSections().filterNot { it.systemID == SystemID.PS2_DISC }.forEach { section ->
        RequiredBiosSectionCard(section, state, viewModel)
    }
    Ps1BiosCard(state, viewModel)
    FirmwareGroup(viewModel, stringResource(R.string.firmware_title)) { enabled, pickFiles ->
        Text(stringResource(R.string.firmware_catalog_hint), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.firmware_pick_any))
        }
    }
    val detected = state.detected.filter { it.usesGeneralImporter }
    val supported = state.notDetected.filter { it.usesGeneralImporter }
    if (detected.isNotEmpty()) DetectedEntries(detected, viewModel)
    if (supported.isNotEmpty()) SupportedEntries(supported)
}

@Composable
private fun Ps2BiosCard(
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
) {
    val context = LocalContext.current.applicationContext
    val ps2 = state.detected.filter { it.systemID == SystemID.PS2_DISC }
    FirmwareGroup(
        viewModel,
        stringResource(R.string.firmware_ps2),
        importer = { ctx, uris -> viewModel.importFirmwareForSystem(ctx, SystemID.PS2_DISC, uris) },
    ) { enabled, pickFiles ->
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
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
                    DeleteBiosButton(bios, viewModel, enabled)
                }
            }
        }
        OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.firmware_pick_ps2))
        }
        val automatic = booleanPreferenceState(Ps2Extras.AUTO_BIOS, true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.firmware_ps2_match), Modifier.weight(1f))
            Switch(checked = automatic.value, onCheckedChange = { automatic.value = it })
        }
        Text(stringResource(R.string.firmware_ps2_fallback), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Ps1BiosCard(
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
) {
    val installed = state.detected.filter { it.systemID == SystemID.PSX }
    val available = state.notDetected.filter { it.systemID == SystemID.PSX }
    FirmwareGroup(
        viewModel,
        stringResource(R.string.firmware_ps1),
        importer = { ctx, uris -> viewModel.importFirmwareForSystem(ctx, SystemID.PSX, uris) },
    ) { enabled, pickFiles ->
        if (installed.isEmpty()) {
            Text(stringResource(R.string.firmware_ps1_default), style = MaterialTheme.typography.bodyMedium)
        }
        installed.forEach { InstalledBiosRow(it, viewModel, enabled) }
        OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.firmware_pick_ps1))
        }
        if (available.isNotEmpty()) {
            var expanded by remember { mutableStateOf(false) }
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.firmware_hide_versions else R.string.firmware_show_versions))
            }
            if (expanded) {
                available.forEach { bios ->
                    Text("${bios.description} · ${bios.displayName()}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun RomFoldersGroup(
    viewModel: BiosSettingsViewModel,
    family: RomFamily,
) {
    val context = LocalContext.current.applicationContext
    val sections by viewModel.romSections.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val romMessage by viewModel.romMessage.collectAsState()
    var target by rememberSaveable { mutableStateOf<SystemID?>(null) }
    val romPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            target?.let { viewModel.importRomsForSystem(context, it, uris) }
            target = null
        }
    ApexCardSettingsGroup(title = { Text(stringResource(R.string.rom_pick_hint)) }) {
        romMessage?.let { Text(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary) }
        if (family == RomFamily.PLAYSTATION) {
            Text(
                stringResource(R.string.rom_archive_hint),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            val width = maxWidth.value / LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = if (family == RomFamily.PLAYSTATION) 1 else (width / 142f).toInt().coerceIn(1, 4)
            val systems = sections.filter { RomFamily.forSystem(it.systemID) == family }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                systems.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { section ->
                            val system = GameSystem.findById(section.systemID.dbname)
                            val label = stringResource(system.shortTitleResId)
                            val title = stringResource(system.titleResId)
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = progress == null,
                                onClick = {
                                    target = section.systemID
                                    romPicker.launch(arrayOf("*/*"))
                                },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(10.dp),
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(label, style = MaterialTheme.typography.titleMedium)
                                    if (title != label) {
                                        Text(
                                            title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Text(
                                        section.extensions,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (row.size < columns) {
                            Spacer(Modifier.weight((columns - row.size).toFloat()))
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.rom_folders_hint),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
        )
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
    FirmwarePage(modifier, viewModel) { enabled ->
        SettingsCard(stringResource(R.string.ps2_engine)) {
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
            Ps2Dashboard()
        }
    }
}

@Composable
private fun FirmwarePage(
    modifier: Modifier,
    viewModel: BiosSettingsViewModel,
    pageKey: Any? = null,
    content: @Composable (enabled: Boolean) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh(context)
    }
    val progress by viewModel.progress.collectAsState()
    val message by viewModel.message.collectAsState()
    val conflict by viewModel.replacement.collectAsState()
    val pending = conflict
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { viewModel.resolveReplacement(false) },
            title = { Text(stringResource(R.string.rom_replace_title)) },
            text = {
                Text(
                    stringResource(R.string.rom_replace_question, pending),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.resolveReplacement(true) }) {
                    Text(stringResource(R.string.rom_replace_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveReplacement(false) }) {
                    Text(stringResource(R.string.rom_replace_no))
                }
            },
        )
    } else {
        progress?.let { value ->
            AlertDialog(
                onDismissRequest = {},
                text = { LinearProgressIndicator(progress = value / 100f, modifier = Modifier.fillMaxWidth()) },
                confirmButton = {
                    TextButton(onClick = viewModel::cancel) {
                        Text(stringResource(R.string.firmware_cancel, value))
                    }
                },
            )
        }
    }
    key(pageKey) {
        ApexSettingsPage(modifier = modifier.fillMaxSize()) {
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) }
            content(progress == null)
        }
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
    SettingsCard(title) {
        content(progress == null) { firmwarePicker.launch(arrayOf("*/*")) }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    ApexCardSettingsGroup(title = { Text(title) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun RequiredBiosSectionCard(
    section: BiosManager.RequiredBiosSection,
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
) {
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
            stringResource(R.string.firmware_required_folder, section.folderPath),
            style = MaterialTheme.typography.bodyMedium,
        )
        detected.forEach { InstalledBiosRow(it, viewModel, enabled) }
        OutlinedButton(enabled = enabled, onClick = pickFiles, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.firmware_required_import, systemTitle))
        }
    }
}

@Composable
private fun InstalledBiosRow(
    bios: Bios,
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(bios.description, style = MaterialTheme.typography.bodyMedium)
            Text(bios.libretroFileName, style = MaterialTheme.typography.bodySmall)
        }
        DeleteBiosButton(bios, viewModel, enabled)
    }
}

@Composable
private fun DetectedEntries(
    detected: List<Bios>,
    viewModel: BiosSettingsViewModel,
) {
    val progress by viewModel.progress.collectAsState()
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
                    DeleteBiosButton(bios, viewModel, progress == null)
                }
            }
        }
    }
}

@Composable
private fun DeleteBiosButton(
    bios: Bios,
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
) {
    val context = LocalContext.current.applicationContext
    var confirming by remember(bios) { mutableStateOf(false) }
    TextButton(enabled = enabled, onClick = { confirming = true }) {
        Text(stringResource(R.string.firmware_delete), color = MaterialTheme.colorScheme.error)
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.firmware_delete_title)) },
            text = { Text(stringResource(R.string.firmware_delete_confirm, bios.libretroFileName)) },
            confirmButton = {
                TextButton(
                    enabled = enabled,
                    onClick = {
                        confirming = false
                        viewModel.deleteBios(context, bios)
                    },
                ) {
                    Text(stringResource(R.string.firmware_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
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
