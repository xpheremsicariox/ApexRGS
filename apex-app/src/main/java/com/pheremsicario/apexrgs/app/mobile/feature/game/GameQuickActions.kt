package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.game.BaseGameScreenViewModel
import com.pheremsicario.apexrgs.app.utils.android.settings.booleanPreferenceState

@Composable
internal fun GameQuickActions(
    viewModel: BaseGameScreenViewModel,
    modifier: Modifier,
) {
    if (!booleanPreferenceState(R.string.pref_key_quick_actions, false).value) return

    var confirmLoad by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.displayCutoutPadding().padding(top = 8.dp),
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.65f),
        contentColor = Color.White,
    ) {
        // D-pad and face button presses should still go to the game when a pad is connected.
        val touchOnly = Modifier.focusProperties { canFocus = false }
        Row {
            if (viewModel.supportsQuickSave) {
                IconButton(modifier = touchOnly, onClick = viewModel::saveQuickSave) {
                    Icon(Icons.Default.Save, stringResource(R.string.quick_save))
                }
                IconButton(
                    modifier = touchOnly,
                    onClick = { confirmLoad = true },
                    enabled = viewModel.hasQuickSave.collectAsState().value,
                ) {
                    Icon(Icons.Default.Restore, stringResource(R.string.quick_load))
                }
            }
            if (viewModel.supportsFastForward) {
                val fast by viewModel.fastForward.collectAsState()
                IconToggleButton(
                    modifier = touchOnly,
                    checked = fast,
                    onCheckedChange = viewModel::setFastForward,
                ) {
                    Icon(
                        Icons.Default.FastForward,
                        stringResource(R.string.game_menu_fast_forward),
                        tint = if (fast) Color.Yellow else Color.White,
                    )
                }
            }
            IconButton(modifier = touchOnly, onClick = viewModel::openRailMenu) {
                Icon(Icons.Default.Menu, stringResource(R.string.game_menu_title))
            }
        }
    }
    if (confirmLoad) {
        AlertDialog(
            onDismissRequest = { confirmLoad = false },
            title = { Text(stringResource(R.string.quick_load)) },
            text = { Text(stringResource(R.string.quick_load_warning)) },
            dismissButton = {
                TextButton(onClick = { confirmLoad = false }) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLoad = false
                    viewModel.loadQuickSave()
                }) { Text(stringResource(R.string.game_menu_load)) }
            },
        )
    }
}
