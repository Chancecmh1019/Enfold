package com.enfold.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Synthetic and bundled in source; never read the user's capture or memory store here.
private val sampleText = (1..3).joinToString("\n\n") { group ->
    val note = "第${group}組在市立圖書館入口集合，週六下午 3:30 前交報名表，請勿附照片，材料費 120 元，"
    note.repeat(10).take(240)
}

private fun exampleScreenshot(file: File) {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 47f }
        canvas.drawText("圖書館志工課程", 74f, 155f, paint)
        listOf("7 月 15 日下午 3:30 報到。", "地點：閱覽室二樓。", "請攜帶紙筆，不要附照片。", "材料費 120 元。", "活動結束後到服務台簽退。")
            .forEachIndexed { i, line -> canvas.drawText(line, 74f, 305f + i * 118f, paint) }
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally { bitmap.recycle() }
}

private suspend fun diagnoseOcr(context: Context, timing: OcrTiming) = withContext(Dispatchers.IO) {
    val temporary = Files.createTempDirectory(context.cacheDir.toPath(), "enfold-perf-").toFile()
    try {
        val sample = File(temporary, "sample.png").also(::exampleScreenshot)
        val database = CaptureDatabase.open(context, File(temporary, "sample.db").absolutePath)
        try {
            val store = CaptureStore(File(temporary, "inbox"), RoomRecords(database)) { /* Disposable fixture. */ }
            store.capture(listOf(CaptureInput("image", "photo", name = "sample.png", mime = "image/png") { sample.inputStream() }))
            val item = checkNotNull(store.beginNextOcr())
            OfflineOcr(store).processOne(item, timing)
        } finally { database.close() }
    } finally { temporary.deleteRecursively() }
}

@Composable
internal fun PerformanceDiagnostics() {
    val capabilities = LocalReleaseCapabilities.current
    if (!capabilities.showDiagnostics) return
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf("") }
    fun test(model: Boolean) {
        if (running || model && !capabilities.canOrganize) return
        running = true
        scope.launch {
            val modelTiming = InferenceTiming()
            val ocrTiming = OcrTiming()
            try {
                if (model) {
                    val input = RecoveredOrganizer.prepare(sampleText)
                    LocalSummary.summarize(context, input.excerpts, java.util.Locale.TAIWAN, timing = modelTiming) {}
                } else diagnoseOcr(context, ocrTiming)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OutOfMemoryError) {
                if (model && modelTiming.result == "not_started") modelTiming.result = "memory"
                if (!model && ocrTiming.result == "not_started") ocrTiming.result = "memory"
            } catch (_: Exception) {
                // The production entry points have already set their own stage/reason.
                if (modelTiming.result == "not_started") modelTiming.result = "setup_failed"
                if (ocrTiming.result == "not_started") ocrTiming.result = "setup_failed"
            } finally {
                val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
                val header = "device=${Build.MANUFACTURER} ${Build.MODEL} sdk=${Build.VERSION.SDK_INT} " +
                    "build_type=${BuildConfig.BUILD_TYPE} sha=${BuildConfig.PERF_REVISION} debuggable=$debuggable"
                result = "$header\n${if (model) modelTiming.report() else ocrTiming.report()}"
                running = false
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
        Text(stringResource(R.string.perf_explanation), style = MaterialTheme.typography.bodyMedium)
        if (capabilities.canOrganize) EnfoldButton(onClick = { test(true) }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.perf_test_model))
        }
        EnfoldOutlinedButton(onClick = { test(false) }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.perf_test_ocr))
        }
        if (running) Text(stringResource(R.string.perf_testing))
        if (!running && result.isNotBlank()) {
            SelectionContainer { Text(result, style = MaterialTheme.typography.bodySmall) }
            EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Enfold diagnostics", result))
            }) { Text(stringResource(R.string.perf_copy)) }
        }
    }
}
