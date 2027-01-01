package com.enfold.studio.roadmap.tables

import com.enfold.studio.Capture
import com.enfold.studio.csv
import com.enfold.studio.hex
import com.enfold.studio.expired
import com.enfold.studio.reviewData
import java.security.MessageDigest

internal enum class Lane { Original, Ocr, OcrCorrection, Asr, TranscriptCorrection }
internal enum class Field(vararg val labels: String) {
    Vendor("Vendor", "商家"), Total("Total", "總計"), Quantity("Quantity", "數量"),
    Event("Event", "活動"), Date("Date", "日期"), Place("Place", "地點"),
    Task("Task", "事項"), Deadline("Deadline", "期限"), Status("Status", "狀態")
}

internal enum class Template(vararg val fields: Field) {
    Expense(Field.Vendor, Field.Total, Field.Quantity),
    Appointment(Field.Event, Field.Date, Field.Place),
    Notice(Field.Task, Field.Deadline, Field.Status)
}

internal data class Locator(val start: Int, val end: Int, val page: Int?, val span: String?)
internal data class Source(val id: String, val lane: Lane, val sha256: String, val asset: String? = null)
internal data class Citation(val source: Source, val start: Int, val end: Int, val locator: Locator?) {
    fun resolve(row: Capture?): String? {
        val live = row?.snapshot(source.lane) ?: return null
        if (live.source != source || !live.text.valid(start, end)) return null
        if (locator != null && (!live.text.valid(locator.start, locator.end) ||
                locator.start > start || locator.end < end)) return null
        return live.text.substring(start, end)
    }
}

private fun String.valid(a: Int, b: Int) =
    a >= 0 && b in 1..length && a < b && !this[a].isLowSurrogate() && !this[b - 1].isHighSurrogate()

private data class Snapshot(val source: Source, val text: String)

private fun Capture.snapshot(lane: Lane): Snapshot? {
    if (trashed || excluded || expired() || id.isBlank()) return null
    val data = runCatching { reviewData(review) }.getOrNull() ?: return null
    if (data.optString("zone") == "private") return null
    val value = when (lane) {
        Lane.Original -> text
        Lane.Ocr -> ocrText
        Lane.OcrCorrection -> ocrCorrection
        Lane.Asr -> voiceSource()?.let { data.opt("asr") as? String }
        Lane.TranscriptCorrection -> voiceSource()?.let { data.opt("transcript") as? String }
    } ?: return null
    if (value.isBlank() || value.length > 65536) return null
    val bytes = value.encodeToByteArray()
    if (bytes.decodeToString() != value) return null
    val original = when (lane) {
        Lane.Ocr, Lane.OcrCorrection -> asset
        Lane.Asr, Lane.TranscriptCorrection -> voiceSource()
        Lane.Original -> null
    }
    return Snapshot(Source(id, lane, MessageDigest.getInstance("SHA-256").digest(bytes).hex(), original), value)
}

internal enum class Review { Unknown, Suggested, Accepted, Corrected, Rejected }
internal data class Cell(val field: Field, val value: String, val citation: Citation?, val state: Review)

private val line = Regex("""(?m)^([^:：\r\n]{1,32})[:：]([^\r\n]*)""")
private val ambiguous = Regex("""[?？~～]|或|待定|不確定|可能|大約|未定|\b(or|maybe|unknown|approx|tbd)\b""", RegexOption.IGNORE_CASE)
private val amount = Regex("""(?:NT[$]|TWD|USD|EUR|新臺幣|新台幣)\s*[+-]?(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d+)?""")
private val quantity = Regex("""\d+(?:\.\d+)?\s*(?:kg|ml|份|公斤|公克|件)""")

private fun Field.accepts(value: String): Boolean {
    if (value.isBlank() || value.length > 512 || ambiguous.containsMatchIn(value)) return false
    return when (this) {
        Field.Total -> amount.matches(value)
        Field.Quantity -> quantity.matches(value)
        Field.Date, Field.Deadline -> runCatching { java.time.LocalDate.parse(value) }.isSuccess
        else -> true
    }
}

internal class TableRow private constructor(val source: Source, val cells: List<Cell>) {
    companion object {
        fun draft(row: Capture, lane: Lane, template: Template, metadata: List<Locator> = emptyList()): TableRow? {
            val (source, text) = row.snapshot(lane) ?: return null
            if (metadata.any { !text.valid(it.start, it.end) }) return null
            val matches = line.findAll(text).toList()
            return TableRow(source, template.fields.map { field ->
                val group = matches.singleOrNull { m ->
                    field.labels.any { it.equals(m.groupValues[1].trim(), ignoreCase = true) }
                }?.groups?.get(2)
                val value = group?.value?.trim().orEmpty()
                if (group == null || !field.accepts(value)) {
                    Cell(field, "", null, Review.Unknown)
                } else {
                    val start = group.range.first + group.value.indexOf(value)
                    val end = start + value.length
                    val meta = metadata.singleOrNull { it.start <= start && end <= it.end }
                    Cell(field, value, Citation(source, start, end, meta), Review.Suggested)
                }
            })
        }
    }

    private fun change(field: Field, transform: (Cell) -> Cell) =
        TableRow(source, cells.map { if (it.field == field) transform(it) else it })

    fun edit(field: Field, value: String) = change(field) {
        if (value.length > 512) return@change it
        it.copy(value = value, state = if (value.isBlank()) Review.Unknown else Review.Corrected)
    }
    fun reject(field: Field) = change(field) { it.copy(value = "", state = Review.Rejected) }
    fun accept(field: Field) = change(field) {
        if (it.state == Review.Suggested) it.copy(state = Review.Accepted) else it
    }
    fun current(row: Capture?) = row?.snapshot(source.lane)?.source == source
    fun ready() = cells.none { it.state == Review.Suggested }
}

internal enum class Format { Csv, Markdown }

private fun String.markdown() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    .replace("\\", "\\\\").replace("|", "&#124;").replace("[", "&#91;").replace("]", "&#93;")
    .replace("\r\n", "\n").replace('\r', '\n').replace("\n", "<br>")

internal fun renderReviewed(rows: List<TableRow>, format: Format, latest: (String) -> Capture?): String? {
    if (rows.isEmpty()) return null
    val lines = mutableListOf(listOf("Capture", "Lane", "Field", "Value", "Review", "Start", "End", "Page", "Span", "SHA256"))
    for (row in rows) {
        val capture = latest(row.source.id)
        if (!row.ready() || !row.current(capture)) return null
        for (cell in row.cells) {
            val ref = cell.citation.takeIf { cell.state == Review.Accepted }
            if (cell.state == Review.Accepted && ref?.resolve(capture) != cell.value) return null
            lines.add(listOf(row.source.id, row.source.lane.name, cell.field.name, cell.value, cell.state.name,
                ref?.start?.toString().orEmpty(), ref?.end?.toString().orEmpty(),
                ref?.locator?.page?.toString().orEmpty(), ref?.locator?.span.orEmpty(), row.source.sha256))
        }
    }
    return when (format) {
        Format.Csv -> lines.joinToString("") { it.csv() }
        Format.Markdown -> lines.apply { add(1, List(first().size) { "---" }) }
            .joinToString("\n") { it.joinToString(" | ", "| ", " |") { value -> value.markdown() } }
    }
}
