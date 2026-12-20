package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.CheatCodes
import com.swordfish.lemuroid.app.shared.game.CheatFormat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

@Composable
internal fun CheatDialog(
    game: Game,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val format = CheatFormat.forSystem(game.systemId) ?: return
    val store = remember(game) { CheatCodes(SharedPreferencesHelper.getSharedPreferences(context), game) }
    var text by rememberSaveable(game) { mutableStateOf(store.text) }
    var enabled by rememberSaveable(game) { mutableStateOf(store.enabled) }
    val codes = format.parse(text)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.game_cheats)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.cheats_hint, CheatFormat.MAX_CODES))
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= CheatFormat.MAX_LENGTH) text = it },
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(format.hint) },
                    isError = codes == null,
                )
                if (codes == null) Text(stringResource(R.string.cheats_invalid))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cheats_enabled), Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !codes.isNullOrEmpty())
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton(
                enabled = codes != null,
                onClick = {
                    store.save(checkNotNull(codes), enabled)
                    dismiss()
                },
            ) { Text(stringResource(R.string.game_menu_save)) }
        },
    )
}
