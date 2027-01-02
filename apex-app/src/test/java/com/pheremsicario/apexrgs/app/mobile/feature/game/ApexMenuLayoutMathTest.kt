package com.pheremsicario.apexrgs.app.mobile.feature.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Menu fit proof at phone sizes: panel + rail + header + chips +
 * save slots inside the available safe area (screen minus 6dp outer
 * padding; safe-drawing insets only shrink the available box, which
 * the math takes as input). Mike's phone class is 800x360dp
 * landscape / 360x800dp portrait; shorter and narrower variants
 * cover gesture-bar insets and enlarged display sizes.
 */
class ApexMenuLayoutMathTest {
    private val screens =
        listOf(
            800f to 360f,
            711f to 320f,
            640f to 360f,
            360f to 800f,
            320f to 640f,
        )

    @Test
    fun toolbarDragsBothWaysAndStopsAtTheSafeEdges() {
        val down = ApexMenuLayoutMath.dragToolbar(0f, 150f, 300)
        assertEquals(0.5f, down, 0.001f)
        assertEquals(0.25f, ApexMenuLayoutMath.dragToolbar(down, -75f, 300), 0.001f)
        assertEquals(1f, ApexMenuLayoutMath.dragToolbar(down, 900f, 300), 0.001f)
        assertEquals(0f, ApexMenuLayoutMath.dragToolbar(down, -900f, 300), 0.001f)
        assertEquals(0f, ApexMenuLayoutMath.dragToolbar(down, 10f, 0), 0.001f)
    }

    @Test
    fun panelFitsAvailableWidthWithTabsAcross() {
        for ((width, height) in screens) {
            val availableWidth = width - 12f
            val availableHeight = height - 12f
            val layout = ApexMenuLayoutMath.compute(availableWidth, availableHeight)
            assertTrue(
                "total ${layout.totalWidthDp} > available $availableWidth at ${width}x$height",
                layout.totalWidthDp <= availableWidth + 0.01f,
            )
            assertTrue(
                "rail ${layout.railHeightDp} > available $availableHeight at ${width}x$height",
                layout.railHeightDp <= availableHeight + 0.01f,
            )
            assertTrue("panel too narrow at ${width}x$height", layout.panelWidthDp >= 220f)
        }
    }

    @Test
    fun headerAndContentViewportFitHeight() {
        for ((width, height) in screens) {
            val availableHeight = height - 12f
            val layout = ApexMenuLayoutMath.compute(width - 12f, availableHeight)
            assertTrue(
                "header+viewport overflow at ${width}x$height",
                8f + layout.headerHeightDp + 6f + layout.tabHeightDp + 6f +
                    layout.contentViewportDp + 8f <=
                    availableHeight + 0.01f,
            )
            // Enough scroll viewport to show several dense rows even
            // on the shortest landscape screen.
            assertTrue(
                "viewport ${layout.contentViewportDp} too short at ${width}x$height",
                layout.contentViewportDp >= 200f,
            )
            assertTrue(
                "cover ${layout.headerCoverDp} exceeds header at ${width}x$height",
                layout.headerCoverDp <= layout.headerHeightDp,
            )
        }
    }

    @Test
    fun chipsAndSaveSlotsFitCardWidth() {
        for ((width, height) in screens) {
            val layout = ApexMenuLayoutMath.compute(width - 12f, height - 12f)
            assertTrue(
                "chip max ${layout.chipMaxDp} > card ${layout.cardContentDp}",
                layout.chipMaxDp <= layout.cardContentDp + 0.01f,
            )
            val slotsTotal = layout.slotChipDp * 7f + 24f
            assertTrue(
                "save slots $slotsTotal > card ${layout.cardContentDp} at ${width}x$height",
                slotsTotal <= layout.cardContentDp + 0.01f,
            )
            assertTrue(
                "slot chip ${layout.slotChipDp} too small to tap at ${width}x$height",
                layout.slotChipDp >= 24f,
            )
            // Header: cover + gap + minimum title column + Done fits
            // the panel content width (title ellipsizes above that).
            val headerFixed = layout.headerCoverDp + 8f + 72f + 8f + 62f
            assertTrue(
                "header fixed $headerFixed > panel content ${layout.panelContentDp}",
                headerFixed <= layout.panelContentDp + 0.01f,
            )
        }
    }

    @Test
    fun scrollbarProgressTargetAndBottomDetection() {
        // Top, middle, bottom progress for the scrollbar thumb.
        assertEquals(0f, ApexMenuLayoutMath.scrollProgress(0, 0, 200, 11), 0.001f)
        assertEquals(0.5f, ApexMenuLayoutMath.scrollProgress(5, 0, 200, 11), 0.001f)
        assertEquals(1f, ApexMenuLayoutMath.scrollProgress(10, 0, 200, 11), 0.001f)
        assertEquals(0.55f, ApexMenuLayoutMath.scrollProgress(5, 100, 200, 11), 0.001f)
        assertEquals(0f, ApexMenuLayoutMath.scrollProgress(0, 0, 0, 1), 0.001f)
        // Dragging the thumb to the track ends targets first/last item:
        // scrolling back up never needs a reverse fling.
        assertEquals(0, ApexMenuLayoutMath.scrollTargetIndex(0f, 11))
        assertEquals(10, ApexMenuLayoutMath.scrollTargetIndex(1f, 11))
        assertEquals(5, ApexMenuLayoutMath.scrollTargetIndex(0.5f, 11))
        assertEquals(0, ApexMenuLayoutMath.scrollTargetIndex(0.5f, 0))
        // More pill hides only when the last item bottom is visible.
        assertTrue(ApexMenuLayoutMath.isAtBottom(10, 700, 720, 11))
        assertTrue(!ApexMenuLayoutMath.isAtBottom(10, 900, 720, 11))
        assertTrue(!ApexMenuLayoutMath.isAtBottom(9, 700, 720, 11))
        assertTrue(!ApexMenuLayoutMath.isAtBottom(-1, 0, 720, 0))
    }

    @Test
    fun moreButtonPagesDownWithOverlapAndClamps() {
        // 76-option Fixes tab, 5 items visible: page to item 4.
        assertEquals(4, ApexMenuLayoutMath.moreScrollTarget(0, 5, 76))
        assertEquals(8, ApexMenuLayoutMath.moreScrollTarget(4, 5, 76))
        // Near the end clamps to the last item, never past it.
        assertEquals(75, ApexMenuLayoutMath.moreScrollTarget(73, 5, 76))
        assertEquals(75, ApexMenuLayoutMath.moreScrollTarget(75, 5, 76))
        // Degenerate cases stay put.
        assertEquals(0, ApexMenuLayoutMath.moreScrollTarget(0, 5, 0))
        assertEquals(3, ApexMenuLayoutMath.moreScrollTarget(2, 1, 10))
        assertEquals(2, ApexMenuLayoutMath.moreScrollTarget(0, 10, 3))
    }
}
