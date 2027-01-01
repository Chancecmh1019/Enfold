package com.enfold.studio

import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class DesktopExcerpt(
    val id: String, val title: String, val excerpt: String, val field: String, val expires: String,
)

internal data class DesktopExcerptSnapshot(val collectionId: String, val items: List<DesktopExcerpt>) {
    fun encode(): String = JSONObject().put("format", "enfold-desktop-excerpts").put("schemaVersion", 1)
        .put("collectionId", collectionId).put("items", JSONArray(items.map {
            JSONObject().put("id", it.id).put("title", it.title).put("excerpt", it.excerpt)
                .put("field", it.field).put("expires", it.expires)
        })).toString()
}

internal fun desktopExcerptSnapshot(
    collectionId: String, memberIds: Set<String>, rows: List<Capture>, today: LocalDate = LocalDate.now(),
): DesktopExcerptSnapshot {
    require(isCanonicalUuid(collectionId))
    val items = rows.asSequence().filter { it.id in memberIds && !it.excluded && !it.trashed && isCanonicalUuid(it.id) }
        .mapNotNull { row ->
            val review = reviewData(row.review)
            if (review.opt("mcp") != true || review.optString("zone") !in setOf("personal", "work")) return@mapNotNull null
            val expires = review.optString("expires")
            if (expires.isNotEmpty()) {
                val date = runCatching { LocalDate.parse(expires) }.getOrNull() ?: return@mapNotNull null
                if (date.toString() != expires || date.isBefore(today)) return@mapNotNull null
            }
            val original = row.text?.takeIf(String::isNotBlank)
            val text = original ?: row.searchableOcr()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            DesktopExcerpt(row.id, row.title.codePointPrefix(160), text.codePointPrefix(240),
                if (original != null) "text" else "ocr", expires)
        }.take(1001).toList()
    require(items.size <= 1000)
    return DesktopExcerptSnapshot(collectionId, items)
}

private fun isCanonicalUuid(value: String) = runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)
private fun String.codePointPrefix(limit: Int) = substring(0, offsetByCodePoints(0, minOf(limit, codePointCount(0, length))))
