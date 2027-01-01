package com.enfold.studio

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.json.JSONObject

/** A complete PDF page boundary. Partial OCR remains private until the final row commit. */
internal data class PdfOcrCheckpoint(val nextPage: Int, val result: OcrResult)

internal class PdfOcrCheckpoints(private val root: File, private val staging: File, private val syncDirectory: (File) -> Unit) {
    private val files = File(root, "ocr-checkpoints")
    private val id = Regex("[a-zA-Z0-9_-]{1,128}")

    private fun entry(captureId: String): File? = if (id.matches(captureId)) File(files, "$captureId.json") else null

    fun read(capture: Capture, pageCount: Int): PdfOcrCheckpoint? = try {
        val file = entry(capture.id)
        if (file == null || file.length() !in 1L..MAX_BYTES) null
        else JSONObject(file.readText()).let { record ->
            val next = record.getInt("next")
            val text = record.getString("text")
            if (record.getInt("version") != 1 || record.getString("ticket") != capture.ocrTicket ||
                record.getString("asset") != capture.asset || record.getInt("pages") != pageCount ||
                next !in 1..pageCount || text.length > MAX_OCR
            ) null else PdfOcrCheckpoint(next, OcrResult(text, record.getBoolean("partial")))
        }
    } catch (_: IOException) { null }
      catch (_: SecurityException) { null }
      catch (_: org.json.JSONException) { null }

    fun write(capture: Capture, pageCount: Int, checkpoint: PdfOcrCheckpoint) {
        val target = entry(capture.id) ?: return
        require(checkpoint.nextPage in 1..pageCount && checkpoint.result.text.length <= MAX_OCR)
        val old = read(capture, pageCount)
        if (old != null && (old.nextPage >= checkpoint.nextPage || old.result.partial)) return
        var temporary: File? = null
        try {
            if (!files.isDirectory) {
                if (!files.mkdir()) return
                if (runCatching { syncDirectory(root) }.isFailure) return
            }
            temporary = File.createTempFile("ocr-checkpoint-", ".part", staging)
            val data = JSONObject().put("version", 1).put("ticket", capture.ocrTicket)
                .put("asset", capture.asset).put("pages", pageCount).put("next", checkpoint.nextPage)
                .put("text", checkpoint.result.text).put("partial", checkpoint.result.partial)
            FileOutputStream(temporary).use { output ->
                output.write(data.toString().encodeToByteArray())
                output.fd.sync()
            }
            Files.move(temporary.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            runCatching { syncDirectory(files) }
        } catch (_: IOException) {
            // A checkpoint is an optimization: failure must not discard the recognized result.
        } catch (_: SecurityException) {
        } finally {
            try { temporary?.delete() } catch (_: SecurityException) { }
        }
    }

    fun storedIds(): List<String> = try {
        files.list().orEmpty().filter { it.endsWith(".json") }
            .map { it.removeSuffix(".json") }.filter(id::matches)
    } catch (_: SecurityException) { emptyList() }

    fun remove(captureId: String) {
        try { entry(captureId)?.delete() } catch (_: SecurityException) { }
    }

    private companion object { const val MAX_BYTES = 6L * MAX_OCR + 4_096L }
}


/** Same production loop used by the renderer and host tests; an interrupted page is repeated. */
internal suspend fun recognizePdfPages(
    store: CaptureStore, lease: Capture, pages: Int, readPage: suspend (Int) -> String,
): OcrResult? {
    val saved = store.resumePdfOcr(lease, pages)
    val result = BoundedOcrText(prefix = saved?.result)
    if (!store.ownsOcrLease(lease)) return null
    if (saved?.result?.partial == true) return result.result()
    for (index in (saved?.nextPage ?: 0) until pages) {
        if (!store.ownsOcrLease(lease)) return null
        val hasRoom = result.appendPage(readPage(index))
        if (!store.checkpointPdfOcr(lease, pages, PdfOcrCheckpoint(index + 1, result.result()))) return null
        if (!hasRoom) break
    }
    return result.result()
}
