package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.pheremsicario.apexrgs.app.shared.game.CheatCatalogParser
import com.pheremsicario.apexrgs.app.shared.game.CheatCodes
import com.pheremsicario.apexrgs.app.shared.game.CheatEntry
import com.pheremsicario.apexrgs.app.shared.game.CheatFetcher
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.app.shared.game.CheatLibrary
import com.pheremsicario.apexrgs.app.shared.game.CheatMatcher
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.util.Locale

@Composable
internal fun CheatDialog(
    game: Game,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val format = CheatFormat.forSystem(game.systemId) ?: return
    val store = remember(game) { CheatCodes(SharedPreferencesHelper.getSharedPreferences(context), game) }
    var library by remember(game) { mutableStateOf(store.load()) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var search by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var warned by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()
    val searchingText = stringResource(R.string.cheat_searching)
    val notFoundText = stringResource(R.string.cheat_not_found)
    val importFailedText = stringResource(R.string.cheat_import_failed)

    fun requestEnable(action: () -> Unit) {
        if (!warned && library.entries.none { it.enabled }) {
            pendingEnable = action
        } else {
            action()
        }
    }

    fun setEntry(
        index: Int,
        entry: CheatEntry,
    ) {
        val entries = library.entries.toMutableList()
        entries[index] = entry
        library = library.copy(entries = entries)
    }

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
                    status =
                        context.getString(
                            R.string.cheat_imported,
                            library.entries.size - before,
                        )
                }
            }
        }

    val editIndex = editing
    if (editIndex != null) {
        val existing = library.entries.getOrNull(editIndex)
        CheatEditor(
            format = format,
            initial = existing,
            valid = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) entries.add(entry) else entries[editIndex] = entry
                library.copy(entries = entries).isValid(format)
            },
            onSave = { entry ->
                val entries = library.entries.toMutableList()
                if (existing == null) entries.add(entry) else entries[editIndex] = entry
                library = library.copy(entries = entries)
                editing = null
            },
            dismiss = { editing = null },
        )
        return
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
                ) { Text(stringResource(R.string.cheat_enable_anyway)) }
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

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.game_cheats)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cheat_browser_hint))
                Text(
                    stringResource(R.string.cheat_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cheats_enabled), Modifier.weight(1f))
                    Switch(
                        checked = library.enabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                requestEnable { library = library.copy(enabled = true) }
                            } else {
                                library = library.copy(enabled = false)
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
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
                                    status =
                                        context.getString(
                                            R.string.cheat_found,
                                            library.entries.size - before,
                                            URLDecoder.decode(result.fileName, "UTF-8"),
                                        )
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.cheat_find_online)) }
                    TextButton(
                        enabled = !busy,
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                    ) { Text(stringResource(R.string.cheat_import)) }
                    TextButton(
                        enabled = library.entries.size < CheatLibrary.MAX_ENTRIES,
                        onClick = { editing = library.entries.size },
                    ) { Text(stringResource(R.string.cheat_add)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = visibleIndexes.isNotEmpty(),
                        onClick = {
                            requestEnable { library = library.enableIndexes(visibleIndexes) }
                        },
                    ) { Text(stringResource(R.string.cheat_enable_shown)) }
                    TextButton(
                        enabled = library.entries.any { it.enabled },
                        onClick = { library = library.disableAll() },
                    ) { Text(stringResource(R.string.cheat_disable_all)) }
                    Text(
                        stringResource(R.string.cheat_favorites_only),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Switch(checked = favoritesOnly, onCheckedChange = { favoritesOnly = it })
                }
                Text(
                    stringResource(
                        R.string.cheat_manager_count,
                        library.entries.count { it.enabled },
                        library.entries.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (library.entries.isEmpty()) {
                    Text(stringResource(R.string.cheat_empty))
                } else if (visibleIndexes.isEmpty()) {
                    Text(stringResource(R.string.cheat_no_match))
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(visibleIndexes) { index ->
                        val entry = library.entries[index]
                        Column {
                            HorizontalDivider()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        setEntry(index, entry.copy(favorite = !entry.favorite))
                                    },
                                ) { Text(if (entry.favorite) "★" else "☆") }
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        entry.code.replace("\n", " + "),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        stringResource(
                                            when (entry.source) {
                                                CheatEntry.SOURCE_LIBRETRO -> R.string.cheat_source_libretro
                                                CheatEntry.SOURCE_IMPORT -> R.string.cheat_source_import
                                                else -> R.string.cheat_source_manual
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = entry.enabled,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            requestEnable {
                                                library = library.enableIndexes(listOf(index))
                                            }
                                        } else {
                                            setEntry(index, entry.copy(enabled = false))
                                        }
                                    },
                                )
                            }
                            Row {
                                TextButton(onClick = { editing = index }) {
                                    Text(stringResource(R.string.cheat_edit))
                                }
                                TextButton(
                                    onClick = {
                                        library =
                                            library.copy(
                                                entries =
                                                    library.entries.filterIndexed { i, _ -> i != index },
                                            )
                                    },
                                ) { Text(stringResource(R.string.cheat_remove)) }
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.cheat_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(format.hint, style = MaterialTheme.typography.labelSmall)
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton(
                enabled = library.isValid(format),
                onClick = {
                    store.save(library)
                    dismiss()
                },
            ) { Text(stringResource(R.string.game_menu_save)) }
        },
    )
}

@Composable
private fun CheatEditor(
    format: CheatFormat,
    initial: CheatEntry?,
    valid: (CheatEntry) -> Boolean,
    onSave: (CheatEntry) -> Unit,
    dismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    val parsed =
        format.parse(code, CheatFormat.MAX_CATALOG_CODE_LENGTH, CheatFormat.MAX_CATALOG_LINES)
    val entry =
        CheatEntry(
            name.trim(),
            parsed?.joinToString("\n").orEmpty(),
            initial?.enabled ?: false,
            initial?.favorite ?: false,
            initial?.source ?: CheatEntry.SOURCE_MANUAL,
        )
    val acceptable = !parsed.isNullOrEmpty() && valid(entry)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(if (initial == null) R.string.cheat_add else R.string.cheat_edit)) },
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
                Text(stringResource(R.string.cheat_editor_hint))
                if (name.isNotBlank() && code.isNotBlank() && !acceptable) {
                    Text(stringResource(R.string.cheats_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton(enabled = acceptable, onClick = { onSave(entry) }) {
                Text(stringResource(R.string.game_menu_save))
            }
        },
    )
}
