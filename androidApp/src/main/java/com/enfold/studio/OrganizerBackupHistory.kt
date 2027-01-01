package com.enfold.studio

import java.time.Instant
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal const val ORGANIZER_HISTORY_KIND = "enfold.organizer.history.v1"
internal const val ORGANIZER_LEGACY_BLOCK_KIND = "enfold.organizer.legacy-block.v1"
private const val MAX_HISTORY_TEXT = 1_048_576
private const val HISTORY_PIECE = 24_000
private const val MAX_HISTORY_PIECES = MAX_HISTORY_TEXT / (HISTORY_PIECE - 1) + 2

internal data class OrganizerHistoryPart(
    val number: Long, val recordedAt: String?, val index: Int, val total: Int, val text: String,
) {
    fun payload(): String = JSONObject().put("kind", ORGANIZER_HISTORY_KIND)
        .put("number", number).put("at", recordedAt ?: JSONObject.NULL)
        .put("part", index).put("parts", total).put("text", text).toString()
}

internal fun organizerHistoryParts(number: Long, recordedAt: String?, text: String): List<OrganizerHistoryPart> {
    require(text.length <= MAX_HISTORY_TEXT && (number == 0L || text.isNotBlank()))
    // Check UTF-16 before yielding data, rather than accepting silent encoder replacement.
    text.encodeToByteArray(throwOnInvalidSequence = true)
    validateOrganizerTime(number, recordedAt)
    val pieces = ArrayList<String>()
    var start = 0
    do {
        var end = minOf(start + HISTORY_PIECE, text.length)
        if (end < text.length && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) end--
        pieces += text.substring(start, end)
        start = end
    } while (start < text.length)
    return pieces.mapIndexed { index, value -> OrganizerHistoryPart(number, recordedAt, index, pieces.size, value) }
}

internal fun JSONObject.organizerHistoryPart(): OrganizerHistoryPart? {
    if (optString("kind") != ORGANIZER_HISTORY_KIND) return null
    fun integral(key: String): Long {
        val value = get(key)
        require(value is Int || value is Long) { "Invalid organizer history number" }
        return (value as Number).toLong()
    }
    val number = integral("number")
    val at = if (get("at") == JSONObject.NULL) null else get("at") as String
    validateOrganizerTime(number, at)
    val index = integral("part")
    val total = integral("parts")
    require(total in 1..MAX_HISTORY_PIECES.toLong() && index in 0 until total)
    val text = get("text") as String
    require(text.length <= HISTORY_PIECE && (text.isNotEmpty() || total == 1L && number == 0L))
    text.encodeToByteArray(throwOnInvalidSequence = true)
    return OrganizerHistoryPart(number, at, index.toInt(), total.toInt(), text)
}

private fun validateOrganizerTime(number: Long, at: String?) {
    require(number in 0 until Long.MAX_VALUE && (at == null) == (number == 0L))
    if (at != null) {
        require(at.length <= 64)
        Instant.parse(at)
    }
}

/** Validates a capture's ordered organizer rows as they are staged, without keeping text. */
internal class OrganizerArchiveSequence {
    private var number = 0L
    private var nextIndex = 0
    private var total = 0
    private var at: String? = null
    private var characters = 0
    private var hasText = false

    fun accept(part: OrganizerHistoryPart) {
        require(part.number == number && part.index == nextIndex) { "Missing or unordered organizer history" }
        if (nextIndex == 0) {
            total = part.total
            at = part.recordedAt
            characters = 0
            hasText = false
        }
        require(part.total == total && part.recordedAt == at) { "Inconsistent organizer history" }
        characters += part.text.length
        hasText = hasText || part.text.isNotBlank()
        require(characters <= MAX_HISTORY_TEXT)
        nextIndex++
        if (nextIndex == total) {
            require(number == 0L || hasText)
            number++
            nextIndex = 0
        }
    }

    fun finish() {
        require(nextIndex == 0 && number >= 2L) { "Incomplete organizer history" }
    }
}

internal fun ReviewAudit.organizerInternal(): Boolean = JSONObject(payload).optString("kind")
    .let { it == ORGANIZER_HISTORY_KIND || it == ORGANIZER_LEGACY_BLOCK_KIND }

private const val AUDIT_PAGE = 16

/** Reuse the capture store's paged audit API, without changing any Room query or schema. */
internal suspend fun CaptureQueries.visitAuditNewest(id: String, visit: (ReviewAudit) -> Boolean) {
    var offset = 0
    while (true) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val entries = reviewAudit(id, offset, AUDIT_PAGE)
        for (entry in entries) if (!visit(entry)) return
        if (entries.size < AUDIT_PAGE) return
        offset = Math.addExact(offset, entries.size)
    }
}

internal suspend fun CaptureQueries.hasOrganizerHistory(id: String, includeLegacyBlock: Boolean = false): Boolean {
    var found = false
    visitAuditNewest(id) { row ->
        val kind = JSONObject(row.payload).optString("kind")
        found = kind == ORGANIZER_HISTORY_KIND || includeLegacyBlock && kind == ORGANIZER_LEGACY_BLOCK_KIND
        !found
    }
    return found
}

internal suspend fun CaptureQueries.actionAudit(id: String, skip: Int, limit: Int): List<ReviewAudit> {
    var remaining = skip
    val result = mutableListOf<ReviewAudit>()
    visitAuditNewest(id) { row ->
        if (!row.organizerInternal()) {
            if (remaining > 0) remaining-- else result += row
        }
        result.size < limit
    }
    return result
}

internal suspend fun CaptureQueries.readOrganizerOriginal(id: String): String? {
    var cursor = 0L
    val text = StringBuilder()
    var count = 0
    var expected = 0
    while (true) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val page = reviewAuditAfter(id, cursor)
        for (entry in page) {
            val part = JSONObject(entry.payload).organizerHistoryPart() ?: continue
            check(part.number == 0L && part.index == count)
            if (count == 0) expected = part.total
            check(part.total == expected)
            text.append(part.text)
            count++
            if (count == expected) return text.toString()
        }
        if (page.isEmpty()) {
            check(count == 0)
            return null
        }
        cursor = page.last().position
    }
}
