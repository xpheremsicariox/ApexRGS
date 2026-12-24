package com.swordfish.lemuroid.app.mobile.feature.games

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameListRow
import com.swordfish.lemuroid.lib.library.db.entity.Game

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesScreen(
    modifier: Modifier = Modifier,
    viewModel: GamesViewModel,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    val games = viewModel.games.collectAsLazyPagingItems()
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("library_layout", Context.MODE_PRIVATE) }
    var columns by remember { mutableIntStateOf(prefs.getInt("columns", 2).coerceIn(1, 3)) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val layouts =
                listOf(
                    1 to R.string.library_layout_list,
                    2 to R.string.library_layout_large,
                    3 to R.string.library_layout_compact,
                )
            layouts.forEach { (count, label) ->
                FilterChip(
                    selected = columns == count,
                    onClick = {
                        columns = count
                        prefs.edit().putInt("columns", count).apply()
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        if (games.loadState.refresh is LoadState.Loading && games.itemCount == 0) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (games.itemCount == 0) {
            LemuroidEmptyView()
        } else if (columns == 1) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(games.itemCount, key = { games.peek(it)?.id ?: "loading-$it" }) { index ->
                    val game = games[index] ?: return@items
                    LemuroidGameListRow(
                        modifier = Modifier.animateItemPlacement(),
                        game = game,
                        onClick = { onGameClick(game) },
                        onLongClick = { onGameLongClick(game) },
                        onFavoriteToggle = { onGameFavoriteToggle(game, it) },
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(games.itemCount, key = { games.peek(it)?.id ?: "loading-$it" }) { index ->
                    val game = games[index] ?: return@items
                    LemuroidGameCard(
                        game = game,
                        onClick = { onGameClick(game) },
                        onLongClick = { onGameLongClick(game) },
                    )
                }
            }
        }
    }
}
