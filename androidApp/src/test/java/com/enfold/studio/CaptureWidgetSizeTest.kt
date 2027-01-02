package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureWidgetSizeTest {
    @Test
    fun changesLayoutOnlyWhenTheNextArrangementFits() {
        val pick = { w: Int, h: Int -> CaptureWidgetSize.bestFit(w, h, CaptureWidgetSize.Large) }
        assertEquals(CaptureWidgetSize.Small, pick(118, 60))
        assertEquals(CaptureWidgetSize.Small, pick(235, 200))
        assertEquals(CaptureWidgetSize.Small, pick(236, 59))
        assertEquals(CaptureWidgetSize.Medium, pick(236, 60))
        assertEquals(CaptureWidgetSize.Medium, pick(280, 119))
        assertEquals(CaptureWidgetSize.Large, pick(236, 120))
    }

    @Test
    fun legacyHostsWithMissingBoundsKeepTheChosenPickerPreset() {
        for (size in CaptureWidgetSize.entries) {
            assertEquals(size, CaptureWidgetSize.bestFit(0, 120, size))
            assertEquals(size, CaptureWidgetSize.bestFit(236, 0, size))
        }
    }
}
