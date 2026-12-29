package com.pheremsicario.apexrgs.app.mobile.feature.game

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.app.utils.android.settings.indexPreferenceState
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper

@Composable
internal fun Ps2GameTools(
    game: Game,
    info: String? = null,
    onDismiss: () -> Unit,
) {
    val prefs = SharedPreferencesHelper.getSharedPreferences(LocalContext.current)
    val releases =
        remember(game.fileUri) {
            Ps2Extras.releases(prefs.getString(Ps2Extras.releaseKey(game.fileUri), null))
        }
    val rating = indexPreferenceState(Ps2Extras.ratingKey(game.fileUri), "Unrated", Ps2Extras.ratings)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PS2 compatibility and patches") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(game.displayName(), style = MaterialTheme.typography.titleMedium)
                info?.let { Text(it) }
                if (releases.isEmpty()) {
                    Text("Launch this game once to identify its executable before changing patches.")
                } else {
                    Text("Changes take effect on the next launch.")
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
