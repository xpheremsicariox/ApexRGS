package com.pheremsicario.apexrgs.app.mobile.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexCutCard
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexCutChip
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexCutPanel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexFilterChip
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexGameImage
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSectionLabel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.apexPanel
import com.pheremsicario.apexrgs.app.shared.systems.MetaSystemInfo
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.MetaSystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

/** Search bar look, wired to the real search screen. */
@Composable
internal fun LibrarySearchBar(onOpenSearch: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .apexPanel(container = colors.surfaceContainerLowest)
                .clickable(onClick = onOpenSearch)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Text(
            stringResource(R.string.hub_search_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Default.Tune, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
    }
}

/** Real counts only: games, systems, and live scan state. */
@Composable
internal fun LibraryStats(
    gameCount: Int,
    systemCount: Int,
    busy: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .apexPanel(container = colors.surfaceContainerLow)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatCell("$gameCount", stringResource(R.string.hub_games_stat), Modifier.weight(1f))
        StatDivider()
        StatCell("$systemCount", stringResource(R.string.hub_systems_stat), Modifier.weight(1f))
        StatDivider()
        Column(Modifier.weight(1f)) {
            Text(
                if (busy) {
                    stringResource(R.string.hub_scanning_short)
                } else {
                    stringResource(R.string.hub_ready)
                },
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                maxLines = 1,
            )
            Text(
                stringResource(R.string.hub_library_tab),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .padding(horizontal = 10.dp)
            .width(1.dp)
            .height(30.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/** All / Favorites / Recent filter the grid; system chips open that system. */
@Composable
internal fun LibraryFilterChips(
    filter: Int,
    onFilter: (Int) -> Unit,
    systems: List<MetaSystemInfo>,
    onOpenSystem: (MetaSystemID) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        item {
            ApexFilterChip(stringResource(R.string.hub_all), filter == 0, { onFilter(0) })
        }
        item {
            ApexFilterChip(
                stringResource(R.string.favorites),
                filter == 1,
                { onFilter(1) },
                icon = Icons.Default.Star,
            )
        }
        item {
            ApexFilterChip(stringResource(R.string.recent), filter == 2, { onFilter(2) })
        }
        items(systems, key = { it.metaSystem.name }) { info ->
            ApexFilterChip(
                stringResource(info.metaSystem.titleResId),
                selected = false,
                onClick = { onOpenSystem(info.metaSystem) },
            )
        }
    }
}

@Composable
internal fun FeaturedGame(
    game: Game?,
    busy: Boolean,
    onPlay: (Game) -> Unit,
    onMore: (Game) -> Unit,
    onFolder: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val gradient = Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainerLowest))
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(ApexCutPanel)
            .background(gradient)
            .border(BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)), ApexCutPanel),
    ) {
        // A small contour pattern drawn at the panel size, with no extra bitmap or animation.
        Canvas(Modifier.matchParentSize()) {
            repeat(11) { line ->
                val x = size.width * (0.55f + line * 0.044f)
                val path = Path()
                path.moveTo(x, size.height)
                path.lineTo(x + size.width * 0.24f, size.height * 0.18f)
                path.lineTo(x + size.width * 0.48f, size.height)
                drawPath(path, colors.primary.copy(alpha = 0.06f), style = Stroke(1.dp.toPx()))
            }
        }
        val coverSize = (maxWidth * 0.36f).coerceAtMost(170.dp)
        val showCover = maxWidth >= 300.dp
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game != null) {
                    val system = GameSystem.findById(game.systemId)
                    val label = if (game.lastPlayedAt == null) R.string.hub_first_pick else R.string.hub_last_played
                    Text(
                        stringResource(label) + "  ·  " + stringResource(system.shortTitleResId),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                    )
                }
                Text(
                    game?.displayName() ?: stringResource(R.string.hub_start),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (game == null) {
                    Text(stringResource(R.string.hub_folder_hint), style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        modifier = Modifier.weight(1f, fill = false),
                        shape = ApexCutChip,
                        onClick = { if (game == null) onFolder() else onPlay(game) },
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(if (game == null) Icons.Default.FolderOpen else Icons.Default.PlayArrow, null)
                        val label = if (game == null) R.string.hub_pick_folder else R.string.hub_play
                        Text(stringResource(label), Modifier.padding(start = 4.dp))
                    }
                    if (game != null) {
                        IconButton(onClick = { onMore(game) }) {
                            Icon(Icons.Default.MoreHoriz, stringResource(R.string.hub_more, game.displayName()))
                        }
                    }
                }
            }
            if (showCover) {
                if (game != null) {
                    ApexGameImage(
                        modifier = Modifier.width(coverSize),
                        game = game,
                        coverRatio = 0.78f,
                    )
                } else {
                    Icon(Icons.Default.SportsEsports, null, Modifier.size(coverSize), tint = colors.primary)
                }
            }
        }
    }
}

@Composable
internal fun SystemShortcuts(
    systems: List<MetaSystemInfo>,
    open: (MetaSystemID) -> Unit,
) {
    if (systems.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ApexSectionLabel(stringResource(R.string.title_systems))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 0.dp),
        ) {
            items(systems, key = { it.metaSystem.name }) { info ->
                Surface(
                    onClick = { open(info.metaSystem) },
                    shape = ApexCutCard,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(56.dp)
                                    .clip(ApexCutChip)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(info.metaSystem.imageResId),
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column {
                            Text(
                                stringResource(info.metaSystem.titleResId),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                stringResource(controllerLabelRes(info.metaSystem)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Text(
                                pluralStringResource(R.plurals.hub_count, info.count, info.count),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The controller style each system actually uses, shown on its home card. */
internal fun controllerLabelRes(system: MetaSystemID): Int =
    when (system) {
        MetaSystemID.NES -> R.string.controller_label_nes
        MetaSystemID.SNES -> R.string.controller_label_snes
        MetaSystemID.GENESIS -> R.string.controller_label_genesis
        MetaSystemID.GB -> R.string.controller_label_gb
        MetaSystemID.GBC -> R.string.controller_label_gbc
        MetaSystemID.GBA -> R.string.controller_label_gba
        MetaSystemID.N64 -> R.string.controller_label_n64
        MetaSystemID.SMS -> R.string.controller_label_sms
        MetaSystemID.PSP -> R.string.controller_label_psp
        MetaSystemID.GG -> R.string.controller_label_gg
        MetaSystemID.ATARI2600 -> R.string.controller_label_atari2600
        MetaSystemID.PSX -> R.string.controller_label_psx
        MetaSystemID.PS2_DISC -> R.string.controller_label_ps2_disc
        MetaSystemID.ARCADE -> R.string.controller_label_arcade
        MetaSystemID.ATARI7800 -> R.string.controller_label_atari7800
        MetaSystemID.LYNX -> R.string.controller_label_lynx
        MetaSystemID.PC_ENGINE -> R.string.controller_label_pce
        MetaSystemID.NGP -> R.string.controller_label_ngp
        MetaSystemID.WS -> R.string.controller_label_ws
        MetaSystemID.DOS -> R.string.controller_label_dos
        MetaSystemID.GAMECUBE -> R.string.controller_label_gamecube
        MetaSystemID.DREAMCAST -> R.string.controller_label_dreamcast
    }
