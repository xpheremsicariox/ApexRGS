package com.pheremsicario.apexrgs.app.mobile.feature.settings.bios

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.core.Ps2MemoryCards
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun Ps2Dashboard(
    engine: Boolean?,
    biosCount: Int,
) {
    val automatic = booleanPreferenceState(Ps2Extras.AUTO_BIOS, true)
    Text(
        when {
            engine == null -> "Checking PS2 engine…"
            !engine -> "Setup needed · Install ARMSX2"
            biosCount == 0 -> "Setup needed · Import a PS2 BIOS"
            else -> "Ready to launch · $biosCount BIOS installed"
        },
        style = MaterialTheme.typography.titleMedium,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Match BIOS to disc region", Modifier.weight(1f))
        Switch(checked = automatic.value, onCheckedChange = { automatic.value = it })
    }
    Text("Your selected BIOS is used when a matching region is unavailable. Turn matching off to always use it.")
    Ps2CardManager()
    Text("Disc swapping", style = MaterialTheme.typography.titleMedium)
    Text(
        "List 2–8 sibling ISO, CSO, ZSO or CHD files in an M3U. Rescan and open it. Use Play → Swap disc.",
    )
    Text("Open a game to configure cheats and compatibility in Play, or adjust graphics in Performance.")
}

@Composable
private fun Ps2CardManager() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val cards = remember { Ps2MemoryCards(DirectoriesManager(context).getSystemDirectory()) }
    var slot by rememberSaveable { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var sizes by remember { mutableStateOf<List<Long>>(emptyList()) }

    suspend fun refresh() {
        sizes = withContext(Dispatchers.IO) { (1..2).map(cards::size) }
    }
    LaunchedEffect(Unit) { refresh() }

    fun transfer(action: (Int) -> Unit) {
        val target = slot
        busy = true
        scope.launch {
            try {
                status =
                    withContext(Dispatchers.IO) {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            "Close the game before transferring cards."
                        } else {
                            action(target)
                            "Card $target transfer complete."
                        }
                    }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Transfer failed. Check the card format, file permissions and available space."
            } finally {
                busy = false
            }
        }
    }

    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) {
                transfer { index ->
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use { cards.export(index, it) }
                }
            }
        }
    val importer =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                transfer { index ->
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { cards.install(index, it) }
                }
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("PS2 memory cards", style = MaterialTheme.typography.titleMedium)
        Text("Save in-game to create a card. Back up existing cards or import a raw .ps2 card into an empty slot.")
        sizes.forEachIndexed { i, bytes ->
            val number = i + 1
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                onClick = {
                    slot = number
                    if (bytes > 0) export.launch("Mcd00$number.ps2") else importer.launch(arrayOf("*/*"))
                },
            ) {
                Text(if (bytes > 0) "Back up card $number · ${bytes / 1024} KiB" else "Import card $number")
            }
        }
        if (busy) {
            Text("Transferring card…")
        } else if (status.isNotEmpty()) {
            Text(status)
        }
    }
}
