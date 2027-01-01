package com.enfold.studio.design

import org.junit.Assert.*
import org.junit.Test

class AdaptiveWorkspaceTest {
    @Test fun shortAndMediumUseOnePane() {
        assertFalse(plan(720, expanded = false).split)
        assertFalse(plan(1040, short = true).split)
        assertTrue(plan(1040).split)
        assertFalse(plan(744, largeType = true).split)
        assertTrue(plan(780, largeType = true).split)
    }

    @Test fun cappedListRejectsExtraColumnsOnUltrawideWindows() {
        val base = plan(1440, largeType = true)
        val large = plan(2144, largeType = true)
        assertEquals(base, large)
        assertEquals(1440, large.contentWidthDp)
        assertTrue(large.columns <= 2)
        val availableForCards = large.listWidthDp - 40 - (large.columns - 1) * 16
        assertTrue(availableForCards / large.columns >= 320)
    }

    @Test fun unselectedOverviewUsesTheEntireBoundedWidth() {
        val overview = plan(2144, selected = false)
        assertFalse(overview.split)
        assertEquals(1160, overview.listWidthDp)
        assertEquals(0, overview.detailWidthDp)
        assertEquals(4, overview.columns)
    }

    @Test fun settingsFallsBackToOneColumnForShortWindowsAndLargeText() {
        assertTrue(plan(1100, settings = true).twoColumnSettings)
        assertFalse(plan(1100, settings = true, largeType = true).twoColumnSettings)
        assertFalse(plan(1100, settings = true, short = true).twoColumnSettings)
        assertFalse(plan(1100, settings = true).split)
    }

    private fun plan(width: Int, expanded: Boolean = true, short: Boolean = false,
        largeType: Boolean = false, selected: Boolean = true, settings: Boolean = false,
    ) = adaptiveWorkspace(width, expanded, short, largeType, rail = true, selected = selected, settings = settings)
}
