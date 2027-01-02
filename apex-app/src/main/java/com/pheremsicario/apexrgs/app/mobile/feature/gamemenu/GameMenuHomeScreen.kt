package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.GamePresetDialog
import com.pheremsicario.apexrgs.app.mobile.feature.game.rememberGameProfile
import com.pheremsicario.apexrgs.app.shared.GameMenuContract
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsList
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import kotlin.reflect.KFunction1

@Composable
fun GameMenuHomeScreen(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        val game = gameMenuRequest.game
        val profile = rememberGameProfile(game)
        var choosingPreset by rememberSaveable(game.fileUri) { mutableStateOf(false) }
        if (choosingPreset) {
            GamePresetDialog(game, profile, null) { choosingPreset = false }
        }
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.perf_preset_game)) },
            subtitle = { Text(stringResource(R.string.perf_preset_hint)) },
            onClick = { choosingPreset = true },
        )
        var showCheats by rememberSaveable { mutableStateOf(false) }
        if (showCheats) CheatDialog(gameMenuRequest.game) { showCheats = false }
        val actions =
            pauseActions(
                states = gameMenuRequest.coreConfig.statesSupported,
                audioEnabled = gameMenuRequest.audioEnabled,
                speedSupported = gameMenuRequest.fastForwardSupported,
                fast = gameMenuRequest.fastForwardEnabled,
                options = gameMenuRequest.advancedCoreOptions.isNotEmpty() || gameMenuRequest.coreOptions.isNotEmpty(),
                cheats = CheatFormat.hasBrowser(gameMenuRequest.game.systemId),
            )
        PauseActions(gameMenuRequest.game.systemId, actions) { action ->
            when (action) {
                PauseAction.SAVE -> navController.navigateToRoute(GameMenuRoute.SAVE)
                PauseAction.LOAD -> navController.navigateToRoute(GameMenuRoute.LOAD)
                PauseAction.OPTIONS -> navController.navigateToRoute(GameMenuRoute.OPTIONS)
                PauseAction.CHEATS -> showCheats = true
                PauseAction.CONTROLS -> onResult { putExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, true) }
                PauseAction.AUDIO ->
                    onResult {
                        putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !gameMenuRequest.audioEnabled)
                    }
                PauseAction.SPEED ->
                    onResult {
                        putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, !gameMenuRequest.fastForwardEnabled)
                    }
            }
        }

        if (gameMenuRequest.numDisks > 1) {
            ApexSettingsList(
                title = { Text(text = stringResource(id = R.string.game_menu_change_disk_button)) },
                items = (1..gameMenuRequest.numDisks).map { stringResource(R.string.game_menu_change_disk_disk, it) },
                useSelectedValueAsSubtitle = false,
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_disk),
                        contentDescription = stringResource(id = R.string.game_menu_change_disk_button),
                    )
                },
                state = rememberMemoryIntSettingState(gameMenuRequest.currentDisk),
                onItemSelected = { index, _ ->
                    onResult { putExtra(GameMenuContract.RESULT_CHANGE_DISK, index) }
                },
            )
        }

        var confirmation by rememberSaveable { mutableStateOf<String?>(null) }
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.game_menu_restart)) },
            icon = { Icon(painterResource(R.drawable.ic_menu_restart), null) },
            onClick = { confirmation = GameMenuContract.RESULT_RESET },
        )
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.game_menu_quit), color = MaterialTheme.colorScheme.error) },
            icon = { Icon(painterResource(R.drawable.ic_menu_quit), null, tint = MaterialTheme.colorScheme.error) },
            onClick = { confirmation = GameMenuContract.RESULT_QUIT },
        )
        confirmation?.let { result ->
            val quit = result == GameMenuContract.RESULT_QUIT
            val title = if (quit) R.string.pause_quit_title else R.string.pause_restart_title
            val label = if (quit) R.string.game_menu_quit else R.string.game_menu_restart
            AlertDialog(
                onDismissRequest = { confirmation = null },
                title = { Text(stringResource(title)) },
                text = { Text(stringResource(R.string.pause_progress)) },
                confirmButton = {
                    TextButton(onClick = { onResult { putExtra(result, true) } }) {
                        Text(stringResource(label), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmation = null }) { Text(stringResource(R.string.cancel)) }
                },
            )
        }
    }
}
