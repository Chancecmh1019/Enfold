package com.enfold.studio

internal enum class PolicyBlockKind { Heading, Paragraph, Bullet }
internal data class PolicyBlock(val kind: PolicyBlockKind, val text: String)
internal data class PolicySpan(val text: String, val bold: Boolean = false, val url: String? = null)

private val policyHeading = Regex("^#{1,6} +(.+)")
private val policyBullet = Regex("^[-*] +(.+)")
private val policyInline = Regex("""\[([^\]]+)\]\(([^)]+)\)|\*\*([^*]+)\*\*""")

/** Only the markdown subset used by the bundled policy is rendered. No HTML or remote images. */
internal fun parsePolicyMarkdown(source: String): List<PolicyBlock> = buildList {
    val paragraph = mutableListOf<String>()
    fun flush() {
        if (paragraph.isNotEmpty()) {
            add(PolicyBlock(PolicyBlockKind.Paragraph, paragraph.joinToString(" ")))
            paragraph.clear()
        }
    }
    for (raw in source.lineSequence()) {
        val line = raw.trim()
        val heading = policyHeading.matchEntire(line)
        val bullet = policyBullet.matchEntire(line)
        when {
            line.isEmpty() -> flush()
            heading != null -> {
                flush()
                // A single top-level document title is supplied by the Settings destination.
                if (!line.startsWith("# ")) add(PolicyBlock(PolicyBlockKind.Heading, heading.groupValues[1]))
            }
            bullet != null -> {
                flush()
                add(PolicyBlock(PolicyBlockKind.Bullet, bullet.groupValues[1]))
            }
            else -> paragraph += line
        }
    }
    flush()
}

internal fun policySpans(text: String): List<PolicySpan> = buildList {
    var offset = 0
    for (match in policyInline.findAll(text)) {
        if (offset < match.range.first) add(PolicySpan(text.substring(offset, match.range.first)))
        val (label, target, bold) = match.destructured
        if (bold.isNotEmpty()) add(PolicySpan(bold, bold = true))
        else {
            val parsed = runCatching { java.net.URI(target) }.getOrNull()
            val https = parsed?.takeIf { it.scheme.equals("https", ignoreCase = true) &&
                it.host != null && it.userInfo == null }?.toString()
            add(PolicySpan(label, url = https))
        }
        offset = match.range.last + 1
    }
    if (offset < text.length) add(PolicySpan(text.substring(offset)))
}
