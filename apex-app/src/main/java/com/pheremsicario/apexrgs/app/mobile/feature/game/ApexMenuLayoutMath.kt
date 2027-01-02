package com.pheremsicario.apexrgs.app.mobile.feature.game

/**
 * Pure dp layout math for the in-game menu, unit-tested at phone
 * sizes (800x360 / 711x320 / 640x360 landscape, 360x800 / 320x640
 * portrait) so panel + header + top tabs + chips + save slots are
 * provably inside the available safe area instead of eyeballed.
 * [availableWidthDp]/[availableHeightDp] are what remains after
 * safe-drawing insets and the outer 6dp padding.
 */
data class ApexMenuLayout(
    val panelWidthDp: Float,
    val railWidthDp: Float,
    val gapDp: Float,
    val totalWidthDp: Float,
    val headerCoverDp: Float,
    val headerHeightDp: Float,
    val contentViewportDp: Float,
    val railItemDp: Float,
    val railHeightDp: Float,
    val panelContentDp: Float,
    val cardContentDp: Float,
    val chipMaxDp: Float,
    val slotChipDp: Float,
    val landscape: Boolean,
    val tabHeightDp: Float = 40f,
)

object ApexMenuLayoutMath {
    /** Relative position keeps the bar reachable after rotating or minimizing. */
    fun dragToolbar(
        fraction: Float,
        deltaPx: Float,
        travelPx: Int,
    ): Float {
        if (travelPx <= 0) return 0f
        return (fraction + deltaPx / travelPx).coerceIn(0f, 1f)
    }

    fun compute(
        availableWidthDp: Float,
        availableHeightDp: Float,
    ): ApexMenuLayout {
        val landscape = availableWidthDp > availableHeightDp
        // No side rail: tabs run across the top of the panel, so
        // portrait gets the full width and landscape a wide panel.
        val railWidth = 0f
        val gap = 0f
        val panelWidth =
            if (landscape) {
                minOf(availableWidthDp * 0.72f, 680f)
            } else {
                minOf(availableWidthDp, 560f)
            }.coerceAtLeast(200f)
        val short = availableHeightDp < 330f
        val headerCover = if (short) 32f else 36f
        val headerHeight = if (short) 40f else 44f
        val tabHeight = if (short) 36f else 42f
        // Panel column: 8 top pad + header + 6 gap + tabs + 6 gap
        // + scroll + 8 bottom.
        val contentViewport =
            availableHeightDp - 8f - headerHeight - 6f - tabHeight - 6f - 8f
        val railItem = 0f
        val railHeight = 0f
        val panelContent = panelWidth - 20f
        val cardContent = panelContent - 20f
        val slotChip = minOf(40f, (cardContent - 24f) / 7f).coerceAtLeast(22f)
        return ApexMenuLayout(
            panelWidthDp = panelWidth,
            railWidthDp = railWidth,
            gapDp = gap,
            totalWidthDp = panelWidth + railWidth + gap,
            headerCoverDp = headerCover,
            headerHeightDp = headerHeight,
            contentViewportDp = contentViewport,
            railItemDp = railItem,
            railHeightDp = railHeight,
            panelContentDp = panelContent,
            cardContentDp = cardContent,
            chipMaxDp = cardContent,
            slotChipDp = slotChip,
            landscape = landscape,
            tabHeightDp = tabHeight,
        )
    }

    /**
     * Scroll progress 0..1 for the slim scrollbar thumb, from the
     * first visible item and its pixel offset. Pure so the thumb
     * position and drag target are unit-tested, not eyeballed.
     */
    fun scrollProgress(
        firstVisibleIndex: Int,
        firstVisibleOffsetPx: Int,
        firstVisibleSizePx: Int,
        totalCount: Int,
    ): Float {
        if (totalCount <= 1) return 0f
        val within =
            if (firstVisibleSizePx > 0) {
                (firstVisibleOffsetPx.toFloat() / firstVisibleSizePx).coerceIn(0f, 1f)
            } else {
                0f
            }
        return ((firstVisibleIndex + within) / (totalCount - 1)).coerceIn(0f, 1f)
    }

    /** Item index a scrollbar drag/tap at [fraction] of the track targets. */
    fun scrollTargetIndex(
        fraction: Float,
        totalCount: Int,
    ): Int {
        if (totalCount <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * (totalCount - 1))
            .toInt()
            .coerceIn(0, totalCount - 1)
    }

    /**
     * True when the last item's bottom is inside the viewport: the
     * More pill must hide there (Mike saw it still showing over the
     * final Presets section) and offer Top instead, so scrolling
     * back up never depends on a hard reverse fling.
     */
    fun isAtBottom(
        lastVisibleIndex: Int,
        lastVisibleBottomPx: Int,
        viewportEndPx: Int,
        totalCount: Int,
    ): Boolean =
        totalCount > 0 &&
            lastVisibleIndex >= totalCount - 1 &&
            lastVisibleBottomPx <= viewportEndPx + 2

    /**
     * Item index the "More" pill scrolls to: one page down from the
     * first visible item, keeping one item of overlap for context,
     * clamped to the last item. The pill used to be a dead indicator
     * overlapping row text; now it is a real page-down button.
     */
    fun moreScrollTarget(
        firstVisibleIndex: Int,
        visibleCount: Int,
        totalCount: Int,
    ): Int {
        if (totalCount <= 0) return 0
        val page = (visibleCount - 1).coerceAtLeast(1)
        return (firstVisibleIndex + page).coerceIn(0, totalCount - 1)
    }
}
