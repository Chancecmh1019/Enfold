package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizerMemoryTest {
    private val focus = row("focus", "校務重要報名")
    private val prefs = OrganizerMemory(enabled = true, referencePinned = true,
        saved = listOf(SavedMemory("user", "先列截止日期。")))

    private fun row(id: String, title: String) = OrganizerReference(
        id, title, "personal", true, false, false, false, 42,
    )

    @Test fun disabledOrOneOffMemoryNeverAddsContext() {
        val candidates = listOf(row("related", "校務報名截止提醒"))
        assertTrue(selectOrganizerContext(prefs.copy(enabled = false), false, focus, focus.title, candidates).isEmpty)
        assertTrue(selectOrganizerContext(prefs, true, focus, focus.title, candidates).isEmpty)
        assertTrue(selectOrganizerContext(prefs, false, focus.copy(zone = "private"), focus.title, candidates).isEmpty)
    }

    @Test fun onlyRelatedPinnedSameZoneEligibleTitlesAreSelected() {
        val valid = row("yes", "校務報名截止提醒")
        val candidates = listOf(focus, valid,
            row("work", "校務報名工作").copy(zone = "work"),
            row("private", "校務報名私人").copy(zone = "private"),
            row("expired", "校務報名逾期").copy(expired = true),
            row("excluded", "校務報名排除").copy(excluded = true),
            row("trashed", "校務報名刪除").copy(trashed = true),
            row("unmarked", "校務報名沒標記").copy(pinned = false),
            row("unrelated", "午餐食譜"))
        val result = selectOrganizerContext(prefs, false, focus, focus.title, candidates)
        assertEquals(listOf(valid.title), result.relatedTitles)
        assertEquals(listOf("先列截止日期。"), result.preferences)
        assertTrue(selectOrganizerContext(prefs.copy(referencePinned = false), false,
            focus, focus.title, candidates).relatedTitles.isEmpty())
    }

    @Test fun memoryContextCannotBecomeEvidenceOrAddForeignFactsToTitle() {
        val source = listOf("登記到一月五日", "請勿寄送附件")
        val context = OrganizerContext(listOf("先列截止日"), listOf("歷史：十月三日送件"))
        val draft = RecoveredOrganizer.read(
            """{"title":"十月三日送件","category":"general","highlights":[1]}""",
            source, false, context)
        assertEquals(source.first(), draft.title)
        assertEquals(listOf(source.first()), draft.evidence)
        val prompt = RecoveredOrganizer.prompt(source, true, context).decodeToString()
        assertTrue(prompt.contains("Related titles for classification only:"))
        assertFalse(prompt.contains("1: 歷史：十月三日送件"))
        assertTrue(prompt.contains("1: 登記到一月五日"))
    }
}
