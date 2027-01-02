package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizerEvidenceTriageTest {
    @Test fun referenceIsOnlyMaskedWhenAnActiveStatementExists() {
        val source = CoverageOrganizer.prepare("舊通知：週二九點。\n本次改到週四。\n舊版公告已撤銷，請勿前往。")
        val result = OrganizerEvidenceTriage.filterCandidates(source)
        assertEquals(source.lines, result.lines)
        assertEquals(listOf(1, 2, 3), result.windows.single().core.map { it.anchor })
        assertFalse(result.windows.single().core[0].selectable)
        assertTrue(result.windows.single().core[2].selectable)
        assertEquals(emptySet<Int>(), OrganizerEvidenceTriage.referenceOnly(listOf("去年有兩場講座。")))
    }

    @Test fun preservesNegationsAndSupportsMultipleLanguages() {
        assertEquals(setOf(1), OrganizerEvidenceTriage.referenceOnly(
            listOf("Old plan: Room A.", "Current update: room C.", "Old plan is no longer valid.")))
        assertEquals(setOf(1), OrganizerEvidenceTriage.referenceOnly(
            listOf("昨年は本館でした。", "本日は別館です。", "ほかの催しは中止です。")))
        assertEquals(setOf(1), OrganizerEvidenceTriage.referenceOnly(
            listOf("지난달에는 오전에 시작했습니다.", "이번에는 오후에 시작합니다.", "다른 강의실은 사용하지 않습니다.")))
    }

    @Test fun referenceAnnotationKeepsTheSourceAndOriginalNumericIds() {
        val source = CoverageOrganizer.prepare("Old plan: Room A.\nCurrent update: Room C.")
        val window = source.windows.single()
        val locale = java.util.Locale.ENGLISH
        val baseline = CoverageOrganizer.evidenceOnlyPrompt(window, locale).decodeToString()
        val annotated = CoverageOrganizer.evidenceOnlyPrompt(window, locale, setOf(1)).decodeToString()
        assertTrue(annotated.contains("1 [possible-reference]:"))
        assertTrue(annotated.contains("Old plan: Room A."))
        assertTrue(annotated.contains("2:"))
        assertEquals(CoverageOrganizer.selectableMask(window), 3)
        assertEquals(baseline, CoverageOrganizer.evidenceOnlyPrompt(window, locale, setOf(999)).decodeToString())
    }
}
