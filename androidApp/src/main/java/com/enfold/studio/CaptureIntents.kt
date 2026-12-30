package com.enfold.studio

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.FileNotFoundException

internal fun textInput(text: String, source: String): CaptureInput {
    require(text.isNotBlank())
    val url = if (text.length <= MAX_TEXT) runCatching { java.net.URI(text.trim()) }.getOrNull() else null
    val online = url?.scheme?.lowercase() in setOf("http", "https") && url?.host != null
    return CaptureInput(if (online) "url" else "text", source, text = text)
}

internal fun ContentResolver.fileInput(uri: Uri, source: String, mimeHint: String? = null): CaptureInput {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    val name = query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null
    }
    val mime = getType(uri)?.takeUnless { it == "application/octet-stream" } ?: mimeHint
    val kind = when {
        mime?.startsWith("image/") == true || source == "photo" -> "image"
        mime == "application/pdf" || name?.endsWith(".pdf", ignoreCase = true) == true -> "pdf"
        else -> "file"
    }
    return CaptureInput(kind, source, name = name ?: "attachment", mime = mime) {
        openInputStream(uri) ?: throw FileNotFoundException()
    }
}

@Suppress("DEPRECATION")
internal fun Intent.sharedUris(): List<Uri> {
    val streams = when (action) {
        Intent.ACTION_SEND -> listOfNotNull(if (Build.VERSION.SDK_INT >= 33)
            getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        Intent.ACTION_SEND_MULTIPLE -> (if (Build.VERSION.SDK_INT >= 33)
            getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)).orEmpty()
        else -> emptyList()
    }
    return if (streams.isNotEmpty()) streams else clipData?.let { clip ->
        (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }.orEmpty()
}
