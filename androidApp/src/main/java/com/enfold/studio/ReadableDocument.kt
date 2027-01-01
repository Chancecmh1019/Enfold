package com.enfold.studio

import java.io.InputStream

internal val readableDocumentMimeTypes
    get() = arrayOf("application/pdf", "text/plain", "text/markdown", "text/x-markdown")

internal data class ReadableDocument(val kind: String, val mime: String)
internal class UnsupportedCaptureFile : IllegalArgumentException()
internal class UnreadableCaptureFile : IllegalArgumentException()

internal fun normalizedCaptureMime(value: String?) = value?.substringBefore(';')?.trim()?.lowercase()

internal fun readableDocument(name: String?, mime: String?): ReadableDocument? {
    val declared = normalizedCaptureMime(mime)
    val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
    val indicated = when (extension) {
        "pdf" -> "application/pdf"
        "txt", "text" -> "text/plain"
        "md", "markdown" -> "text/markdown"
        "" -> null
        else -> return null
    }
    val allowed = when (declared) {
        null, "", "application/octet-stream" -> indicated
        "text/plain" -> indicated.takeIf { it == "text/markdown" } ?: declared
        "text/x-markdown", "text/markdown" -> "text/markdown"
        "application/pdf" -> declared
        else -> return null
    } ?: return null
    if (indicated != null && indicated != allowed) return null
    return ReadableDocument(if (allowed == "application/pdf") "pdf" else "file", allowed)
}

/** Inspect the bounded, staged bytes, not just a provider's claimed MIME type. */
internal fun isReadableUtf8(input: InputStream): Boolean = try {
    java.io.InputStreamReader(input, Charsets.UTF_8.newDecoder()).use { reader ->
        val chars = CharArray(4096)
        var hasText = false
        while (true) {
            val size = reader.read(chars)
            if (size < 0) break
            for (i in 0 until size) {
                val char = chars[i]
                if (char.isISOControl() && char !in "\t\r\n\u000c") return false
                if (!char.isWhitespace() && char != '\uFEFF') hasText = true
            }
        }
        hasText
    }
} catch (_: java.nio.charset.CharacterCodingException) {
    false
}
