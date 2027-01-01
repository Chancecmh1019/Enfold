package com.enfold.studio

import android.content.Context
import android.content.Intent
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Only in-process producers can supply one staged attachment to the common preview. */
internal object AttachmentReviewHandoff {
    private val items = mutableMapOf<String, ScreenFrame.Ready>()

    suspend fun stage(context: Context, source: CaptureInput, note: String = ""): String =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "attachment-review").apply { mkdirs() }
            val now = System.currentTimeMillis()
            directory.listFiles().orEmpty().filter { it.isFile && now - it.lastModified() > 86_400_000L }
                .forEach(File::delete)
            val token = UUID.randomUUID().toString()
            val file = File(directory, "$token.part")
            try {
                val open = requireNotNull(source.open)
                open().use { input ->
                    file.outputStream().use { sink ->
                        val bytes = ByteArray(64 * 1024)
                        var size = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(bytes)
                            if (read < 0) break
                            size += read
                            if (size > MAX_ASSET) throw UnreadableCaptureFile()
                            sink.write(bytes, 0, read)
                        }
                        if (size == 0L) throw UnreadableCaptureFile()
                    }
                }
                source.verifyStaged?.invoke(file)
                val frame = ScreenFrame.Ready(file, source.kind, source.source, source.name ?: "attachment",
                    source.mime, note.take(MAX_TEXT))
                synchronized(items) {
                    // A newer selection explicitly replaces an unopened pending handoff.
                    items.values.forEach { it.file.delete() }
                    items.clear()
                    items[token] = frame
                }
                token
            } catch (error: Throwable) {
                file.delete()
                throw error
            }
        }

    fun take(token: String): ScreenFrame.Ready? = synchronized(items) { items.remove(token) }

    fun intent(context: Context, token: String) =
        Intent(context, ScreenCaptureActivity::class.java).putExtra(ScreenCaptureActivity.EXTRA_STAGED, token)
}
