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

    @Test fun newMemorySettingsAreOnButSavedOptOutsArePreserved() {
        val fresh = OrganizerMemory()
        assertTrue(fresh.enabled)
        assertTrue(fresh.referencePinned)
        assertTrue(fresh.deadlinesFirst)
        val persisted = decodeOrganizerMemory(org.json.JSONObject(
            """{"version":1,"enabled":false,"referencePinned":false,"deadlinesFirst":false,"saved":[]}""",
        ))
        assertFalse(persisted.enabled)
        assertFalse(persisted.referencePinned)
        assertFalse(persisted.deadlinesFirst)
    }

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

    @Test fun allSavedPreferencesReachThePromptAndOptOutRemovesThem() {
        val saved = List(MAX_SAVED_MEMORIES) { SavedMemory(it.toString(), "排列偏好 ${it + 1}") }
        val settings = prefs.copy(saved = saved, referencePinned = false)
        val originals = listOf("登記到一月五日", "請勿寄送附件")
        val active = selectOrganizerContext(settings, false, focus, originals.joinToString("\n"), emptyList())
        assertEquals(saved.map(SavedMemory::text), active.preferences)
        val prompt = RecoveredOrganizer.prompt(originals, true, active).decodeToString()
        assertTrue(saved.all { it.text in prompt })
        val disabled = selectOrganizerContext(settings, true, focus, originals.first(), emptyList())
        assertFalse(RecoveredOrganizer.prompt(originals, true, disabled).decodeToString().contains("排列偏好"))
    }

    @Test fun deadlinePreferenceReordersOnlySelectedOriginalsAndHonorsOptOut() {
        val source = listOf("請勿寄送附件", "印刷費用 120 元", "繳交截止日為 1 月 15 日 15:00")
        val json = """{"title":"印刷費用 120 元","category":"work","highlights":[1,2,3]}"""
        val settings = prefs.copy(deadlinesFirst = true, referencePinned = false)
        fun evidence(skip: Boolean) = RecoveredOrganizer.read(json, source, true,
            selectOrganizerContext(settings, skip, focus, source.joinToString(), emptyList())).evidence
        assertEquals(listOf(source[2], source[0], source[1]), evidence(false))
        assertEquals(source, evidence(true))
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
