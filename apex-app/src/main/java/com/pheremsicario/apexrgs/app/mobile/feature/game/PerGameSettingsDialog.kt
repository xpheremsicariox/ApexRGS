package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.GameSettingsReset
import com.pheremsicario.apexrgs.app.shared.settings.LaunchCrashFlag
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper

/**
 * Per-game settings before launching, from the library game sheet.
 * PS2 reuses the exact Display/Performance cards and preset rows the
 * in-game menu edits; other systems get the same profile choice.
 * Everything here writes the same preference keys a launch reads.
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
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = game.displayName(),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.game_settings_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.game_settings_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (crashed) {
                    Text(
                        text = stringResource(R.string.game_settings_crashed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = { resetSettings() }) {
                        Text(stringResource(R.string.game_settings_reset))
                    }
                }
                key(resetCount) {
                    val profile = rememberGameProfile(game)
                    if (system == SystemID.PS2_DISC) {
                        val keys = Ps2Graphics.Keys(gameKey)
                        val rows = rememberPs2PresetRows(keys, profile)
                        val globalSaver = booleanPreferenceState(R.string.pref_key_battery_saver, false)
                        Ps2GraphicsCard(null, keys, globalSaver.value, rows, game.fileUri)
                        Ps2PerformanceCard(keys, rows)
                    } else {
                        Text(
                            text = stringResource(R.string.apex_menu_profile),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.apex_menu_profile_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Column(Modifier.selectableGroup()) {
                            PerformanceProfile.entries.forEachIndexed { index, entry ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .selectable(
                                                selected = profile.value == index,
                                                role = Role.RadioButton,
                                                onClick = { profile.value = index },
                                            ).padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    RadioButton(selected = profile.value == index, onClick = null)
                                    Text(stringResource(entry.label))
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = { confirmingReset = true }) {
                    Text(
                        stringResource(R.string.game_settings_reset),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(onClick = dismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.game_settings_done))
                }
            }
        }
    }
    if (confirmingReset) {
        AlertDialog(
            onDismissRequest = { confirmingReset = false },
            title = { Text(stringResource(R.string.game_settings_reset)) },
            text = { Text(stringResource(R.string.game_settings_reset_confirm, game.displayName())) },
            confirmButton = {
                TextButton(onClick = { resetSettings() }) {
                    Text(
                        stringResource(R.string.game_settings_reset),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingReset = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
