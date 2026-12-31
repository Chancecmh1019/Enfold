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
            val ticket = checkNotNull(capture.ocrTicket)
            try {
                val result = heavyJob.withLock {
                    recognize(capture) { store.stillQueued(capture.id, ticket) }
                }
                store.completeOcr(capture.id, ticket, result.text, result.partial)
            } catch (_: JobStopped) {
                continue
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OutOfMemoryError) {
                Log.w("EnfoldOcr", "Offline recognition exceeded available memory")
                store.completeOcr(capture.id, ticket, null)
            } catch (error: Exception) {
                Log.w("EnfoldOcr", "Offline recognition failed: ${error.javaClass.simpleName}")
                store.completeOcr(capture.id, ticket, null)
            }
        }
    }

    private suspend fun recognize(row: Capture, stillQueued: suspend () -> Boolean): OcrResult {
        val file = store.asset(checkNotNull(row.asset))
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
                    val result = BoundedOcrText()
                    for (i in 0 until pdf.pageCount) {
                        if (!stillQueued()) throw JobStopped()
                        val bitmap = pdf.openPage(i).use { page ->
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
                        if (!result.appendPage(client.read(bitmap))) break
                    }
                    result.result()
                }
            } else {
                BoundedOcrText().apply { appendPage(client.read(decodeImage(file))) }.result()
            }
        } finally {
            client.close()
        }
    }

    private suspend fun TextRecognizer.read(bitmap: Bitmap): String = try {
        // Keep the bitmap alive until the native task completes, including after a UI cancel.
        suspendCoroutine { continuation ->
            process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                if (task.isSuccessful) continuation.resume(task.result.text)
                else continuation.resumeWithException(task.exception ?: IllegalStateException("Recognition stopped"))
            }
        }
    } finally {
        bitmap.recycle()
    }

    private fun decodeImage(file: File): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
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
