package com.pheremsicario.apexrgs.app.mobile.feature.cheats

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.CheatDialog
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexEmptyView
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSmallGameImage
import com.pheremsicario.apexrgs.app.shared.game.CheatCatalogParser
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
import com.pheremsicario.apexrgs.app.shared.game.CheatEntry
import com.pheremsicario.apexrgs.app.shared.game.CheatFetcher
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.game.CheatLibrary
import com.pheremsicario.apexrgs.app.shared.game.CheatMatcher
import com.pheremsicario.apexrgs.app.shared.game.DolphinCheats
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.zip.GZIPInputStream

private val SUPPORTED_SYSTEM_IDS =
    listOf(
        "psp",
        "psx",
        "ps2_disc",
        "dreamcast",
        "nes",
        "snes",
        "gb",
        "gbc",
        "gba",
        "gc",
        "md",
        "scd",
        "sms",
        "gg",
        "n64",
    )

@Composable
fun CheatMenuScreen(
    modifier: Modifier = Modifier,
    viewModel: CheatMenuViewModel,
) {
    val uiState by viewModel.state.collectAsState()
    if (uiState.loading) {
        LinearProgressIndicator(modifier = modifier.fillMaxWidth())
        return
    }
    val groups = remember(uiState.games) { uiState.games.groupBy { it.systemId } }
    val systems = remember(groups) { SUPPORTED_SYSTEM_IDS.sortedByDescending { it in groups } }
    var selectedSystemId by rememberSaveable { mutableStateOf(systems.first()) }
    val games = groups[selectedSystemId].orEmpty()
    var selectedId by rememberSaveable(selectedSystemId) { mutableStateOf<Int?>(null) }
    val selected = games.firstOrNull { it.id == selectedId }
    if (selected != null) {
        CheatDialog(selected) { selectedId = null }
    }
    Column(modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(systems, key = { it }) { id ->
                val count = groups[id]?.size ?: 0
                val system = GameSystem.findById(id)
                FilterChip(
                    selected = selectedSystemId == id,
                    onClick = { selectedSystemId = id },
                    label = { Text("${stringResource(system.shortTitleResId)} ($count)") },
                )
            }
        }
        if (games.isEmpty()) {
            ApexEmptyView(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.cheat_menu_no_games_for_system),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(games, key = { it.id }) { game ->
                    GamePickerCard(game, selectedId == game.id) { selectedId = game.id }
                }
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
        shape = CutCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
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
                Text(
                    game.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun GameCheatWorkspace(
    modifier: Modifier = Modifier,
    game: Game,
    store: CheatCodes,
    onSaved: () -> Unit,
    dismiss: () -> Unit,
    bundled: List<CheatEntry>? = null,
) {
    val context = LocalContext.current
    val format = CheatFormat.forSystem(game.systemId) ?: return
    val scope = rememberCoroutineScope()

    val gameCube = format == CheatFormat.GAMECUBE
    var library by remember(store, bundled) {
        val saved = store.load()
        mutableStateOf(if (gameCube) DolphinCheats.restore(saved, requireNotNull(bundled)) else saved)
    }
    var dirty by remember(game.id) { mutableStateOf(false) }
    var search by remember(game.id) { mutableStateOf("") }
    var favoritesOnly by remember(game.id) { mutableStateOf(false) }
    var status by remember(game.id) { mutableStateOf<String?>(null) }
    var busy by remember(game.id) { mutableStateOf(false) }
    var editingIndex by remember(game.id) { mutableStateOf<Int?>(null) }
    var warned by remember(game.id) { mutableStateOf(false) }
    var pendingEnable by remember(game.id) { mutableStateOf<(() -> Unit)?>(null) }

    fun requestEnable(action: () -> Unit) {
        if (!warned && (!library.enabled || library.entries.none { it.enabled })) {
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

    val ps2 = format == CheatFormat.PS2
    val onlineSource = if (ps2) CheatEntry.SOURCE_PCSX2 else CheatEntry.SOURCE_LIBRETRO
    val searchingText = stringResource(if (ps2) R.string.cheat_ps2_searching else R.string.cheat_searching)
    val notFoundText = stringResource(if (ps2) R.string.cheat_ps2_not_found else R.string.cheat_not_found)
    val importFailedText = stringResource(R.string.cheat_import_failed)
    val savedText = stringResource(if (ps2) R.string.cheat_ps2_saved else R.string.cheat_menu_saved)

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val parsed =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val text =
                                context.contentResolver
                                    .openInputStream(uri)
                                    ?.use { stream ->
                                        CheatCatalogParser.read(stream)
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

    val dreamcast = format == CheatFormat.DREAMCAST
    var advanced by remember { mutableStateOf(false) }
    var matches by remember { mutableStateOf(emptyList<String>()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        if (gameCube) return@LaunchedEffect
        if (chosen == null) {
            if (retry == 0 && library.entries.any { it.source == onlineSource }) return@LaunchedEffect
            busy = true
            status = searchingText
            matches =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val names =
                            context.assets.open("cheats/${game.systemId}.idx").use { input ->
                                GZIPInputStream(input).bufferedReader().use { it.readLines() }
                            }
                        val id = store.pspId
                        if (ps2) {
                            CheatMatcher.ps2Matches(names, requireNotNull(store.ps2Crc))
                        } else if (id != null) {
                            CheatMatcher.pspMatches(names, id)
                        } else {
                            CheatMatcher.matches(names, game.title, game.fileName)
                        }
                    }.getOrDefault(emptyList())
                }
            chosen = if (dreamcast) null else matches.singleOrNull()
            busy = false
        }
        val name = chosen
        if (name == null) {
            status = if (matches.isEmpty()) notFoundText else context.getString(R.string.cheat_choose_set)
            return@LaunchedEffect
        }
        val url = CheatMatcher.catalogUrl(game.systemId, name) ?: return@LaunchedEffect
        busy = true
        status = searchingText
        val result =
            withContext(Dispatchers.IO) {
                CheatFetcher().fetchFirst(listOf(url))?.let {
                    CheatCatalogParser.parse(it.text, format, onlineSource)
                }
            }
        busy = false
        if (result == null) {
            status = context.getString(R.string.cheat_offline)
        } else if (result.isEmpty()) {
            status = importFailedText
        } else {
            val before = library.entries.size
            library = library.merge(result)
            val added = library.entries.size - before
            if (added > 0) dirty = true
            status = context.getString(R.string.cheat_found, added, name)
        }
    }

    val active = library.entries.filter { it.enabled }
    val freeChars = format.activeCharLimit - active.sumOf { it.code.length }
    val valid = remember(library) { library.isValid(format) }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(game.displayName(), style = MaterialTheme.typography.titleLarge)
                val subtitle =
                    store.ps2Crc?.let { stringResource(R.string.cheat_ps2_hint, it) }
                        ?: store.gameCubeId ?: store.pspId ?: game.fileName
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                if (dreamcast) {
                    Text(stringResource(R.string.cheat_dc_warning), style = MaterialTheme.typography.bodySmall)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                status?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (matches.size > 1 || (dreamcast && chosen == null)) {
                items(matches) { name ->
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            chosen = name
                            retry++
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(name) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { advanced = !advanced }) { Text(stringResource(R.string.cheat_options)) }
                    Spacer(Modifier.weight(1f))
                    if (!gameCube) {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                chosen = null
                                retry++
                            },
                        ) { Text(stringResource(R.string.cheat_find_online)) }
                    }
                }
            }
            if (advanced) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.cheats_enabled), Modifier.weight(1f))
                        Switch(checked = library.enabled, onCheckedChange = { checked ->
                            val change = {
                                library = library.copy(enabled = checked)
                                dirty = true
                            }
                            if (checked) requestEnable(change) else change()
                        })
                    }
                    if (!gameCube) {
                        Row {
                            TextButton(enabled = !busy, onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                                Text(stringResource(if (ps2) R.string.cheat_ps2_import else R.string.cheat_import))
                            }
                            if (!ps2 && !dreamcast) {
                                TextButton(
                                    enabled = !busy && library.entries.size < CheatLibrary.MAX_ENTRIES,
                                    onClick = { editingIndex = library.entries.size },
                                ) { Text(stringResource(R.string.cheat_add)) }
                            }
                        }
                    }
                    Row {
                        if (!gameCube && !ps2 && !dreamcast && format != CheatFormat.PSP) {
                            TextButton(
                                enabled = visibleIndexes.isNotEmpty(),
                                onClick = {
                                    requestEnable {
                                        library = library.enableIndexes(visibleIndexes)
                                        dirty = true
                                    }
                                },
                            ) { Text(stringResource(R.string.cheat_enable_shown)) }
                        }
                        TextButton(
                            enabled = library.entries.any { it.enabled },
                            onClick = {
                                library = library.disableAll()
                                dirty = true
                            },
                        ) { Text(stringResource(R.string.cheat_disable_all)) }
                    }
                }
            }
            if (library.entries.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.cheat_search)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text(stringResource(R.string.cheat_favorites_only)) },
                    )
                    if (!library.enabled && library.entries.any { it.enabled }) {
                        TextButton(onClick = {
                            requestEnable {
                                library = library.copy(enabled = true)
                                dirty = true
                            }
                        }) {
                            Text(stringResource(R.string.cheat_resume))
                        }
                    }
                }
            }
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
                        shape = CutCornerShape(8.dp),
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
                                    if (advanced) {
                                        Text(
                                            text = entry.code.replace("\n", " + "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Switch(
                                    checked = entry.enabled,
                                    enabled =
                                        entry.enabled ||
                                            (active.size < format.enabledLimit && entry.code.length <= freeChars),
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            requestEnable {
                                                library = library.enableIndexes(listOf(index), format.enabledLimit)
                                                dirty = true
                                            }
                                        } else {
                                            updateEntry(index, entry.copy(enabled = false))
                                        }
                                    },
                                )
                            }
                            if (advanced && !gameCube) {
                                Row {
                                    if (!ps2 && !dreamcast) {
                                        TextButton(onClick = { editingIndex = index }) {
                                            Text(stringResource(R.string.cheat_edit))
                                        }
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
            item {
                Text(
                    text =
                        stringResource(
                            when {
                                gameCube -> R.string.cheat_gc_attribution
                                ps2 -> R.string.cheat_ps2_attribution
                                else -> R.string.cheat_attribution
                            },
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    R.string.cheat_manager_count,
                    active.size,
                    library.entries.size,
                ),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
            )
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
            Button(
                enabled = dirty && valid,
                onClick = {
                    if (store.save(library)) {
                        Toast.makeText(context, savedText, Toast.LENGTH_SHORT).show()
                        onSaved()
                        dismiss()
                    } else {
                        Toast.makeText(context, R.string.cheat_too_large, Toast.LENGTH_LONG).show()
                    }
                },
            ) { Text(stringResource(R.string.game_menu_save)) }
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
