package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.utils.android.ComposableLifecycle
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsPage
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.lib.bios.Bios
import com.pheremsicario.apexrgs.lib.bios.BiosManager
import com.pheremsicario.apexrgs.lib.bios.BiosSection
import com.pheremsicario.apexrgs.lib.bios.biosSections
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.RomFamily
import com.pheremsicario.apexrgs.lib.library.RomImportBatch
import com.pheremsicario.apexrgs.lib.library.SystemFolders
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
        FirmwarePage(Modifier.weight(1f), viewModel, pageKey = page to family) { enabled ->
            val info by viewModel.uiState.collectAsState()
            val state = info
            when {
                state == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                page == 0 -> RomFoldersGroup(viewModel, family, enabled)
                else -> SystemBios(state, viewModel, enabled)
            }
        }
    }
}

@Composable
private fun SystemBios(
    state: BiosManager.BiosInfo,
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            viewModel.importFirmware(context, uris)
        }
    val automatic = booleanPreferenceState(Ps2Extras.AUTO_BIOS, true)
    SettingsCard(stringResource(R.string.firmware_title)) {
        Button(
            enabled = enabled,
            onClick = { picker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().fileDrop(viewModel, enabled),
        ) {
            Text(stringResource(R.string.firmware_pick_any))
        }
        Text(stringResource(R.string.firmware_catalog_hint), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.firmware_ps2_match), Modifier.weight(1f))
            Switch(checked = automatic.value, onCheckedChange = { automatic.value = it }, enabled = enabled)
        }
        Text(stringResource(R.string.firmware_ps2_fallback), style = MaterialTheme.typography.bodyMedium)
    }
    val sections = remember(state) { biosSections(state.detected, state.notDetected) }
    SettingsCard(stringResource(R.string.settings_bios_category_not_detected)) {
        sections.forEachIndexed { index, section ->
            if (index > 0) HorizontalDivider()
            key(section.system) {
                SupportedSystem(section, state.activePs2, viewModel, enabled)
            }
        }
    }
}

@Composable
private fun SupportedSystem(
    section: BiosSection,
    activePs2: Bios?,
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
) {
    val system = section.system
    val title = stringResource(GameSystem.findById(system.dbname).titleResId)
    val color = if (section.required) Color(0xFFFFC45C) else MaterialTheme.colorScheme.onSurface
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = { expanded = !expanded })
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            val status =
                when {
                    section.installed.isNotEmpty() ->
                        stringResource(R.string.firmware_installed, section.installed.size)
                    section.required -> stringResource(R.string.firmware_missing)
                    else -> stringResource(R.string.firmware_optional)
                }
            Text(
                if (section.required) stringResource(R.string.firmware_required, status) else status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (section.required) color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription =
                stringResource(if (expanded) R.string.firmware_hide_versions else R.string.firmware_show_versions),
        )
    }
    val guidance =
        when (system) {
            SystemID.SEGACD -> R.string.firmware_sega_regions
            SystemID.LYNX -> R.string.firmware_lynx_required
            SystemID.PS2_DISC -> R.string.firmware_ps2_default
            SystemID.PSX -> if (expanded && section.installed.isEmpty()) R.string.firmware_ps1_default else null
            else -> null
        }
    guidance?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
    if (!expanded) return
    if (section.required) {
        Text(
            stringResource(R.string.firmware_required_folder, SystemFolders.folderName(system)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (system == SystemID.PS2_DISC && section.installed.isNotEmpty()) {
        Ps2Selection(section.installed, activePs2, viewModel, enabled)
    } else {
        section.installed.forEach { InstalledBiosRow(it, viewModel, enabled) }
    }
    section.available.forEach { bios ->
        Text(
            "${bios.description} · ${bios.displayName()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Ps2Selection(
    installed: List<Bios>,
    active: Bios?,
    viewModel: BiosSettingsViewModel,
    enabled: Boolean,
) {
    val context = LocalContext.current.applicationContext
    Text(stringResource(R.string.firmware_ps2_default_choice), style = MaterialTheme.typography.labelLarge)
    Column(Modifier.selectableGroup()) {
        installed.forEach { bios ->
            val selected = active == bios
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
}

@Composable
private fun RomFoldersGroup(
    viewModel: BiosSettingsViewModel,
    family: RomFamily,
    enabled: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val sections by viewModel.romSections.collectAsState()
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
                                modifier = Modifier.weight(1f).fileDrop(viewModel, enabled, section.systemID),
                                enabled = enabled,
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
    val status by viewModel.engineStatus.collectAsState()
    val engine = status
    val links = LocalUriHandler.current
    val enginePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.installEngine(context, uri)
        }
    FirmwarePage(modifier, viewModel) { enabled ->
        SettingsCard(stringResource(R.string.ps2_engine)) {
            when {
                !viewModel.supported -> Text(stringResource(R.string.ps2_engine_arm64))
                engine == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else -> {
                    val revision = engine.installed
                    if (revision == null) {
                        Text(stringResource(R.string.ps2_engine_description))
                    } else {
                        Text(stringResource(R.string.ps2_engine_ready, revision))
                        engine.newerPinnedRevision?.let { newer ->
                            Text(
                                stringResource(R.string.ps2_engine_newer, newer),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            stringResource(R.string.ps2_engine_check_hint),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val label = if (revision == null) R.string.ps2_engine_install else R.string.ps2_engine_update
                    OutlinedButton(
                        enabled = enabled,
                        onClick = { viewModel.installEngine(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(label)) }
                    TextButton(enabled = enabled, onClick = { enginePicker.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.ps2_engine_import))
                    }
                    if (revision != null) {
                        TextButton(enabled = enabled, onClick = { viewModel.removeEngine(context) }) {
                            Text(stringResource(R.string.ps2_engine_remove))
                        }
                    }
                }
            }
            HorizontalDivider()
            Text(stringResource(R.string.ps2_engine_credits), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { links.openUri("https://github.com/ARMSX2/ARMSX2") }) {
                Text(stringResource(R.string.ps2_engine_project))
            }
        }
    }
}

@Composable
private fun RomImportDialog(
    status: BiosSettingsViewModel.RomStatus,
    cancel: () -> Unit,
) {
    val transfer = status.transfer
    val title =
        when (transfer?.phase) {
            null -> R.string.rom_opening
            RomImportBatch.Phase.COPYING -> R.string.rom_copying
            RomImportBatch.Phase.READING_7Z -> R.string.rom_reading_7z
            RomImportBatch.Phase.EXTRACTING_ZIP -> R.string.rom_extracting_zip
            RomImportBatch.Phase.EXTRACTING_7Z -> R.string.rom_extracting_7z
        }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                status.name?.let {
                    Text(if (status.count > 1) "(${status.index}/${status.count}) $it" else it, maxLines = 2)
                }
                val total = transfer?.total
                if (transfer == null || total == null || transfer.bytes == 0L) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = (transfer.bytes.toFloat() / total).coerceAtMost(1f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (transfer != null && transfer.bytes > 0) {
                    val context = LocalContext.current
                    val done = Formatter.formatFileSize(context, transfer.bytes)
                    Text(if (total == null) done else "$done / ${Formatter.formatFileSize(context, total)}")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = cancel) { Text(stringResource(android.R.string.cancel)) }
        },
    )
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
    val rom by viewModel.romProgress.collectAsState()
    val message by viewModel.message.collectAsState()
    val detailMessage by viewModel.detailMessage.collectAsState()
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
    } else if (rom != null) {
        rom?.let { RomImportDialog(it, viewModel::cancel) }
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
            detailMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            content(progress == null && rom == null)
        }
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
