package com.enfold.studio

import java.time.LocalDate

internal data class EvidenceDate(val quote: String, val needsReview: Boolean)

internal data class RecoveredEvidence(
    val dates: List<EvidenceDate>, val actions: List<String>,
    val table: List<List<String>>, val branches: List<Pair<String, List<String>>>,
) {
    companion object {
        private val cutoff = Regex("""(?<![0-9０-９])(?:24|２４)\s*(?:[:：]\s*(?:00|００)|時)""")
        private val range = Regex("""(?:至|到|[~～〜–—]|\bto\b)""", RegexOption.IGNORE_CASE)
        private val action = Regex(
            """^(?:(?:請|務必|須|需(?!要)|應(?!該是)|不要|不得|禁止|不必)\s*\S|(?:please|must|do not|submit|bring|register|send|cancel)\b)""",
            RegexOption.IGNORE_CASE,
        )
        private val marker = Regex("""^\s*(?:[-*]|\d{1,3}[.)、])\s*""")
        private val branch = Regex("""^\s+(?:[-*]|\d{1,3}[.)、])\s+(.+)$""")
        private val separator = Regex("""^:?-{3,}:?$""")

        fun from(source: String, reference: LocalDate): RecoveredEvidence {
            val lines = source.take(24_000).lineSequence().take(400).toList()
            val clauses = lines.asSequence().flatMap { line -> line.splitToSequence('。', '；', ';') }
                .map { marker.replaceFirst(it.trim(), "") }.filter { it.isNotBlank() && it.length <= 300 }.toList()
            val dates = clauses.mapNotNull { quote ->
                val parsed = LocaleParser.parse(quote, reference)
                val hasCutoff = cutoff.containsMatchIn(quote)
                if (OrganizerSignals.isInterfaceLine(quote)) null
                else if (parsed.date == null && parsed.time == null && !parsed.ambiguous && !hasCutoff) null
                else EvidenceDate(quote, parsed.requiresYearConfirmation || parsed.ambiguous || parsed.date == null ||
                    hasCutoff || range.containsMatchIn(quote))
            }.distinct().take(6)
            val actions = clauses.filter { action.containsMatchIn(it) }.distinct().take(6)

            val table = lines.windowed(2).firstNotNullOfOrNull { (header, rule) ->
                val columns = cells(header)
                if (columns.size !in 2..5 || cells(rule).size != columns.size ||
                    !cells(rule).all(separator::matches)) null
                else {
                    val index = lines.indexOf(rule)
                    (listOf(columns) + lines.drop(index + 1).takeWhile { cells(it).size == columns.size }
                        .take(6).map(::cells)).takeIf { it.size > 1 }
                }
            }.orEmpty()

            var heading: String? = null
            val groups = linkedMapOf<String, MutableList<String>>()
            for (line in lines) {
                val item = branch.matchEntire(line)?.groupValues?.get(1)?.trim()
                if (item != null && item.length <= 160 && heading != null) {
                    val entries = groups.getOrPut(heading) { mutableListOf() }
                    if (entries.size < 5) entries += item
                } else {
                    heading = if (line.isNotBlank() && line.first().isWhitespace().not()) {
                        line.trim().removePrefix("### ").removePrefix("## ").removePrefix("# ")
                            .takeIf { it.length in 1..90 && '|' !in it }
                    } else null
                }
            }
            return RecoveredEvidence(dates, actions, table, groups.entries.take(4).map { it.key to it.value })
        }

        private fun cells(line: String): List<String> {
            if ('|' !in line) return emptyList()
            return line.trim().removePrefix("|").removeSuffix("|").split('|').map(String::trim)
        }
    }
}
