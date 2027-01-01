package com.enfold.studio

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** App-private PCM drafts stay outside the library and its exported backups until Send. */
internal class VoiceDraftFiles(private val directory: File, private val syncDirectory: (File) -> Unit) {
    private val reserved = mutableSetOf<File>()
    private var recording: File? = null

    @Synchronized fun start(): File? {
        if (recording != null) return null
        return File(directory, "voice-${UUID.randomUUID()}.wav").also {
            recording = it
            reserved += it
        }
    }

    @Synchronized fun stopped(file: File) {
        if (recording == file) recording = null
    }

    @Synchronized fun release(file: File) {
        stopped(file)
        reserved -= file
    }

    @Synchronized fun takeLatest(): File? =
        directory.listFiles().orEmpty().asSequence()
            .filter { voiceDraftId(it) != null && it !in reserved && it.isFile && it.length() > 44 }
            .maxWithOrNull(compareBy<File> { it.lastModified() }.thenBy { it.name })
            ?.also { reserved += it }

    fun finalize(file: File) {
        require(file.parentFile == directory && voiceDraftId(file) != null)
        RandomAccessFile(file, "rw").use { out ->
            // Interrupted capture can leave a header with length zero, or one partial PCM sample.
            val length = (out.length() - 44) and 1L.inv()
            require(length in 2L..(32000L * 1200))
            val header = wavHeader(length.toInt())
            out.seek(0)
            val actual = ByteArray(44).also(out::readFully)
            if (!actual.contentEquals(header)) {
                require(actual.contentEquals(wavHeader(0))) { "Unsupported recording format" }
                out.seek(0)
                out.write(header)
            }
            if (length != out.length() - 44) out.setLength(44 + length)
            out.fd.sync()
        }
        syncDirectory(directory)
    }

    fun remove(file: File) {
        require(file.parentFile == directory && voiceDraftId(file) != null)
        Files.deleteIfExists(file.toPath())
        syncDirectory(directory)
        release(file)
    }
}

internal fun voiceDraftId(file: File): String? {
    val name = file.name
    if (!name.startsWith("voice-") || !name.endsWith(".wav")) return null
    val id = name.removePrefix("voice-").removeSuffix(".wav")
    return runCatching { UUID.fromString(id).toString().takeIf { it == id } }.getOrNull()
}


// Coordinate recording confirmations across activities without changing library storage or recovery.
internal class VoiceConfirmation(private val store: CaptureStore) {
    suspend fun alreadySaved(file: File): Boolean = mutex.withLock { saved(file) }

    suspend fun send(file: File) = mutex.withLock {
        if (!saved(file)) {
            store.capture(listOf(CaptureInput("file", "entry", name = file.name, mime = "audio/wav",
                open = file::inputStream)))
        }
    }

    private suspend fun saved(file: File): Boolean {
        require(voiceDraftId(file) != null)
        val sameName = (store.list(false, file.name) + store.list(true, file.name))
            .filter { it.name == file.name }
        if (sameName.isEmpty()) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { source ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = source.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().hex()
        return sameName.any { it.kind == "file" && it.mime == "audio/wav" && it.asset == hash }
            .also { check(it) { "Recording draft identity is already in use by other content" } }
    }

    private companion object { val mutex = Mutex() }
}
