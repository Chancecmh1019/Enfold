package com.enfold.studio.roadmap.eligibility

import com.enfold.studio.Capture
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class EligibilityTest {
    private val row = Capture("id", "text", "share", 0, "", "", "original", null, null, null)
    private val today = LocalDate.of(2026, 12, 31)
    private val allow = DefaultRule(Purpose.Analysis, Zone.Personal, true, source = "share")
    private fun checkRow(current: Capture?, vararg rules: DefaultRule) =
        eligibility(current, Zone.Personal, Purpose.Analysis, today, rules.toList())

    @Test fun denyOverridesAndRevocation() {
        val deny = allow.copy(allow = false, kind = "text")
        assertEquals(Verdict.Allowed, checkRow(row, allow))
        assertEquals(Verdict.Denied, checkRow(row, deny, allow))
        assertEquals(Verdict.Denied, checkRow(row, allow, deny))
        assertEquals(Verdict.NeedsConsent, checkRow(row))
        assertEquals(Verdict.NeedsConsent, checkRow(row.copy(source = "entry"), allow))
        assertEquals(Verdict.NeedsConsent, checkRow(row, allow.copy(purpose = Purpose.Memory)))
        assertEquals(Verdict.Unavailable, checkRow(null, allow))
        assertEquals("original", row.text)
    }

    @Test fun hardBoundaries() {
        for (changed in listOf(row.copy(excluded = true), row.copy(trashed = true),
                row.copy(review = """{"zone":"private"}"""), row.copy(review = """{"zone":"work"}"""),
                row.copy(review = """{"expires":"2026-12-30"}"""), row.copy(review = """{"expires":"?"}"""),
                row.copy(review = "invalid"))) {
            assertNotEquals(Verdict.Allowed, checkRow(changed, allow))
        }
        assertEquals(Verdict.Allowed, checkRow(row.copy(review = """{"expires":"2026-12-31"}"""), allow))
    }

    @Test fun explicitDisclosure() {
        fun result(current: Capture, use: Purpose, id: String? = null) =
            eligibility(current, Zone.Personal, use, today, listOf(allow.copy(purpose = use, captureId = id)))
        assertEquals(Verdict.NeedsConsent, result(row, Purpose.Widget))
        assertEquals(Verdict.Allowed, result(row, Purpose.Widget, "id"))
        assertEquals(Verdict.NeedsConsent, result(row, Purpose.Desktop))
        assertEquals(Verdict.NeedsConsent, result(row.copy(review = """{"mcp":"true"}"""), Purpose.Desktop))
        assertEquals(Verdict.Allowed, result(row.copy(review = """{"mcp":true}"""), Purpose.Desktop))
    }
}
