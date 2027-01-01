package com.enfold.studio

internal fun ocrDifference(before: String, after: String): Pair<String, String>? {
    if (before == after) return null
    var start = before.commonPrefixWith(after).length
    if (start > 0 && before[start - 1].isHighSurrogate()) start--
    var oldEnd = before.length
    var newEnd = after.length
    while (oldEnd > start && newEnd > start && before[oldEnd - 1] == after[newEnd - 1]) {
        oldEnd--
        newEnd--
    }
    if (oldEnd < before.length && newEnd < after.length &&
        before[oldEnd].isLowSurrogate() && after[newEnd].isLowSurrogate()) {
        oldEnd++
        newEnd++
    }
    fun bounded(text: String, from: Int, to: Int): String {
        val end = minOf(from + 1200, to)
        val safeEnd = if (end > from && end < to && text[end - 1].isHighSurrogate()) end - 1 else end
        return text.substring(from, safeEnd) + if (safeEnd < to) "…" else ""
    }
    return bounded(before, start, oldEnd) to bounded(after, start, newEnd)
}
