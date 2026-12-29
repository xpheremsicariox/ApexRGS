package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun Ps2GameTools(
    game: Game,
    disc: Int = 0,
    info: String? = null,
    onDismiss: () -> Unit,
) {
    val prefs = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val releases =
        remember(game.fileUri) {
            prefs.getString(Ps2Extras.releaseKey(game.fileUri), null).orEmpty().split(',')
                .filter { it.matches(Regex("[A-F0-9]{8}")) }
        }
    val rating = indexPreferenceState(Ps2Extras.ratingKey(game.fileUri), "Unrated", Ps2Extras.ratings)
    var index by remember { mutableStateOf(if (disc in releases.indices) disc else 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PS2 cheats and compatibility") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(game.displayName(), style = MaterialTheme.typography.titleMedium)
                info?.let { Text(it) }
                if (releases.isEmpty()) {
                    Text("Launch this game once to identify its executable before adding cheats.")
                } else {
                    Text("Changes take effect on the next launch. Use a PNACH for this exact game revision.")
                    if (releases.size > 1) {
                        Text("Cheat list for disc ${index + 1} of ${releases.size}")
                        TextButton(onClick = { index = (index + 1) % releases.size }) { Text("View next disc") }
                    }
                    key(releases[index]) { Ps2CheatList(releases[index]) }
                    Text("Engine patches · when available", style = MaterialTheme.typography.titleSmall)
                    val wide = booleanPreferenceState("${Ps2Extras.WIDESCREEN}_${releases.first()}", false)
                    val fields = booleanPreferenceState("${Ps2Extras.DEINTERLACE}_${releases.first()}", false)
                    Ps2Toggle("Widescreen", wide.value) { wide.value = it }
                    Ps2Toggle("Remove interlacing", fields.value) { fields.value = it }
                }
                Text("Compatibility on this device", style = MaterialTheme.typography.titleSmall)
                Ps2Extras.ratings.forEachIndexed { i, label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = rating.value == i, onClick = { rating.value = i })
                        Text(label)
                    }
                }
            }
        },
    )
}

@Composable
private fun Ps2Toggle(
    label: String,
    checked: Boolean,
    change: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change)
    }
}

@Composable
private fun Ps2CheatList(crc: String) {
    val context = LocalContext.current
    val prefs = SharedPreferencesHelper.getSharedPreferences(context)
    val scope = rememberCoroutineScope()
    val codeKey = Ps2Extras.codeKey(crc)
    val enabledKey = Ps2Extras.enabledKey(crc)
    var pack by remember { mutableStateOf(prefs.getString(codeKey, null)) }
    var enabled by remember { mutableStateOf(prefs.getStringSet(enabledKey, emptySet()).orEmpty().toSet()) }
    var error by remember { mutableStateOf(false) }
    val groups = remember(pack) { pack?.let { Ps2Extras.parse(it) }.orEmpty() }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    try {
                        val text =
                            withContext(Dispatchers.IO) {
                                requireNotNull(context.contentResolver.openInputStream(uri)).use(Ps2Extras::readPack)
                            }
                        prefs.edit().putString(codeKey, text).remove(enabledKey).apply()
                        pack = text
                        enabled = emptySet()
                        error = false
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = true
                    }
                }
            }
        }
    Text("CRC $crc · ${enabled.size} of ${groups.size} enabled")
    TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
        Text(if (pack == null) "Import PNACH cheat list" else "Replace PNACH and reset switches")
    }
    if (error) Text("Use a PNACH up to 256 KiB with standard patch lines.", color = MaterialTheme.colorScheme.error)
    groups.forEach { group ->
        Ps2Toggle(group.name, group.name in enabled) { checked ->
            enabled = if (checked) enabled + group.name else enabled - group.name
            prefs.edit().putStringSet(enabledKey, enabled).apply()
        }
    }
    if (enabled.isNotEmpty()) {
        TextButton(onClick = {
            enabled = emptySet()
            prefs.edit().remove(enabledKey).apply()
        }) { Text("Turn off all cheats") }
    }
}
