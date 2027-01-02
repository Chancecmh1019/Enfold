package com.enfold.studio

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class OrganizerEvidenceOnlyTest {
    private val ref = LocalDate.of(2027, 1, 1)

    @Test fun explicitCurrentSectionKeepsOriginalLinesAndRejectsArchiveIds() {
        val text = "## 歷史資料\n去年在南門集合。\n## 最新通知\n本次改至北門集合。\n傍晚六點開始。"
        val source = CoverageOrganizer.prepare(text, provenance = true)
        assertTrue(source.scopedPrimary)
        assertEquals(text.lines(), source.lines)
        val window = source.windows.single()
        assertEquals(listOf(4, 5), window.core.filter { it.selectable }.map { it.anchor })
        assertFalse(CoverageOrganizer.evidenceOnlyPrompt(window, Locale.TAIWAN).decodeToString().contains("去年在南門集合"))
        assertTrue(runCatching { CoverageOrganizer.readEvidenceOnly("[2]", window, source, ref) }.isFailure)
        val doc = CoverageOrganizer.readEvidenceOnly("[4]", window, source, ref)
        assertEquals("本次改至北門集合。", doc.sections.single().items.single().text)
    }

    @Test fun mentioningHistoryInOrdinaryProseDoesNotRemoveSubsequentLines() {
        val source = CoverageOrganizer.prepare("背景補充為什麼要改期。\n請帶申請表。\n請帶申請表。", provenance = true)
        assertFalse(source.scopedPrimary)
        assertEquals(listOf(1, 2), source.windows.single().core.filter { it.selectable }.map { it.anchor })
        assertEquals(3, source.lines.size)
    }
}
