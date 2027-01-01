package com.enfold.studio

import com.enfold.studio.design.connectedWeights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectedControlsTest {
    @Test fun pressTransfersSpaceOnlyBetweenNeighbors() {
        val base = listOf(1.4f, 1f, 1f, 1f)
        val pressed = connectedWeights(base, listOf(0f, 1f, 0f, 0f))
        assertTrue(pressed[1] > base[1])
        assertTrue(pressed[0] < base[0] && pressed[2] < base[2])
        assertEquals(base[3], pressed[3])
        assertEquals(base.sum(), pressed.sum(), 0.00001f)
        assertEquals(1.15f, pressed[1], 0.00001f)
        assertEquals(base, connectedWeights(base, listOf(0f, 0f, 0f, 0f)))
    }
    @Test fun edgePressLeavesFarButtonStill() {
        val base = listOf(1.4f, 1f, 1f)
        val pressed = connectedWeights(base, listOf(1f, 0f, 0f))
        assertEquals(1.55f, pressed[0], 0.00001f)
        assertEquals(0.85f, pressed[1], 0.00001f)
        assertEquals(1f, pressed[2], 0.00001f)
        assertEquals(base.sum(), pressed.sum(), 0.00001f)
    }
}
