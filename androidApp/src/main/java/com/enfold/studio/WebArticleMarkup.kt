package com.enfold.studio

private val articleTokens = Regex(
    """(?s)<!--.*?(?:-->|$)|<(\/?)([A-Za-z][A-Za-z0-9:-]*)((?:[^<>"']|"[^"]*"|'[^']*')*)>""",
)
private val webAttr = Regex("""(?i)(?:^|\s)([a-z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'<>]+))""")
private val webVoid = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
private val structuralChrome = setOf("nav", "aside", "footer", "form", "button")
private val chromeName = Regex(
    """(?i)(?:^|[\s_-])(?:navbar|navigation|breadcrumb|recommend(?:ed|ation)?|related|trending|newsletter|footer|sidebar|share-buttons|social-share|advertisement|ad-slot|cookie-banner)(?:$|[\s_-])""",
)
private val articleName = Regex("""(?i)(?:^|[\s_-])(?:article[-_](?:body|content|text)|news[-_](?:body|content)|story[-_](?:body|content)|post[-_](?:body|content|text)|entry[-_]content)(?:$|[\s_-])""")
private val headlineTag = Regex("""(?is)<h1(?:\s[^>]*)?>(.*?)</h1\s*>""")
private val paragraphTag = Regex("""(?i)<p(?:\s|>)""")
private val nonspace = Regex("""\s+""")

private data class Scope(val name: String, val from: Int, val openEnd: Int, val rank: Int, val hidden: Boolean)
private data class ArticleRange(val from: Int, val until: Int, val rank: Int)
internal data class WebArticleMarkup(val headline: String?, val body: String)

/** Select a meaningful publisher article before falling back to the general reading copy. */
internal fun selectWebArticleMarkup(html: String): WebArticleMarkup? {
    val hidden = mutableListOf<IntRange>()
    val candidates = mutableListOf<ArticleRange>()
    val stack = mutableListOf<Scope>()
    var hiddenDepth = 0
    fun finish(scope: Scope, closing: Int, end: Int) {
        if (scope.hidden) {
            hiddenDepth--
            if (hiddenDepth == 0) hidden += scope.from until end
        } else if (scope.rank > 0 && hiddenDepth == 0 && closing > scope.openEnd && candidates.size < 64) {
            candidates += ArticleRange(scope.openEnd, closing, scope.rank)
        }
    }
    for (token in articleTokens.findAll(html)) {
        val name = token.groupValues[2].lowercase()
        if (name.isEmpty()) continue
        val beginning = token.range.first
        val end = token.range.last + 1
        if (token.groupValues[1] == "/") {
            val index = stack.indexOfLast { it.name == name }
            if (index >= 0) {
                while (stack.lastIndex > index) finish(stack.removeAt(stack.lastIndex), beginning, beginning)
                finish(stack.removeAt(stack.lastIndex), beginning, end)
            }
            continue
        }
        val raw = token.groupValues[3]
        if (name in webVoid || raw.trimEnd().endsWith("/")) continue
        if (stack.size >= 96) return null
        val attributes = webAttr.findAll(raw).associate { match ->
            match.groupValues[1].lowercase() to match.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()
        }
        val labels = listOfNotNull(attributes["class"], attributes["id"]).joinToString(" ")
        val hiddenHere = name in structuralChrome || attributes["role"] in setOf("navigation", "complementary", "contentinfo") ||
            attributes["aria-hidden"].equals("true", ignoreCase = true) || chromeName.containsMatchIn(labels)
        val rank = when {
            hiddenHere || hiddenDepth > 0 -> 0
            attributes["itemprop"].equals("articleBody", ignoreCase = true) -> 4
            articleName.containsMatchIn(labels) -> 3
            name == "article" -> 2
            name == "main" || attributes["role"] == "main" -> 1
            else -> 0
        }
        if (hiddenHere) hiddenDepth++
        stack += Scope(name, beginning, end, rank, hiddenHere)
    }
    if (hidden.isEmpty() && candidates.isEmpty()) return null
    val spans = hidden.sortedBy(IntRange::first)
    fun clean(start: Int, end: Int): String = buildString {
        var position = start
        for (span in spans) {
            val left = span.first.coerceAtLeast(start)
            val right = (span.last + 1).coerceAtMost(end)
            if (right <= position || left >= end) continue
            if (left > position) append(html, position, left)
            position = right.coerceAtLeast(position)
        }
        if (position < end) append(html, position, end)
    }
    val scored = candidates.mapNotNull { candidate ->
        val markup = clean(candidate.from, candidate.until)
        val paragraphs = paragraphTag.findAll(markup).take(16).count()
        val plainLength = articleTokens.replace(markup, "").replace(nonspace, " ").trim().length
        val qualifies = when (candidate.rank) {
            4 -> plainLength >= 45
            3 -> plainLength >= 80
            2 -> plainLength >= 100
            else -> plainLength >= 200 && paragraphs >= 2
        }
        if (!qualifies) null else Triple(candidate.rank, paragraphs * 80 + plainLength.coerceAtMost(4_000), markup)
    }
    val chosen = scored.maxWithOrNull(compareBy<Triple<Int, Int, String>>({ it.first }, { it.second }))?.third
    val body = chosen ?: clean(0, html.length)
    val headline = headlineTag.find(body)?.groupValues?.get(1) ?: if (chosen != null) {
        headlineTag.findAll(clean(0, html.length)).take(2).toList().singleOrNull()?.groupValues?.get(1)
    } else null
    return WebArticleMarkup(headline, body)
}
