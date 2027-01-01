package com.enfold.studio

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.Build
import android.provider.OpenableColumns
import java.io.File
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
    val declared = normalizedCaptureMime(getType(uri))
    val mime = declared?.takeUnless { it == "application/octet-stream" } ?:
        normalizedCaptureMime(mimeHint)?.takeUnless { it.endsWith("/*") }
    val extension = name?.substringAfterLast('.', "")?.lowercase()
    if (extension in setOf("apk", "apks", "xapk", "apkm", "aab", "zip", "rar", "7z", "tar", "gz", "exe") ||
        declared == "application/vnd.android.package-archive" || mime == "application/vnd.android.package-archive") {
        throw UnsupportedCaptureFile()
    }
    val format = readableDocument(name, mime)
    val (kind, storedMime) = when {
        source == "file" -> format?.let { it.kind to it.mime } ?: throw UnsupportedCaptureFile()
        source == "photo" || mime?.startsWith("image/") == true -> "image" to mime
        mime?.startsWith("audio/") == true -> "file" to mime
        format != null -> format.kind to format.mime
        else -> throw UnsupportedCaptureFile()
    }
    val verify: ((File) -> Unit)? = when (storedMime) {
        "application/pdf" -> ::verifyReadablePdf
        "text/plain", "text/markdown" -> { file ->
            if (!isReadableUtf8(file.inputStream())) throw UnreadableCaptureFile()
        }
        else -> null
    }
    return CaptureInput(kind, source, name = name ?: "attachment", mime = storedMime, verifyStaged = verify) {
        openInputStream(uri) ?: throw FileNotFoundException()
    }
}

private fun verifyReadablePdf(file: File) {
    try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { original ->
            val descriptor = original.dup()
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (error: Exception) {
                descriptor.close()
                throw error
            }
            renderer.use {
                if (it.pageCount < 1) throw UnreadableCaptureFile()
                it.openPage(0).use { page ->
                    if (page.width < 1 || page.height < 1) throw UnreadableCaptureFile()
                }
            }
        }
    } catch (_: Exception) {
        throw UnreadableCaptureFile()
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
