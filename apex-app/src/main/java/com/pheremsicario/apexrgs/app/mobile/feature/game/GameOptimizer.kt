package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.PerformancePresetOptions
import com.pheremsicario.apexrgs.app.shared.settings.HardwareScanner
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.shared.settings.Ps2PresetStore
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun profileKeys(system: SystemID): List<String> =
    if (system == SystemID.PS2_DISC) Ps2Graphics.profiles else PerformanceProfile.entries.map { it.key }

@Composable
internal fun rememberGameProfile(game: Game): SettingValueState<Int> {
    val system = GameSystem.findById(game.systemId).id
    val preference =
        remember(system, game.fileUri) {
            PerformanceProfile.forGameKey(system, "${game.systemId}|${game.fileUri}")
        }
    return key(preference) {
        indexPreferenceState(preference, PerformanceProfile.INHERIT.key, profileKeys(system))
    }
}

/**
 * Simple per-game performance choice on a black/crimson Apex card: the game,
 * a moving bar while this phone is checked, then one card per
 * preset with a plain outcome. Hardware detection stays internal
 * and only decides what Auto applies — no spec readout, no
 * paragraphs. Auto/Speed/Balanced/Quality/Battery.
 */
@Composable
internal fun GameOptimizerDialog(
    game: Game,
    profile: SettingValueState<Int>,
    recentSpeed: Int?,
    onApplyPs2Preset: ((String) -> Unit)? = null,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val system = GameSystem.findById(game.systemId)
    val isPs2 = system.id == SystemID.PS2_DISC
    val current = profileKeys(system.id).getOrNull(profile.value) ?: PerformanceProfile.INHERIT.key
    // Internal only: what Auto would apply on this phone. Null while
    // the check runs, which is what the moving bar shows.
    val recommended by produceState<PerformanceProfile?>(null, game.fileUri) {
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    HardwareScanner
                        .get(
                            context,
                            SharedPreferencesHelper.getSharedPreferences(context),
                        ).forGame(system.id, recentSpeed)
                }.getOrDefault(PerformanceProfile.BALANCED)
            }
    }
    var manual by rememberSaveable(game.systemId, game.fileUri) { mutableStateOf<String?>(null) }
    // Custom is never preselected for overwrite; picking a preset
    // is the explicit replacement.
    val selected = manual ?: if (current == Ps2Graphics.CUSTOM) null else current
    Dialog(onDismissRequest = dismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = ApexSettingColors.panel,
            shape = CutCornerShape(20.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    game.displayName(),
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
                        stringResource(R.string.perf_preset_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = ApexSettingColors.text,
                    )
                    ApexScopeLabel(
                        stringResource(R.string.apex_scope_this_game),
                        changed = current != PerformanceProfile.INHERIT.key,
                    )
                }
                if (recommended == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ApexMovingBar()
                        Text(
                            stringResource(R.string.apex_checking_phone),
                            style = MaterialTheme.typography.bodySmall,
                            color = ApexSettingColors.secondary,
                        )
                    }
                }
                if (current == Ps2Graphics.CUSTOM && manual == null) {
                    Text(
                        stringResource(R.string.perf_preset_custom_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = ApexSettingColors.secondary,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PerformancePresetOptions.forSystem(isPs2).forEach { option ->
                        ApexChoiceCard(
                            title = stringResource(option.labelRes),
                            description = stringResource(option.descriptionRes),
                            selected = selected == option.key,
                            changed =
                                current == option.key &&
                                    option.key != PerformanceProfile.INHERIT.key,
                            onClick = { manual = option.key },
                        )
                    }
                }
                Text(
                    stringResource(R.string.perf_preset_applies),
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSettingColors.secondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = dismiss) {
                        Text(
                            stringResource(R.string.cancel),
                            color = ApexSettingColors.secondary,
                        )
                    }
                    Button(
                        enabled = manual != null && (manual != Ps2Graphics.INHERIT || recommended != null),
                        onClick = {
                            val choice = manual ?: return@Button
                            // Auto materializes the phone's recommended
                            // bundle for PS2, so it changes real settings;
                            // other systems store Auto and resolve at launch.
                            val applied =
                                if (choice == Ps2Graphics.INHERIT && isPs2) {
                                    (recommended ?: return@Button).key
                                } else {
                                    choice
                                }
                            if (isPs2) {
                                if (onApplyPs2Preset != null) {
                                    onApplyPs2Preset(applied)
                                } else {
                                    Ps2PresetStore.apply(
                                        SharedPreferencesHelper.getSharedPreferences(context),
                                        Ps2Graphics.Keys("${game.systemId}|${game.fileUri}"),
                                        applied,
                                    )
                                    profile.value = profileKeys(system.id).indexOf(applied)
                                }
                            } else {
                                profile.value = profileKeys(system.id).indexOf(choice)
                            }
                            Toast.makeText(context, R.string.optimize_saved, Toast.LENGTH_SHORT).show()
                            dismiss()
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = ApexSettingColors.accent,
                                contentColor = ApexSettingColors.rail,
                                disabledContainerColor = ApexSettingColors.chip,
                                disabledContentColor = ApexSettingColors.secondary,
                            ),
                        shape = CutCornerShape(12.dp),
                    ) { Text(stringResource(R.string.optimize_save)) }
                }
            }
        }
    }
}
