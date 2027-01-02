package com.pheremsicario.apexrgs.app.shared.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.viewmodel.GameViewModelRetroGameView

@Composable
fun BaseGameScreen(
    viewModel: BaseGameScreenViewModel,
    gameScreen: @Composable (BaseGameScreenViewModel) -> Unit,
) {
    val gameState =
        viewModel
            .getGameState()
            .collectAsState(GameViewModelRetroGameView.GameState.Uninitialized)
            .value

    val isGameReady =
        gameState is GameViewModelRetroGameView.GameState.Loaded ||
            gameState is GameViewModelRetroGameView.GameState.Ready

    if (isGameReady) {
        gameScreen(viewModel)
    } else {
        val loading = gameState as? GameViewModelRetroGameView.GameState.Loading
        val firstLoad = loading?.firstLoad
        val coverUrl = firstLoad?.coverUrl ?: loading?.coverUrl
        Box(modifier = Modifier.fillMaxSize()) {
            // The game itself, shown while it loads: cover art
            // behind a dark scrim, never a bare black wall.
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.45f,
                )
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
            )
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                        .clip(CutCornerShape(10.dp))
                        .background(Color(0xE60A0507))
                        .border(1.dp, Color(0xFFE1062C), CutCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.apexrgs_brand),
                    style = MaterialTheme.typography.titleMedium,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    color = Color(0xFFE1062C),
                )
                if (firstLoad != null) {
                    // First launch (or material preset/hardware
                    // change): title, moving bar, short ticker,
                    // preset chips + Start.
                    Text(
                        text = firstLoad.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = firstLoad.heading,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    if (firstLoad.loading) {
                        // Core load has no honest fraction; the bar
                        // keeps moving instead of parking at 75%.
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFE1062C),
                            trackColor = Color(0xFF241318),
                        )
                    } else {
                        val animatedProgress by animateFloatAsState(
                            targetValue = firstLoad.progress,
                            label = "firstLoadProgress",
                        )
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFE1062C),
                            trackColor = Color(0xFF241318),
                        )
                    }
                    Text(
                        text = firstLoad.step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                    if (firstLoad.awaitingChoice) {
                        firstLoad.reason?.let { reason ->
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                        var selected by remember(firstLoad.title, firstLoad.defaultChoice) {
                            mutableStateOf(firstLoad.defaultChoice)
                        }
                        PerformancePresetPicker(
                            options =
                                firstLoad.choices.mapNotNull {
                                    PerformancePresetOptions.byKey(it.key)
                                },
                            selectedKey = selected,
                            onSelect = { selected = it },
                            dark = true,
                        )
                        Button(
                            shape = CutCornerShape(6.dp),
                            onClick = {
                                selected?.let { viewModel.confirmFirstLoadChoice(it) }
                            },
                            enabled = selected != null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.first_load_start))
                        }
                    }
                    // Short ticker: at most six plain lines.
                    Column(
                        modifier = Modifier.heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        firstLoad.changes.takeLast(6).forEach { change ->
                            Text(
                                text = change,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 2,
                            )
                        }
                    }
                } else {
                    loading?.title?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFFE1062C),
                        trackColor = Color(0xFF241318),
                    )
                    val message = loading?.message
                    AnimatedVisibility(message != null) {
                        Text(
                            text = message!!,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}
