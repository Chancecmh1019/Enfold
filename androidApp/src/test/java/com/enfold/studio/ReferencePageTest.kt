package com.enfold.studio

import androidx.compose.ui.geometry.Rect
import com.enfold.studio.design.ReferenceMotion
import com.enfold.studio.design.ReferencePage
import org.junit.Assert.assertEquals
import org.junit.Test

class ReferencePageTest {
    private val card = Rect(24f, 160f, 336f, 300f)

    @Test fun routeUsesCardWidthTopAndOpacityWindows() {
        val start = ReferencePage.pose(0f, 360f, 760f, card, 28f, 32f, closing = false)
        assertEquals(312f / 360f, start.scale, 0.00001f)
        assertEquals(24f, start.x, 0.00001f)
        assertEquals(160f, start.y, 0.00001f)
        assertEquals(0f, start.opacity, 0.00001f)
        assertEquals(1f, ReferencePage.pose(.35f, 360f, 760f, card, 28f, 32f, closing = false).opacity, 0.00001f)
        assertEquals(0f, ReferencePage.pose(.10f, 360f, 760f, card, 28f, 32f, closing = true).opacity, 0.00001f)
        assertEquals(0f, ReferencePage.pose(1f, 360f, 760f, card, 28f, 32f, closing = false).radius, 0.00001f)
    }

    @Test fun backSwipeAnchorsTrailingEdgeAndCommitKeepsCurrentPose() {
        val ltr = ReferencePage.pose(.5f, 360f, 760f, card, 28f, 32f, closing = false, gesture = true)
        val rtl = ReferencePage.pose(.5f, 360f, 760f, card, 28f, 32f, closing = false, rtl = true, gesture = true)
        assertEquals(.8f, ltr.scale, 0.00001f)
        assertEquals(360f, ltr.x + 360f * ltr.scale, 0.00001f)
        assertEquals(0f, rtl.x, 0.00001f)
        assertEquals(ltr, ReferencePage.pose(.5f, 360f, 760f, card, 28f, 32f, closing = true, released = .5f))
    }

    @Test fun derivesFlutterUnitMassStiffnessWithoutMixingDurationAndSettleTime() {
        assertEquals(322.2728f, ReferenceMotion.stiffness(350), .001f)
        assertEquals(438.6491f, ReferenceMotion.stiffness(300), .001f)
        assertEquals(.75f, ReferenceMotion.glass<Float>().dampingRatio, .0001f)
    }
}
