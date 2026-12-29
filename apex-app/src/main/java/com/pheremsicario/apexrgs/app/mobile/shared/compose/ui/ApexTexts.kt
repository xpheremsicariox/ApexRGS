package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.app.utils.games.GameUtils
import com.pheremsicario.apexrgs.lib.core.Ps2Extras
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.preferences.SharedPreferencesHelper

@Composable
fun ApexGameTexts(
    modifier: Modifier = Modifier,
    game: Game,
) {
    val context = LocalContext.current
    val subtitle = remember(game) { mutableStateOf(GameUtils.getGameSubtitle(context, game)) }
    if (game.systemId == "ps2_disc") {
        DisposableEffect(game) {
            val preferences = SharedPreferencesHelper.getSharedPreferences(context)
            val rating = Ps2Extras.ratingKey(game.fileUri)
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == rating) subtitle.value = GameUtils.getGameSubtitle(context, game)
                }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }
    }

    ApexTexts(modifier, game.displayName(), subtitle.value)
}

@Composable
fun ApexTexts(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = modifier.padding(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
