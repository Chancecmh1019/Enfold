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
