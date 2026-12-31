package com.enfold.studio

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusRuleTest {
    private val now = LocalDateTime.of(2026, 12, 31, 9, 0)
    private val plain = Capture("plain", "text", "test", 0, "text", "", "", null, null, null)
    private val draft = plain.copy(id = "draft", review = """{"state":"draft"}""")
    private val expired = plain.copy(id = "expired", review = """{"expires":"2026-12-30"}""")
    private val failed = plain.copy(id = "failed", kind = "pdf", ocrState = "failed")

    @Test fun eachConditionTestsItsOwnFieldsAndRespectsType() {
        val rows = listOf(draft, expired, failed, expired.copy(id = "today", review = """{"expires":"2026-12-31"}"""))
        for ((trigger, id) in listOf(FocusTrigger.Drafts to "draft", FocusTrigger.Expired to "expired",
            FocusTrigger.RecognitionFailed to "failed")) {
            assertEquals(listOf(id), focusRows(rows, "All", trigger, now.toLocalDate()).map { it.id })
        }
        assertEquals(emptyList<Capture>(), focusRows(rows, "Image", FocusTrigger.RecognitionFailed, now.toLocalDate()))
        assertEquals(emptyList<Capture>(), focusRows(rows, "unknown", FocusTrigger.Drafts, now.toLocalDate()))
    }

    @Test fun privateExcludedTrashedAndInvalidRowsNeverAppear() {
        val rows = listOf(
            draft,
            draft.copy(id = "private", review = """{"state":"draft","zone":"private"}"""),
            draft.copy(id = "excluded", excluded = true),
            draft.copy(id = "trashed", trashed = true),
            draft.copy(id = "invalid", review = "broken"),
        )
        assertEquals(listOf("draft"), focusRows(rows, "All", FocusTrigger.Drafts, LocalDate.of(2026, 12, 31)).map { it.id })
    }

    @Test fun existingRuleMigratesAndCountIsLimitedToOneLocalDay() {
        assertEquals(FocusTrigger.Drafts, FocusTrigger.fromStored(null))
        assertNull(FocusTrigger.fromStored("unknown"))
        fun preview(shown: String? = null, hour: Int = 9, current: LocalDateTime = now) =
            focusPreviewCount(listOf(draft), "All", FocusTrigger.Drafts, hour, shown, current)
        assertEquals(1, preview())
        assertEquals(0, preview(current = now.minusMinutes(1)))
        assertEquals(0, preview(shown = "2026-12-31"))
        assertEquals(0, preview(shown = "2027-01-01"))
        assertEquals(1, preview(shown = "2026-12-30"))
        assertEquals(0, preview(hour = 24))
    }
}
