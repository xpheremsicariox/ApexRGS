package com.pheremsicario.apexrgs.app.mobile.feature.settings.general

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexActionCard
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexChangedDot
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexChipRow
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexScopeLabel
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexSliderRow
import com.pheremsicario.apexrgs.app.mobile.feature.game.ApexToggleRow
import com.pheremsicario.apexrgs.app.mobile.feature.main.MainRoute
import com.pheremsicario.apexrgs.app.mobile.feature.main.navigateToRoute
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSectionLabel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSwipeTabStrip
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexTabPager
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.app.shared.library.LibraryMaintenanceManager
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.intPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.stringListResource
import kotlinx.coroutines.launch

/**
 * Global settings, reference movement in Sith style: horizontally
 * scrolling tab chips over page-by-page content. Swipe or tap moves
 * whole pages across; pages are clipped with no crossfade, so text
 * never overlaps mid-transition. One big card per setting, plain
 * explanation, red dot when changed from default, and every card
 * says it applies globally to all games. Per-game settings live on
 * the game itself and say "This game" instead.
 */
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

    // Hoisted so the tab strip can show changed-from-default dots
    // that move the moment a card below changes.
    val autosave = booleanPreferenceState(R.string.pref_key_autosave, true)
    val quickActions = booleanPreferenceState(R.string.pref_key_quick_actions, false)
    val hapticValues = stringListResource(R.array.pref_key_haptic_feedback_mode_values)
    val haptic =
        indexPreferenceState(R.string.pref_key_haptic_feedback_mode, "press", hapticValues)
    val batterySaver = booleanPreferenceState(R.string.pref_key_battery_saver, false)
    // Global PS2 Clock Speed (CPU) default; a game's own row wins.
    val ps2Clock =
        indexPreferenceState(
            Ps2Graphics.GLOBAL_CLOCK_KEY,
            Ps2Graphics.CLOCK_DEFAULT,
            Ps2Graphics.eeCycleRates,
        )
    val performanceMode = booleanPreferenceState(R.string.pref_key_performance_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val hdQuality =
        intPreferenceState(
            key = stringResource(id = R.string.pref_key_hd_mode_quality),
            default = 2,
        )
    val shaderValues = stringListResource(R.array.pref_key_shader_filter_values).toList()
    val shader = indexPreferenceState(R.string.pref_key_shader_filter, "auto", shaderValues)
    val gameSizeValues = stringListResource(R.array.game_size_values)
    val gameSize = indexPreferenceState(R.string.pref_key_game_size, "100", gameSizeValues)
    val layoutValues = stringListResource(R.array.game_layout_mode_values)
    val layoutMode =
        indexPreferenceState(R.string.pref_key_game_layout_mode, "full", layoutValues)
    val alignmentValues =
        stringListResource(R.array.pref_key_viewport_alignment_values).toList()
    val alignment =
        indexPreferenceState(
            R.string.pref_key_viewport_alignment,
            "center",
            alignmentValues,
        )

    val generalChanged =
        !autosave.value ||
            quickActions.value ||
            haptic.value != hapticValues.indexOf("press").coerceAtLeast(0)
    val performanceChanged =
        batterySaver.value ||
            ps2Clock.value != Ps2Graphics.eeCycleRates.indexOf(Ps2Graphics.CLOCK_DEFAULT) ||
            performanceMode.value ||
            immersiveMode.value ||
            hdMode.value ||
            hdQuality.value != 2 ||
            shader.value != shaderValues.indexOf("auto").coerceAtLeast(0) ||
            gameSize.value != gameSizeValues.indexOf("100").coerceAtLeast(0) ||
            layoutMode.value != layoutValues.indexOf("full").coerceAtLeast(0) ||
            alignment.value != alignmentValues.indexOf("center").coerceAtLeast(0)
    val changedTabs =
        buildSet {
            if (generalChanged) add(0)
            if (performanceChanged) add(1)
        }

    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val globalScope = stringResource(R.string.apex_scope_global)

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "ApexRGS",
                style = MaterialTheme.typography.titleLarge,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            ApexScopeLabel(globalScope, changed = changedTabs.isNotEmpty())
        }
        if (changedTabs.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(start = 14.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ApexChangedDot(changed = true)
                Text(
                    text = stringResource(R.string.apex_changed_from_default),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ApexSwipeTabStrip(
            labels =
                listOf(
                    stringResource(R.string.settings_tab_general),
                    stringResource(R.string.settings_tab_performance),
                    stringResource(R.string.settings_tab_advanced),
                ),
            selectedIndex = pagerState.currentPage,
            changedTabs = changedTabs,
            onSelect = { page ->
                scope.launch { pagerState.animateScrollToPage(page) }
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
        ApexTabPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    0 -> {
                        RomsSettings(
                            state = state,
                            viewModel = viewModel,
                            onEngine = {
                                navController.navigateToRoute(MainRoute.SETTINGS_PS2)
                            },
                            onAddRoms = {
                                navController.navigateToRoute(MainRoute.SETTINGS_BIOS)
                            },
                            onChangeFolder = { viewModel.changeLocalStorageFolder() },
                            indexingInProgress = indexingInProgress,
                            scanInProgress = scanInProgress,
                        )
                        GeneralSettings(
                            navController = navController,
                            isSaveSyncSupported = state.isSaveSyncSupported,
                            autosave = autosave,
                            globalScope = globalScope,
                        )
                        InputSettings(
                            quickActions = quickActions,
                            haptic = haptic,
                            hapticDefault = hapticValues.indexOf("press").coerceAtLeast(0),
                            globalScope = globalScope,
                        )
                        BackupMenu(viewModel.transfer)
                        ApexRgsAbout()
                    }
                    1 ->
                        PerformanceSettings(
                            ps2Clock = ps2Clock,
                            batterySaver = batterySaver,
                            performanceMode = performanceMode,
                            immersiveMode = immersiveMode,
                            hdMode = hdMode,
                            hdQuality = hdQuality,
                            shader = shader,
                            shaderDefault = shaderValues.indexOf("auto").coerceAtLeast(0),
                            gameSize = gameSize,
                            gameSizeDefault = gameSizeValues.indexOf("100").coerceAtLeast(0),
                            layoutMode = layoutMode,
                            layoutDefault = layoutValues.indexOf("full").coerceAtLeast(0),
                            alignment = alignment,
                            alignmentDefault =
                                alignmentValues.indexOf("center").coerceAtLeast(0),
                            globalScope = globalScope,
                        )
                    else -> AdvancedSettingsLinks(navController, globalScope)
                }
            }
        }
    }
}

@Composable
private fun InputSettings(
    quickActions: SettingValueState<Boolean>,
    haptic: SettingValueState<Int>,
    hapticDefault: Int,
    globalScope: String,
) {
    ApexSectionLabel(stringResource(id = R.string.settings_category_input))
    ApexToggleRow(
        title = stringResource(R.string.quick_actions),
        description = stringResource(R.string.quick_actions_description),
        scope = globalScope,
        changed = quickActions.value,
        checked = quickActions.value,
    ) { quickActions.value = it }
    ApexChipRow(
        title = stringResource(id = R.string.settings_title_enable_touch_feedback),
        scope = globalScope,
        changed = haptic.value != hapticDefault,
        options = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        selectedIndex = haptic.value,
    ) { haptic.value = it }
}

@Composable
private fun GeneralSettings(
    navController: NavController,
    isSaveSyncSupported: Boolean,
    autosave: SettingValueState<Boolean>,
    globalScope: String,
) {
    ApexSectionLabel(stringResource(id = R.string.settings_category_general))
    ApexToggleRow(
        title = stringResource(id = R.string.settings_title_enable_autosave),
        description = stringResource(id = R.string.settings_description_enable_autosave),
        scope = globalScope,
        changed = !autosave.value,
        checked = autosave.value,
    ) { autosave.value = it }
    if (isSaveSyncSupported) {
        ApexActionCard(
            title = stringResource(id = R.string.settings_title_save_sync),
            description = stringResource(id = R.string.settings_description_save_sync),
            scope = globalScope,
        ) { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) }
    }
    ApexActionCard(
        title = stringResource(id = R.string.cheat_menu_title),
        description = stringResource(id = R.string.cheat_menu_subtitle),
        scope = globalScope,
    ) { navController.navigateToRoute(MainRoute.CHEATS) }
}

@Composable
private fun AdvancedSettingsLinks(
    navController: NavController,
    globalScope: String,
) {
    ApexSectionLabel(stringResource(id = R.string.settings_tab_advanced))
    ApexActionCard(
        title = stringResource(id = R.string.settings_title_advanced_settings),
        description = stringResource(id = R.string.settings_description_advanced_settings),
        scope = globalScope,
    ) { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) }
    ApexActionCard(
        title = stringResource(id = R.string.settings_title_gamepad_settings),
        description = stringResource(id = R.string.settings_description_gamepad_settings),
        scope = globalScope,
    ) { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) }
}

@Composable
private fun PerformanceSettings(
    ps2Clock: SettingValueState<Int>,
    batterySaver: SettingValueState<Boolean>,
    performanceMode: SettingValueState<Boolean>,
    immersiveMode: SettingValueState<Boolean>,
    hdMode: SettingValueState<Boolean>,
    hdQuality: SettingValueState<Int>,
    shader: SettingValueState<Int>,
    shaderDefault: Int,
    gameSize: SettingValueState<Int>,
    gameSizeDefault: Int,
    layoutMode: SettingValueState<Int>,
    layoutDefault: Int,
    alignment: SettingValueState<Int>,
    alignmentDefault: Int,
    globalScope: String,
) {
    val effectsEnabled = !performanceMode.value && !batterySaver.value
    ApexSectionLabel(stringResource(id = R.string.settings_tab_performance))
    ApexToggleRow(
        title = stringResource(R.string.settings_title_battery_saver),
        description = stringResource(R.string.settings_description_battery_saver),
        scope = globalScope,
        changed = batterySaver.value,
        checked = batterySaver.value,
    ) { batterySaver.value = it }
    ApexToggleRow(
        title = stringResource(id = R.string.settings_title_performance_mode),
        description = stringResource(R.string.settings_description_performance_mode),
        scope = globalScope,
        changed = performanceMode.value,
        checked = performanceMode.value,
    ) { performanceMode.value = it }
    ApexToggleRow(
        title = stringResource(id = R.string.settings_title_immersive_mode),
        description = stringResource(R.string.settings_description_immersive_mode),
        scope = globalScope,
        changed = immersiveMode.value,
        checked = immersiveMode.value,
        enabled = effectsEnabled,
    ) { immersiveMode.value = it }
    ApexToggleRow(
        title = stringResource(id = R.string.settings_title_hd_mode),
        description = stringResource(R.string.settings_description_hd_mode),
        scope = globalScope,
        changed = hdMode.value,
        checked = hdMode.value,
        enabled = effectsEnabled,
    ) { hdMode.value = it }
    ApexSliderRow(
        title = stringResource(R.string.settings_title_hd_quality),
        description = stringResource(R.string.settings_description_hd_quality),
        scope = globalScope,
        changed = hdQuality.value != 2,
        value = hdQuality.value.toFloat(),
        valueRange = 0f..2f,
        steps = 1,
        valueLabel = hdQuality.value.toString(),
        enabled = effectsEnabled && hdMode.value,
    ) { hdQuality.value = it.toInt() }
    ApexChipRow(
        title = stringResource(id = R.string.display_filter),
        description = stringResource(R.string.settings_help_display_filter),
        scope = globalScope,
        changed = shader.value != shaderDefault,
        options = stringListResource(R.array.pref_key_shader_filter_display_names),
        selectedIndex = shader.value,
        enabled = effectsEnabled && !hdMode.value,
    ) { shader.value = it }
    ApexChipRow(
        title = stringResource(R.string.game_size),
        description = stringResource(R.string.game_size_hint),
        scope = globalScope,
        changed = gameSize.value != gameSizeDefault,
        options = stringListResource(R.array.game_size_labels),
        selectedIndex = gameSize.value,
    ) { gameSize.value = it }
    ApexChipRow(
        title = stringResource(R.string.game_layout),
        description = stringResource(R.string.game_layout_hint),
        scope = globalScope,
        changed = layoutMode.value != layoutDefault,
        options = stringListResource(R.array.game_layout_mode_labels),
        selectedIndex = layoutMode.value,
    ) { layoutMode.value = it }
    ApexChipRow(
        title = stringResource(id = R.string.settings_title_viewport_alignment),
        description = stringResource(R.string.settings_help_alignment),
        scope = globalScope,
        changed = alignment.value != alignmentDefault,
        options = stringListResource(R.array.pref_key_viewport_alignment_display_names),
        selectedIndex = alignment.value,
    ) { alignment.value = it }
}

@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    viewModel: SettingsViewModel,
    onEngine: () -> Unit,
    onAddRoms: () -> Unit,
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

    ApexCardSettingsGroup(title = { Text(text = stringResource(id = R.string.rom_hub)) }) {
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.rom_add)) },
            subtitle = { Text(stringResource(R.string.rom_hub_hint)) },
            onClick = onAddRoms,
            enabled = !indexingInProgress && !maintenanceBusy,
        )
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
            title = { Text(stringResource(R.string.ps2_engine_name)) },
            subtitle = { Text(stringResource(R.string.ps2_engine_required)) },
            enabled = !indexingInProgress && !maintenanceBusy && !scanInProgress,
            onClick = onEngine,
        )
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
