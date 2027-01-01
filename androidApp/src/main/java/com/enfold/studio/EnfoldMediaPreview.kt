package com.enfold.studio

import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.WallIconAction

import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Displays a local original, never a network URL. Large previews retain PDF
 * pagination; the inbox deliberately requests only page one at a lower size.
 */
@Composable
internal fun EnfoldMediaPreview(
    file: File,
    kind: String,
    description: String?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    showPageControls: Boolean = large,
    cropAspectRatio: Float? = null,
    previewHeightLimit: Dp? = null,
    fittedImageShape: Shape? = null,
) {
    var page by rememberSaveable(file.absolutePath) { mutableIntStateOf(0) }
    var pages by rememberSaveable(file.absolutePath) { mutableIntStateOf(0) }
    val request = MediaRequest(file, kind, if (showPageControls) page else 0, if (large) 1440 else 640)
    val preview = key(request) {
        val result by produceState(MediaPreviews.cached(request)) {
            if (value == null) value = MediaPreviews.load(request)
        }
        result
    }
    LaunchedEffect(preview?.pages) {
        preview?.pages?.takeIf { it > 0 }?.let { pages = it }
    }

    val natural = preview?.bitmap?.let { it.width.toFloat() / it.height } ?: 0.85f
    val ratio = cropAspectRatio ?: if (large) natural else natural.coerceIn(0.75f, 16f / 9f)
    val sizing = if (previewHeightLimit == null) Modifier.aspectRatio(ratio) else Modifier.layout { measurable, bounds ->
        val limit = previewHeightLimit.roundToPx()
        val width = bounds.constrainWidth(if (bounds.hasBoundedWidth) bounds.maxWidth else (limit * ratio).roundToInt())
        val height = bounds.constrainHeight((width / ratio).roundToInt().coerceAtMost(limit))
        val previewPlaceable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { previewPlaceable.placeRelative(0, 0) }
    }
    Box(
        modifier = modifier.then(sizing),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = preview?.bitmap
        when {
            bitmap != null && fittedImageShape != null -> BoxWithConstraints(Modifier.matchParentSize(),
                contentAlignment = Alignment.Center) {
                val width = minOf(maxWidth, maxHeight * natural)
                val height = minOf(maxHeight, maxWidth / natural)
                Image(bitmap.asImageBitmap(), description ?: stringResource(R.string.original),
                    Modifier.size(width, height).clip(fittedImageShape), contentScale = ContentScale.Fit)
            }
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = description ?: stringResource(R.string.original),
                modifier = Modifier.matchParentSize(),
                contentScale = contentScale,
                alignment = if (contentScale == ContentScale.Crop) Alignment.TopCenter else Alignment.Center,
            )
            preview == null && large -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
            preview != null -> Text(
                text = stringResource(R.string.preview_error),
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    if (showPageControls && pages > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnfoldTextButton(enabled = preview != null && page > 0, onClick = { page-- }) {
                Text(stringResource(R.string.previous_page))
            }
            Text(
                stringResource(R.string.page_number, page + 1, pages),
                modifier = Modifier.padding(top = 12.dp),
            )
            EnfoldTextButton(enabled = preview != null && page + 1 < pages, onClick = { page++ }) {
                Text(stringResource(R.string.next_page))
            }
        }
    }
}

/** A separate local image viewer. Pinching never edits the capture. */
@Composable
internal fun FullImagePreview(file: File, dismiss: () -> Unit, metadata: @Composable () -> Unit) {
    val request = remember(file) { MediaRequest(file, "image", 0, 2048) }
    val media by produceState(MediaPreviews.cached(request), request) {
        if (value == null) value = MediaPreviews.load(request)
    }
    var zoom by remember(file) { mutableFloatStateOf(1f) }
    var pan by remember(file) { mutableStateOf(Offset.Zero) }
    var viewport by remember(file) { mutableStateOf(IntSize.Zero) }
    val bitmap = media?.bitmap
    val gestures = rememberTransformableState { factor, movement, _ ->
        val next = (zoom * factor).coerceIn(1f, 4f)
        val fit = bitmap?.let { minOf(viewport.width.toFloat() / it.width, viewport.height.toFloat() / it.height) } ?: 0f
        val limitX = ((bitmap?.width ?: 0) * fit * next - viewport.width).coerceAtLeast(0f) / 2f
        val limitY = ((bitmap?.height ?: 0) * fit * next - viewport.height).coerceAtLeast(0f) / 2f
        pan = Offset((pan.x + movement.x).coerceIn(-limitX, limitX),
            (pan.y + movement.y).coerceIn(-limitY, limitY))
        zoom = next
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val showMetadata = maxHeight >= 480.dp
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.small),
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        WallIconAction(R.drawable.ic_wall_close, R.string.close, dismiss)
                        Spacer(Modifier.weight(1f))
                        if (zoom > 1f) EnfoldTextButton(onClick = { zoom = 1f; pan = Offset.Zero }) {
                            Text(stringResource(R.string.reset_image_zoom))
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().clip(EnfoldDesign.card).clipToBounds()
                        .onSizeChanged { size -> if (size != viewport) { viewport = size; zoom = 1f; pan = Offset.Zero } }
                        .transformable(gestures),
                        contentAlignment = Alignment.Center) {
                        when {
                            bitmap != null -> Image(bitmap.asImageBitmap(), stringResource(R.string.original),
                                Modifier.matchParentSize().graphicsLayer {
                                    scaleX = zoom; scaleY = zoom
                                    translationX = pan.x; translationY = pan.y
                                }, contentScale = ContentScale.Fit)
                            media == null -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                            else -> Text(stringResource(R.string.preview_error),
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (showMetadata) metadata()
                }
            }
        }
    }
}

/** Only the beginning of a long-text original is read for its card. */
@Composable
internal fun EnfoldTextPreview(file: File): String? = key(file) {
    val preview by produceState(MediaPreviews.textCache.get(file)) {
        if (value == null) value = MediaPreviews.loadText(file)
    }
    preview
}

private data class MediaRequest(val file: File, val kind: String, val page: Int, val maxEdge: Int)
private data class MediaPage(val bitmap: Bitmap?, val pages: Int = 0)

private object MediaPreviews {
    // Bound decoded pixel memory and don't make a new queue or cache for each pane.
    private val bitmaps = object : LruCache<MediaRequest, MediaPage>(
        (Runtime.getRuntime().maxMemory() / 16).coerceIn(4L shl 20, 16L shl 20).toInt(),
    ) {
        override fun sizeOf(key: MediaRequest, value: MediaPage): Int =
            value.bitmap?.allocationByteCount ?: 1
    }
    val textCache = LruCache<File, String>(128)
    private val decoder = Dispatchers.IO.limitedParallelism(2)
    private val locks = Array(16) { Mutex() }

    fun cached(request: MediaRequest): MediaPage? = bitmaps.get(request)

    suspend fun load(request: MediaRequest): MediaPage = withContext(decoder) {
        val lock = locks[request.hashCode() and (locks.size - 1)]
        lock.withLock {
            cached(request)?.let { return@withLock it }
            coroutineContext.ensureActive()
            val result = try {
                when (request.kind) {
                    "pdf" -> decodePdf(request)
                    "image" -> MediaPage(decodeImage(request.file, request.maxEdge))
                    else -> MediaPage(null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                MediaPage(null)
            } catch (_: OutOfMemoryError) {
                bitmaps.evictAll()
                MediaPage(null)
            }
            coroutineContext.ensureActive()
            // Originals are immutable and addressed by hash, so no mtime lookup is needed.
            if (result.bitmap != null) bitmaps.put(request, result)
            result
        }
    }

    suspend fun loadText(file: File): String? = withContext(decoder) {
        textCache.get(file)?.let { return@withContext it }
        coroutineContext.ensureActive()
        val text = try {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(1024)
                var size = 0
                while (size < buffer.size) {
                    val count = reader.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    size += count
                }
                if (size > 0 && buffer[size - 1].isHighSurrogate()) size--
                String(buffer, 0, size).trim()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        coroutineContext.ensureActive()
        text?.also { textCache.put(file, it) }
    }
}

private fun decodePdf(request: MediaRequest): MediaPage =
    ParcelFileDescriptor.open(request.file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
            renderer.openPage(request.page).use { page ->
                val scale = request.maxEdge.toFloat() / maxOf(page.width, page.height)
                val bitmap = Bitmap.createBitmap(
                    (page.width * scale).roundToInt().coerceAtLeast(1),
                    (page.height * scale).roundToInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
                bitmap.eraseColor(android.graphics.Color.WHITE)
                val transform = Matrix().apply { setScale(scale, scale) }
                page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                MediaPage(bitmap, renderer.pageCount)
            }
        }
    }

private fun decodeImage(file: File, maxEdge: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) return decodeModernImage(file, maxEdge)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth < 1 || bounds.outHeight < 1) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }) ?: return null
    val orientation = try {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> matrix.setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> matrix.setValues(floatArrayOf(0f, -1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f))
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        else -> return bitmap
    }
    val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
}

@TargetApi(28)
private fun decodeModernImage(file: File, maxEdge: Int): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
        val size = info.size
        val longest = maxOf(size.width, size.height)
        if (longest > maxEdge) {
            val scale = maxEdge.toFloat() / longest
            decoder.setTargetSize(
                (size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1),
            )
        }
    }

/** Cache an accent per immutable original. A small sample never scans the full-size preview. */
@Composable
internal fun EnfoldMediaColor(file: File, kind: String): androidx.compose.ui.graphics.Color? = key(file, kind) {
    val request = MediaRequest(file, kind, 0, 640)
    val color by produceState(MediaColors.get(request)) {
        if (value == null) {
            val bitmap = (MediaPreviews.cached(request) ?: MediaPreviews.load(request)).bitmap
            if (bitmap != null) {
                value = withContext(Dispatchers.Default) {
                    sampleMediaAccent(bitmap).also { MediaColors.put(request, it) }
                }
            }
        }
    }
    color
}

private val MediaColors = LruCache<MediaRequest, androidx.compose.ui.graphics.Color>(96)

private fun sampleMediaAccent(bitmap: Bitmap): androidx.compose.ui.graphics.Color {
    val bucketWeight = FloatArray(18)
    val bucketRed = FloatArray(18)
    val bucketGreen = FloatArray(18)
    val bucketBlue = FloatArray(18)
    val hsv = FloatArray(3)
    var neutralRed = 0f
    var neutralGreen = 0f
    var neutralBlue = 0f
    var neutralWeight = 0f
    for (row in 0 until 12) for (column in 0 until 12) {
        val x = ((2L * column + 1) * bitmap.width / 24).toInt()
        val y = ((2L * row + 1) * bitmap.height / 24).toInt()
        val pixel = bitmap.getPixel(x, y)
        val opacity = android.graphics.Color.alpha(pixel) / 255f
        if (opacity < 0.4f) continue
        val red = android.graphics.Color.red(pixel) / 255f
        val green = android.graphics.Color.green(pixel) / 255f
        val blue = android.graphics.Color.blue(pixel) / 255f
        neutralRed += red * opacity
        neutralGreen += green * opacity
        neutralBlue += blue * opacity
        neutralWeight += opacity
        android.graphics.Color.colorToHSV(pixel, hsv)
        if (hsv[1] < 0.16f || hsv[2] < 0.11f) continue
        val bucket = (hsv[0] / 20f).toInt().coerceIn(0, 17)
        // A PDF's white paper should not drown out its more distinctive printed ink.
        val weight = opacity * hsv[1] * hsv[2]
        bucketWeight[bucket] += weight
        bucketRed[bucket] += red * weight
        bucketGreen[bucket] += green * weight
        bucketBlue[bucket] += blue * weight
    }
    val strongest = bucketWeight.indices.maxBy { bucketWeight[it] }
    val weight = bucketWeight[strongest]
    if (weight >= 0.7f) return androidx.compose.ui.graphics.Color(
        (bucketRed[strongest] / weight).coerceIn(0f, 1f),
        (bucketGreen[strongest] / weight).coerceIn(0f, 1f),
        (bucketBlue[strongest] / weight).coerceIn(0f, 1f),
    )
    if (neutralWeight > 0f) return androidx.compose.ui.graphics.Color(
        (neutralRed / neutralWeight).coerceIn(0f, 1f),
        (neutralGreen / neutralWeight).coerceIn(0f, 1f),
        (neutralBlue / neutralWeight).coerceIn(0f, 1f),
    )
    return androidx.compose.ui.graphics.Color(0xFF50685B)
}
