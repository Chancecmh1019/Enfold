package com.enfold.studio

/** Formats newly recognized reading text only, never an original or a user's correction. */
internal object OcrReadingText {
    data class Page(val text: String, val layout: List<OrganizerOcrLine>?)

    private val literals = Regex(
        """`[^`\n]+`|(?i:https?://|www\.)[A-Za-z0-9/?=&%#~:;+,._@!$*'()\[\]-]+|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}|(?<![A-Za-z0-9])\d+(?:[.:/,\-]\d+)+%?|\b[A-Za-z][\w+-]*(?:[./][A-Za-z0-9_+-]+)+\b|(?i:(?:e\.g\.|i\.e\.|Mr\.|Dr\.|vs\.))""",
    )
    private val codeLine = Regex(
        """^\s*(?:```|//|/\*|\#\s|[{}]|(?:val|var|fun|let|const|import|return|def|class|SELECT|FROM|WHERE)\s|[A-Za-z_]\w*\s*\()|[=<>]=|=>|->|&&|\|\|""",
    )
    private val listStart = Regex("""^\s*(?:[-*•·]\s|[（(]?\d+[.)、）．]\s*|第[一二三四五六七八九十\d]+[點條項章節])""")
    private val endOfThought = setOf('。', '！', '？', '；', '!', '?', ';', '.', '：', ':', '…')
    private val fullWidth = mapOf(
        ',' to '，', '.' to '。', '!' to '！', '?' to '？', ':' to '：', ';' to '；',
        '(' to '（', ')' to '）', '[' to '［', ']' to '］', '%' to '％',
    )

    fun format(raw: String, layout: List<OrganizerOcrLine>?): Page {
        if (layout.isNullOrEmpty() || !matchesRaw(raw, layout)) {
            return Page(raw.splitToSequence('\n').joinToString("\n", transform = ::line), null)
        }
        val byBlock = layout.groupBy { it.block }
        // Han-only titles in a Korean/Japanese block are ambiguous. Keep that entire block untouched.
        val preservedBlocks = byBlock.filterValues { lines -> lines.any { it.text.any(::nonChineseSyllabary) } }.keys
        val reading = layout.map { entry ->
            if (entry.block in preservedBlocks) entry else entry.copy(text = line(entry.text))
        }
        return Page(buildString {
            var cursor = 0
            reading.forEachIndexed { index, entry ->
                val rawLine = layout[index].text
                val start = raw.indexOf(rawLine, cursor)
                val gap = raw.substring(cursor, start)
                val before = reading.getOrNull(index - 1)
                if (before != null && entry.block !in preservedBlocks && gap.count { it == '\n' } <= 1 &&
                    isWrap(before, entry, byBlock.getValue(entry.block))) {
                    if (needsSpace(before.text.last(), entry.text.first())) append(' ')
                } else append(gap)
                append(entry.text)
                cursor = start + rawLine.length
            }
            append(raw.substring(cursor))
        }, reading)
    }

    private fun matchesRaw(raw: String, entries: List<OrganizerOcrLine>): Boolean {
        var cursor = 0
        for (entry in entries) {
            if (entry.text.isBlank()) return false
            val start = raw.indexOf(entry.text, cursor)
            if (start < 0 || (cursor until start).any { !raw[it].isWhitespace() }) return false
            cursor = start + entry.text.length
        }
        return (cursor until raw.length).all { raw[it].isWhitespace() }
    }

    internal fun line(text: String): String {
        if (text.none(::han) || text.any(::nonChineseSyllabary) || codeLine.containsMatchIn(text)) return text
        val protected = BooleanArray(text.length)
        for (match in literals.findAll(text)) {
            val value = match.value
            val end = if (value.startsWith("http", true) || value.startsWith("www.", true)) {
                value.trimEnd('.', ',', '!', '?', ';', ':', ')', ']').length
            } else value.length
            for (i in match.range.first until match.range.first + end) protected[i] = true
        }
        val result = StringBuilder(text.length)
        var start = 0
        fun appendSentence(end: Int) {
            val chinese = (start until end).any { !protected[it] && han(text[it]) }
            for (i in start until end) {
                result.append(if (chinese && !protected[i]) fullWidth[text[i]] ?: text[i] else text[i])
            }
            start = end
        }
        for (i in text.indices) {
            if (protected[i] || text[i] !in setOf('.', '!', '?', '。', '！', '？')) continue
            // Existing CJK punctuation splits even without a space; ASCII periods in
            // uninterrupted Latin words do not split them.
            if (text[i] in "。！？" || i == text.lastIndex || text[i + 1].isWhitespace() || han(text[i + 1])) {
                appendSentence(i + 1)
            }
        }
        appendSentence(text.length)
        return result.toString()
    }

    private fun isWrap(before: OrganizerOcrLine, after: OrganizerOcrLine, block: List<OrganizerOcrLine>): Boolean {
        if (before.block != after.block || codeLine.containsMatchIn(before.text) || codeLine.containsMatchIn(after.text) ||
            listStart.containsMatchIn(before.text) || listStart.containsMatchIn(after.text)) return false
        val previous = before.text.trim()
        val next = after.text.trim()
        if (previous.length < 10 || next.isEmpty() || previous.trimEnd('」', '』', '”', '"', '）', ')')
                .lastOrNull() in endOfThought || next.first() in "，。！？；：、") return false
        val beforeLeft = before.left ?: return false
        val afterLeft = after.left ?: return false
        val right = before.right ?: return false
        val blockRight = block.maxOfOrNull { it.right ?: 0 } ?: return false
        val span = blockRight - beforeLeft
        if (span < 100 || right - beforeLeft < span * 0.86 ||
            kotlin.math.abs(afterLeft - beforeLeft) > maxOf(8, (span * 0.04).toInt())) return false
        val beforeTop = before.top ?: return false
        val height = (before.bottom ?: return false) - beforeTop
        val afterTop = after.top ?: return false
        val nextHeight = (after.bottom ?: return false) - afterTop
        val step = afterTop - beforeTop
        if (height <= 0 || nextHeight !in (height * 0.70).toInt()..(height * 1.42).toInt() ||
            step !in (height * 0.68).toInt()..(height * 1.55).toInt()) return false
        val chinese = previous.any(::han) && next.any(::han)
        val latinContinuation = previous.none(::han) && next.none(::han) &&
            next.first() in 'a'..'z' && previous.last().isLetter()
        return chinese || latinContinuation
    }

    private fun needsSpace(left: Char, right: Char): Boolean =
        !left.isWhitespace() && !right.isWhitespace() && (left.isLetterOrDigit() || left in "),]") &&
            right.isLetterOrDigit() && !(han(left) && han(right))

    private fun han(c: Char): Boolean = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN

    private fun nonChineseSyllabary(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
        Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> true
        else -> false
    }
}
