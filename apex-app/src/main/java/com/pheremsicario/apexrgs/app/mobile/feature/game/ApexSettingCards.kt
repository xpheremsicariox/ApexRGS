package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pheremsicario.apexrgs.R

/**
 * Shared Apex setting cards: black armored surfaces with crimson accents, one angular card per
 * setting with a title, a short plain explanation and its control.
 * Crimson is the accent: selection, glow edges, changed dot. Every component here is a real control;
 * callers pass live state and write the same keys a launch reads.
 */
internal object ApexSettingColors {
    val panel = Color(0xFF0A0507)
    val rail = Color(0xFF050203)
    val card = Color(0xFF171014)
    val chip = Color(0xFF241318)
    val accent = Color(0xFFE1062C)
    val secondary = Color(0xFFC9B8BC)
    val divider = Color(0xFF7A1E2E)
    val red = Color(0xFFFF2A44)
    val text = Color.White
}

/** Small red dot marking a value changed from its default. */
@Composable
internal fun ApexChangedDot(changed: Boolean) {
    if (!changed) return
    val description = stringResource(R.string.apex_changed_from_default)
    Box(
        modifier =
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(ApexSettingColors.red)
                .semantics { contentDescription = description },
    )
}

/** Pill naming what a setting applies to, e.g. this game or all games. */
@Composable
internal fun ApexScopeLabel(
    text: String,
    changed: Boolean = false,
) {
    Row(
        modifier =
            Modifier
                .clip(CutCornerShape(6.dp))
                .background(ApexSettingColors.chip)
                .border(1.dp, ApexSettingColors.divider, CutCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ApexChangedDot(changed)
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = ApexSettingColors.secondary,
        )
    }
}

/** Title plus short explanation, with scope pill and changed dot. */
@Composable
private fun ApexSettingHeader(
    title: String,
    description: String?,
    scope: String?,
    changed: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApexSettingColors.text,
                )
                ApexChangedDot(changed)
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexSettingColors.secondary,
                )
            }
        }
        if (!scope.isNullOrBlank()) {
            ApexScopeLabel(scope)
        }
    }
}

/** One angular card per setting. */
@Composable
internal fun ApexSettingCard(
    title: String,
    description: String? = null,
    scope: String? = null,
    changed: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(ApexSettingColors.card)
                .border(1.dp, ApexSettingColors.divider, CutCornerShape(8.dp))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ApexSettingHeader(title, description, scope, changed)
        content()
    }
}

/** Card with a toggle; the whole card flips it. */
@Composable
internal fun ApexToggleRow(
    title: String,
    description: String? = null,
    scope: String? = null,
    changed: Boolean = false,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(ApexSettingColors.card)
                .border(1.dp, ApexSettingColors.divider, CutCornerShape(8.dp))
                .toggleable(value = checked, role = Role.Switch) { onCheckedChange(it) }
                .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            ApexSettingHeader(title, description, scope, changed)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ApexSettingColors.accent,
                    uncheckedThumbColor = ApexSettingColors.secondary,
                    uncheckedTrackColor = ApexSettingColors.chip,
                    uncheckedBorderColor = ApexSettingColors.divider,
                ),
        )
    }
}

/** One selectable chip. Selected is crimson. */
@Composable
internal fun ApexChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color.White else ApexSettingColors.secondary,
        modifier =
            Modifier
                .clip(CutCornerShape(6.dp))
                .background(if (selected) ApexSettingColors.accent else ApexSettingColors.chip)
                .border(
                    1.dp,
                    if (selected) ApexSettingColors.accent else ApexSettingColors.divider,
                    CutCornerShape(6.dp),
                ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Card whose control is a wrapping row of single-select chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ApexChipRow(
    title: String,
    description: String? = null,
    scope: String? = null,
    changed: Boolean = false,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    ApexSettingCard(title, description, scope, changed) {
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { index, label ->
                ApexChip(label, selected = index == selectedIndex) { onSelect(index) }
            }
        }
    }
}

/** Top tab chips switching real sections of a settings screen. */
@Composable
internal fun ApexTabChips(
    tabs: List<String>,
    selectedIndex: Int,
    changedTabs: Set<Int> = emptySet(),
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(ApexSettingColors.rail)
                .border(1.dp, ApexSettingColors.divider, CutCornerShape(8.dp))
                .padding(4.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(CutCornerShape(6.dp))
                        .background(if (selected) ApexSettingColors.accent.copy(alpha = 0.24f) else Color.Transparent)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    1.dp,
                                    ApexSettingColors.accent,
                                    CutCornerShape(6.dp),
                                )
                            } else {
                                Modifier
                            },
                        ).selectable(selected = selected, role = Role.Tab) { onSelect(index) }
                        .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) Color.White else ApexSettingColors.secondary,
                )
                if (index in changedTabs) {
                    Box(
                        modifier =
                            Modifier
                                .padding(start = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ApexSettingColors.red),
                    )
                }
            }
        }
    }
}

/** Card whose control is a drag slider with its current value shown. */
@Composable
internal fun ApexSliderRow(
    title: String,
    description: String? = null,
    scope: String? = null,
    changed: Boolean = false,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
) {
    ApexSettingCard(title, description, scope, changed) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                modifier = Modifier.weight(1f),
                colors =
                    SliderDefaults.colors(
                        thumbColor = ApexSettingColors.accent,
                        activeTrackColor = ApexSettingColors.accent,
                        inactiveTrackColor = ApexSettingColors.chip,
                    ),
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = ApexSettingColors.text,
                modifier =
                    Modifier
                        .clip(CutCornerShape(8.dp))
                        .background(ApexSettingColors.chip)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/** Chevron drawn in Apex colors; points right closed, down open. */
@Composable
private fun ApexChevron(expanded: Boolean) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 2.2.dp.toPx()
        val w = size.width
        val h = size.height
        val points =
            if (expanded) {
                listOf(Offset(w * 0.2f, h * 0.35f), Offset(w * 0.5f, h * 0.65f), Offset(w * 0.8f, h * 0.35f))
            } else {
                listOf(Offset(w * 0.35f, h * 0.2f), Offset(w * 0.65f, h * 0.5f), Offset(w * 0.35f, h * 0.8f))
            }
        drawLine(ApexSettingColors.secondary, points[0], points[1], stroke, StrokeCap.Round)
        drawLine(ApexSettingColors.secondary, points[1], points[2], stroke, StrokeCap.Round)
    }
}

/**
 * Grouped row (e.g. Advanced) that expands its real settings inline.
 * The header row is the toggle; expanded content renders below it.
 */
@Composable
internal fun ApexChevronGroupRow(
    title: String,
    description: String? = null,
    scope: String? = null,
    changed: Boolean = false,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(ApexSettingColors.card)
                .border(1.dp, ApexSettingColors.divider, CutCornerShape(8.dp)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ApexSettingHeader(title, description, scope, changed)
            }
            ApexChevron(expanded)
        }
        if (expanded) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ApexSettingColors.divider),
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content()
            }
        }
    }
}

/**
 * One plain-outcome choice as its own card, e.g. a performance
 * preset. Selected gets the crimson edge and filled marker.
 */
@Composable
internal fun ApexChoiceCard(
    title: String,
    description: String,
    selected: Boolean,
    changed: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(8.dp))
                .background(if (selected) ApexSettingColors.chip else ApexSettingColors.card)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) ApexSettingColors.accent else ApexSettingColors.divider,
                    CutCornerShape(6.dp),
                ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(
                        2.dp,
                        if (selected) ApexSettingColors.accent else ApexSettingColors.secondary,
                        CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier =
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(ApexSettingColors.accent),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ApexSettingColors.text,
                )
                ApexChangedDot(changed)
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = ApexSettingColors.secondary,
            )
        }
    }
}

/** Moving bar for real loading work, crimson on black. */
@Composable
internal fun ApexMovingBar(modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        modifier =
            modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CutCornerShape(8.dp)),
        color = ApexSettingColors.accent,
        trackColor = ApexSettingColors.chip,
    )
}
