package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.CheatCodes
import com.swordfish.lemuroid.app.shared.game.CheatEntry
import com.swordfish.lemuroid.app.shared.game.CheatFormat
import com.swordfish.lemuroid.app.shared.game.CheatLibrary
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
    var library by remember(game) { mutableStateOf(store.load()) }
    var editing by remember { mutableStateOf<Int?>(null) }

    val editIndex = editing
    if (editIndex != null) {
        val existing = library.entries.getOrNull(editIndex)
        CheatEditor(
            format = format,
            initial = existing,
            valid = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) entries.add(entry) else entries[editIndex] = entry
                library.copy(entries = entries).isValid(format)
            },
            onSave = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) entries.add(entry) else entries[editIndex] = entry
                library = library.copy(entries = entries)
                editing = null
            },
            dismiss = { editing = null },
        )
        return
    }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.game_cheats)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.cheat_manager_hint, CheatFormat.MAX_CODES))
                Text(format.hint, style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cheats_enabled), Modifier.weight(1f))
                    Switch(checked = library.enabled, onCheckedChange = { library = library.copy(enabled = it) })
                }
                Text(
                    stringResource(
                        R.string.cheat_manager_count,
                        library.entries.count { it.enabled },
                        library.entries.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
                library.entries.forEachIndexed { index, entry ->
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.titleSmall)
                            Text(entry.code, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = entry.enabled,
                            onCheckedChange = { checked ->
                                val entries = library.entries.toMutableList()
                                entries[index] = entry.copy(enabled = checked)
                                library = library.copy(entries = entries)
                            },
                        )
                    }
                    Row {
                        TextButton(onClick = { editing = index }) {
                            Text(stringResource(R.string.cheat_edit))
                        }
                        TextButton(
                            onClick = {
                                library = library.copy(entries = library.entries.filterIndexed { i, _ -> i != index })
                            },
                        ) {
                            Text(stringResource(R.string.cheat_remove))
                        }
                    }
                }
                TextButton(
                    enabled = library.entries.size < CheatFormat.MAX_CODES,
                    onClick = { editing = library.entries.size },
                ) {
                    Text(stringResource(R.string.cheat_add))
                }
                if (library.entries.isEmpty()) Text(stringResource(R.string.cheat_empty))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton(
                enabled = library.isValid(format),
                onClick = {
                    store.save(library)
                    dismiss()
                },
            ) { Text(stringResource(R.string.game_menu_save)) }
        },
    )
}

@Composable
private fun CheatEditor(
    format: CheatFormat,
    initial: CheatEntry?,
    valid: (CheatEntry) -> Boolean,
    onSave: (CheatEntry) -> Unit,
    dismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    val parsed = format.parse(code)
    val entry = CheatEntry(name.trim(), parsed?.joinToString("\n").orEmpty(), initial?.enabled ?: false)
    val acceptable = !parsed.isNullOrEmpty() && valid(entry)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(if (initial == null) R.string.cheat_add else R.string.cheat_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= CheatLibrary.MAX_NAME) name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.cheat_name)) },
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= CheatFormat.MAX_LENGTH) code = it },
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(format.hint) },
                    isError = code.isNotBlank() && parsed.isNullOrEmpty(),
                )
                Text(stringResource(R.string.cheat_editor_hint))
                if (name.isNotBlank() && code.isNotBlank() && !acceptable) {
                    Text(stringResource(R.string.cheats_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton(enabled = acceptable, onClick = { onSave(entry) }) {
                Text(stringResource(R.string.game_menu_save))
            }
        },
    )
}
