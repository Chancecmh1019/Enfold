package com.enfold.studio

import java.net.URI
import java.util.Locale

internal data class OfflineLink(val value: String, val host: String)

/** Validate locally; never open, resolve DNS, expand, or follow the pasted address. */
internal fun offlineLink(value: String): OfflineLink? {
    val text = value.trim()
    if (text.length !in 1..2048 || text.any { it.isWhitespace() || it.isISOControl() }) return null
    val uri = runCatching { URI(text) }.getOrNull() ?: return null
    val protocol = uri.scheme?.lowercase(Locale.ROOT)
    val host = uri.host?.takeIf(String::isNotBlank) ?: return null
    if (protocol !in setOf("http", "https") || uri.rawUserInfo != null || uri.port > 65535) return null
    return OfflineLink(text, host)
}

private val sharedAddresses = Regex(
    """\bhttps?://[^\s<>"，。！？；：、「」『』（）【】《》]+""", RegexOption.IGNORE_CASE,
)

/** Select browser targets without changing the saved text or accessing the network. */
internal fun sharedWebLinks(text: String, limit: Int = 5): List<OfflineLink> {
    require(limit > 0)
    offlineLink(text)?.let { return listOf(it) }
    return sharedAddresses.findAll(text).mapNotNull { match ->
        val candidate = match.value.trimEnd('.', ',', ';', '!', '?', '\'', '。')
        val balanced = candidate.trimEnd(')').let { prefix ->
            val closing = (candidate.length - prefix.length)
                .coerceAtMost((prefix.count { it == '(' } - prefix.count { it == ')' }).coerceAtLeast(0))
            prefix + ")".repeat(closing)
        }
        offlineLink(balanced)
    }.distinctBy { it.value }.take(limit).toList()
}


/** A returned link, or a page with no prose, is not evidence for the local model. */
internal fun downloadedWebContent(text: String?, requestedUrl: String): String? {
    val readable = text?.trim()?.takeIf(String::isNotBlank) ?: return null
    if (readable == requestedUrl || offlineLink(readable) != null) return null
    val withoutUrls = sharedAddresses.replace(readable, "")
    return readable.takeIf { withoutUrls.any(Char::isLetterOrDigit) }
}

/** Keep the original address unchanged; fetch only a public HTTPS version of it. */
internal fun secureReadingAddress(address: String): String? {
    val link = offlineLink(address) ?: return null
    val uri = URI(link.value)
    if (uri.scheme.equals("https", ignoreCase = true)) return link.value
    if (uri.port != -1 && uri.port != 80) return null
    val path = uri.rawPath.orEmpty()
    val query = uri.rawQuery?.let { "?$it" }.orEmpty()
    return "https://${uri.host}$path$query"
}
