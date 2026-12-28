package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.cheats.GameCheatWorkspace
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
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
                if (game.systemId == "psp") {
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
