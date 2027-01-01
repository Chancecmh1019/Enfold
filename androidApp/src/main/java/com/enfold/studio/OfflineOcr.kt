package com.enfold.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** The database is the queue. A process restart retries any unfinished capture. */
internal class OfflineOcr(private val store: CaptureStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        scope.launch {
            while (true) {
                try {
                    store.changes.collect { drain() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("EnfoldOcr", "Could not access the OCR queue: ${error.javaClass.simpleName}")
                    delay(5_000)
                }
            }
        }
    }

    private suspend fun drain() {
        while (true) {
            val capture = store.beginNextOcr() ?: return
            processOne(capture)
        }
    }

    internal suspend fun processOne(capture: Capture, timing: OcrTiming = OcrTiming()) {
        val ticket = checkNotNull(capture.ocrTicket)
        val started = perfNow()
        try {
            val result = heavyJob.withLock {
                timing.lockWaitMs = perfMs(started)
                recognize(capture, timing) { store.ownsOcrLease(capture) }
            }
            val dbStart = perfNow()
            val published = store.completeOcr(capture.id, ticket, result.text, result.partial, result.layout,
                expectedAttempt = capture.ocrAttempts)
            timing.databaseMs = perfMs(dbStart)
            timing.result = when {
                !published -> "cancelled"
                result.text.isBlank() -> "empty"
                result.partial -> "partial"
                else -> "ok"
            }
        } catch (_: JobStopped) {
            timing.result = "cancelled"
        } catch (cancelled: CancellationException) {
            timing.result = "cancelled"
            throw cancelled
        } catch (_: OutOfMemoryError) {
            timing.result = "memory"
            Log.w("EnfoldOcr", "Offline recognition exceeded available memory")
            val dbStart = perfNow()
            store.completeOcr(capture.id, ticket, null, expectedAttempt = capture.ocrAttempts)
            timing.databaseMs = perfMs(dbStart)
        } catch (error: Exception) {
            timing.result = "failed"
            Log.w("EnfoldOcr", "Offline recognition failed: ${error.javaClass.simpleName}")
            val dbStart = perfNow()
            store.completeOcr(capture.id, ticket, null, expectedAttempt = capture.ocrAttempts)
            timing.databaseMs = perfMs(dbStart)
        } finally {
            timing.totalMs = perfMs(started)
            Log.i(ENFOLD_PERF_TAG, timing.report())
        }
    }

    private suspend fun recognize(row: Capture, timing: OcrTiming, stillQueued: suspend () -> Boolean): OcrResult {
        val file = store.asset(checkNotNull(row.asset))
        timing.sourceBytes = file.length()
        val client = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        return try {
            if (!stillQueued()) throw JobStopped()
            if (row.kind == "pdf") {
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = try {
                    PdfRenderer(fd)
                } catch (error: Throwable) {
                    fd.close()
                    throw error
                }
                renderer.use { pdf ->
                    recognizePdfPages(store, row, pdf.pageCount) { i ->
                        val decodeStart = perfNow()
                        val bitmap = pdf.openPage(i).use { page ->
                            timing.sourceSize = "${page.width}x${page.height}"
                            val scale = minOf(3.0, MAX_EDGE.toDouble() / maxOf(page.width, page.height))
                            Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                                try {
                                    it.eraseColor(Color.WHITE)
                                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                } catch (error: Throwable) {
                                    it.recycle()
                                    throw error
                                }
                            }
                        }
                        timing.decodeMs += perfMs(decodeStart)
                        client.read(bitmap, timing, includeLayout = false).text
                    } ?: throw JobStopped()
                }
            } else {
                val decodeStart = perfNow()
                val bitmap = try { decodeImage(file, timing) } finally { timing.decodeMs += perfMs(decodeStart) }
                val recognized = client.read(bitmap, timing, includeLayout = true)
                val bounded = BoundedOcrText().apply { appendPage(recognized.text) }.result()
                if (bounded.partial) bounded else bounded.copy(layout = recognized.layout)
            }
        } finally {
            client.close()
        }
    }

    private data class RecognizedPage(val text: String, val layout: List<OrganizerOcrLine>?)

    private suspend fun TextRecognizer.read(
        bitmap: Bitmap, timing: OcrTiming, includeLayout: Boolean,
    ): RecognizedPage {
        val started = perfNow()
        timing.tileCount++
        timing.decodedSize = "${bitmap.width}x${bitmap.height}"
        return try {
            // Keep the bitmap alive until the native task completes, including after a UI cancel.
            val result = suspendCoroutine<Text> { continuation ->
                process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                    if (task.isSuccessful) continuation.resume(task.result)
                    else continuation.resumeWithException(task.exception ?: IllegalStateException("Recognition stopped"))
                }
            }
            val text = result.text
            val layout = if (text.length <= MAX_OCR) {
                imageLayout(result, bitmap.width, bitmap.height)
            } else null
            val formatted = OcrReadingText.format(text, layout)
            RecognizedPage(formatted.text, formatted.layout.takeIf { includeLayout })
        } finally {
            timing.recognizeMs += perfMs(started)
            bitmap.recycle()
        }
    }

    private fun imageLayout(
        result: Text, width: Int, height: Int,
    ): List<OrganizerOcrLine>? {
        fun normalized(value: Int, dimension: Int): Int =
            ((value.coerceIn(0, dimension).toLong() * 1000) / dimension).toInt()
        val lines = mutableListOf<OrganizerOcrLine>()
        for ((blockIndex, block) in result.textBlocks.withIndex()) {
            for (line in block.lines) {
                if (line.text.isBlank()) continue
                if (lines.size == OrganizerOcrLayout.maxLines || blockIndex > OrganizerOcrLayout.maxLines) return null
                val bounds = line.boundingBox
                lines += OrganizerOcrLine(
                    line.text, blockIndex, lines.size, bounds?.let { normalized(it.left, width) },
                    bounds?.let { normalized(it.top, height) }, bounds?.let { normalized(it.right, width) },
                    bounds?.let { normalized(it.bottom, height) },
                )
            }
        }
        return lines.takeIf { it.isNotEmpty() }
    }

    private fun decodeImage(file: File, timing: OcrTiming): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                timing.sourceSize = "${info.size.width}x${info.size.height}"
                val edge = maxOf(info.size.width, info.size.height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                if (edge > MAX_EDGE) {
                    val ratio = MAX_EDGE.toDouble() / edge
                    decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1))
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        timing.sourceSize = "${bounds.outWidth}x${bounds.outHeight}"
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path,
            BitmapFactory.Options().apply { inSampleSize = sample }))
        val orientation = runCatching {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        }.getOrDefault(1)
        val matrix = Matrix()
        when (orientation) {
            2 -> matrix.setScale(-1f, 1f)
            3 -> matrix.setRotate(180f)
            4 -> matrix.setScale(1f, -1f)
            5 -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            6 -> matrix.setRotate(90f)
            7 -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
            8 -> matrix.setRotate(270f)
        }
        if (matrix.isIdentity) return bitmap
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } finally {
            bitmap.recycle()
        }
    }

    private class JobStopped : Exception()
    private companion object { const val MAX_EDGE = 2400 }
}
