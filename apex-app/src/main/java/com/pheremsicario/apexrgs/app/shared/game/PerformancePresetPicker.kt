package com.pheremsicario.apexrgs.app.shared.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.shared.settings.FirstLoadLogic
import com.pheremsicario.apexrgs.app.shared.settings.Ps2Graphics

/** One plain preset choice: a name and one line about the outcome. */
data class PerformancePresetOption(
    val key: String,
    val labelRes: Int,
    val descriptionRes: Int,
)

/**
 * The one simple preset picker used on the optimizing screen, the
 * per-game sheet and the in-game optimize dialog. Hardware detection
 * stays internal: Auto is just "recommended for this phone", with no
 * spec readout anywhere.
 */
object PerformancePresetOptions {
    val auto =
        PerformancePresetOption(
            Ps2Graphics.INHERIT,
            R.string.perf_preset_auto,
            R.string.perf_preset_auto_desc,
        )
    val speed =
        PerformancePresetOption("speed", R.string.perf_preset_speed, R.string.perf_preset_speed_desc)
    val balanced =
        PerformancePresetOption(
            "balanced",
            R.string.perf_preset_balanced,
            R.string.perf_preset_balanced_desc,
        )
    val quality =
        PerformancePresetOption(
            "quality",
            R.string.perf_preset_quality,
            R.string.perf_preset_quality_desc,
        )
    val battery =
        PerformancePresetOption(
            Ps2Graphics.BATTERY,
            R.string.perf_preset_battery,
            R.string.perf_preset_battery_desc,
        )
    val keepCurrent =
        PerformancePresetOption(
            FirstLoadLogic.KEEP_CURRENT,
            R.string.perf_preset_keep,
            R.string.perf_preset_keep_desc,
        )

    /** PS2 gets Battery too; other systems have no battery bundle. */
    fun forSystem(isPs2: Boolean): List<PerformancePresetOption> =
        if (isPs2) {
            listOf(auto, speed, balanced, quality, battery)
        } else {
            listOf(auto, speed, balanced, quality)
        }

    fun byKey(key: String): PerformancePresetOption? =
        listOf(auto, speed, balanced, quality, battery, keepCurrent).firstOrNull { it.key == key }
}

@Composable
fun PerformancePresetPicker(
    options: List<PerformancePresetOption>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
) {
    val textColor = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor =
        if (dark) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .selectable(
                            selected = selectedKey == option.key,
                            role = Role.RadioButton,
                            onClick = { onSelect(option.key) },
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(
                    selected = selectedKey == option.key,
                    onClick = null,
                    colors =
                        if (dark) {
                            RadioButtonDefaults.colors(
                                selectedColor = Color.White,
                                unselectedColor = Color.White.copy(alpha = 0.7f),
                            )
                        } else {
                            RadioButtonDefaults.colors()
                        },
                )
                Column {
                    Text(
                        stringResource(option.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                    Text(
                        stringResource(option.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                    )
                }
            }
        }
    }
}
