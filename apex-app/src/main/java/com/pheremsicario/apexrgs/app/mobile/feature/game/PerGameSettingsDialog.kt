package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexTabPager
import com.pheremsicario.apexrgs.app.shared.game.PerformancePresetOptions
import com.pheremsicario.apexrgs.app.shared.settings.GameSettingsReset
import com.pheremsicario.apexrgs.app.shared.settings.LaunchCrashFlag
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.launch

/**
 * Per-game settings before launching, from the library game sheet.
 * Navy Apex cards with top tab chips for PS2: Display and Performance
 * reuse the exact cards and preset rows the in-game menu edits;
 * other systems get the same plain-outcome preset choice as cards.
 * A red dot marks anything changed from default. Everything here
 * writes the same preference keys a launch reads.
 */
@Composable
internal fun PerGameSettingsDialog(
    game: Game,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val system = GameSystem.findById(game.systemId).id
    val gameKey = "${game.systemId}|${game.fileUri}"
    var resetCount by remember(game.fileUri) { mutableIntStateOf(0) }
    var crashed by remember(game.fileUri) {
        mutableStateOf(LaunchCrashFlag.lastLaunchCrashed(prefs, gameKey))
    }
    var confirmingReset by remember(game.fileUri) { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val pagerScope = rememberCoroutineScope()
    var advancedOpen by remember(game.fileUri) { mutableStateOf(false) }

    fun resetSettings() {
        GameSettingsReset.reset(prefs, system, gameKey)
        crashed = false
        confirmingReset = false
        // Recreate every row state from the cleared preferences.
        resetCount++
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ApexSettingColors.panel,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = game.displayName(),
                    style = MaterialTheme.typography.titleLarge,
                    color = ApexSettingColors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.game_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = ApexSettingColors.text,
                    )
                    ApexScopeLabel(stringResource(R.string.apex_scope_this_game))
                }
                Text(
                    text = stringResource(R.string.game_settings_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSettingColors.secondary,
                )
                if (crashed) {
                    ApexSettingCard(
                        title = stringResource(R.string.game_settings_reset),
                        description = stringResource(R.string.game_settings_crashed),
                        scope = stringResource(R.string.apex_scope_this_game),
                        changed = true,
                    ) {
                        Button(
                            onClick = { resetSettings() },
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = ApexSettingColors.red,
                                    contentColor = ApexSettingColors.text,
                                ),
                            shape = CutCornerShape(8.dp),
                        ) {
                            Text(stringResource(R.string.game_settings_reset))
                        }
                    }
                }
                key(resetCount) {
                    val profile = rememberGameProfile(game)
                    if (system == SystemID.PS2_DISC) {
                        val keys = Ps2Graphics.Keys(gameKey)
                        val rows = rememberPs2PresetRows(keys, profile)
                        val globalSaver = booleanPreferenceState(R.string.pref_key_battery_saver, false)
                        val changed = rows.label != Ps2Graphics.INHERIT
                        ApexTabChips(
                            tabs =
                                listOf(
                                    stringResource(R.string.apex_tab_display),
                                    stringResource(R.string.perf_preset_title),
                                ),
                            selectedIndex = pagerState.currentPage,
                            changedTabs = if (changed) setOf(0, 1) else emptySet(),
                            onSelect = { page ->
                                pagerScope.launch {
                                    pagerState.animateScrollToPage(page)
                                }
                            },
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
                                        .padding(top = 6.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (page == 0) {
                                    Ps2GraphicsCard(
                                        null,
                                        keys,
                                        globalSaver.value,
                                        rows,
                                        game.fileUri,
                                    )
                                } else {
                                    Ps2PerformanceCard(keys, rows, game.fileUri)
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val selectedKey =
                                PerformanceProfile.entries.getOrNull(profile.value)?.key
                            ApexSettingCard(
                                title = stringResource(R.string.perf_preset_title),
                                description = stringResource(R.string.perf_preset_applies),
                                scope = stringResource(R.string.apex_scope_this_game),
                                changed =
                                    selectedKey != null &&
                                        selectedKey != PerformanceProfile.INHERIT.key,
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PerformancePresetOptions
                                        .forSystem(isPs2 = false)
                                        .forEach { option ->
                                            ApexChoiceCard(
                                                title = stringResource(option.labelRes),
                                                description = stringResource(option.descriptionRes),
                                                selected = selectedKey == option.key,
                                                changed =
                                                    selectedKey == option.key &&
                                                        option.key != PerformanceProfile.INHERIT.key,
                                                onClick = {
                                                    profile.value =
                                                        PerformanceProfile.entries
                                                            .indexOfFirst { it.key == option.key }
                                                },
                                            )
                                        }
                                }
                            }
                        }
                    }
                }
                ApexChevronGroupRow(
                    title = stringResource(R.string.apex_advanced),
                    scope = stringResource(R.string.apex_scope_this_game),
                    expanded = advancedOpen,
                    onToggle = { advancedOpen = !advancedOpen },
                ) {
                    TextButton(onClick = { confirmingReset = true }) {
                        Text(
                            stringResource(R.string.game_settings_reset),
                            color = ApexSettingColors.red,
                        )
                    }
                }
                Button(
                    onClick = dismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = ApexSettingColors.accent,
                            contentColor = ApexSettingColors.rail,
                        ),
                    shape = CutCornerShape(8.dp),
                ) {
                    Text(stringResource(R.string.game_settings_done))
                }
            }
        }
    }
    if (confirmingReset) {
        AlertDialog(
            onDismissRequest = { confirmingReset = false },
            containerColor = ApexSettingColors.panel,
            title = {
                Text(
                    stringResource(R.string.game_settings_reset),
                    color = ApexSettingColors.text,
                )
            },
            text = {
                Text(
                    stringResource(R.string.game_settings_reset_confirm, game.displayName()),
                    color = ApexSettingColors.secondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { resetSettings() }) {
                    Text(
                        stringResource(R.string.game_settings_reset),
                        color = ApexSettingColors.red,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingReset = false }) {
                    Text(
                        stringResource(R.string.cancel),
                        color = ApexSettingColors.secondary,
                    )
                }
            },
        )
    }
}
