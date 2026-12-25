package com.swordfish.lemuroid.app.mobile.feature.settings.general

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ApexRgsBrand
import com.swordfish.lemuroid.app.shared.gamecrash.GameCrashActivity
import com.swordfish.lemuroid.app.shared.gamecrash.GameExitDiagnostics
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val notices =
    listOf(
        "Credits and core sources" to "NOTICE.txt",
        "ApexRGS / Lemuroid — GPLv3" to "Lemuroid-GPLv3.txt",
        "LibretroDroid — GPLv3" to "LibretroDroid-GPLv3.txt",
        "Play! — BSD notice" to "Play-source-license.txt",
        "Oboe — Apache 2.0" to "Oboe-LICENSE.txt",
        "Play! — build provenance" to "PlayStation.md",
        "Dolphin — licensing overview" to "Dolphin-COPYING.txt",
        "Genesis Plus GX — reference license" to "Genesis-Plus-GX.txt",
        "Snes9x — reference license" to "Snes9x.txt",
        "FinalBurn Neo — reference license" to "FinalBurn-Neo.txt",
        "MAME 2003-Plus — reference license" to "MAME-2003-Plus.txt",
        "Inherited library notices" to "Legacy-dependency-notices.txt",
    )

@Composable
internal fun ApexRgsAbout() {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var showNotices by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }

    LemuroidCardSettingsGroup(title = { Text(stringResource(R.string.apexrgs_about)) }) {
        ApexRgsBrand(Modifier.padding(16.dp))
        Text(
            text = stringResource(R.string.apexrgs_upstream_credit),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LemuroidSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_source)) },
            onClick = { uri.openUri("https://github.com/xpheremsicariox/ApexRGS") },
        )
        LemuroidSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_original)) },
            onClick = { uri.openUri("https://github.com/Swordfish90/Lemuroid") },
        )
        LemuroidSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_game_diagnostics)) },
            subtitle = { Text(stringResource(R.string.apexrgs_game_diagnostics_hint)) },
            onClick = {
                scope.launch {
                    val report = withContext(Dispatchers.IO) { GameExitDiagnostics.manualReport(context) }
                    GameCrashActivity.launch(context, context.getString(R.string.apexrgs_game_diagnostics), report)
                }
            },
        )
        LemuroidSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_licenses)) },
            subtitle = { Text(stringResource(R.string.apexrgs_license_summary)) },
            onClick = { showNotices = true },
        )
    }

    if (showNotices) {
        AlertDialog(
            onDismissRequest = { showNotices = false },
            title = { Text(stringResource(R.string.apexrgs_licenses)) },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    notices.forEach { notice ->
                        TextButton(
                            onClick = {
                                showNotices = false
                                selected = notice
                            },
                        ) {
                            Text(notice.first)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotices = false }) { Text(stringResource(R.string.apexrgs_close)) }
            },
        )
    }

    selected?.let { notice ->
        val content =
            remember(notice.second) {
                runCatching {
                    context.assets.open("licenses/${notice.second}").bufferedReader().use { it.readText() }
                }.getOrElse { context.getString(R.string.apexrgs_license_error) }
            }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(notice.first) },
            text = {
                SelectionContainer {
                    Text(content, Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton(onClick = { selected = null }) { Text(stringResource(R.string.apexrgs_close)) }
            },
        )
    }
}
