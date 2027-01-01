package com.enfold.studio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.view.WindowManager
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal sealed interface ScreenFrame {
    data class Ready(
        val file: File, val kind: String = "image", val source: String = "entry",
        val name: String = "Screenshot.png", val mime: String? = "image/png", val note: String = "",
    ) : ScreenFrame
    data object Failed : ScreenFrame
}

/** One foreground capture owned by a visible activity; no persisted capture grants. */
internal object ScreenCaptureExchange {
    val results = MutableStateFlow<Map<String, ScreenFrame>>(emptyMap())
    @Volatile private var active: String? = null

    @Synchronized fun open(): String = UUID.randomUUID().toString().also {
        results.value.values.filterIsInstance<ScreenFrame.Ready>().forEach { frame -> frame.file.delete() }
        results.value = emptyMap()
        active = it
    }

    @Synchronized fun isActive(id: String) = active == id

    @Synchronized fun complete(id: String, value: ScreenFrame) {
        if (active == id) results.update { it + (id to value) }
        else (value as? ScreenFrame.Ready)?.file?.delete()
    }

    @Synchronized fun close(id: String) {
        if (active != id) return
        active = null
        (results.value[id] as? ScreenFrame.Ready)?.file?.delete()
        results.value = emptyMap()
    }
}

class ScreenCaptureService : Service() {
    private val completed = AtomicBoolean(false)
    private val thread = HandlerThread("EnfoldOneFrame")
    private lateinit var handler: Handler
    private var session: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var images: ImageReader? = null
    private var request: String? = null
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() = finishFrame(ScreenFrame.Failed)
    }

    override fun onCreate() {
        super.onCreate()
        thread.start()
        handler = Handler(thread.looper)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (request != null) return START_NOT_STICKY
        val command = intent
        val id = command?.getStringExtra(EXTRA_ID)
        if (command == null || id == null || !ScreenCaptureExchange.isActive(id)) {
            stopSelf()
            return START_NOT_STICKY
        }
        request = id
        try {
            val notification = notification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else startForeground(NOTIFICATION_ID, notification)
            val grant = if (Build.VERSION.SDK_INT >= 33)
                command.getParcelableExtra(EXTRA_GRANT, Intent::class.java)
            else command.getParcelableExtra<Intent>(EXTRA_GRANT)
            if (grant == null) {
                finishFrame(ScreenFrame.Failed)
                return START_NOT_STICKY
            }
            startFrame(grant)
        } catch (_: Exception) {
            finishFrame(ScreenFrame.Failed)
        } catch (_: OutOfMemoryError) {
            finishFrame(ScreenFrame.Failed)
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = requireNotNull(getSystemService(NotificationManager::class.java))
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.screen_capture_label),
            NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_capture_tile)
            .setContentTitle(getString(R.string.screen_capture_in_progress))
            .setVisibility(Notification.VISIBILITY_SECRET).setOngoing(true).build()
    }

    @Suppress("DEPRECATION")
    private fun startFrame(grant: Intent) {
        val metrics = resources.displayMetrics
        val windowManager = requireNotNull(getSystemService(WindowManager::class.java))
        val raw = if (Build.VERSION.SDK_INT >= 30) windowManager.maximumWindowMetrics.bounds
        else android.graphics.Rect().apply {
            val size = android.graphics.Point()
            windowManager.defaultDisplay.getRealSize(size)
            set(0, 0, size.x, size.y)
        }
        val scale = minOf(1.0, 2560.0 / maxOf(raw.width(), raw.height()).coerceAtLeast(1))
        val width = (raw.width() * scale).toInt().coerceAtLeast(1)
        val height = (raw.height() * scale).toInt().coerceAtLeast(1)
        val projectionManager = requireNotNull(getSystemService(MediaProjectionManager::class.java))
        val projection = requireNotNull(projectionManager.getMediaProjection(android.app.Activity.RESULT_OK, grant))
        session = projection
        projection.registerCallback(callback, handler)
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        images = reader
        fun readFrame(source: ImageReader) {
            if (completed.get()) return
            try {
                source.acquireLatestImage()?.use { frame -> finishFrame(writeFrame(frame)) }
            } catch (_: Exception) {
                finishFrame(ScreenFrame.Failed)
            } catch (_: OutOfMemoryError) {
                finishFrame(ScreenFrame.Failed)
            }
        }
        reader.setOnImageAvailableListener(::readFrame, handler)
        // Start mirroring after consent closes, rather than queuing frames of the
        // permission dialog and trying to discard them after capture has started.
        handler.postDelayed({
            if (completed.get()) return@postDelayed
            try {
                display = requireNotNull(projection.createVirtualDisplay("Enfold screenshot", width, height,
                    (metrics.densityDpi * scale).toInt().coerceAtLeast(1), DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface, null, handler))
            } catch (_: Exception) {
                finishFrame(ScreenFrame.Failed)
            } catch (_: OutOfMemoryError) {
                finishFrame(ScreenFrame.Failed)
            }
        }, 350)
        handler.postDelayed({ finishFrame(ScreenFrame.Failed) }, 6_000)
    }

    private fun writeFrame(image: Image): ScreenFrame {
        val id = requireNotNull(request)
        val directory = File(cacheDir, "screen-preview").apply { mkdirs() }
        val output = File(directory, "$id.png")
        val plane = image.planes.single()
        check(plane.pixelStride == 4)
        val width = image.width
        val height = image.height
        val buffer = plane.buffer
        val compact = ByteBuffer.allocateDirect(width * height * 4)
        val end = buffer.limit()
        repeat(height) { row ->
            val start = row * plane.rowStride
            buffer.limit(end)
            buffer.position(start)
            buffer.limit(start + width * 4)
            compact.put(buffer)
        }
        compact.flip()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.copyPixelsFromBuffer(compact)
            output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            return ScreenFrame.Ready(output)
        } catch (error: Exception) {
            output.delete()
            throw error
        } finally {
            bitmap.recycle()
        }
    }

    private fun finishFrame(frame: ScreenFrame) {
        if (!completed.compareAndSet(false, true)) {
            (frame as? ScreenFrame.Ready)?.file?.delete()
            return
        }
        handler.post {
            releaseCapture()
            request?.let { ScreenCaptureExchange.complete(it, frame) }
            stopSelf()
        }
    }

    private fun releaseCapture() {
        handler.removeCallbacksAndMessages(null)
        images?.setOnImageAvailableListener(null, null)
        display?.release()
        display = null
        images?.close()
        images = null
        session?.unregisterCallback(callback)
        session?.stop()
        session = null
    }

    override fun onDestroy() {
        handler.post {
            releaseCapture()
            thread.quitSafely()
        }
        super.onDestroy()
    }

    companion object {
        internal const val EXTRA_ID = "screenCaptureId"
        internal const val EXTRA_GRANT = "screenCaptureGrant"
        private const val CHANNEL = "screen-capture"
        private const val NOTIFICATION_ID = 741
    }
}
