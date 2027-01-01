package com.enfold.studio

internal fun focusRows(rows: List<Capture>, kind: String): List<Capture> {
    val filter = CaptureFilter.entries.find { it.name == kind } ?: return emptyList()
    return rows.filter { row ->
        if (row.trashed || row.excluded || !filter.accepts(row)) return@filter false
        val review = reviewData(row.review)
        review.optString("zone") != "private" && review.optString("state") == "draft"
    }
}
