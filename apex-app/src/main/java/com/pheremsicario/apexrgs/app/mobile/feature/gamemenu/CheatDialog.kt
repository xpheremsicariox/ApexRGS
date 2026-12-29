package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.pheremsicario.apexrgs.app.shared.game.CheatEntry
import com.pheremsicario.apexrgs.app.shared.game.DolphinCheats
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.game.PspDiscInspector
import com.pheremsicario.apexrgs.lib.library.GameCubeRelease
import com.pheremsicario.apexrgs.lib.library.Ps2CheatDiscInspector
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
    disc: Int = 0,
    onSaved: () -> Unit = {},
    dismiss: () -> Unit,
) {
    key(game.systemId, game.fileUri) {
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                if (game.systemId == "gc") {
                    GameCubeWorkspace(game, running, release, onSaved, dismiss)
                } else if (game.systemId == "ps2_disc") {
                    Ps2Workspace(game, running, disc, dismiss)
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
private fun GameCubeWorkspace(
    game: Game,
    running: Boolean,
    release: String?,
    onSaved: () -> Unit,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var serial by remember { mutableStateOf<String?>(null) }
    var catalog by remember { mutableStateOf(emptyList<CheatEntry>()) }
    LaunchedEffect(release, running) {
        val id =
            if (running) {
                release
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse(game.fileUri)
                        val stream =
                            if (uri.scheme == null) {
                                File(game.fileUri).inputStream()
                            } else {
                                context.contentResolver.openInputStream(uri)
                            }
                        stream?.let { GameCubeRelease.identify(it) }
                    }.getOrNull()
                }
            }
        if (id != null) {
            catalog =
                withContext(Dispatchers.IO) {
                    runCatching { DolphinCheats.catalog(id, context.assets.open("dolphin-sys.zip")) }
                        .getOrDefault(emptyList())
                }
        }
        serial = id
        loading = false
    }
    val id = serial
    if (id != null && catalog.isNotEmpty()) {
        val store =
            remember(id) {
                CheatCodes(SharedPreferencesHelper.getSharedPreferences(context), game, gameCubeId = id)
            }
        GameCheatWorkspace(game = game, store = store, onSaved = onSaved, dismiss = dismiss, bundled = catalog)
    } else {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(game.displayName(), style = MaterialTheme.typography.titleLarge)
            when {
                loading -> LinearProgressIndicator()
                id == null -> Text(stringResource(R.string.cheat_gc_missing))
                else -> Text(stringResource(R.string.cheat_gc_empty, id))
            }
            TextButton(onClick = dismiss) { Text(stringResource(android.R.string.ok)) }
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

@Composable
private fun Ps2Workspace(
    game: Game,
    running: Boolean,
    disc: Int,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = SharedPreferencesHelper.getSharedPreferences(context)
    var releases by remember { mutableStateOf<List<String>?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val cached = Ps2Extras.releases(prefs.getString(Ps2Extras.releaseKey(game.fileUri), null))
        val ext = game.fileName.substringAfterLast('.').lowercase()
        releases =
            if (running || cached.isNotEmpty() || ext !in setOf("iso", "cso", "ciso", "zso", "chd")) {
                cached
            } else {
                withContext(Dispatchers.IO) {
                    val crc =
                        runCatching {
                            val uri = Uri.parse(game.fileUri)
                            val resolver = context.contentResolver
                            val input =
                                if (uri.scheme == null) {
                                    File(game.fileUri).inputStream()
                                } else {
                                    val descriptor =
                                        requireNotNull(resolver.openFileDescriptor(uri, "r"))
                                    ParcelFileDescriptor.AutoCloseInputStream(descriptor)
                                }
                            Ps2CheatDiscInspector.identify(input, ext)
                        }.getOrNull()
                    listOfNotNull(crc)
                }
            }
    }
    val ids = releases.orEmpty()
    val crc = selected ?: ids.singleOrNull()
    if (crc != null) {
        // ARMSX2 reloads the staged list only on launch.
        val store = remember(crc) { CheatCodes(prefs, game, ps2Crc = crc) }
        GameCheatWorkspace(game = game, store = store, onSaved = {}, dismiss = dismiss)
    } else {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(game.displayName(), style = MaterialTheme.typography.titleLarge)
            when {
                releases == null -> LinearProgressIndicator()
                ids.isEmpty() -> Text(stringResource(R.string.cheat_ps2_missing))
                else ->
                    ids.forEachIndexed { index, id ->
                        TextButton(onClick = { selected = id }) {
                            val label = stringResource(R.string.cheat_ps2_disc, index + 1, id)
                            Text(if (running && disc == index) "● $label" else label)
                        }
                    }
            }
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}
