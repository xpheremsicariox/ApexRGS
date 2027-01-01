package com.pheremsicario.apexrgs.app.mobile.feature.game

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
import com.pheremsicario.apexrgs.app.shared.settings.HardwareScan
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
    // Custom is a derived label, never a choice to apply.
    val choices = profileKeys(system.id) - Ps2Graphics.CUSTOM
    val current = profileKeys(system.id).getOrNull(profile.value) ?: PerformanceProfile.INHERIT.key
    val result by produceState<Result<HardwareScan?>?>(null, game.fileUri) {
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    HardwareScanner.get(
                        context,
                        SharedPreferencesHelper.getSharedPreferences(context),
                    )
                }
            }
    }
    val scan = result?.getOrNull()
    val recommendation = scan?.forGame(system.id, recentSpeed)
    // Keep edits local until Save, including when the scan finishes or the phone rotates.
    var manual by rememberSaveable(game.systemId, game.fileUri) { mutableStateOf<String?>(null) }
    // A hand-tuned Custom setup is never pre-selected for overwrite:
    // the recommendation only becomes the selection once tapped.
    val selected =
        manual ?: if (current == Ps2Graphics.CUSTOM) current else recommendation?.key ?: current
    val labels =
        PerformanceProfile.entries.associate { it.key to it.label } +
            mapOf(
                Ps2Graphics.BATTERY to R.string.ps2_graphics_saver,
                Ps2Graphics.CUSTOM to R.string.ps2_graphics_custom,
            )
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
                if (scan != null && recommendation != null) {
                    Text(
                        stringResource(R.string.optimize_recommended, stringResource(recommendation.label)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(
                            R.string.optimize_auto_reason,
                            scan.tier().key.replaceFirstChar { it.uppercase() },
                            scan.reasonFactors().joinToString(" · "),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    DetectedHardwareLines(scan)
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
                Text(
                    stringResource(
                        if (isPs2) R.string.optimize_next_launch_ps2 else R.string.optimize_next_launch,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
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
                enabled = manual != null || (recommendation != null && current != Ps2Graphics.CUSTOM),
                onClick = {
                    if (isPs2 && selected != Ps2Graphics.CUSTOM) {
                        // Materialize the whole bundle, not just the
                        // label. In-game, the hoisted rows move too.
                        if (onApplyPs2Preset != null) {
                            onApplyPs2Preset(selected)
                        } else {
                            Ps2PresetStore.apply(
                                SharedPreferencesHelper.getSharedPreferences(context),
                                Ps2Graphics.Keys("${game.systemId}|${game.fileUri}"),
                                selected,
                            )
                            profile.value = profileKeys(system.id).indexOf(selected)
                        }
                    } else {
                        profile.value = choices.indexOf(selected)
                    }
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

/** Detected hardware, plainly: chip, GPU, memory, display, audio. */
@Composable
private fun DetectedHardwareLines(scan: HardwareScan) {
    val lines =
        buildList {
            val chip =
                listOfNotNull(scan.socManufacturer, scan.socModel)
                    .joinToString(" ")
                    .ifEmpty { listOfNotNull(scan.board, scan.hardware).joinToString(" · ") }
            if (chip.isNotEmpty()) add(stringResource(R.string.hardware_chip, chip))
            scan.gpuRenderer?.let {
                add(
                    stringResource(
                        R.string.hardware_gpu,
                        it,
                        scan.glVersion ?: "OpenGL ES ${scan.glesLabel}",
                        scan.glExtensionsCount,
                        scan.maxTextureSize,
                    ),
                )
            }
            add(
                stringResource(
                    R.string.hardware_memory,
                    scan.ramTotalMiB / 1024.0,
                    scan.memoryClassMiB,
                    scan.cpuCores,
                    scan.abis.firstOrNull() ?: "",
                ),
            )
            if (scan.displayModes.isNotEmpty()) {
                add(stringResource(R.string.hardware_display, scan.displayModes.joinToString(", ")))
            }
            scan.vulkanLabel?.let { add(stringResource(R.string.hardware_vulkan, it)) }
            if (scan.audioSampleRate > 0) {
                add(
                    stringResource(
                        R.string.hardware_audio,
                        scan.audioSampleRate,
                        scan.audioFramesPerBuffer,
                        stringResource(
                            if (scan.lowLatencyAudioFeature) {
                                R.string.hardware_audio_low_latency
                            } else {
                                R.string.hardware_audio_standard
                            },
                        ),
                    ),
                )
            }
            scan.thermalHeadroom?.let {
                add(stringResource(R.string.hardware_thermal, (it * 100).toInt()))
            }
        }
    lines.forEach { line ->
        Text(line, style = MaterialTheme.typography.bodySmall)
    }
}
