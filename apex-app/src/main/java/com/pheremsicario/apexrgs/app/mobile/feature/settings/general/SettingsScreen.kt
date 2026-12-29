package com.pheremsicario.apexrgs.app.mobile.feature.settings.general

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.navigation.NavController
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.main.MainRoute
import com.pheremsicario.apexrgs.app.mobile.feature.main.navigateToRoute
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.app.shared.library.LibraryMaintenanceManager
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.PhoneTuning
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsList
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsPage
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsSlider
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsSwitch
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.intPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.stringListResource
import com.pheremsicario.apexrgs.lib.library.GameSystem
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
) {
    val state =
        viewModel.uiState
            .collectAsState(SettingsViewModel.State())
            .value

    val scanInProgress =
        viewModel.directoryScanInProgress
            .collectAsState(false)
            .value

    val indexingInProgress =
        viewModel.indexingInProgress
            .collectAsState(false)
            .value

    ApexSettingsPage(modifier = modifier) {
        RomsSettings(
            state = state,
            viewModel = viewModel,
            onChangeFolder = { viewModel.changeLocalStorageFolder() },
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
        )
        GeneralSettings()
        PerformanceSettings()
        InputSettings(navController = navController)
        MiscSettings(
            indexingInProgress = indexingInProgress,
            isSaveSyncSupported = state.isSaveSyncSupported,
            navController = navController,
        )
        ApexRgsAbout()
    }
}

@Composable
private fun MiscSettings(
    indexingInProgress: Boolean,
    isSaveSyncSupported: Boolean,
    navController: NavController,
) {
    ApexCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_misc)) },
    ) {
        if (isSaveSyncSupported) {
            ApexSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.settings_title_save_sync)) },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_save_sync))
                },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) },
            )
        }
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.cheat_menu_title)) },
            subtitle = {
                Text(text = stringResource(id = R.string.cheat_menu_subtitle))
            },
            onClick = { navController.navigateToRoute(MainRoute.CHEATS) },
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_open_cores_selection)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_open_cores_selection))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
        )
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.ps2_dashboard_title)) },
            subtitle = { Text(stringResource(R.string.ps2_dashboard_details)) },
            enabled = !indexingInProgress,
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_PS2) },
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_display_bios_info)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_display_bios_info))
            },
            enabled = !indexingInProgress,
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_advanced_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_advanced_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
        )
    }
}

@Composable
private fun InputSettings(navController: NavController) {
    ApexCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_input)) },
    ) {
        ApexSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_quick_actions, false),
            title = { Text(stringResource(R.string.quick_actions)) },
            subtitle = { Text(stringResource(R.string.quick_actions_description)) },
        )
        ApexSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_haptic_feedback_mode,
                    "press",
                    stringListResource(R.array.pref_key_haptic_feedback_mode_values),
                ),
            title = {
                Text(text = stringResource(id = R.string.settings_title_enable_touch_feedback))
            },
            items = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_gamepad_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_gamepad_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
        )
    }
}

@Composable
private fun PerformanceSettings() {
    val selection = rememberPhoneSelection()
    val active = PhoneTuning.fromKey(PhoneTuning.choices.getOrNull(selection.value))
    var expanded by rememberSaveable { mutableStateOf(false) }
    val labels = PerformanceProfile.entries.map { stringResource(it.label) }
    val values = PerformanceProfile.entries.map { it.key }
    ApexCardSettingsGroup(
        title = { Text(stringResource(R.string.settings_category_performance)) },
    ) {
        PhoneScanControls(selection)
        val systems =
            if (expanded) {
                (PerformanceProfile.systems + GameSystem.all().map { it.id }).distinct()
            } else {
                PerformanceProfile.systems
            }
        systems.forEach { system ->
            val choices =
                if (active == null) {
                    labels
                } else {
                    val preset = stringResource(active.profile(system).label)
                    listOf(stringResource(R.string.phone_scan_auto, preset)) + labels.drop(1)
                }
            ApexSettingsList(
                state =
                    indexPreferenceState(
                        PerformanceProfile.preferenceKey(system),
                        PerformanceProfile.INHERIT.key,
                        values,
                    ),
                title = { Text(stringResource(GameSystem.findById(system.dbname).titleResId)) },
                items = choices,
            )
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.phone_scan_less else R.string.phone_scan_all))
        }
    }
}

@Composable
private fun GeneralSettings() {
    val performanceMode = booleanPreferenceState(R.string.pref_key_performance_mode, false)
    val batterySaver = booleanPreferenceState(R.string.pref_key_battery_saver, false)
    val effectsEnabled = !performanceMode.value && !batterySaver.value
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)

    ApexCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_general)) },
    ) {
        ApexSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_autosave, true),
            title = { Text(text = stringResource(id = R.string.settings_title_enable_autosave)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_autosave)) },
        )
        ApexSettingsSwitch(
            state = batterySaver,
            title = { Text(stringResource(R.string.settings_title_battery_saver)) },
            subtitle = { Text(stringResource(R.string.settings_description_battery_saver)) },
        )
        ApexSettingsSwitch(
            state = performanceMode,
            title = { Text(text = stringResource(id = R.string.settings_title_performance_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_performance_mode)) },
        )
        ApexSettingsSwitch(
            enabled = effectsEnabled,
            state = immersiveMode,
            title = { Text(text = stringResource(id = R.string.settings_title_immersive_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_immersive_mode)) },
        )
        ApexSettingsSwitch(
            enabled = effectsEnabled,
            state = hdMode,
            title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
        )
        ApexSettingsSlider(
            enabled = effectsEnabled && hdMode.value,
            state =
                intPreferenceState(
                    key = stringResource(id = R.string.pref_key_hd_mode_quality),
                    default = 2,
                ),
            steps = 1,
            valueRange = 0f..2f,
            title = { Text(text = stringResource(R.string.settings_title_hd_quality)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_quality)) },
        )
        ApexSettingsList(
            enabled = effectsEnabled && !hdMode.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_shader_filter,
                    "auto",
                    stringListResource(R.array.pref_key_shader_filter_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.display_filter)) },
            subtitle = { Text(stringResource(R.string.settings_help_display_filter)) },
            items = stringListResource(R.array.pref_key_shader_filter_display_names),
        )
        ApexSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_game_size,
                    "100",
                    stringListResource(R.array.game_size_values),
                ),
            title = { Text(stringResource(R.string.game_size)) },
            subtitle = { Text(stringResource(R.string.game_size_hint)) },
            items = stringListResource(R.array.game_size_labels),
        )
        ApexSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_game_layout_mode,
                    "full",
                    stringListResource(R.array.game_layout_mode_values),
                ),
            title = { Text(stringResource(R.string.game_layout)) },
            subtitle = { Text(stringResource(R.string.game_layout_hint)) },
            items = stringListResource(R.array.game_layout_mode_labels),
        )
        ApexSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_viewport_alignment,
                    "center",
                    stringListResource(R.array.pref_key_viewport_alignment_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_viewport_alignment)) },
            subtitle = { Text(stringResource(R.string.settings_help_alignment)) },
            items = stringListResource(R.array.pref_key_viewport_alignment_display_names),
        )
    }
}

@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    viewModel: SettingsViewModel,
    onChangeFolder: () -> Unit,
    indexingInProgress: Boolean,
    scanInProgress: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentDirectory = state.currentDirectory
    val emptyDirectory = stringResource(R.string.none)

    val currentDirectoryName =
        remember(state.currentDirectory) {
            runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(currentDirectory))?.name
            }.getOrNull() ?: emptyDirectory
        }

    var maintenanceBusy by remember { mutableStateOf(false) }
    var missingReport by remember { mutableStateOf<LibraryMaintenanceManager.MissingReport?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var scanReport by remember { mutableStateOf<String?>(null) }

    ApexCardSettingsGroup(title = { Text(text = stringResource(id = R.string.roms)) }) {
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.directory)) },
            subtitle = { Text(text = currentDirectoryName) },
            onClick = { onChangeFolder() },
            enabled = !indexingInProgress,
        )
        if (scanInProgress) {
            ApexSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.stop)) },
                onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
            )
        } else {
            ApexSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.rescan)) },
                onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                enabled = !indexingInProgress && !maintenanceBusy,
            )
        }
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.library_remove_missing)) },
            subtitle = {
                Text(
                    text =
                        if (maintenanceBusy) {
                            stringResource(id = R.string.library_remove_missing_checking)
                        } else {
                            stringResource(id = R.string.library_remove_missing_subtitle)
                        },
                )
            },
            onClick = {
                maintenanceBusy = true
                scope.launch {
                    missingReport = runCatching { viewModel.scanMissingGames() }.getOrNull()
                    maintenanceBusy = false
                }
            },
            enabled = !indexingInProgress && !maintenanceBusy,
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.library_reset_index)) },
            subtitle = { Text(text = stringResource(id = R.string.library_reset_index_subtitle)) },
            onClick = { showResetConfirm = true },
            enabled = !indexingInProgress && !maintenanceBusy,
        )
        ApexSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.library_scan_report)) },
            onClick = {
                scanReport =
                    context
                        .getSharedPreferences(LibraryIndexScheduler.REPORT_PREFS, Context.MODE_PRIVATE)
                        .getString(LibraryIndexScheduler.REPORT_KEY, null)
                        ?: context.getString(R.string.library_scan_report_none)
            },
        )
    }

    missingReport?.let { report ->
        val noneMissing = report.missing.isEmpty() && report.uncheckable.isEmpty()
        AlertDialog(
            onDismissRequest = { missingReport = null },
            title = { Text(stringResource(R.string.library_remove_missing)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    if (noneMissing) {
                        Text(
                            stringResource(
                                R.string.library_remove_missing_none,
                                report.entriesChecked,
                            ),
                        )
                    }
                    if (report.missing.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.library_remove_missing_heading,
                                report.missing.size,
                            ),
                        )
                        report.missing.take(50).forEach { entry ->
                            Text("• ${entry.name} (${entry.systemId}) — ${entry.fileName}")
                        }
                        if (report.missing.size > 50) {
                            Text(stringResource(R.string.library_remove_missing_more, report.missing.size - 50))
                        }
                    }
                    if (report.uncheckable.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.library_remove_missing_uncheckable_heading,
                                report.uncheckable.size,
                            ),
                        )
                        report.uncheckable.take(50).forEach { entry ->
                            Text("• ${entry.name} (${entry.systemId}) — ${entry.fileName}")
                        }
                        if (report.uncheckable.size > 50) {
                            Text(
                                stringResource(
                                    R.string.library_remove_missing_more,
                                    report.uncheckable.size - 50,
                                ),
                            )
                        }
                    }
                    Text(
                        stringResource(
                            R.string.library_remove_missing_present,
                            report.entriesChecked,
                            report.presentCount,
                        ),
                    )
                    if (report.uncheckable.isNotEmpty()) {
                        TextButton(
                            enabled = !maintenanceBusy,
                            onClick = {
                                maintenanceBusy = true
                                scope.launch {
                                    val removed =
                                        viewModel.removeMissingEntries(
                                            (report.missing + report.uncheckable).map { it.gameId },
                                        )
                                    missingReport = null
                                    maintenanceBusy = false
                                    resultMessage =
                                        context.getString(
                                            R.string.library_remove_missing_done,
                                            removed,
                                            if (removed == 1) "y" else "ies",
                                        )
                                }
                            },
                        ) {
                            Text(stringResource(R.string.library_remove_missing_force))
                        }
                    }
                }
            },
            confirmButton = {
                if (report.missing.isNotEmpty()) {
                    TextButton(
                        enabled = !maintenanceBusy,
                        onClick = {
                            maintenanceBusy = true
                            scope.launch {
                                val removed =
                                    viewModel.removeMissingEntries(report.missing.map { it.gameId })
                                missingReport = null
                                maintenanceBusy = false
                                resultMessage =
                                    context.getString(
                                        R.string.library_remove_missing_done,
                                        removed,
                                        if (removed == 1) "y" else "ies",
                                    )
                            }
                        },
                    ) {
                        Text(stringResource(R.string.library_remove_missing_confirm))
                    }
                } else {
                    TextButton(onClick = { missingReport = null }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { missingReport = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.library_reset_index)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    Text(stringResource(R.string.library_reset_index_confirm))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !maintenanceBusy,
                    onClick = {
                        showResetConfirm = false
                        maintenanceBusy = true
                        scope.launch {
                            val removed = viewModel.resetLibraryIndex()
                            LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
                            maintenanceBusy = false
                            resultMessage =
                                context.getString(R.string.library_reset_index_done, removed)
                        }
                    },
                ) {
                    Text(stringResource(R.string.library_reset_index_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    resultMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { resultMessage = null },
            title = { Text(stringResource(R.string.library_cleanup_title)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    Text(message)
                }
            },
            confirmButton = {
                TextButton(onClick = { resultMessage = null }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    scanReport?.let { report ->
        AlertDialog(
            onDismissRequest = { scanReport = null },
            title = { Text(stringResource(R.string.library_scan_report)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    Text(report)
                }
            },
            confirmButton = {
                TextButton(onClick = { scanReport = null }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}
