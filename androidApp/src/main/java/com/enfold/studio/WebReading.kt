package com.enfold.studio

import android.text.Html
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class WebReading(
    val status: String,
    val text: String? = null,
    val partial: Boolean = false,
    val httpStatus: Int? = null,
    val ticket: String? = null,
)

internal fun Capture.webReadingAddress(): String? =
    if (kind == "url") text?.let(::offlineLink)?.value else null

/** Device-local reading copies are independent of the capture and never change its original text. */
internal class WebReadingService(
    private val directory: File,
    private val store: CaptureStore,
    private val enabled: () -> Boolean,
    private val ready: (Capture) -> Unit,
    private val readPage: (String) -> WebReadResult = PublicWebReader::read,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private val revision = MutableStateFlow(0L)
    val updates = revision.asStateFlow()

    fun start() {
        scope.launch {
            wake.trySend(Unit)
            for (event in wake) {
                try {
                    for (name in directory.list().orEmpty().filter { it.endsWith(".json") }.sorted()) {
                        val id = name.removeSuffix(".json")
                        if (snapshot(id)?.status == "queued") fetch(id)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Leave durable unfinished work for the next wake instead of spinning.
                    delay(1_000)
                }
            }
        }
    }

    fun stage(rows: List<Capture>) {
        if (!enabled()) return
        for (row in rows) {
            if (row.webReadingAddress() != null && row.allowsOrganization() && snapshot(row.id) == null) {
                enqueue(row.id, retry = false)
            }
        }
        wake.trySend(Unit)
    }

    fun retry(id: String) {
        if (!enabled()) return
        scope.launch {
            val row = store.findCurrentForOrganizer(id) ?: return@launch
            if (row.webReadingAddress() != null && row.allowsOrganization()) {
                if (enqueue(id, retry = true)) wake.trySend(Unit)
            }
        }
    }

    private suspend fun fetch(id: String) {
        val queued = snapshot(id)?.takeIf { it.status == "queued" } ?: return
        val row = store.findCurrentForOrganizer(id)
        val address = row?.webReadingAddress()
        if (row == null || address == null) {
            discard(listOf(id))
            return
        }
        if (!enabled() || !row.allowsOrganization()) {
            finish(id, queued, WebReading("off"))
            return
        }
        val result = try {
            val fetchAddress = secureReadingAddress(address)
            val page = if (fetchAddress != null) readPage(fetchAddress) else WebReadResult.Failure(WebReadFailure.Cleartext)
            when (page) {
                is WebReadResult.Failure -> WebReading(page.reason.name, httpStatus = page.httpStatus)
                is WebReadResult.Success -> {
                    // No WebView, scripts, external resources, or network subrequests are used.
                    val readable = if (page.isHtml) renderedWebText(page.body) else page.body.trim()
                    val text = downloadedWebContent(readable, address)?.take(MAX_READING_TEXT)?.trimEnd()
                    if (text.isNullOrBlank()) WebReading("Empty")
                    else WebReading("done", text, page.partial || readable.length > MAX_READING_TEXT)
                }
            }
        } catch (_: OutOfMemoryError) {
            WebReading("InvalidResponse")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            WebReading("Network")
        }
        val current = store.findCurrentForOrganizer(id)
        if (current == null || current.webReadingAddress() != address) {
            discard(listOf(id))
            return
        }
        if (!enabled() || !current.allowsOrganization()) {
            finish(id, queued, WebReading("off"))
            return
        }
        if (finish(id, queued, result) && result.status == "done" && !result.text.isNullOrBlank()) ready(current)
    }

    fun snapshot(id: String): WebReading? = synchronized(lock) {
        if (!SAFE_ID.matches(id)) return@synchronized null
        try {
            val data = JSONObject(entry(id).openRead().bufferedReader().use { it.readText() })
            WebReading(data.getString("status"), data.optString("text").takeIf(String::isNotBlank),
                data.optBoolean("partial"), data.optInt("httpStatus").takeIf { it in 100..599 },
                data.optString("ticket").takeIf(String::isNotBlank))
        } catch (_: IOException) {
            null
        } catch (_: org.json.JSONException) {
            null
        }
    }

    private fun enqueue(id: String, retry: Boolean): Boolean = synchronized(lock) {
        val current = snapshot(id)
        if (!enabled() || !SAFE_ID.matches(id) ||
            (current != null && (!retry || current.status in setOf("queued", "done")))) return@synchronized false
        write(id, WebReading("queued", ticket = UUID.randomUUID().toString()))
        true
    }

    private fun finish(id: String, queued: WebReading, result: WebReading): Boolean = synchronized(lock) {
        if (snapshot(id) != queued) return@synchronized false
        write(id, result)
        true
    }

    private fun write(id: String, value: WebReading) = synchronized(lock) {
        if (!SAFE_ID.matches(id)) return@synchronized
        check(directory.isDirectory || directory.mkdirs())
        val file = entry(id)
        val data = JSONObject().put("status", value.status).put("text", value.text).put("partial", value.partial)
            .put("httpStatus", value.httpStatus).put("ticket", value.ticket)
        val stream = file.startWrite()
        try {
            stream.write(data.toString().encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        revision.update { it + 1L }
    }

    fun discard(ids: Collection<String>) = synchronized(lock) {
        for (id in ids) if (SAFE_ID.matches(id)) entry(id).delete()
        revision.update { it + 1L }
    }

    private fun entry(id: String) = AtomicFile(File(directory, "$id.json"))

    private companion object {
        const val MAX_READING_TEXT = 220_000
        val SAFE_ID = Regex("[A-Za-z0-9_-]{1,128}")
    }
}

private val hiddenWebText = Regex(
    """(?is)<!--.*?-->|<(script|style|template|svg|canvas|iframe|object|head|noscript)(?:\s[^>]*)?>.*?(?:</\1\s*>|$)""",
)
private val pageTitle = Regex("""(?is)<title(?:\s[^>]*)?>(.*?)</title\s*>""")
private val webCells = Regex("""(?i)</(?:th|td)\s*>""")
private val webRows = Regex("""(?i)</(?:tr|table|section|article|summary|header|footer|main|aside)\s*>""")

private fun renderedWebText(body: String): String {
    val visible = body.replace(hiddenWebText, "")
    val selected = selectWebArticleMarkup(visible)
    val titleHtml = selected?.headline ?: pageTitle.find(body)?.groupValues?.get(1)
    val title = titleHtml?.let {
        Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }.orEmpty()
    val markup = (selected?.body ?: visible).replace(webCells, " &#160;&#160; ").replace(webRows, "<br>")
    val plain = Html.fromHtml(markup, Html.FROM_HTML_MODE_LEGACY).toString()
        .lineSequence().joinToString("\n") { it.trimEnd() }.trim().replace(Regex("\\n{3,}"), "\n\n")
    if (plain.isBlank()) return ""
    return listOf(title.takeUnless { plain.startsWith(it) }.orEmpty(), plain)
        .filter(String::isNotBlank).joinToString("\n\n")
}
