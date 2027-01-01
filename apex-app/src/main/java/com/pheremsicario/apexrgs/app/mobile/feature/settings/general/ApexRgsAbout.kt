package com.pheremsicario.apexrgs.app.mobile.feature.settings.general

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
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexRgsBrand
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameCrashActivity
import com.pheremsicario.apexrgs.app.shared.gamecrash.GameExitDiagnostics
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexCardSettingsGroup
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val notices =
    listOf(
        "Credits and core sources" to "NOTICE.txt",
        "Emulator credits and license references" to "Core-credits.txt",
        "mGBA — Mozilla Public License 2.0" to "MPL-2.0.txt",
        "ApexRGS / Lemuroid — GPLv3" to "ApexRGS-GPLv3.txt",
        "LibretroDroid — GPLv3" to "LibretroDroid-GPLv3.txt",
        "Oboe — Apache 2.0" to "Oboe-LICENSE.txt",
        "Android libraries — Apache 2.0" to "Apache-2.0.txt",
        "Apache Commons and XZ for Java" to "Archive-libraries.txt",
        "Cheat database — CC BY-SA 4.0" to "CC-BY-SA-4.0.txt",
        "CHD scanner — libchdr" to "libchdr.txt",
        "CHD scanner components" to "libchdr-components.txt",
        "Flycast — GPLv2" to "Flycast-GPLv2.txt",
        "Dolphin — licensing overview" to "Dolphin-COPYING.txt",
        "Genesis Plus GX — reference license" to "Genesis-Plus-GX.txt",
        "Snes9x — reference license" to "Snes9x.txt",
        "FinalBurn Neo — reference license" to "FinalBurn-Neo.txt",
        "MAME 2003-Plus — reference license" to "MAME-2003-Plus.txt",
        "DOSBox Pure — upstream reference" to "Upstream-dosbox_pure.txt",
        "Dolphin components — upstream reference" to "Upstream-Dolphin-components.txt",
        "FCEUmm / Beetle PCE Fast, NeoPop and Cygne — upstream reference" to "Upstream-fceumm.txt",
        "FinalBurn Neo — upstream reference" to "Upstream-fbneo.txt",
        "FinalBurn Neo components and MAME terms" to "Upstream-FBNeo-components.txt",
        "Gambatte — upstream reference" to "Upstream-gambatte.txt",
        "Genesis Plus GX — upstream reference" to "Upstream-genesis_plus_gx.txt",
        "Genesis Plus GX components" to "Upstream-Genesis-components.txt",
        "Handy — upstream reference" to "Upstream-handy.txt",
        "Mupen64Plus-Next / Flycast — upstream reference" to "Upstream-mupen64plus_next_gles3.txt",
        "PCSX ReARMed — upstream reference" to "Upstream-pcsx_rearmed.txt",
        "PPSSPP / PSPSDK — upstream reference" to "Upstream-ppsspp.txt",
        "ProSystem — upstream reference" to "Upstream-prosystem.txt",
        "Snes9x components — upstream reference" to "Upstream-Snes9x-components.txt",
        "Stella — upstream reference" to "Upstream-stella.txt",
        "mGBA — upstream reference" to "Upstream-mgba.txt",
        "GLideN64 and N64 renderer component references" to "Upstream-Graphics-additional.txt",
        "N64 and PCSX ReARMed recompiler component references" to "Upstream-Recompiler-additional.txt",
        "PPSSPP, disc readers and Dolphin component references" to "Upstream-Disc-additional.txt",
        "Flycast component references" to "Upstream-Flycast-additional.txt",
        "mGBA, ProSystem, Snes9x and Stella component references" to "Upstream-Cartridge-additional.txt",
        "Inherited library notices" to "Legacy-dependency-notices.txt",
    )

@Composable
internal fun ApexRgsAbout() {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var showNotices by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }

    ApexCardSettingsGroup(title = { Text(stringResource(R.string.apexrgs_about)) }) {
        ApexRgsBrand(Modifier.padding(16.dp))
        SelectionContainer {
            Text(
                text = stringResource(R.string.apexrgs_package_id, context.packageName),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Text(
            text = stringResource(R.string.apexrgs_upstream_credit),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_source)) },
            onClick = { uri.openUri("https://github.com/xpheremsicariox/ApexRGS") },
        )
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_original)) },
            onClick = { uri.openUri("https://github.com/Swordfish90/Lemuroid") },
        )
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.apexrgs_game_diagnostics)) },
            subtitle = { Text(stringResource(R.string.apexrgs_game_diagnostics_hint)) },
            onClick = {
                scope.launch {
                    val report = withContext(Dispatchers.IO) { GameExitDiagnostics.manualReport(context) }
                    GameCrashActivity.launch(context, context.getString(R.string.apexrgs_game_diagnostics), report)
                }
            },
        )
        ApexSettingsMenuLink(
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
                    // The original FB Neo file mixes Latin-1 and UTF-8 copyright signs.
                    val raw = context.assets.open("licenses/${notice.second}").use { it.readBytes() }
                    if (notice.second == "Upstream-fbneo.txt") {
                        raw.toString(Charsets.ISO_8859_1).replace("Â©", "©")
                    } else {
                        raw.decodeToString()
                    }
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
