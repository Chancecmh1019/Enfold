package com.enfold.studio

internal data class OcrResult(
    val text: String, val partial: Boolean, val layout: List<OrganizerOcrLine>? = null,
)

internal class BoundedOcrText(private val limit: Int = MAX_OCR, prefix: OcrResult? = null) {
    private val text = StringBuilder(prefix?.text.orEmpty().also { require(it.length <= limit) })
    private var partial = prefix?.partial ?: false

    /** Returns false when the prefix is full and no more pages should be recognized. */
    fun appendPage(page: String): Boolean {
        if (partial) return false
        if (page.isEmpty()) return true
        if (text.isNotEmpty() && !append("\n\n")) return false
        return append(page)
    }

    private fun append(value: String): Boolean {
        val remaining = limit - text.length
        val length = value.length
        var end = minOf(length, remaining)
        if (end in 1 until length && value[end - 1].isHighSurrogate() && value[end].isLowSurrogate()) end--
        text.append(value, 0, end)
        partial = end < length
        return !partial
    }

    fun result() = OcrResult(text.toString(), partial)
}
