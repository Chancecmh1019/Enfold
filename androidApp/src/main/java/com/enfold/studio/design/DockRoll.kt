package com.enfold.studio.design

import kotlin.math.PI
import kotlin.math.abs

/** The touch distance around one revolution of the 66 dp button's inset face. */
internal const val DOCK_ROLL_DIAMETER_DP = 62f

internal fun dockRollAfterDrag(startAngle: Float, fingerTravelDp: Float): Float {
    if (!startAngle.isFinite() || !fingerTravelDp.isFinite()) return 0f
    val travelPerTurn = PI * DOCK_ROLL_DIAMETER_DP
    val angle = (startAngle - (fingerTravelDp / travelPerTurn) * 360.0) % 360.0
    return ((angle + 360.0) % 360.0).toFloat()
}

/** Choose an axis once; then return total signed finger travel without dropping touch slop. */
internal class DockTouchDrag(private val slop: Float) {
    private enum class Axis { Undecided, Horizontal, Vertical }
    private var axis = Axis.Undecided

    fun verticalTravel(horizontal: Float, vertical: Float): Float? {
        if (!horizontal.isFinite() || !vertical.isFinite()) return null
        if (axis == Axis.Undecided && maxOf(abs(horizontal), abs(vertical)) >= slop) {
            axis = if (abs(vertical) > abs(horizontal)) Axis.Vertical else Axis.Horizontal
        }
        return vertical.takeIf { axis == Axis.Vertical }
    }
}
