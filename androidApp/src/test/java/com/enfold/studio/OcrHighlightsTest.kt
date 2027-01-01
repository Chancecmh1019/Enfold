package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrHighlightsTest {
    @Test fun highlightsSeparatedEditsWithoutPaintingTheirContext() {
        val old = "日期：週一；地點：甲教室；帶學生證"
        val new = "日期：週三；地點：乙教室；帶學生證"
        val highlights = ocrHighlights(old, new)
        assertFalse(highlights.approximate)
        assertEquals(listOf("一", "甲"), highlights.removed.map(old::substring))
        assertEquals(listOf("三", "乙"), highlights.added.map(new::substring))
    }

    @Test fun preservesSupplementaryCharactersAndHandlesBlankText() {
        val first = "\uD840\uDC00"
        val second = "\uD840\uDC01"
        val change = ocrHighlights("甲" + first, "甲" + second)
        assertEquals(listOf(first), change.removed.map(("甲" + first)::substring))
        assertEquals(listOf(second), change.added.map(("甲" + second)::substring))
        assertEquals(listOf(0..1), ocrHighlights("", first).added)
        assertTrue(ocrHighlights(first, first).added.isEmpty())
    }

    @Test fun boundedFallbackDoesNotMarkSharedEdges() {
        val before = "原文" + "甲".repeat(500) + "截止"
        val after = "原文" + "乙".repeat(500) + "截止"
        val ranges = ocrHighlights(before, after, maxEdits = 4)
        assertTrue(ranges.approximate)
        assertEquals(listOf(2..501), ranges.removed)
        assertEquals(listOf(2..501), ranges.added)
    }

    @Test fun leavesTheSameUnmarkedSequenceAcrossMixedSmallEdits() {
        val rng = kotlin.random.Random(2027)
        fun sample() = List(rng.nextInt(16)) { "甲乙丙丁"[rng.nextInt(4)] }.joinToString("")
        fun keep(value: String, ranges: List<IntRange>) =
            value.filterIndexed { index, _ -> ranges.none { index in it } }
        repeat(300) {
            val before = sample()
            val after = sample()
            val diff = ocrHighlights(before, after)
            assertFalse(diff.approximate)
            assertEquals(keep(before, diff.removed), keep(after, diff.added))
        }
    }
}
