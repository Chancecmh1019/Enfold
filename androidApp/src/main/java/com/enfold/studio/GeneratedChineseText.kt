package com.enfold.studio

import com.github.houbb.opencc4j.util.ZhTwConverterUtil
import java.util.Locale

/**
 * Normalizes generated text only. Do not apply to originals, OCR, backups, or user edits.
 * Taiwan phrase conversion is not language detection, fact checking, or proofreading.
 */
internal object GeneratedChineseText {
    fun draft(text: String, targetChinese: Boolean): String =
        if (targetChinese) normalize(text) else text

    // These are machine-readable literals, not Chinese punctuation.
    private val literal = Regex(
        """`+[^`\n]+`+|https?://[^\s，。！？；：「」『』、（）【】《》]+|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}|(?<![A-Za-z0-9])\d+(?:[.:/]\d+)+""",
    )
    private val asciiPunctuation = """!"#$%&'()*+,-./:;<=>?@[\]^_`{|}~"""

    fun organizerInput(text: String): String = text.lineSequence().joinToString("\n") { line ->
        if (line.none(::isHan) || line.any(::isNonMandarinSyllabary)) line
        else buildString {
            var offset = 0
            literal.findAll(line).forEach { match ->
                append(chineseProse(line.substring(offset, match.range.first)))
                val value = match.value
                val preserved = if (value.startsWith("http")) value.trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}') else value
                append(preserved)
                append(chineseProse(value.drop(preserved.length)))
                offset = match.range.last + 1
            }
            append(chineseProse(line.substring(offset)))
        }
    }

    private fun chineseProse(text: String) = buildString {
        ZhTwConverterUtil.toTraditional(text).forEach { c ->
            append(when {
                c == '.' -> '。'
                c in asciiPunctuation -> (c.code + 0xFEE0).toChar()
                else -> c
            })
        }
    }

    fun organizerTitle(text: String, locale: Locale): String =
        // A kana-free Japanese title may still be Japanese. Never transliterate it.
        if (locale.language in setOf("ja", "ko")) text else organizerInput(text)

    fun mandarinTranscript(text: String): String = normalize(text)

    private fun normalize(text: String): String {
        if (text.none(::isHan)) return text
        return text.split('\n').joinToString("\n") { line ->
            // Protect non-Mandarin lines containing Japanese kana or Hangul.
            if (line.none(::isHan) || line.any(::isNonMandarinSyllabary)) line
            else ZhTwConverterUtil.toTraditional(line)
        }
    }

    private fun isHan(c: Char): Boolean =
        c in '\u3400'..'\u4dbf' || c in '\u4e00'..'\u9fff' || c in '\uf900'..'\ufaff'

    private fun isNonMandarinSyllabary(c: Char): Boolean =
        c in '\u3041'..'\u3096' || c in '\u30a1'..'\u30fa' ||
            c in '\u31f0'..'\u31ff' || c in '\uff66'..'\uff9f' ||
            c in '\u1100'..'\u11ff' || c in '\u3131'..'\u318e' || c in '\uac00'..'\ud7a3'
}
