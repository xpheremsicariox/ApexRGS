package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared angular look: black panels, a thin crimson border with a
 * faint static glow (one small shadow, no blur/animation), and
 * SMALL corner cuts only. Big cuts read as octagons on chips and
 * cards, which is exactly what this replaces.
 */
val ApexCutChip = CutCornerShape(6.dp)
val ApexCutCard = CutCornerShape(8.dp)
val ApexCutPanel = CutCornerShape(10.dp)

@Composable
fun Modifier.apexPanel(
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    glow: Boolean = false,
): Modifier {
    val primary = MaterialTheme.colorScheme.primary
    return this
        .then(
            if (glow) {
                Modifier.shadow(6.dp, ApexCutPanel, ambientColor = primary, spotColor = primary)
            } else {
                Modifier
            },
        ).clip(ApexCutPanel)
        .background(container)
        .border(1.dp, borderColor, ApexCutPanel)
}

/** Letterspaced section label with a short crimson tick, sample style. */
@Composable
fun ApexSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(width = 14.dp, height = 2.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/**
 * Segmented top tabs: one bordered strip, the selected segment is a
 * filled crimson-tinted angular cell with a crimson border. Every
 * segment is a real control wired by the caller.
 */
@Composable
fun ApexSegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(ApexCutCard)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant, ApexCutCard)
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(ApexCutChip)
                        .background(
                            if (selected) colors.primary.copy(alpha = 0.22f) else Color.Transparent,
                        ).then(
                            if (selected) {
                                Modifier.border(1.dp, colors.primary, ApexCutChip)
                            } else {
                                Modifier
                            },
                        ).clickable { onSelect(index) }
                        .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icons.getOrNull(index)?.let { icon ->
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (selected) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                    Box(Modifier.size(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Small-cut filter chip; selected is crimson filled like the sample. */
@Composable
fun ApexFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .height(34.dp)
                .clip(ApexCutChip)
                .background(if (selected) colors.primary else colors.surfaceContainerLow)
                .border(
                    1.dp,
                    if (selected) colors.primary else colors.outlineVariant,
                    ApexCutChip,
                ).clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Box(Modifier.size(5.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) colors.onPrimary else colors.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * Reference movement, Sith skin: a horizontally scrolling strip of
 * tab chips. The selected chip is crimson-filled and the strip
 * auto-scrolls it into view whenever selection moves (tap or
 * swipe). Chips never shrink or ellipsize to fit; the strip
 * scrolls instead, so labels stay big and readable.
 */
@Composable
fun ApexSwipeTabStrip(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
    changedTabs: Set<Int> = emptySet(),
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex, labels.size) {
        if (labels.isEmpty()) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.width
        // Land the selected chip a third in from the left edge so
        // the next tab peeks in, like the reference. LazyRow
        // clamps the offset at both ends on its own.
        listState.animateScrollToItem(
            selectedIndex.coerceIn(labels.indices),
            scrollOffset = if (viewport > 0) -viewport / 3 else 0,
        )
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(labels) { index, label ->
            val selected = index == selectedIndex
            Row(
                modifier =
                    Modifier
                        .height(44.dp)
                        .clip(ApexCutChip)
                        .background(
                            if (selected) colors.primary else colors.surfaceContainerLow,
                        ).border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant,
                            ApexCutChip,
                        ).clickable { onSelect(index) }
                        .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icons.getOrNull(index)?.let { icon ->
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (selected) colors.onPrimary else colors.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Box(Modifier.size(6.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colors.onPrimary else colors.onSurface,
                    maxLines = 1,
                )
                if (index in changedTabs) {
                    Box(
                        Modifier
                            .padding(start = 7.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.onPrimary else colors.primary),
                    )
                }
            }
        }
    }
}

/**
 * Page-by-page tab content: swipe or tap moves whole pages across.
 * Pages are clipped to the pager viewport and there is no alpha or
 * crossfade anywhere, so text can never overlap or ghost
 * mid-transition; the incoming page simply slides in beside the
 * outgoing one. One neighbour page is pre-composed so the slide
 * starts instantly on a 4GB/720p phone; lazy page content still
 * only composes its visible rows.
 */
@Composable
fun ApexTabPager(
    state: PagerState,
    modifier: Modifier = Modifier,
    userScrollEnabled: Boolean = true,
    pageContent: @Composable (Int) -> Unit,
) {
    HorizontalPager(
        state = state,
        modifier = modifier.clip(ApexCutPanel),
        beyondViewportPageCount = 1,
        userScrollEnabled = userScrollEnabled,
    ) { page ->
        Box(
            Modifier
                .fillMaxWidth()
                .clip(ApexCutPanel),
        ) {
            pageContent(page)
        }
    }
}
