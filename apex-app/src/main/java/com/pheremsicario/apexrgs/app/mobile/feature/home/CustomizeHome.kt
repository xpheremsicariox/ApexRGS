package com.pheremsicario.apexrgs.app.mobile.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R

/**
 * Only real home choices: brand header and the Systems row.
 * Accent colors, compact covers, featured hero, and section
 * reordering were removed with the sample library layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomizeHome(
    layout: HomeLayout,
    update: (HomeLayout) -> Unit,
    close: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = CutCornerShape(topStart = 12.dp, topEnd = 12.dp),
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
            HomeSwitch(R.string.interface_header, layout.showHeader) {
                update(layout.copy(showHeader = it))
            }
            HomeSwitch(R.string.title_systems, HomeSection.SYSTEMS !in layout.hidden) {
                update(layout.toggle(HomeSection.SYSTEMS))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { update(HomeLayout()) }) {
                    Text(stringResource(R.string.interface_defaults))
                }
                Button(onClick = close, shape = CutCornerShape(6.dp)) {
                    Text(stringResource(R.string.interface_done))
                }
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
