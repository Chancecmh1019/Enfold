package com.enfold.studio.design

import kotlin.math.roundToInt

internal const val WIDE_WORKSPACE_MAX_DP = 1440
internal const val WIDE_OVERVIEW_MAX_DP = 1160
internal const val WIDE_SETTINGS_INDEX_MAX_DP = 1000
internal const val WIDE_SETTINGS_DETAIL_MAX_DP = 680

/** Derive pane/card sizes from the bounded content region, not the physical display. */
internal data class AdaptiveWorkspace(
    val contentWidthDp: Int,
    val listWidthDp: Int,
    val detailWidthDp: Int,
    val columns: Int,
    val split: Boolean,
    val twoColumnSettings: Boolean,
)

internal fun adaptiveWorkspace(
    usableWidthDp: Int,
    expanded: Boolean,
    short: Boolean,
    largeType: Boolean,
    rail: Boolean,
    selected: Boolean,
    settings: Boolean,
): AdaptiveWorkspace {
    val panelBudget = usableWidthDp.coerceIn(0, WIDE_WORKSPACE_MAX_DP)
    val minimum = if (largeType) 780 else 640
    val split = selected && expanded && !short && !settings && panelBudget >= minimum
    val total = if (split) panelBudget else usableWidthDp.coerceIn(0, WIDE_OVERVIEW_MAX_DP)
    val detail = if (split) (total * 0.43f).roundToInt()
        .coerceIn(if (largeType) 400 else 320, if (largeType) 620 else 560) else 0
    val list = (total - detail - if (split) 1 else 0).coerceAtLeast(0)
    val card = if (largeType) 320 else 220
    val columns = if (!rail && !split) {
        // Preserve the established compact-phone layout.
        if (largeType) 1 else (list / 170).coerceIn(2, 4)
    } else ((list - 40 + 16) / (card + 16)).coerceIn(1, 4)
    return AdaptiveWorkspace(total, list, detail, columns, split,
        rail && !short && !largeType && usableWidthDp >= 848)
}
