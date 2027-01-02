package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.pheremsicario.apexrgs.app.shared.covers.CoverUtils
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

@Composable
fun ApexGameImage(
    modifier: Modifier = Modifier,
    game: Game,
    coverRatio: Float = 1.45f,
) {
    val fallbackDrawable =
        remember(game) {
            CoverUtils.getFallbackDrawable(game)
        }

    val fallbackPainter = rememberDrawablePainter(drawable = fallbackDrawable)

    AsyncImage(
        model = remember(game.customCoverUri, game.coverFrontUrl) { game.displayCoverUrl() },
        contentDescription = game.displayName(),
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(coverRatio)
                .clip(ApexCutCard)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ApexCutCard)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        fallback = fallbackPainter,
        error = fallbackPainter,
        placeholder = fallbackPainter,
        contentScale = ContentScale.Crop,
    )
}
