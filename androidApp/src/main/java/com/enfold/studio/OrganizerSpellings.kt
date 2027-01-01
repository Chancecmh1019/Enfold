package com.enfold.studio

/**
 * Personal terms are spelling hints, not facts to insert or a speech-recognition grammar.
 * Bounds apply to native prompt input; the full dictionary remains saved locally.
 */
internal fun organizerSpellings(terms: List<String>, source: List<String>): List<String> =
    terms.asSequence().filter { term ->
        term.isNotBlank() && term.codePointCount(0, term.length) <= 48 &&
            term.none { it.isISOControl() || it in "<>" } &&
            spellingPattern(term).let { match -> source.any(match::containsMatchIn) }
    }.distinct().take(6).toList()

private fun spellingPattern(term: String): Regex {
    fun westernWord(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c.isDigit() || c == '_'
    val left = if (westernWord(term.first())) "(?<![A-Za-z0-9_])" else ""
    val right = if (westernWord(term.last())) "(?![A-Za-z0-9_])" else ""
    return Regex(left + Regex.escape(term) + right, RegexOption.IGNORE_CASE)
}

internal fun preferredTitleSpelling(title: String, matched: List<String>): String {
    val terms = matched.filter(String::isNotBlank).sortedByDescending(String::length)
    if (terms.isEmpty()) return title
    val pattern = terms.joinToString("|") { "(?:${spellingPattern(it).pattern})" }
    return Regex(pattern, RegexOption.IGNORE_CASE).replace(title) { match ->
        terms.first { it.equals(match.value, ignoreCase = true) }
    }
}
