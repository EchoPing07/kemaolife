package com.github.echoping07.kemaolife.ui

import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.BottomBarStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockedNavBarMetricsTest {

    @Test
    fun contentHeightMatchesLabelVisibility() {
        assertEquals(64.dp, DockedNavBarMetrics.contentHeight(showLabels = true))
        assertEquals(56.dp, DockedNavBarMetrics.contentHeight(showLabels = false))
        assertTrue(
            DockedNavBarMetrics.contentHeight(showLabels = false) <
                DockedNavBarMetrics.contentHeight(showLabels = true),
        )
    }

    @Test
    fun allFourBottomBarStylesReportConsistentFloatingAndReservedMetrics() {
        assertTrue(BottomBarMetrics.isFloating(BottomBarStyle.MIUIX_FLOATING))
        assertTrue(BottomBarMetrics.isFloating(BottomBarStyle.M3E_FLOATING))
        assertFalse(BottomBarMetrics.isFloating(BottomBarStyle.MIUIX_DOCKED))
        assertFalse(BottomBarMetrics.isFloating(BottomBarStyle.M3E_DOCKED))

        for (style in BottomBarStyle.entries) {
            val withLabels = BottomBarMetrics.reservedHeight(style, showLabels = true)
            val iconOnly = BottomBarMetrics.reservedHeight(style, showLabels = false)
            assertTrue("iconOnly should be shorter than withLabels for $style", iconOnly < withLabels)

            val clearance = BottomBarMetrics.floatingScrollClearance(style, showLabels = true)
            assertTrue("scroll clearance should exceed bar height for $style", clearance > withLabels)
        }
    }

    @Test
    fun snackbarBottomPaddingClearsBottomBarOnHomeAndResetsOnSubPages() {
        for (style in BottomBarStyle.entries) {
            for (showLabels in listOf(true, false)) {
                val homePadding = BottomBarMetrics.snackbarBottomPadding(
                    isOnHome = true,
                    style = style,
                    showLabels = showLabels,
                )
                val barHeight = BottomBarMetrics.reservedHeight(style, showLabels)
                assertEquals(barHeight + 8.dp, homePadding)

                val subPagePadding = BottomBarMetrics.snackbarBottomPadding(
                    isOnHome = false,
                    style = style,
                    showLabels = showLabels,
                )
                assertEquals(16.dp, subPagePadding)
            }
        }
    }
}
