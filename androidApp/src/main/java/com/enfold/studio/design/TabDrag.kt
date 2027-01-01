package com.enfold.studio.design

/** A drag moves the selection towards the finger, rather than scrolling the pages underneath it. */
internal fun tabAfterDrag(
    index: Int, tabCount: Int, travel: Float, threshold: Float, rtl: Boolean,
): Int {
    if (index !in 0 until tabCount) return index
    val logicalDistance = if (rtl) -travel else travel
    val move = when {
        logicalDistance > threshold -> 1
        logicalDistance < -threshold -> -1
        else -> 0
    }
    return (index + move).coerceIn(0, tabCount - 1)
}
