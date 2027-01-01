package com.enfold.studio.design

import kotlin.math.PI

/** A full turn is the circumference of the inset compact control face. */
internal const val DOCK_ROLL_DIAMETER_DP = 68f

internal fun dockRollAfterScroll(angle: Double, consumedDp: Double): Double {
    if (!angle.isFinite() || !consumedDp.isFinite()) return 0.0
    if (consumedDp == 0.0) return angle
    val travelPerTurn = PI * DOCK_ROLL_DIAMETER_DP
    val next = (angle - consumedDp / travelPerTurn * 360.0) % 360.0
    return (next + 360.0) % 360.0
}
