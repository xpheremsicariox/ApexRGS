package com.pheremsicario.apexrgs.app.mobile.feature.cheats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexEmptyView
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSmallGameImage
import com.pheremsicario.apexrgs.app.shared.game.CheatCatalogParser
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
import com.pheremsicario.apexrgs.app.shared.game.CheatEntry
import com.pheremsicario.apexrgs.app.shared.game.CheatFetcher
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.game.CheatLibrary
import com.pheremsicario.apexrgs.app.shared.game.CheatMatcher
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.util.Locale

private val SUPPORTED_SYSTEM_IDS =
    listOf("nes", "snes", "gb", "gbc", "gba", "md", "scd", "sms", "gg", "psx", "n64", "nds")

@Composable
fun CheatMenuScreen(
    modifier: Modifier = Modifier,
    viewModel: CheatMenuViewModel,
) {
    val uiState by viewModel.state.collectAsState()
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }

    val orderedSystems =
        remember(uiState.games) {
            val counts = uiState.games.groupingBy { it.systemId }.eachCount()
            val withGames = SUPPORTED_SYSTEM_IDS.filter { (counts[it] ?: 0) > 0 }
            val withoutGames = SUPPORTED_SYSTEM_IDS.filter { (counts[it] ?: 0) == 0 }
            withGames + withoutGames
        }

    var selectedSystemId by remember(orderedSystems) {
        mutableStateOf(orderedSystems.firstOrNull() ?: "psx")
    }

    val systemGames =
        remember(uiState.games, selectedSystemId) {
            uiState.games.filter { it.systemId == selectedSystemId }
        }

    var selectedGameId by remember(selectedSystemId, systemGames) {
        mutableStateOf(systemGames.firstOrNull()?.id)
    }

    val selectedGame =
        remember(systemGames, selectedGameId) {
            systemGames.firstOrNull { it.id == selectedGameId } ?: systemGames.firstOrNull()
        }

    if (uiState.loading) {
        Column(modifier = modifier.fillMaxSize()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        Text(
            text = stringResource(R.string.title_systems),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(orderedSystems, key = { it }) { sysId ->
                val system = GameSystem.findById(sysId)
                val count = uiState.games.count { it.systemId == sysId }
                FilterChip(
                    selected = selectedSystemId == sysId,
                    onClick = { selectedSystemId = sysId },
                    label = {
                        Text("${stringResource(system.shortTitleResId)} ($count)")
                    },
                )
            }
        }

        Text(
            text = stringResource(R.string.title_games),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        if (systemGames.isEmpty()) {
            ApexEmptyView(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.cheat_menu_no_games_for_system),
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(systemGames, key = { it.id }) { game ->
                    val isSelected = selectedGame?.id == game.id
                    GamePickerCard(
                        game = game,
                        selected = isSelected,
                        onClick = { selectedGameId = game.id },
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))

            if (selectedGame != null) {
                GameCheatWorkspace(
                    modifier = Modifier.weight(1f),
                    game = selectedGame,
                    store = remember(selectedGame) { CheatCodes(prefs, selectedGame) },
                )
            }
        }
    }
}

@Composable
private fun GamePickerCard(
    game: Game,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier =
                Modifier
                    .width(210.dp)
                    .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ApexSmallGameImage(
                modifier = Modifier.size(48.dp),
                game = game,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.displayName(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GameCheatWorkspace(
    modifier: Modifier = Modifier,
    game: Game,
    store: CheatCodes,
) {
    val context = LocalContext.current
    val format = CheatFormat.forSystem(game.systemId) ?: return
    val scope = rememberCoroutineScope()

    var library by remember(game.id) { mutableStateOf(store.load()) }
    var dirty by remember(game.id) { mutableStateOf(false) }
    var search by remember(game.id) { mutableStateOf("") }
    var favoritesOnly by remember(game.id) { mutableStateOf(false) }
    var status by remember(game.id) { mutableStateOf<String?>(null) }
    var busy by remember(game.id) { mutableStateOf(false) }
    var editingIndex by remember(game.id) { mutableStateOf<Int?>(null) }
    var warned by remember(game.id) { mutableStateOf(false) }
    var pendingEnable by remember(game.id) { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(game.id) {
        library = store.load()
        dirty = false
        status = null
    }

    fun requestEnable(action: () -> Unit) {
        if (!warned && library.entries.none { it.enabled }) {
            pendingEnable = action
        } else {
            action()
        }
    }

    fun updateEntry(
        index: Int,
        entry: CheatEntry,
    ) {
        val updated = library.entries.toMutableList()
        updated[index] = entry
        library = library.copy(entries = updated)
        dirty = true
    }

    val searchingText = stringResource(R.string.cheat_searching)
    val notFoundText = stringResource(R.string.cheat_not_found)
    val importFailedText = stringResource(R.string.cheat_import_failed)
    val savedText = stringResource(R.string.cheat_menu_saved)

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val parsed =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val text =
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    stream.readBytes().take(2097152).toByteArray()
                                        .toString(Charsets.UTF_8)
                                }.orEmpty()
                            CheatCatalogParser.parse(text, format, CheatEntry.SOURCE_IMPORT)
                        }.getOrDefault(emptyList())
                    }
                busy = false
                if (parsed.isEmpty()) {
                    status = importFailedText
                } else {
                    val before = library.entries.size
                    library = library.merge(parsed)
                    dirty = true
                    status =
                        context.getString(
                            R.string.cheat_imported,
                            library.entries.size - before,
                        )
                }
            }
        }

    pendingEnable?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingEnable = null },
            title = { Text(stringResource(R.string.cheat_confirm_title)) },
            text = { Text(stringResource(R.string.cheat_confirm_body)) },
            dismissButton = {
                TextButton(onClick = { pendingEnable = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        warned = true
                        pendingEnable = null
                        action()
                    },
                ) {
                    Text(stringResource(R.string.cheat_enable_anyway))
                }
            },
        )
    }

    val query = search.trim().lowercase(Locale.ROOT)
    val visibleIndexes =
        library.entries.indices.filter { index ->
            val entry = library.entries[index]
            (!favoritesOnly || entry.favorite) &&
                (query.isBlank() || entry.name.lowercase(Locale.ROOT).contains(query))
        }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        stringResource(
                            R.string.cheat_manager_count,
                            library.entries.count { it.enabled },
                            library.entries.size,
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.cheats_enabled),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(end = 8.dp),
            )
            Switch(
                checked = library.enabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        requestEnable {
                            library = library.copy(enabled = true)
                            dirty = true
                        }
                    } else {
                        library = library.copy(enabled = false)
                        dirty = true
                    }
                },
            )
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            singleLine = true,
            label = { Text(stringResource(R.string.cheat_search)) },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    status = searchingText
                    scope.launch {
                        val urls =
                            CheatMatcher.candidateUrls(
                                game.systemId,
                                game.title,
                                game.fileName,
                                game.displayName(),
                            )
                        val result =
                            withContext(Dispatchers.IO) {
                                runCatching { CheatFetcher().fetchFirst(urls) }.getOrNull()
                            }
                        busy = false
                        val parsed =
                            result?.let {
                                CheatCatalogParser.parse(
                                    it.text,
                                    format,
                                    CheatEntry.SOURCE_LIBRETRO,
                                )
                            }.orEmpty()
                        if (result == null || parsed.isEmpty()) {
                            status = notFoundText
                        } else {
                            val before = library.entries.size
                            library = library.merge(parsed)
                            dirty = true
                            status =
                                context.getString(
                                    R.string.cheat_found,
                                    library.entries.size - before,
                                    URLDecoder.decode(result.fileName, "UTF-8"),
                                )
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.cheat_find_online))
            }
            TextButton(
                enabled = !busy,
                onClick = { importLauncher.launch(arrayOf("*/*")) },
            ) {
                Text(stringResource(R.string.cheat_import))
            }
            TextButton(
                enabled = library.entries.size < CheatLibrary.MAX_ENTRIES,
                onClick = { editingIndex = library.entries.size },
            ) {
                Text(stringResource(R.string.cheat_add))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                enabled = visibleIndexes.isNotEmpty(),
                onClick = {
                    requestEnable {
                        library = library.enableIndexes(visibleIndexes)
                        dirty = true
                    }
                },
            ) {
                Text(stringResource(R.string.cheat_enable_shown))
            }
            TextButton(
                enabled = library.entries.any { it.enabled },
                onClick = {
                    library = library.disableAll()
                    dirty = true
                },
            ) {
                Text(stringResource(R.string.cheat_disable_all))
            }
            Text(
                text = stringResource(R.string.cheat_favorites_only),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
            )
            Switch(
                checked = favoritesOnly,
                onCheckedChange = { favoritesOnly = it },
            )
        }

        status?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (library.entries.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.cheat_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else if (visibleIndexes.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.cheat_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else {
                items(visibleIndexes, key = { it }) { index ->
                    val entry = library.entries[index]
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        updateEntry(index, entry.copy(favorite = !entry.favorite))
                                    },
                                ) {
                                    Text(if (entry.favorite) "★" else "☆")
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = entry.code.replace("\n", " + "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Switch(
                                    checked = entry.enabled,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            requestEnable {
                                                library = library.enableIndexes(listOf(index))
                                                dirty = true
                                            }
                                        } else {
                                            updateEntry(index, entry.copy(enabled = false))
                                        }
                                    },
                                )
                            }
                            Row {
                                TextButton(onClick = { editingIndex = index }) {
                                    Text(stringResource(R.string.cheat_edit))
                                }
                                TextButton(
                                    onClick = {
                                        library =
                                            library.copy(
                                                entries =
                                                    library.entries.filterIndexed { i, _ ->
                                                        i != index
                                                    },
                                            )
                                        dirty = true
                                    },
                                ) {
                                    Text(stringResource(R.string.cheat_remove))
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.cheat_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    if (dirty) {
                        stringResource(R.string.cheat_menu_unsaved)
                    } else {
                        format.hint
                    },
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (dirty) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                enabled = library.isValid(format),
                onClick = {
                    store.save(library)
                    dirty = false
                    status = savedText
                },
            ) {
                Text(stringResource(R.string.game_menu_save))
            }
        }
    }

    val currentEditIndex = editingIndex
    if (currentEditIndex != null) {
        val existing = library.entries.getOrNull(currentEditIndex)
        CheatEntryEditorDialog(
            format = format,
            initial = existing,
            canSave = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) {
                    entries.add(entry)
                } else {
                    entries[currentEditIndex] = entry
                }
                library.copy(entries = entries).isValid(format)
            },
            onSave = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) {
                    entries.add(entry)
                } else {
                    entries[currentEditIndex] = entry
                }
                library = library.copy(entries = entries)
                dirty = true
                editingIndex = null
            },
            onDismiss = { editingIndex = null },
        )
    }
}

@Composable
private fun CheatEntryEditorDialog(
    format: CheatFormat,
    initial: CheatEntry?,
    canSave: (CheatEntry) -> Boolean,
    onSave: (CheatEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    val parsed =
        format.parse(
            code,
            CheatFormat.MAX_CATALOG_CODE_LENGTH,
            CheatFormat.MAX_CATALOG_LINES,
        )
    val candidate =
        CheatEntry(
            name = name.trim(),
            code = parsed?.joinToString("\n").orEmpty(),
            enabled = initial?.enabled ?: false,
            favorite = initial?.favorite ?: false,
            source = initial?.source ?: CheatEntry.SOURCE_MANUAL,
        )
    val acceptable = !parsed.isNullOrEmpty() && canSave(candidate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.cheat_add else R.string.cheat_edit,
                ),
            )
        },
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
                    onValueChange = {
                        if (it.length <= CheatFormat.MAX_CATALOG_CODE_LENGTH) code = it
                    },
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(format.hint) },
                    isError = code.isNotBlank() && parsed.isNullOrEmpty(),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(stringResource(R.string.cheat_editor_hint))
                if (name.isNotBlank() && code.isNotBlank() && !acceptable) {
                    Text(
                        text = stringResource(R.string.cheats_invalid),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = acceptable,
                onClick = { onSave(candidate) },
            ) {
                Text(stringResource(R.string.game_menu_save))
            }
        },
    )
}
