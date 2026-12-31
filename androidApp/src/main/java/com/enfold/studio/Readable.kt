package com.enfold.studio

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal enum class Readable(val label: Int, val mime: String, val suffix: String) {
    Originals(R.string.only_originals, "application/zip", "zip"),
    Markdown(R.string.read_markdown, "text/markdown", "md"),
    Csv(R.string.read_csv, "text/csv", "csv"),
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
    }

    fun append(row: Capture, asset: (String) -> java.io.File) {
        val date = java.time.Instant.ofEpochMilli(row.created).toString()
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
    }
    override fun close() { zip?.close() ?: output.flush() }
}
