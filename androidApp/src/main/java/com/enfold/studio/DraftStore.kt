package com.enfold.studio

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A process-wide, ordered writer for both activity instances and lifecycle flushes. */
internal class DraftStore(path: File) {
    data class Snapshot(val revision: Long, val text: String)

    private val file = AtomicFile(path)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot = _snapshot.asStateFlow()
    private val _writeFailed = MutableStateFlow(false)
    val writeFailed = _writeFailed.asStateFlow()
    private var writtenRevision = 0L

    init {
        io.launch {
            writeLock.withLock {
                val initial = try {
                    file.openRead().bufferedReader().use { it.readText() }
                } catch (_: FileNotFoundException) {
                    ""
                } catch (_: IOException) {
                    _writeFailed.value = true
                    ""
                }
                synchronized(this@DraftStore) {
                    if (_snapshot.value == null) _snapshot.value = Snapshot(0, initial)
                }
            }
            snapshot.collectLatest {
                if (it != null && it.revision > 0) {
                    delay(350)
                    flush()
                }
            }
        }
    }

    @Synchronized fun edit(text: String) {
        val previous = _snapshot.value
        if (previous?.text != text) _snapshot.value = Snapshot((previous?.revision ?: 0) + 1, text)
    }

    fun background() {
        io.launch { flush() }
    }

    suspend fun clearIfUnchanged(saved: Snapshot) {
        synchronized(this) {
            if (_snapshot.value == saved) edit("")
        }
        withContext(Dispatchers.IO) { flush() }
    }

    private suspend fun flush() = writeLock.withLock {
        val newest = _snapshot.value ?: return@withLock
        if (newest.revision <= writtenRevision) return@withLock
        try {
            val output = file.startWrite()
            try {
                output.write(newest.text.toByteArray(Charsets.UTF_8))
                output.fd.sync()
                if (_snapshot.value != newest) {
                    file.failWrite(output)
                } else {
                    // The sole writer holds writeLock; no newer write can be overtaken.
                    file.finishWrite(output)
                    writtenRevision = newest.revision
                    _writeFailed.value = false
                }
            } catch (error: Throwable) {
                file.failWrite(output)
                throw error
            }
        } catch (_: IOException) {
            _writeFailed.value = true
        }
    }

    companion object {
        private var shared: DraftStore? = null
        @Synchronized fun get(directory: File): DraftStore = shared ?: DraftStore(
            File(directory, "text-capture.draft"),
        ).also { shared = it }
    }
}
