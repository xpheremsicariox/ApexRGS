package com.pheremsicario.apexrgs.app.mobile.feature.home

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.Accent
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.rememberAccent
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.resolveAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomizeHome(
    layout: HomeLayout,
    update: (HomeLayout) -> Unit,
    close: () -> Unit,
) {
    val accent = rememberAccent()
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier =
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.interface_customize), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.interface_accent), color = MaterialTheme.colorScheme.primary)
            AccentPicker(resolveAccent(accent.value).name, accent::set)
            HomeSwitch(R.string.interface_compact, layout.compact) { update(layout.copy(compact = it)) }
            HomeSwitch(R.string.interface_header, layout.showHeader) { update(layout.copy(showHeader = it)) }
            HomeSwitch(R.string.interface_featured, layout.showFeatured) { update(layout.copy(showFeatured = it)) }
            Text(stringResource(R.string.interface_sections), color = MaterialTheme.colorScheme.primary)
            layout.order.forEachIndexed { index, section ->
                val label = stringResource(section.label)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    IconButton(
                        onClick = { update(layout.move(section, -1)) },
                        enabled = index > 0,
                    ) {
                        Icon(Icons.Default.ArrowUpward, stringResource(R.string.interface_move_up, label))
                    }
                    IconButton(
                        onClick = { update(layout.move(section, 1)) },
                        enabled = index < layout.order.lastIndex,
                    ) {
                        Icon(Icons.Default.ArrowDownward, stringResource(R.string.interface_move_down, label))
                    }
                    Switch(
                        modifier = Modifier.semantics { contentDescription = label },
                        checked = section !in layout.hidden,
                        onCheckedChange = { update(layout.toggle(section)) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    update(HomeLayout())
                    accent.set(Accent.APEX.name)
                }) { Text(stringResource(R.string.interface_defaults)) }
                Button(onClick = close) { Text(stringResource(R.string.interface_done)) }
            }
        }
    }
}

@Composable
private fun HomeSwitch(
    label: Int,
    checked: Boolean,
    update: (Boolean) -> Unit,
) {
    val title = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(
            modifier = Modifier.semantics { contentDescription = title },
            checked = checked,
            onCheckedChange = update,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(
    selected: String,
    choose: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Accent.values().forEach { accent ->
            val system = accent == Accent.SYSTEM
            if (system && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@forEach
            val label = stringResource(accent.label)
            val active = accent.name == selected
            Box(
                Modifier
                    .size(48.dp)
                    .selectable(active, role = Role.RadioButton) { choose(accent.name) }
                    .semantics { contentDescription = label }
                    .padding(5.dp)
                    .background(if (system) MaterialTheme.colorScheme.primaryContainer else accent.color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (active) {
                    val tint = if (system) MaterialTheme.colorScheme.onPrimaryContainer else Color.Black
                    Icon(Icons.Default.Check, null, tint = tint)
                } else if (system) {
                    Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}
