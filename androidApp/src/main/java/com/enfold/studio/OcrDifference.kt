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

internal data class OcrHighlights(
    val removed: List<IntRange>, val added: List<IntRange>, val approximate: Boolean = false,
)

/** Bounded rather than quadratic on long OCR scans; ranges use UTF-16 offsets for Compose. */
internal fun ocrHighlights(before: String, after: String, maxEdits: Int = 160): OcrHighlights {
    require(maxEdits in 0..256)
    if (before == after) return OcrHighlights(emptyList(), emptyList())
    val old = before.codePoints().toArray()
    val new = after.codePoints().toArray()
    val oldOffsets = codePointOffsets(old)
    val newOffsets = codePointOffsets(new)
    var prefix = 0
    while (prefix < minOf(old.size, new.size) && old[prefix] == new[prefix]) prefix++
    var oldEnd = old.size
    var newEnd = new.size
    while (oldEnd > prefix && newEnd > prefix && old[oldEnd - 1] == new[newEnd - 1]) {
        oldEnd--
        newEnd--
    }
    fun broad() = OcrHighlights(
        listOfNotNull((oldOffsets[prefix] until oldOffsets[oldEnd]).takeUnless { it.isEmpty() }),
        listOfNotNull((newOffsets[prefix] until newOffsets[newEnd]).takeUnless { it.isEmpty() }),
        approximate = oldEnd > prefix && newEnd > prefix,
    )
    val n = oldEnd - prefix
    val m = newEnd - prefix
    if (n == 0 || m == 0 || kotlin.math.abs(n - m) > maxEdits) return broad()
    val middle = maxEdits + 1
    val v = IntArray(2 * middle + 1)
    val trace = ArrayList<IntArray>(maxEdits + 1)
    for (d in 0..maxEdits) {
        trace += v.copyOf()
        for (k in -d..d step 2) {
            val i = middle + k
            var x = if (k == -d || (k != d && v[i - 1] < v[i + 1])) v[i + 1] else v[i - 1] + 1
            var y = x - k
            while (x < n && y < m && old[prefix + x] == new[prefix + y]) {
                x++
                y++
            }
            v[i] = x
            if (x < n || y < m) continue
            val deleted = mutableListOf<Int>()
            val inserted = mutableListOf<Int>()
            for (dist in d downTo 1) {
                val prev = trace[dist]
                val diag = x - y
                val j = middle + diag
                val prevK = if (diag == -dist || (diag != dist && prev[j - 1] < prev[j + 1])) diag + 1 else diag - 1
                val prevX = prev[middle + prevK]
                val prevY = prevX - prevK
                while (x > prevX && y > prevY) {
                    x--
                    y--
                }
                if (x == prevX) inserted += prefix + --y else deleted += prefix + --x
            }
            return OcrHighlights(
                highlightRanges(deleted.asReversed(), oldOffsets),
                highlightRanges(inserted.asReversed(), newOffsets),
            )
        }
    }
    return broad()
}

private fun codePointOffsets(points: IntArray): IntArray =
    IntArray(points.size + 1).apply {
        points.indices.forEach { i -> this[i + 1] = this[i] + Character.charCount(points[i]) }
    }

private fun highlightRanges(indices: List<Int>, offsets: IntArray): List<IntRange> = buildList {
    var start = -1
    var end = -1
    indices.forEach { index ->
        if (index != end) {
            if (start >= 0) add(offsets[start] until offsets[end])
            start = index
        }
        end = index + 1
    }
    if (start >= 0) add(offsets[start] until offsets[end])
}
