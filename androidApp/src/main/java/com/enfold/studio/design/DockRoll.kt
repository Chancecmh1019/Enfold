package com.enfold.studio.design

/** Move the face by consumed vertical distance without reversing within a revolution. */
internal fun dockRollAfterScroll(angle: Float, consumedDp: Float): Float {
    if (!angle.isFinite() || !consumedDp.isFinite()) return 0f
    val remainder = (angle - consumedDp * 0.55f) % 360f
    return if (remainder < 0f) remainder + 360f else remainder
}
