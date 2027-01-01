package com.enfold.studio

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PrivacySettingsDataTest {
    private val today = LocalDate.parse("2026-12-31")
    private val capture = Capture("id", "text", "entry", 0, "Return kit", "", "synthetic", "Kit.txt", null, null)

    @Test fun affectedIndexIgnoresTrashAndExplainsWhyEachItemAppears() {
        val restricted = capture.copy(id = "private", excluded = true, review = """{"zone":"private","mcp":true}""")
        val eligible = capture.copy(id = "excerpt", review = """{"mcp":true}""")
        val expired = capture.copy(id = "expired", review = """{"expires":"2026-12-30"}""")
        val excluded = capture.copy(id = "excluded", excluded = true)
        val rows = listOf(capture, restricted, eligible, expired, excluded, restricted.copy(id = "trash", trashed = true))
        assertEquals(listOf("private", "excerpt", "expired", "excluded"), rows.privacyMatches("", today).map { it.id })
        assertEquals(setOf(PrivacyReason.Private), restricted.privacyReasons(today))
        assertEquals(setOf(PrivacyReason.SharedExcerpt), eligible.privacyReasons(today))
        assertEquals(setOf(PrivacyReason.Expired), expired.privacyReasons(today))
        assertEquals(setOf(PrivacyReason.Excluded), excluded.privacyReasons(today))
        assertEquals(5, rows.privacyMatches("KIT.TXT", today).size)
        assertTrue(capture.copy(review = """{"expires":"2026-12-31"}""").privacyReasons(today).isEmpty())
    }

    @Test fun expiryPickerRoundTripsCivilDatesWithoutTimeZoneDrift() {
        val leapDay = "2028-02-29"
        val millis = Instant.parse("2028-02-29T00:00:00Z").toEpochMilli()
        assertEquals(millis, expiryPickerMillis(leapDay))
        assertEquals(leapDay, expiryFromPickerMillis(millis))
        assertNull(expiryPickerMillis("2027-02-29"))
        assertNull(expiryPickerMillis(""))
    }

    @Test fun privacyTokenTracksRestrictionsButNotActionText() {
        val initial = capture.copy(review = """{"zone":"work","state":"draft"}""")
        assertEquals(itemPrivacyToken(initial), itemPrivacyToken(initial.copy(
            review = """{"zone":"work","state":"confirmed","asr":"test"}""",
        )))
        assertNotEquals(itemPrivacyToken(initial), itemPrivacyToken(initial.copy(excluded = true)))
        assertNotEquals(itemPrivacyToken(initial), itemPrivacyToken(initial.copy(
            review = """{"zone":"work","expires":"2026-12-30"}""",
        )))
    }

    @Test fun vocabularyEditsPreserveExistingTextAndDelimiters() {
        val existing = "Alpha, 傳統詞，Duplicate,Duplicate"
        val terms = personalTerms(existing)
        assertEquals(listOf("Alpha", "傳統詞", "Duplicate", "Duplicate"), terms.map { it.text })
        assertEquals("Alpha, 傳統詞，Duplicate", removePersonalTerm(existing, terms.last()))
        assertEquals("Alpha,Duplicate,Duplicate", removePersonalTerm(existing, terms[1]))
        assertEquals(existing + ",New term", addPersonalTerm(existing, " New term "))
        assertEquals(existing, addPersonalTerm(existing, "傳統詞"))
        assertEquals(existing, addPersonalTerm(existing, "word,word"))
    }
}
