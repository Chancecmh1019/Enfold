package com.enfold.studio

import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal enum class Readable(val label: Int, val mime: String, val suffix: String) {
    Originals(R.string.only_originals, "application/zip", "zip"),
    Markdown(R.string.read_markdown, "text/markdown", "md"),
    Csv(R.string.read_csv, "text/csv", "csv"),
    Evidence(R.string.read_evidence, "text/csv", "csv"),
}

// A quoted CSV field can still be a spreadsheet expression. Test the first
// significant character including Unicode whitespace, BOM and control prefixes.
internal fun csvCell(value: String): String {
    val first = value.dropWhile { it.isWhitespace() || it.isISOControl() || it.category == CharCategory.FORMAT }.firstOrNull()
    val protect = first != null && first in "=+-@＝＋－＠" || value.firstOrNull() in listOf('\t', '\r', '\n')
    return "\"" + (if (protect) "'" else "") + value.replace("\"", "\"\"") + "\""
}

internal fun List<String>.csv() = joinToString(",", postfix = "\r\n", transform = ::csvCell)

internal class ReadableWriter(private val output: OutputStream, private val format: Readable) : AutoCloseable {
    private val zip = if (format == Readable.Originals) ZipOutputStream(output.buffered()) else null
    init {
        if (format == Readable.Csv) output.write(listOf("ID", "UTC", "Title", "Original", "File",
            "SHA256", "OCR", "Correction", "Note", "Transcript").csv().toByteArray())
        if (format == Readable.Evidence) output.write(listOf("Capture ID", "Capture UTC", "Capture Kind",
            "Capture Source", "Asset SHA256", "Evidence Lane", "Evidence SHA256",
            "Start UTF16", "End UTF16 Exclusive", "Text").csv().toByteArray())
    }

    suspend fun append(
        row: Capture,
        asset: (String) -> java.io.File,
        organizerMarkdown: (suspend (Capture, (String, String) -> Unit) -> Unit)? = null,
    ) {
        val date = java.time.Instant.ofEpochMilli(row.created).toString()
        if (format == Readable.Evidence) {
            row.forEachEvidenceLine(date) { fields -> output.write(fields.csv().toByteArray()) }
            return
        }
        if (zip != null) {
            val ext = if (row.asset == null) "txt" else row.name.orEmpty().substringAfterLast('.', "")
                .takeIf { it.matches(Regex("[a-zA-Z0-9]{1,10}")) } ?: "bin"
            zip.putNextEntry(ZipEntry("${java.util.UUID.fromString(row.id)}.$ext"))
            if (row.asset == null) zip.write(requireNotNull(row.text).toByteArray())
            else asset(row.asset).inputStream().use { transfer(it, zip, MAX_ASSET) }
            zip.closeEntry()
            return
        }
        val fields = listOf(row.id, date, row.title, row.text, row.name, row.asset, row.ocrText,
            row.ocrCorrection, row.note, row.transcript()).map { it.orEmpty() }
        val content = if (format == Readable.Csv) fields.csv() else buildString {
            append("## $date · ${row.id}\n\n")
            for ((i, label) in listOf("Title", "Original", "File", "SHA256", "OCR", "Correction", "Note", "Transcript").withIndex()) {
                val value = fields[i+2]
                if (value.isNotEmpty()) {
                    append("$label\n\n")
                    value.lineSequence().forEach { append("    $it\n") }
                    append("\n")
                }
            }
        }
        output.write(content.toByteArray())
        if (format == Readable.Markdown && !row.trashed && !row.excluded &&
            runCatching { reviewData(row.review).optString("zone") != "private" }.getOrDefault(false)
        ) organizerMarkdown?.invoke(row) { heading, value ->
            if (value.isNotEmpty()) {
                output.write("### $heading\n\n".toByteArray())
                value.lineSequence().forEach { output.write("    $it\n".toByteArray()) }
                output.write('\n'.code)
            }
        }
    }
    override fun close() { zip?.close() ?: output.flush() }
}


/** Evidence spans index the exact saved lane, not a normalized or model-generated copy. */
private fun Capture.forEachEvidenceLine(date: String, emit: (List<String>) -> Unit) {
    if (trashed || excluded) return
    val review = runCatching { reviewData(review) }.getOrNull() ?: return
    if (review.optString("zone") == "private") return
    data class Lane(val key: String, val source: String?, val assetHash: String?)
    val voice = voiceSource()
    val lanes = listOf(
        Lane("original", text, asset),
        Lane("ocr", ocrText, asset),
        Lane("ocr_correction", ocrCorrection, asset),
        Lane("recognition", voice?.let { review.optString("asr") }, voice),
        Lane("transcript_correction", voice?.let { review.optString("transcript") }, voice),
    )
    for (lane in lanes) {
        val sourceText = lane.source?.takeIf(String::isNotBlank) ?: continue
        val digest = MessageDigest.getInstance("SHA-256").digest(sourceText.encodeToByteArray()).hex()
        var start = 0
        while (start < sourceText.length) {
            var end = start
            while (end < sourceText.length && sourceText[end] != '\r' && sourceText[end] != '\n') end++
            val value = sourceText.substring(start, end)
            if (value.isNotBlank()) emit(listOf(id, date, kind, source, lane.assetHash.orEmpty(), lane.key,
                digest, start.toString(), end.toString(), value))
            start = end + when {
                end == sourceText.length -> 0
                sourceText[end] == '\r' && sourceText.getOrNull(end + 1) == '\n' -> 2
                else -> 1
            }
        }
    }
}
