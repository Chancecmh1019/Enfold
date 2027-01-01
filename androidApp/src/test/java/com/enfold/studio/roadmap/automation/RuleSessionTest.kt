package com.enfold.studio.roadmap.automation

import com.enfold.studio.Capture
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RuleSessionTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val live = Live(Capture("target", "text", "manual", 1, "", "", "original", null, null, null,
        review = """{"expires":"2026-12-30"}"""), 7)
    private val event = live.event("evt", Signal.Saved)
    private val draft = RuleDraft("review", Signal.Saved, Proposal.Review)
    private val rule = draft.copy(enabled = true, proposal = Proposal.SuggestTag("Travel"))
    private val session = RuleSession()
    private fun preview() = session.preview(rule, event, live, today) as Result.Preview

    @Test fun disabledAndTest() {
        assertEquals(Result.Skip(Reason.Disabled), session.preview(draft, event, live, today))
        val test = session.preview(draft, event, live, today, true) as Result.Preview
        assertEquals(Reason.TestOnly, session.decide(test, draft, live, today, Choice.Confirm))
        assertEquals(Result.Skip(Reason.Unsupported), session.preview(rule.copy(schema = 2), event, live, today))
        assertTrue(session.history().isEmpty())
    }

    @Test fun clockBoundary() {
        val expired = rule.copy(signal = Signal.Stale, proposal = Proposal.SuggestCollection("Archive"))
        val stale = event.copy(signal = Signal.Stale)
        for (offset in listOf(1L, 2L)) {
            assertEquals(Result.Skip(Reason.NotExpired), session.preview(expired, stale, live, today.minusDays(offset)))
        }
        val shown = session.preview(expired, stale, live, today) as Result.Preview
        assertEquals(Reason.PastExpiry, shown.reason)
        assertEquals(Reason.NotExpired, session.decide(shown, expired, live, today.minusDays(1), Choice.Confirm))
    }

    @Test fun retryAndReplay() {
        val shown = preview()
        assertEquals("target", shown.event.target)
        assertEquals(Proposal.SuggestTag("Travel"), shown.rule.proposal)
        assertEquals(Reason.SavedItem, shown.reason)
        assertEquals(Reason.Retry, session.decide(shown, rule, live, today, Choice.Retry))
        assertEquals(Reason.Confirmed, session.decide(shown, rule, live, today, Choice.Confirm))
        assertEquals(Reason.Duplicate, session.decide(shown, rule, live, today, Choice.Confirm))
        val reopened = RuleSession(session.history())
        assertEquals(Result.Skip(Reason.Duplicate), reopened.preview(rule, event, live, today))
        assertEquals("original", live.capture.text)
    }

    @Test fun vetoAndChange() {
        val shown = preview()
        assertEquals(Reason.Changed, session.decide(shown, rule.copy(proposal = Proposal.Review), live, today, Choice.Confirm))
        assertEquals(Reason.Changed, session.decide(shown, rule, live.copy(revision = 8), today, Choice.Confirm))
        assertEquals(Reason.Unavailable, session.decide(shown, rule,
            live.copy(capture = live.capture.copy(id = "other")), today, Choice.Confirm))
        assertEquals(Reason.Vetoed, session.decide(shown, rule, live, today, Choice.Veto))
        assertEquals(Result.Skip(Reason.Duplicate), session.preview(rule, event, live, today))
    }

    @Test fun revocation() {
        for (changed in listOf(null, live.capture.copy(trashed = true), live.capture.copy(excluded = true),
                live.capture.copy(review = """{"zone":"private"}"""))) {
            val shown = preview()
            session.decide(shown, rule, live, today, Choice.Veto)
            assertEquals(Reason.Unavailable, session.decide(shown, rule, changed?.let { Live(it, 7) }, today, Choice.Confirm))
            assertTrue(session.history().isEmpty())
        }
    }

    @Test fun boundedHistory() {
        repeat(129) {
            val p = session.preview(rule, event.copy(id = it.toString()), live, today) as Result.Preview
            session.decide(p, rule, live, today, Choice.Confirm)
        }
        assertEquals(128, session.history().size)
        assertEquals("1", session.history().first().eventId)
    }
}
