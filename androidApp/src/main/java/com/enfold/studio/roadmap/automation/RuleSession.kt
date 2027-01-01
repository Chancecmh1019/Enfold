package com.enfold.studio.roadmap.automation

import com.enfold.studio.Capture
import com.enfold.studio.MAX_COLLECTION_NAME
import com.enfold.studio.reviewData
import java.time.LocalDate

internal enum class Signal { Saved, Stale }
internal sealed interface Proposal {
    data object Review : Proposal
    data class SuggestTag(val tag: String) : Proposal
    data class SuggestCollection(val collection: String) : Proposal
}

internal data class RuleDraft(
    val id: String,
    val signal: Signal,
    val proposal: Proposal,
    val enabled: Boolean = false,
    val schema: Int = 1,
) {
    fun valid(): Boolean {
        val label = when (proposal) {
            Proposal.Review -> return id.length in 1..128 && id.isNotBlank()
            is Proposal.SuggestTag -> proposal.tag
            is Proposal.SuggestCollection -> proposal.collection
        }
        return id.length in 1..128 && id.isNotBlank() && label.isNotBlank() &&
            label.length <= (if (proposal is Proposal.SuggestCollection) MAX_COLLECTION_NAME else 80) && label.none { it.isISOControl() }
    }
}

internal data class Event(val id: String, val target: String, val revision: Long, val signal: Signal)
internal data class Live(val capture: Capture, val revision: Long) {
    fun event(id: String, signal: Signal) = Event(id, capture.id, revision, signal)
}
internal enum class Reason {
    Unsupported, Disabled, Invalid, Unavailable, Changed, WrongSignal, NotExpired, Duplicate,
    SavedItem, PastExpiry, TestOnly, Vetoed, Retry, Confirmed
}
internal sealed interface Result {
    data class Skip(val reason: Reason) : Result
    data class Preview(
        val event: Event, val rule: RuleDraft, val reason: Reason, val testOnly: Boolean,
    ) : Result
}

internal data class Receipt(val ruleId: String, val target: String, val eventId: String, val reason: Reason)
internal enum class Choice { Confirm, Veto, Retry }

/** A serialized, bounded review session. No capture mutation or automatic execution. */
internal class RuleSession(history: List<Receipt> = emptyList()) {
    private val recent = history.takeLast(128).toMutableList()
    fun history() = recent.toList()
    fun revoke(target: String) { recent.removeAll { it.target == target } }

    private fun allowed(row: Capture): Boolean = !row.trashed && !row.excluded &&
        runCatching { reviewData(row.review).optString("zone", "personal") in setOf("work", "personal") }
            .getOrDefault(false)

    fun preview(rule: RuleDraft, event: Event, live: Live?, today: LocalDate, test: Boolean = false): Result {
        if (live == null || live.capture.id != event.target || !allowed(live.capture)) {
            if (!test && (live == null || live.capture.id == event.target)) revoke(event.target)
            return Result.Skip(Reason.Unavailable)
        }
        if (rule.schema != 1) return Result.Skip(Reason.Unsupported)
        if (!rule.enabled && !test) return Result.Skip(Reason.Disabled)
        if (!rule.valid() || event.id.isBlank() || event.id.length > 128 ||
            event.target.isBlank() || event.target.length > 128 || event.revision < 0) return Result.Skip(Reason.Invalid)
        if (event.revision != live.revision) return Result.Skip(Reason.Changed)
        if (rule.signal != event.signal) return Result.Skip(Reason.WrongSignal)
        if (!test && recent.any { it.ruleId == rule.id && it.target == event.target && it.eventId == event.id }) {
            return Result.Skip(Reason.Duplicate)
        }
        val reason = when (rule.signal) {
            Signal.Saved -> Reason.SavedItem
            Signal.Stale -> {
                val expires = reviewData(live.capture.review).optString("expires")
                val day = runCatching { LocalDate.parse(expires) }.getOrNull()
                if (day == null || !day.isBefore(today)) return Result.Skip(Reason.NotExpired)
                Reason.PastExpiry
            }
        }
        return Result.Preview(event, rule, reason, test)
    }

    /** Confirm only the exact reviewed proposal. The caller owns durable apply and rollback. */
    fun decide(shown: Result.Preview, rule: RuleDraft, live: Live?, today: LocalDate, choice: Choice): Reason {
        if (shown.testOnly) return Reason.TestOnly
        val now = preview(rule, shown.event, live, today)
        if (now is Result.Skip) return now.reason
        if (now != shown) return Reason.Changed
        val result = when (choice) {
            Choice.Retry -> return Reason.Retry
            Choice.Confirm -> Reason.Confirmed
            Choice.Veto -> Reason.Vetoed
        }
        recent.add(Receipt(rule.id, shown.event.target, shown.event.id, result))
        if (recent.size > 128) recent.removeAt(0)
        return result
    }
}
