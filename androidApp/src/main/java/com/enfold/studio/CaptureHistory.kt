package com.enfold.studio

import java.util.UUID
import org.json.JSONObject

/** Keep the old JSON arrays as ordered rows without pruning any entries. */
internal data class LegacyCaptureHistory(
    val review: String,
    val versions: List<OcrVersion>,
    val audit: List<ReviewAudit>,
)

internal fun splitCaptureHistory(captureId: String, source: String): LegacyCaptureHistory {
    // Parse before applying the metadata limit. The arrays are independent data.
    val review = JSONObject(source)
    val embedded = review.has("versions") || review.has("audit")
    val versions = when (val entries = review.remove("versions")) {
        null -> emptyList()
        is org.json.JSONArray -> List(entries.length()) { index ->
            val entry = entries.getJSONObject(index)
            val revision = UUID.nameUUIDFromBytes("ocr-history:$captureId:$index".toByteArray(Charsets.UTF_8))
            OcrVersion(captureId, index + 1L, revision.toString(), entry.getString("text"),
                entry.getBoolean("manual"), entry.getString("time"))
        }
        else -> throw IllegalArgumentException("Invalid OCR revision list")
    }
    val audit = when (val entries = review.remove("audit")) {
        null -> emptyList()
        is org.json.JSONArray -> List(entries.length()) { index ->
            ReviewAudit(captureId, index + 1L, entries.getJSONObject(index).toString())
        }
        else -> throw IllegalArgumentException("Invalid review audit list")
    }
    val normalized = if (embedded) review.toString() else source
    reviewData(normalized)
    return LegacyCaptureHistory(normalized, versions, audit)
}

private val voiceReviewKeys = setOf("asr", "asrModel", "transcript", "transcriptRevisionLogged")

/** Review controls have a separate write owner from voice, so one cannot clobber the other. */
internal fun mergeReviewWithoutChangingVoice(source: String, latest: String, requested: String): String {
    fun actionFields(value: String): JSONObject = JSONObject(value).apply { voiceReviewKeys.forEach { remove(it) } }
    val sourceAction = actionFields(source)
    val latestAction = actionFields(latest)
    check(sourceAction.toString() == latestAction.toString()) { "Review metadata changed while editing" }
    return actionFields(requested).apply {
        val latestValues = JSONObject(latest)
        for (key in voiceReviewKeys) if (latestValues.has(key)) put(key, latestValues.get(key))
    }.toString()
}

internal const val TRANSCRIPT_CORRECTION = "enfold.transcript.correction.v1"

internal fun ReviewAudit.transcriptCorrection(): com.enfold.studio.roadmap.transcripts.Revision? =
    runCatching {
        val data = JSONObject(payload)
        if (data.optString("kind") != TRANSCRIPT_CORRECTION) return null
        val text = data.getString("text")
        require(text.isNotBlank() && text.length <= MAX_TEXT)
        com.enfold.studio.roadmap.transcripts.Revision(text, data.optLong("recordedAt", -1).takeIf { it >= 0 }, true)
    }.getOrNull()
