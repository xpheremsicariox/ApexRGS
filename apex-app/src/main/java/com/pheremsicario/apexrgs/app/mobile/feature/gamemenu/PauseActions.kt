package com.pheremsicario.apexrgs.app.mobile.feature.gamemenu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.rememberInterfacePreference
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink

internal enum class PauseAction {
    SAVE,
    LOAD,
    AUDIO,
    SPEED,
    CONTROLS,
    OPTIONS,
    CHEATS,
    ;

    companion object {
        const val MAX_PINS = 3

        fun restore(
            saved: String,
            available: List<PauseAction>,
        ) = saved
            .split(",")
            .mapNotNull { name -> available.find { it.name == name } }
            .distinct()
            .take(MAX_PINS)
    }
}

internal data class ActionItem(
    val action: PauseAction,
    val label: Int,
    val icon: ImageVector,
)

internal fun pauseActions(
    states: Boolean,
    audioEnabled: Boolean,
    speedSupported: Boolean,
    fast: Boolean,
    options: Boolean,
    cheats: Boolean,
) = buildList {
    if (states) {
        add(ActionItem(PauseAction.SAVE, R.string.game_menu_save, Icons.Default.Save))
        add(ActionItem(PauseAction.LOAD, R.string.game_menu_load, Icons.Default.FolderOpen))
    }
    val audioLabel = if (audioEnabled) R.string.game_menu_mute_audio else R.string.pause_unmute
    val audioIcon = if (audioEnabled) Icons.Default.VolumeOff else Icons.Default.VolumeUp
    add(ActionItem(PauseAction.AUDIO, audioLabel, audioIcon))
    if (speedSupported) {
        val speedLabel = if (fast) R.string.pause_normal_speed else R.string.game_menu_fast_forward
        val speedIcon = if (fast) Icons.Default.PlayArrow else Icons.Default.FastForward
        add(ActionItem(PauseAction.SPEED, speedLabel, speedIcon))
    }
    add(ActionItem(PauseAction.CONTROLS, R.string.game_menu_edit_touch_controls, Icons.Default.SportsEsports))
    if (options) add(ActionItem(PauseAction.OPTIONS, R.string.game_menu_settings, Icons.Default.Tune))
    if (cheats) add(ActionItem(PauseAction.CHEATS, R.string.game_cheats, Icons.Default.Code))
}

@Composable
internal fun PauseActions(
    systemId: String,
    items: List<ActionItem>,
    runAction: (PauseAction) -> Unit,
) {
    val available = items.map { it.action }
    val defaults = available.take(PauseAction.MAX_PINS).joinToString(",") { it.name }
    val setting = rememberInterfacePreference("pause_pins_$systemId", defaults)
    val pinned = PauseAction.restore(setting.value, available)
    var editing by rememberSaveable { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.pause_pinned),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(onClick = { editing = !editing }) {
            Text(stringResource(if (editing) R.string.interface_done else R.string.pause_edit))
        }
    }
    if (editing) {
        Text(
            stringResource(R.string.pause_pin_hint),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        items.forEach { item ->
            val checked = item.action in pinned
            val enabled = checked || pinned.size < PauseAction.MAX_PINS
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(checked, enabled = enabled, role = Role.Checkbox) { add ->
                        val next = if (add) pinned + item.action else pinned - item.action
                        setting.set(next.joinToString(",") { it.name })
                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked, onCheckedChange = null, enabled = enabled)
                Text(stringResource(item.label))
            }
        }
        TextButton(onClick = { setting.set(defaults) }, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.interface_defaults))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pinned.forEach { action ->
                val item = items.first { it.action == action }
                Surface(
                    onClick = { runAction(action) },
                    shape = CutCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(item.icon, null, Modifier.size(25.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(item.label),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        items.filterNot { it.action in pinned }.forEach { item ->
            ApexSettingsMenuLink(
                title = { Text(stringResource(item.label)) },
                icon = { Icon(item.icon, null) },
                onClick = { runAction(item.action) },
            )
        }
    }
}
