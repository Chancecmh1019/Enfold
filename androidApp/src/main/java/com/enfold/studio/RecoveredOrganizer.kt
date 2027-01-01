package com.enfold.studio

import org.json.JSONObject

internal data class OrganizerDraft(val title: String, val category: String, val evidence: List<String>)

internal object RecoveredOrganizer {
    private val categories = setOf("work", "study", "personal", "reference", "general")

    fun excerpts(source: String): List<String> = source.take(LocalSummary.inputLimit)
        .splitToSequence('\n', '。', '；', ';')
        .map(String::trim).filter(String::isNotBlank)
        .distinct().take(8).toList()

    fun read(json: String, originals: List<String>, traditionalChinese: Boolean): OrganizerDraft {
        val output = JSONObject(json)
        val title = output.getString("title").trim()
        val category = output.getString("category")
        require(title.length in 1..96 && title.none(Char::isISOControl) && category in categories)
        val indices = output.getJSONArray("highlights")
        require(indices.length() in 1..4)
        val evidence = (0 until indices.length()).map { i ->
            val index = indices.get(i) as? Int ?: error("Expected a source line index")
            require(index in 1..originals.size)
            originals[index - 1]
        }.distinct()
        return OrganizerDraft(GeneratedChineseText.draft(title, traditionalChinese), category, evidence)
    }
}
