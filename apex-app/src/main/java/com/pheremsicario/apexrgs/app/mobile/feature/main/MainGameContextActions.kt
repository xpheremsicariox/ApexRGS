package com.pheremsicario.apexrgs.app.mobile.feature.main

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.game.PerGameSettingsDialog
import com.pheremsicario.apexrgs.app.mobile.feature.game.Ps2MemoryCardsActivity
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.CheatDialog
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexGameTexts
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSectionLabel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSmallGameImage
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.settings.GameSettingsReset
import com.pheremsicario.apexrgs.app.shared.settings.LaunchCrashFlag
import com.pheremsicario.apexrgs.lib.library.GameDeletePlan
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.library.formatFileSize
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import com.pheremsicario.apexrgs.lib.saves.SavesManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainGameContextActions(
    savesManager: SavesManager,
    selectedGameState: MutableState<Game?>,
    shortcutSupported: Boolean,
    onGamePlay: (Game) -> Unit,
    onGameRestart: (Game) -> Unit,
    onFavoriteToggle: (Game, Boolean) -> Unit,
    onCreateShortcut: (Game) -> Unit,
    onSetCustomName: (Game, String) -> Unit,
    onClearCustomName: (Game) -> Unit,
    onSetCustomCoverUri: (Game, String) -> Unit,
    onClearCustomCoverUri: (Game) -> Unit,
    onLoadDeletePlan: suspend (Game) -> GameDeletePlan?,
    onDeleteGame: (Game, Boolean) -> Unit,
) {
    val modalSheetState = rememberModalBottomSheetState(true)
    val selectedGame = selectedGameState.value

    LaunchedEffect(selectedGame) {
        if (selectedGame != null) {
            modalSheetState.show()
        } else {
            modalSheetState.hide()
        }
    }

    if (selectedGame != null) {
        ModalBottomSheet(
            sheetState = modalSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = CutCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = {
                Box(
                    Modifier
                        .padding(top = 10.dp, bottom = 2.dp)
                        .size(width = 44.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.primary, CutCornerShape(2.dp)),
                )
            },
            onDismissRequest = { selectedGameState.value = null },
        ) {
            ContextActionContent(
                savesManager = savesManager,
                selectedGame = selectedGame,
                onGamePlay = onGamePlay,
                selectedGameState = selectedGameState,
                onGameRestart = onGameRestart,
                onFavoriteToggle = onFavoriteToggle,
                shortcutSupported = shortcutSupported,
                onCreateShortcut = onCreateShortcut,
                onSetCustomName = onSetCustomName,
                onClearCustomName = onClearCustomName,
                onSetCustomCoverUri = onSetCustomCoverUri,
                onClearCustomCoverUri = onClearCustomCoverUri,
                onLoadDeletePlan = onLoadDeletePlan,
                onDeleteGame = onDeleteGame,
            )
        }
    }
}

@Composable
private fun ContextActionContent(
    savesManager: SavesManager,
    selectedGame: Game,
    onGamePlay: (Game) -> Unit,
    selectedGameState: MutableState<Game?>,
    onGameRestart: (Game) -> Unit,
    onFavoriteToggle: (Game, Boolean) -> Unit,
    shortcutSupported: Boolean,
    onCreateShortcut: (Game) -> Unit,
    onSetCustomName: (Game, String) -> Unit,
    onClearCustomName: (Game) -> Unit,
    onSetCustomCoverUri: (Game, String) -> Unit,
    onClearCustomCoverUri: (Game) -> Unit,
    onLoadDeletePlan: suspend (Game) -> GameDeletePlan?,
    onDeleteGame: (Game, Boolean) -> Unit,
) {
    var showCustomNameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember(selectedGame.id) { mutableStateOf(false) }

    val imagePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            if (uri != null) {
                onSetCustomCoverUri(selectedGame, uri.toString())
                selectedGameState.value = null
            }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Bottom)),
    ) {
        ContextActionHeader(game = selectedGame)
        SheetGroupLabel(stringResource(R.string.hub_play))
        val coreManagedSaves = GameSystem.findById(selectedGame.systemId).managesOwnSaves
        val playLabel = if (coreManagedSaves) R.string.hub_play else R.string.game_context_menu_resume
        ContextActionEntry(
            label = stringResource(id = playLabel),
            icon = Icons.Default.PlayArrow,
            onClick = {
                onGamePlay(selectedGame)
                selectedGameState.value = null
            },
        )
        if (!coreManagedSaves) {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_restart),
                icon = Icons.Default.RestartAlt,
                onClick = {
                    onGameRestart(selectedGame)
                    selectedGameState.value = null
                },
            )
        }

        if (selectedGame.isFavorite) {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_remove_from_favorites),
                icon = Icons.Default.FavoriteBorder,
                onClick = {
                    onFavoriteToggle(selectedGame, false)
                    selectedGameState.value = null
                },
            )
        } else {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_add_to_favorites),
                icon = Icons.Default.Favorite,
                onClick = {
                    onFavoriteToggle(selectedGame, true)
                    selectedGameState.value = null
                },
            )
        }

        if (selectedGame.systemId == "ps2_disc") {
            val context = LocalContext.current
            ContextActionEntry(
                label = stringResource(R.string.ps2_cards_title),
                icon = Icons.Default.Save,
                onClick = { context.startActivity(Intent(context, Ps2MemoryCardsActivity::class.java)) },
            )
        }
        // Per-game settings before launching: same preset/display/
        // performance/frame cap/audio rows the in-game menu edits.
        val sheetContext = LocalContext.current
        val sheetPrefs =
            remember(selectedGame.fileUri) {
                SharedPreferencesHelper.getSharedPreferences(sheetContext)
            }
        val sheetGameKey = "${selectedGame.systemId}|${selectedGame.fileUri}"
        var lastLaunchCrashed by remember(selectedGame.fileUri) {
            mutableStateOf(LaunchCrashFlag.lastLaunchCrashed(sheetPrefs, sheetGameKey))
        }
        if (lastLaunchCrashed) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.game_settings_crashed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = {
                        GameSettingsReset.reset(
                            sheetPrefs,
                            GameSystem.findById(selectedGame.systemId).id,
                            sheetGameKey,
                        )
                        lastLaunchCrashed = false
                    },
                ) {
                    Text(stringResource(R.string.game_settings_reset))
                }
            }
        }
        SheetGroupLabel(stringResource(R.string.apex_menu_play))
        var showGameSettings by rememberSaveable(selectedGame.fileUri) { mutableStateOf(false) }
        ContextActionEntry(
            label = stringResource(R.string.game_settings_title),
            icon = Icons.Default.Settings,
            onClick = { showGameSettings = true },
        )
        if (showGameSettings) {
            PerGameSettingsDialog(selectedGame) { showGameSettings = false }
        }
        if (CheatFormat.hasBrowser(selectedGame.systemId)) {
            var showCheats by rememberSaveable(selectedGame) { mutableStateOf(false) }
            ContextActionEntry(
                label = stringResource(R.string.game_cheats),
                icon = Icons.Default.Code,
                onClick = { showCheats = true },
            )
            if (showCheats) CheatDialog(selectedGame) { showCheats = false }
        }
        if (!coreManagedSaves) SaveTransferActions(selectedGame, savesManager)
        SheetGroupLabel(stringResource(R.string.hub_library_tab))
        if (shortcutSupported) {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_create_shortcut),
                icon = Icons.Default.AppShortcut,
                onClick = {
                    onCreateShortcut(selectedGame)
                    selectedGameState.value = null
                },
            )
        }

        if (selectedGame.customName != null) {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_remove_custom_name),
                icon = Icons.Default.Clear,
                onClick = {
                    onClearCustomName(selectedGame)
                    selectedGameState.value = null
                },
            )
        } else {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_add_custom_name),
                icon = Icons.Default.Edit,
                onClick = {
                    showCustomNameDialog = true
                },
            )
        }

        val hasArtwork = selectedGame.customCoverUri != null
        ContextActionEntry(
            label =
                stringResource(
                    if (hasArtwork) R.string.replace_custom_artwork else R.string.game_context_menu_add_custom_artwork,
                ),
            icon = Icons.Default.Image,
            onClick = { imagePickerLauncher.launch("image/*") },
        )
        if (hasArtwork) {
            ContextActionEntry(
                label = stringResource(id = R.string.game_context_menu_remove_custom_artwork),
                icon = Icons.Default.Clear,
                onClick = {
                    onClearCustomCoverUri(selectedGame)
                    selectedGameState.value = null
                },
            )
        }
        Divider()
        ContextActionEntry(
            label = stringResource(R.string.library_delete_game),
            icon = Icons.Default.Delete,
            onClick = { showDeleteDialog = true },
        )
    }

    if (showDeleteDialog) {
        var deletePlan by remember(selectedGame.id) { mutableStateOf<GameDeletePlan?>(null) }
        var planLoaded by remember(selectedGame.id) { mutableStateOf(false) }
        LaunchedEffect(selectedGame.id) {
            deletePlan = runCatching { onLoadDeletePlan(selectedGame) }.getOrNull()
            planLoaded = true
        }
        val plan = deletePlan
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = {
                Text(
                    if (plan?.needsWritePermission == false) {
                        stringResource(R.string.library_delete_title)
                    } else {
                        selectedGame.displayName()
                    },
                )
            },
            text = {
                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        !planLoaded ->
                            Text(
                                modifier = Modifier.padding(top = 12.dp),
                                text = stringResource(R.string.library_delete_loading),
                            )
                        plan == null ->
                            Text(
                                modifier = Modifier.padding(top = 12.dp),
                                text = stringResource(R.string.library_delete_failed),
                            )
                        plan.needsWritePermission -> Text(stringResource(R.string.library_delete_read_only))
                        else -> {
                            Text(stringResource(R.string.library_delete_confirm, selectedGame.displayName()))
                            if (plan.filesToDelete.isNotEmpty()) {
                                Text(
                                    modifier = Modifier.padding(top = 12.dp),
                                    text = stringResource(R.string.library_delete_files_heading),
                                )
                                plan.filesToDelete.forEach { file ->
                                    Text("• ${file.name} (${formatFileSize(file.sizeBytes)})")
                                }
                            }
                            if (plan.sharedFilesKept.isNotEmpty()) {
                                Text(
                                    modifier = Modifier.padding(top = 12.dp),
                                    text = stringResource(R.string.library_delete_shared_heading),
                                )
                                plan.sharedFilesKept.forEach { file ->
                                    Text("• ${file.name} (${formatFileSize(file.sizeBytes)})")
                                }
                            }
                            Text(
                                modifier = Modifier.padding(top = 12.dp),
                                text = stringResource(R.string.library_delete_saves_kept),
                            )
                            Text(
                                modifier = Modifier.padding(top = 12.dp),
                                text = stringResource(R.string.library_delete_how_it_works),
                            )
                            TextButton(
                                modifier = Modifier.padding(top = 8.dp),
                                onClick = {
                                    showDeleteDialog = false
                                    onDeleteGame(selectedGame, false)
                                    selectedGameState.value = null
                                },
                            ) {
                                Text(stringResource(R.string.library_remove_only))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = plan != null,
                    onClick = {
                        showDeleteDialog = false
                        onDeleteGame(selectedGame, plan?.needsWritePermission == false)
                        selectedGameState.value = null
                    },
                ) {
                    val label =
                        if (plan?.needsWritePermission == true) {
                            R.string.library_remove_only
                        } else {
                            R.string.library_delete_game
                        }
                    Text(stringResource(label))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showCustomNameDialog) {
        CustomNameDialog(
            initialName = selectedGame.fileName,
            onDismiss = { showCustomNameDialog = false },
            onConfirm = { newName ->
                showCustomNameDialog = false
                onSetCustomName(selectedGame, newName)
                selectedGameState.value = null
            },
        )
    }
}

@Composable
private fun SheetGroupLabel(text: String) {
    ApexSectionLabel(
        text = text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun ContextActionHeader(game: Game) {
    Row(
        modifier =
            Modifier.padding(
                start = 16.dp,
                top = 8.dp,
                bottom = 8.dp,
                end = 16.dp,
            ),
    ) {
        ApexSmallGameImage(
            modifier =
                Modifier
                    .width(78.dp)
                    .height(78.dp)
                    .align(Alignment.CenterVertically),
            game = game,
        )
        ApexGameTexts(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            game = game,
        )
    }
}

@Composable
internal fun ContextActionEntry(
    modifier: Modifier = Modifier,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            modifier = Modifier.padding(start = 16.dp),
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            modifier = Modifier.padding(start = 16.dp),
            text = label,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun FakeScrim(modalSheetState: SheetState) {
    AnimatedVisibility(
        visible = modalSheetState.targetValue != SheetValue.Hidden,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(BottomSheetDefaults.ScrimColor),
        )
    }
}
