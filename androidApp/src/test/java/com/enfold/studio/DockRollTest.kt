package com.enfold.studio

import com.enfold.studio.design.dockRollAfterScroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockRollTest {
    @Test fun oneDirectionKeepsAdvancingPastAQuarterTurn() {
        val angles = List(6) { -45f }.runningFold(0f, ::dockRollAfterScroll)
        assertTrue(angles.zipWithNext().all { (a, b) -> b > a })
    }

    @Test fun oppositeDragsUndoEachOtherAcrossTheSeam() {
        val pastSeam = dockRollAfterScroll(355f, -20f)
        assertEquals(6f, pastSeam, 0.01f)
        assertEquals(355f, dockRollAfterScroll(pastSeam, 20f), 0.01f)
    }

    @Test fun stationaryContentLeavesTheChromeStill() {
        assertEquals(117f, dockRollAfterScroll(117f, 0f), 0f)
    }
}
