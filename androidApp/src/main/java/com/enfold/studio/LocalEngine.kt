package com.enfold.studio

import com.enfold.studio.shared.SearchText
import java.net.URI
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class Fact(val type: String, val value: String, val span: IntRange)
internal sealed interface Decision {
    data class Evidence(val source: String, val facts: List<Fact>) : Decision
    data object Abstain : Decision
    data object Unavailable : Decision
    data object Failed : Decision
}

internal interface DecisionEngine : AutoCloseable {
    val id: String
    fun available(): Boolean
    suspend fun warmUp()
    suspend fun run(source: Capture): Decision
    fun cancel()
}

internal class RuleEngine : DecisionEngine {
    override val id = "literal-v1"
    @Volatile private var cancelled = false
    override fun available() = !cancelled
    override suspend fun warmUp() { cancelled = false }
    override fun cancel() { cancelled = true }
    override fun close() = cancel()

    private val rules = mapOf(
        "currency" to Regex("""(?:NT\$|TWD|USD|EUR|新臺幣|新台幣)\s*\d+(?:,\d{3})*(?:\.\d+)?(?![\d,])"""),
        "email" to Regex("""[A-Za-z0-9_.+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""),
        "url" to Regex("""https?://[a-zA-Z0-9./?%&=+_:#~-]+"""),
        "phone" to Regex("""(?<!\d)(?:09|\+886[ -]?9)\d{2}[ -]?\d{3}[ -]?\d{3}(?!\d)"""),
        "address" to Regex("""[\p{IsHan}]{2,3}[縣市][\p{IsHan}]{1,8}[區鎮鄉市][\p{IsHan}\d]{1,18}[街路]\d{1,5}號"""),
        "quantity" to Regex("""\d+(?:\.\d+)?\s*(?:kg|km|ml|公斤|公里|公升|公克|份)"""),
    )

    override suspend fun run(source: Capture): Decision {
        if (source.excluded || source.trashed) return Decision.Abstain
        if (cancelled) return Decision.Unavailable
        val text = source.evidence()
        val matches = mutableListOf<Fact>()
        for ((type, regex) in rules) {
            currentCoroutineContext().ensureActive()
            if (cancelled) return Decision.Unavailable
            for (m in regex.findAll(text).take(12)) {
                if (m.value.length > 512) continue
                if (type == "url" && runCatching { URI(m.value).host }.getOrNull() == null) continue
                matches += Fact(type, m.value, m.range)
            }
        }
        val date = source.proposal()
        if (date.date != null && date.span != null) matches += Fact("date", text.substring(date.span), date.span)
        return if (matches.isEmpty()) Decision.Abstain else Decision.Evidence(source.id, matches.sortedBy { it.span.first })
    }
}

internal fun Capture.matchReason(q: String): Int {
    fun String?.matchesTerm() = this != null && q in SearchText.normalize(this)
    return when {
        title.matchesTerm() -> R.string.title
        text.matchesTerm() -> R.string.original
        searchableOcr().matchesTerm() -> R.string.ocr_heading
        transcript().matchesTerm() -> R.string.transcript
        note.matchesTerm() -> R.string.note
        else -> R.string.kind_file
    }
}

internal fun Capture.rank(q: String) = when {
    SearchText.normalize(title) == q -> 5
    matchReason(q) == R.string.title -> 4
    matchReason(q) == R.string.original -> 3
    matchReason(q) == R.string.ocr_heading -> 2
    else -> 1
}
