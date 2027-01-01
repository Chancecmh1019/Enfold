package com.enfold.studio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

internal fun wavHeader(length: Int): ByteArray =
    ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + length).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000)
        .putShort(2).putShort(16).put("data".toByteArray()).putInt(length).array()

/** Seek only when the saved voice asset is the supported, complete PCM WAV format. */
internal fun voiceDurationMs(audio: File): Long? = runCatching {
    val bytes = audio.length() - 44
    require(bytes in 2..MAX_ASSET && bytes % 2 == 0L)
    audio.inputStream().buffered().use { input ->
        val header = ByteArray(44)
        require(input.read(header) == header.size && header.contentEquals(wavHeader(bytes.toInt())))
    }
    (bytes / 32).takeIf { it > 0 }
}.getOrNull()

internal enum class VoiceCapturePhase { Idle, Preparing, Starting, Review, Saving, Discarding, Saved, Failed }

internal data class MicStatus(val recording: Boolean = false, val ms: Long = 0, val peak: Float = 0f)

internal class Microphone(private val context: Context, private val drafts: VoiceDraftFiles) {
    val state = MutableStateFlow(MicStatus())
    @Volatile private var stopping = false
    @Volatile var busy = false
        private set

    fun stop() { stopping = true }

    fun begin(scope: CoroutineScope, finish: (File?) -> Unit) {
        if (busy) return
        val draft = drafts.start()
        if (draft == null) {
            finish(null)
            return
        }
        stopping = false
        busy = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var file: File? = null
            try {
                withContext(Dispatchers.IO) { record(draft) }
                file = draft
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // An interrupted file remains available for explicit review on next open.
            } finally {
                if (file == null) drafts.release(draft) else drafts.stopped(draft)
                busy = false
                state.value = MicStatus()
            }
            finish(file)
        }
    }

    private suspend fun record(file: File) {
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(min > 0)
        val mic = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16384))
        try {
            check(!stopping && mic.state == AudioRecord.STATE_INITIALIZED)
            RandomAccessFile(file, "rw").use { out ->
                out.write(wavHeader(0))
                mic.startRecording()
                check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                state.value = MicStatus(true)
                val buffer = ByteArray(3200)
                while (!stopping && out.length() < 32000L * 1200 && file.usableSpace > out.length() + 8388608) {
                    currentCoroutineContext().ensureActive()
                    val count = mic.read(buffer, 0, buffer.size)
                    if (count <= 0) break
                    out.write(buffer, 0, count)
                    state.value = MicStatus(true, (out.length() - 44) / 32, pcm16Peak(buffer, count))
                }
            }
            drafts.finalize(file)
        } finally {
            runCatching { mic.stop() }
            mic.release()
            if (file.length() <= 44) file.delete()
        }
    }
}

internal fun pcm16Peak(buffer: ByteArray, count: Int): Float {
    var peak = 0
    for (index in 1 until minOf(buffer.size, count) step 2) {
        val sample = ((buffer[index].toInt() shl 8) or (buffer[index - 1].toInt() and 0xff)).toShort()
        peak = maxOf(peak, kotlin.math.abs(sample.toInt()))
    }
    return peak / 32768f
}

internal suspend fun unpackModel(packageDir: File, temp: File): File {
    val file = File(packageDir, "package")
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(65536)
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    require(digest.digest().hex() == packageDir.name)
    var size = 0L
    var entries = 0
    ZipInputStream(file.inputStream().buffered()).use { zip ->
        val buffer = ByteArray(65536)
        while (true) {
            val entry = zip.nextEntry ?: break
            require(++entries <= 5000 && entry.name.length <= 320)
            val path = entry.name.trimEnd('/').split('/')
            require(path.size <= 10 && path.all { it.matches(Regex("[a-zA-Z0-9_.-]+")) && it !in setOf(".", "..") })
            val dest = File(temp, entry.name)
            require(dest.canonicalPath.startsWith(temp.canonicalPath + File.separator))
            if (entry.isDirectory) {
                require(zip.read() == -1)
                continue
            }
            require(!dest.exists() && (dest.parentFile!!.isDirectory || dest.parentFile!!.mkdirs()))
            dest.outputStream().use { out ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = zip.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= 1073741824 && temp.usableSpace > 33554432)
                    out.write(buffer, 0, count)
                }
            }
        }
    }
    return temp.walkTopDown().single { File(it, "am/final.mdl").isFile && File(it, "conf/mfcc.conf").isFile }
}

internal suspend fun transcribe(audio: File, model: File, cache: File, budgetMs: Long? = null,
    onSegment: suspend (String) -> Unit = {},
): String =
    withContext(Dispatchers.IO) {
        heavyJob.withLock {
            if (budgetMs == null) decodeSpeech(audio, model, cache, onSegment)
            else withTimeout(budgetMs) { decodeSpeech(audio, model, cache, onSegment) }
        }
    }

private suspend fun decodeSpeech(audio: File, model: File, cache: File, onSegment: suspend (String) -> Unit): String {
    val stage = java.nio.file.Files.createTempDirectory(cache.toPath(), "speech-").toFile()
    return try {
        val root = unpackModel(model, stage)
        val lines = StringBuilder()
        suspend fun segment(json: String) {
            val data = JSONObject(json)
            val words = data.optJSONArray("result") ?: return
            if (words.length() == 0) return
            val start = (1000 * words.getJSONObject(0).getDouble("start")).toLong()
            val end = (1000 * words.getJSONObject(words.length()-1).getDouble("end")).toLong()
            lines.appendLine("[$start–$end ms] " + data.getString("text"))
            require(lines.length <= MAX_TEXT)
            onSegment(lines.toString())
        }
        audio.inputStream().buffered().use { input ->
            val header = ByteArray(44)
            require(input.read(header) == 44 && header.contentEquals(wavHeader((audio.length()-44).toInt())))
            Model(root.absolutePath).use { acoustic ->
                Recognizer(acoustic, 16000f).use { engine ->
                    engine.setWords(true)
                    val chunk = ByteArray(8000)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(chunk)
                        if (n < 0) break
                        if (engine.acceptWaveForm(chunk, n)) segment(engine.result)
                    }
                    segment(engine.finalResult)
                }
            }
        }
        require(lines.isNotBlank())
        lines.toString()
    } finally { stage.deleteRecursively() }
}
