package com.enfold.studio

import com.enfold.studio.design.DOCK_ROLL_DIAMETER_DP
import com.enfold.studio.design.DockTouchDrag
import com.enfold.studio.design.dockRollAfterDrag
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DockRollTest {
    private val quarterTurn = (PI * DOCK_ROLL_DIAMETER_DP / 4).toFloat()

    @Test fun aQuarterOfTheFaceCircumferenceRollsExactlyNinetyDegrees() {
        assertEquals(90f, dockRollAfterDrag(0f, -quarterTurn), 0.01f)
        assertEquals(270f, dockRollAfterDrag(0f, quarterTurn), 0.01f)
    }

    @Test fun fullTurnsWrapAndReturningToTheStartingPointRestoresTheAngle() {
        assertEquals(355f, dockRollAfterDrag(355f, quarterTurn * 4), 0.01f)
        assertEquals(85f, dockRollAfterDrag(355f, -quarterTurn), 0.01f)
        assertEquals(355f, dockRollAfterDrag(355f, 0f), 0f)
    }

    @Test fun verticalDragKeepsEveryPixelAndImmediatelyFollowsAReversal() {
        val drag = DockTouchDrag(8f)
        assertNull(drag.verticalTravel(2f, -6f))
        assertEquals(-12f, drag.verticalTravel(2f, -12f)!!, 0f)
        assertEquals(-5f, drag.verticalTravel(3f, -5f)!!, 0f)
        assertEquals(8f, drag.verticalTravel(10f, 8f)!!, 0f)
    }

    @Test fun horizontalSwipeDoesNotAccumulateVerticalRoll() {
        val drag = DockTouchDrag(8f)
        assertNull(drag.verticalTravel(12f, 2f))
        assertNull(drag.verticalTravel(30f, 20f))
        assertNull(drag.verticalTravel(30f, 45f))
    }

    @Test fun aNewTouchStartsWithoutMomentum() {
        val previous = DockTouchDrag(8f)
        assertEquals(25f, previous.verticalTravel(0f, 25f)!!, 0f)
        val next = DockTouchDrag(8f)
        assertNull(next.verticalTravel(0f, 1f))
        assertEquals(117f, dockRollAfterDrag(117f, 0f), 0f)
    }
}
