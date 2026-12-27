package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.cheats.GameCheatWorkspace
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
import com.pheremsicario.apexrgs.app.shared.game.PlayCheats
import com.pheremsicario.apexrgs.lib.game.Ps2DiscInspector
import com.pheremsicario.apexrgs.lib.game.PspDiscInspector
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun CheatDialog(
    game: Game,
    running: Boolean = false,
    release: String? = null,
    onSaved: () -> Unit = {},
    dismiss: () -> Unit,
) {
    key(game.systemId, game.fileUri) {
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                if (game.systemId == "ps2") {
                    PlayWorkspace(game, running, release, onSaved, dismiss)
                } else if (game.systemId == "psp") {
                    PspWorkspace(game, running, release, onSaved, dismiss)
                } else {
                    val context = LocalContext.current
                    val store = remember { CheatCodes(SharedPreferencesHelper.getSharedPreferences(context), game) }
                    GameCheatWorkspace(game = game, store = store, onSaved = onSaved, dismiss = dismiss)
                }
            }
        }
    }
}

@Composable
private fun PlayWorkspace(
    game: Game,
    running: Boolean,
    release: String?,
    onSaved: () -> Unit,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    var loading by remember { mutableStateOf(true) }
    var disc by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(release) {
        disc =
            if (running) {
                release
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse(game.fileUri)
                        when (game.fileName.substringAfterLast('.').lowercase()) {
                            "cue" -> prefs.getString(PlayCheats.lastDiscKey(game), null)
                            "bin", "iso" ->
                                if (uri.scheme == null) {
                                    Ps2DiscInspector.identity(File(game.fileUri))?.releaseKey
                                } else {
                                    context.contentResolver.openFileDescriptor(uri, "r")?.let { descriptor ->
                                        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {
                                            Ps2DiscInspector.identity(it.channel)?.releaseKey
                                        }
                                    }
                                }
                            else -> null
                        }
                    }.getOrNull()
                }
            }
        loading = false
    }
    val current = disc
    val presets = PlayCheats.presets(current)
    var selected by remember(current) {
        mutableStateOf(current?.let { PlayCheats.selected(prefs, game, it) }.orEmpty())
    }
    var pending by remember { mutableStateOf<String?>(null) }
    var warned by remember { mutableStateOf(false) }
    pending?.let { id ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.cheat_confirm_title)) },
            text = { Text(stringResource(R.string.cheat_ps2_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    warned = true
                    selected = selected + id
                    pending = null
                }) { Text(stringResource(R.string.cheat_enable_anyway)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    Column(Modifier.padding(16.dp)) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(game.displayName(), style = MaterialTheme.typography.titleLarge)
                Text(current ?: game.fileName, style = MaterialTheme.typography.bodySmall)
            }
            if (loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (presets.isEmpty()) {
                item { Text(stringResource(R.string.cheat_ps2_missing)) }
            } else {
                items(presets) { preset ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(preset.title, Modifier.weight(1f))
                        Switch(
                            checked = preset.id in selected,
                            onCheckedChange = { checked ->
                                when {
                                    !checked -> selected = selected - preset.id
                                    warned -> selected = selected + preset.id
                                    else -> pending = preset.id
                                }
                            },
                        )
                    }
                }
                item { Text(stringResource(R.string.cheat_ps2_warning)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
            if (current != null && presets.isNotEmpty()) {
                Button(onClick = {
                    prefs.edit().putStringSet(PlayCheats.key(game, current), selected).apply()
                    onSaved()
                    dismiss()
                }) { Text(stringResource(R.string.game_menu_save)) }
            }
        }
    }
}

@Composable
private fun PspWorkspace(
    game: Game,
    running: Boolean,
    release: String?,
    onSaved: () -> Unit,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var serial by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(release) {
        serial =
            if (running) {
                release
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse(game.fileUri)
                        if (uri.scheme == null) {
                            PspDiscInspector.identify(File(game.fileUri))
                        } else {
                            context.contentResolver.openFileDescriptor(uri, "r")?.let { descriptor ->
                                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {
                                    PspDiscInspector.identify(it.channel)
                                }
                            }
                        }
                    }.getOrNull()
                }
            }
        loading = false
    }
    val id = serial
    if (id != null) {
        val store = remember(id) { CheatCodes(SharedPreferencesHelper.getSharedPreferences(context), game, id) }
        GameCheatWorkspace(game = game, store = store, onSaved = onSaved, dismiss = dismiss)
    } else {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(game.displayName(), style = MaterialTheme.typography.titleLarge)
            if (loading) LinearProgressIndicator() else Text(stringResource(R.string.cheat_psp_missing))
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}
