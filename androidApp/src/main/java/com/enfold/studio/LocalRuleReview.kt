package com.enfold.studio

import com.enfold.studio.roadmap.automation.*
import com.enfold.studio.roadmap.automation.Result as RuleResult
import kotlinx.coroutines.ensureActive
import java.security.MessageDigest
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** A prepared proposal carries no captured text and cannot be forged by imported note content. */
internal data class CollectionRulePreview(
    val targetLabel: String, val collection: ManualCollection, val decision: RuleResult.Preview,
)

internal fun collectionRulePreview(
    row: Capture, collection: ManualCollection, signal: Signal, today: LocalDate, test: Boolean,
): CollectionRulePreview? {
    val fields = runCatching { reviewData(row.review) }.getOrNull() ?: return null
    val stableEvent = JSONArray(listOf(row.id, row.created, signal.name,
        if (signal == Signal.Stale) fields.optString("expires") else "")).toString()
    val revision = ruleHash(JSONArray(listOf(row.id, row.created, row.title, row.note, row.text, row.review,
        row.excluded, row.trashed, row.asset, row.ocrText, row.ocrCorrection, row.voiceAsset,
        collection.id, collection.name)).toString()).take(15).toLong(16)
    val rule = RuleDraft("add/" + ruleHash(collection.id), signal,
        Proposal.SuggestCollection(collection.name), enabled = !test)
    val live = Live(row, revision)
    val decision = RuleSession().preview(rule, live.event(ruleHash(stableEvent), signal), live, today, test)
    return (decision as? RuleResult.Preview)?.let { CollectionRulePreview(row.title, collection, it) }
}

private fun ruleHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.encodeToByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

internal suspend fun Records.applyCollectionRule(
    shown: CollectionRulePreview, choice: Choice, today: LocalDate,
): Reason = atomically {
    if (shown.decision.testOnly) return@atomically Reason.TestOnly
    val id = shown.decision.event.target
    val row = find(id) ?: return@atomically Reason.Unavailable
    val collection = collections().firstOrNull { it.id == shown.collection.id }
        ?: return@atomically Reason.Unavailable
    val fresh = collectionRulePreview(row, collection, shown.decision.event.signal, today, test = false)
        ?: return@atomically Reason.Unavailable
    if (fresh != shown) return@atomically Reason.Changed
    val eventId = shown.decision.event.id
    val ruleId = shown.decision.rule.id
    var cursor = 0L
    while (true) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val page = reviewAuditAfter(id, cursor)
        if (page.isEmpty()) break
        if (page.any {
                val payload = JSONObject(it.payload)
                payload.optString("destination") == "local-collection-rule" &&
                    payload.optString("rule") == ruleId && payload.optString("event") == eventId
            }) return@atomically Reason.Duplicate
        cursor = page.last().position
    }
    val live = Live(row, fresh.decision.event.revision)
    val result = RuleSession().decide(shown.decision, fresh.decision.rule, live, today, choice)
    if (result != Reason.Confirmed && result != Reason.Vetoed) return@atomically result
    if (result == Reason.Confirmed) {
        putCollectionItem(CollectionItem(collection.id, id))
    }
    val payload = JSONObject().put("destination", "local-collection-rule")
        .put("decision", result.name.lowercase()).put("rule", ruleId).put("event", eventId)
    putReviewAudit(listOf(ReviewAudit(id, lastReviewAuditPosition(id) + 1, payload.toString())))
    result
}
