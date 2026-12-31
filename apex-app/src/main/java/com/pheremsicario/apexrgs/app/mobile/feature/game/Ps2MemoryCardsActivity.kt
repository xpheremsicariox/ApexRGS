package com.pheremsicario.apexrgs.app.mobile.feature.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.AppTheme
import com.pheremsicario.apexrgs.app.shared.game.GameProcessLock
import com.pheremsicario.apexrgs.lib.core.Ps2MemoryCards
import com.pheremsicario.apexrgs.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Runs outside the emulator process so it can wait for the core to flush both slots.
class Ps2MemoryCardsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    Ps2CardManager(onDone = { finish() })
                }
            }
        }
    }
}

@Composable
private fun Ps2CardManager(onDone: () -> Unit) {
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
    var waiting by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // The game activity returns its result before GameService terminates.
        val ready =
            withContext(Dispatchers.IO) {
                repeat(50) {
                    if (!GameProcessLock.isHeldByAnotherProcess(context)) return@withContext true
                    delay(100)
                }
                false
            }
        if (ready) refresh()
        waiting = false
    }
    BackHandler(enabled = busy) {}

    fun transfer(action: (Int) -> Unit) {
        val target = slot
        busy = true
        scope.launch {
            try {
                status =
                    withContext(Dispatchers.IO) {
                        if (GameProcessLock.isHeldByAnotherProcess(context)) {
                            context.getString(R.string.ps2_cards_busy)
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
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.ps2_cards_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.ps2_cards_help))
        if (sizes.isEmpty()) {
            Text(stringResource(if (waiting) R.string.ps2_cards_wait else R.string.ps2_cards_busy))
        }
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
        TextButton(onClick = onDone, enabled = !busy) {
            Text(stringResource(R.string.ps2_cards_done))
        }
    }
}
