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

    fun organizerTitle(text: String, locale: Locale): String =
        // A kana-free Japanese title may still be Japanese. Never transliterate it.
        if (locale.language in setOf("ja", "ko")) text else normalize(text)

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
