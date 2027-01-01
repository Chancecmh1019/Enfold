package com.enfold.studio

import com.enfold.studio.design.tabAfterDrag
import org.junit.Assert.assertEquals
import org.junit.Test

class TabDragTest {
    @Test fun leftAndRightSelectTheAdjacentVisibleTab() {
        assertEquals(2, tabAfterDrag(1, 3, 50f, 36f, rtl = false))
        assertEquals(0, tabAfterDrag(1, 3, -50f, 36f, rtl = false))
        assertEquals(0, tabAfterDrag(1, 3, 50f, 36f, rtl = true))
        assertEquals(2, tabAfterDrag(1, 3, -50f, 36f, rtl = true))
    }

    @Test fun shortGesturesAndTheEndsDoNotSwitchTabs() {
        assertEquals(1, tabAfterDrag(1, 3, 36f, 36f, rtl = false))
        assertEquals(0, tabAfterDrag(0, 3, -50f, 36f, rtl = false))
        assertEquals(2, tabAfterDrag(2, 3, 50f, 36f, rtl = false))
    }
}
