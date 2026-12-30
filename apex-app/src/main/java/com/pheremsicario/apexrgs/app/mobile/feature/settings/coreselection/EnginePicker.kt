package com.pheremsicario.apexrgs.app.mobile.feature.settings.coreselection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.utils.android.settings.ApexSettingsMenuLink
import com.pheremsicario.apexrgs.lib.library.CoreID
import com.pheremsicario.apexrgs.lib.library.SystemID

@Composable
internal fun EngineSettingsRows(
    viewModel: CoresSelectionViewModel,
    onPick: (SystemID) -> Unit,
) {
    val cores by viewModel.selectedCores.collectAsState(emptyList())
    val busy by viewModel.indexingInProgress.collectAsState(true)
    cores.forEach { (system, current) ->
        ApexSettingsMenuLink(
            title = { Text(stringResource(R.string.engine_for_system, stringResource(system.titleResId))) },
            subtitle = { Text(current.coreID.coreDisplayName) },
            enabled = !busy,
            onClick = { onPick(system.id) },
        )
    }
}

@Composable
internal fun EnginePickerDialog(
    viewModel: CoresSelectionViewModel,
    systemId: SystemID,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val cores by viewModel.selectedCores.collectAsState(emptyList())
    val busy by viewModel.indexingInProgress.collectAsState(true)
    val (system, current) = cores.firstOrNull { it.system.id == systemId } ?: return
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.engine_for_system, stringResource(system.titleResId))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.apexrgs_engine_selection_help),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column(Modifier.selectableGroup()) {
                    system.systemCoreConfigs.forEach { config ->
                        val selected = current.coreID == config.coreID
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .selectable(
                                        selected = selected,
                                        enabled = !busy,
                                        role = Role.RadioButton,
                                        onClick = {
                                            if (!selected) viewModel.changeCore(system, config, context)
                                            dismiss()
                                        },
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null, enabled = !busy)
                            val name = config.coreID.coreDisplayName
                            Text(
                                if (config.coreID == CoreID.MELONDS) {
                                    stringResource(R.string.engine_recommended, name)
                                } else {
                                    name
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
