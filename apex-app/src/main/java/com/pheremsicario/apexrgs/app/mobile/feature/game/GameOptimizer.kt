package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.PhoneHardware
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun readPhone(context: Context): PhoneHardware? {
    val manager = context.getSystemService(ActivityManager::class.java) ?: return null
    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)
    return PhoneHardware(
        ramMiB = memory.totalMem / (1024 * 1024),
        cores = Runtime.getRuntime().availableProcessors(),
        gles = manager.deviceConfigurationInfo.reqGlEsVersion,
        lowRam = manager.isLowRamDevice,
        is64Bit = Process.is64Bit(),
    ).takeIf { it.ramMiB > 0 && it.gles >= 0x10000 }
}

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

@Composable
internal fun GameOptimizerDialog(
    game: Game,
    profile: SettingValueState<Int>,
    recentSpeed: Int?,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val system = GameSystem.findById(game.systemId)
    val choices = profileKeys(system.id)
    val current = choices.getOrNull(profile.value) ?: PerformanceProfile.INHERIT.key
    val result by produceState<Result<PhoneHardware?>?>(null, game.fileUri) {
        value = withContext(Dispatchers.IO) { runCatching { readPhone(context) } }
    }
    val phone = result?.getOrNull()
    val recommendation = phone?.forGame(system.id, recentSpeed)
    // Keep edits local until Save, including when the scan finishes or the phone rotates.
    var manual by rememberSaveable(game.systemId, game.fileUri) { mutableStateOf<String?>(null) }
    val selected = manual ?: recommendation?.key ?: current
    val labels =
        PerformanceProfile.entries.associate { it.key to it.label } +
            (Ps2Graphics.BATTERY to R.string.ps2_graphics_saver)
    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            Text(
                game.displayName(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(
                        R.string.optimize_current,
                        stringResource(system.titleResId),
                        stringResource(labels.getValue(current)),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (phone != null && recommendation != null) {
                    Text(
                        stringResource(R.string.optimize_recommended, stringResource(recommendation.label)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(
                            R.string.phone_scan_hardware,
                            phone.ramMiB / 1024.0,
                            phone.cores,
                            phone.gles ushr 16,
                            phone.gles and 0xffff,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (recentSpeed != null) {
                        Text(
                            stringResource(R.string.optimize_speed, recentSpeed),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(
                        stringResource(if (result == null) R.string.phone_scan_reading else R.string.phone_scan_failed),
                    )
                }
                Text(stringResource(R.string.optimize_next_launch), style = MaterialTheme.typography.bodySmall)
                Column(Modifier.selectableGroup()) {
                    choices.forEach { choice ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = selected == choice,
                                        role = Role.RadioButton,
                                        onClick = { manual = choice },
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected == choice, onClick = null)
                            Text(stringResource(labels.getValue(choice)))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = manual != null || recommendation != null,
                onClick = {
                    profile.value = choices.indexOf(selected)
                    Toast.makeText(context, R.string.optimize_saved, Toast.LENGTH_SHORT).show()
                    dismiss()
                },
            ) { Text(stringResource(R.string.optimize_save)) }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
