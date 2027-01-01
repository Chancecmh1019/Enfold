package com.enfold.studio

import com.enfold.studio.design.DOCK_ROLL_DIAMETER_DP
import com.enfold.studio.design.dockRollAfterScroll
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Test

class DockRollTest {
    private val quarterTurn = PI * DOCK_ROLL_DIAMETER_DP / 4

    @Test fun aQuarterOfTheFaceCircumferenceRollsExactlyNinetyDegrees() {
        assertEquals(90.0, dockRollAfterScroll(0.0, -quarterTurn), 0.0001)
        assertEquals(270.0, dockRollAfterScroll(0.0, quarterTurn), 0.0001)
    }

    @Test fun fullTurnsWrapAndReversingRestoresTheAngle() {
        assertEquals(355.0, dockRollAfterScroll(355.0, quarterTurn * 4), 0.0001)
        assertEquals(85.0, dockRollAfterScroll(355.0, -quarterTurn), 0.0001)
        val moved = dockRollAfterScroll(355.0, -87.25)
        assertEquals(355.0, dockRollAfterScroll(moved, 87.25), 0.0001)
    }

    @Test fun oneFastPacketAndManySlowPacketsGiveTheSameAngle() {
        val fast = dockRollAfterScroll(117.0, -987.5)
        val slow = List(790) { -1.25 }.fold(117.0, ::dockRollAfterScroll)
        assertEquals(fast, slow, 0.0001)
    }

    @Test fun noConsumedTravelAtEitherEdgeLeavesTheFaceStill() {
        for (direction in listOf(-1.0, 1.0)) {
            val angleAtEdge = dockRollAfterScroll(117.0, direction * 98.25)
            val angleAfterExtraDrags = List(50) { 0.0 }.fold(angleAtEdge, ::dockRollAfterScroll)
            assertEquals(angleAtEdge, angleAfterExtraDrags, 0.0)
        }
    }
}
