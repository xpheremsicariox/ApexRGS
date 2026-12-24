package com.swordfish.lemuroid.app.mobile.feature.game

/**
 * Pure dp layout math for the rail menu, unit-tested at phone sizes
 * (800x360 / 711x320 / 640x360 landscape, 360x800 / 320x640
 * portrait) so panel + rail + header + chips + save slots are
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
)

object ApexMenuLayoutMath {
    fun compute(
        availableWidthDp: Float,
        availableHeightDp: Float,
    ): ApexMenuLayout {
        val landscape = availableWidthDp > availableHeightDp
        val railWidth = 56f
        val gap = 6f
        val panelWidth =
            if (landscape) {
                minOf(availableWidthDp * 0.52f, 560f)
            } else {
                minOf(availableWidthDp - railWidth - gap, 560f)
            }.coerceAtLeast(200f)
        val short = availableHeightDp < 330f
        val headerCover = if (short) 32f else 36f
        val headerHeight = if (short) 40f else 44f
        // Panel column: 8 top pad + header + 6 gap + scroll + 8 bottom.
        val contentViewport = availableHeightDp - 8f - headerHeight - 6f - 8f
        val railItem = if (short) 42f else 48f
        val railHeight = railItem * 5f + 6f * 4f + 12f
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
        )
    }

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
