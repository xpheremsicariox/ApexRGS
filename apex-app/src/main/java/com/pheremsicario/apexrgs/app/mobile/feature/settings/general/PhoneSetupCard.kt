package com.pheremsicario.apexrgs.app.mobile.feature.settings.general

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.base.SettingValueState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.PerformanceProfile
import com.pheremsicario.apexrgs.app.shared.settings.PhoneHardware
import com.pheremsicario.apexrgs.app.shared.settings.PhoneTuning
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.library.GameSystem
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

@Composable
internal fun rememberPhoneSelection() =
    indexPreferenceState(
        PhoneTuning.PREFERENCE,
        PhoneTuning.ASK,
        PhoneTuning.choices,
    )

@Composable
fun PhoneSetupCard() {
    val selection = rememberPhoneSelection()
    if (PhoneTuning.choices.getOrNull(selection.value) != PhoneTuning.ASK) return
    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        PhoneScanControls(selection, home = true)
    }
}

@Composable
internal fun PhoneScanControls(
    selection: SettingValueState<Int>,
    home: Boolean = false,
) {
    val context = LocalContext.current.applicationContext
    val active = PhoneTuning.fromKey(PhoneTuning.choices.getOrNull(selection.value))
    var attempt by remember { mutableStateOf(0) }
    val result by produceState<Result<PhoneHardware?>?>(null, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { readPhone(context) } }
    }
    val phone = result?.getOrNull()
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(if (active == null) R.string.phone_scan_title else R.string.phone_scan_active),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (phone != null) {
            val suggested = phone.recommendation()
            val counts = GameSystem.all().groupingBy { suggested.profile(it.id) }.eachCount()
            Text(
                stringResource(
                    R.string.phone_scan_hardware,
                    phone.ramMiB / 1024.0,
                    phone.cores,
                    phone.gles ushr 16,
                    phone.gles and 0xffff,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(
                    R.string.phone_scan_summary,
                    counts[PerformanceProfile.SPEED] ?: 0,
                    counts[PerformanceProfile.BALANCED] ?: 0,
                    counts[PerformanceProfile.QUALITY] ?: 0,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.phone_scan_details), style = MaterialTheme.typography.bodySmall)
            if (active != suggested) {
                Button(
                    onClick = {
                        selection.value = PhoneTuning.choices.indexOf(suggested.key)
                        Toast.makeText(context, R.string.phone_scan_applied, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.phone_scan_apply, GameSystem.all().size))
                }
            }
        } else {
            Text(stringResource(if (result == null) R.string.phone_scan_reading else R.string.phone_scan_failed))
        }
        if (!home) {
            Text(stringResource(R.string.settings_description_profiles), style = MaterialTheme.typography.bodySmall)
        }
        if (result != null && (!home || phone == null)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.phone_scan_again)) }
        }
        if (home || active != null) {
            TextButton(onClick = { selection.value = PhoneTuning.choices.indexOf(PhoneTuning.OFF) }) {
                Text(stringResource(if (home) R.string.phone_scan_later else R.string.phone_scan_disable))
            }
        }
    }
}
