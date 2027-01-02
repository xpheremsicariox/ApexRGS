package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

/**
 * Library card, sample layout: landscape cover art with a crimson
 * play badge on its corner, title under it, then a system chip row.
 * Tap plays, long-press / dots open game actions.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ApexGameCard(
    modifier: Modifier = Modifier,
    game: Game,
    onClick: () -> Unit = { },
    onLongClick: () -> Unit = { },
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .apexPanel(container = colors.surfaceContainerLow)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            ApexGameImage(game = game)
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(30.dp)
                        .clip(ApexCutChip)
                        .background(colors.primary.copy(alpha = 0.92f))
                        .border(1.dp, colors.primary, ApexCutChip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.hub_play),
                    tint = colors.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (game.isFavorite) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = stringResource(R.string.favorites),
                    tint = colors.primary,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp),
                )
            }
        }
        Text(
            text = game.displayName(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        ) {
            val system = GameSystem.findByIdOrNull(game.systemId)
            if (system != null) {
                Text(
                    text = stringResource(system.shortTitleResId),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .clip(ApexCutChip)
                            .border(1.dp, colors.outlineVariant, ApexCutChip)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            Box(Modifier.weight(1f))
            IconButton(onClick = onLongClick, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Default.MoreHoriz,
                    stringResource(R.string.hub_more, game.displayName()),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
