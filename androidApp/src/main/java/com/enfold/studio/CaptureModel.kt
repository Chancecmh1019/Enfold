package com.enfold.studio

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.system.Os
import android.system.OsConstants
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CaptureModel(app: Application) : AndroidViewModel(app) {
    private val resolver = app.contentResolver
    private val store = CaptureService.get(app)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(InboxState())
    val state = _state.asStateFlow()

    init { action { store.recover() } }

    fun capture(intent: Intent) {
        if (intent.action !in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) return
        action(R.string.saved) {
            val incoming = intent.sharedUris().map { resolver.fileInput(it, "share", intent.type) }
            val plain = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            val clips = intent.clipData?.let { clip ->
                (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).text?.toString() }
            }.orEmpty()
            val texts = (listOfNotNull(plain) + clips).filter(String::isNotBlank).distinct()
            store.capture(incoming + texts.map { textInput(it, "share") })
        }
    }

    fun add(text: String) = action(R.string.saved) { store.capture(listOf(textInput(text, "entry"))) }

    fun files(uris: List<Uri>, source: String) = action(R.string.saved) {
        store.capture(uris.map { resolver.fileInput(it, source) })
    }

    fun query(value: String) {
        _state.value = _state.value.copy(query = value)
        action(allowBusy = false) {}
    }

    fun showTrash(value: Boolean) {
        _state.value = _state.value.copy(trash = value)
        action(allowBusy = false) {}
    }

    fun edit(id: String, title: String, note: String) = action(R.string.saved) { store.edit(id, title, note) }
    fun trash(id: String) = action(R.string.moved_to_trash) { store.trash(id, true) }
    fun restore(id: String) = action(R.string.restored) { store.trash(id, false) }
    fun delete(id: String) = action(R.string.deleted) { store.destroy(id) }
    fun asset(hash: String): File = store.asset(hash)

    fun saveOriginal(uri: Uri, hash: String) = action(R.string.original_saved) {
        requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
            store.saveOriginal(out, hash)
        }
    }

    fun export(uri: Uri) = action(R.string.exported) {
        requireNotNull(resolver.openOutputStream(uri, "w")).use { store.export(it) }
    }

    fun import(uri: Uri) = action(R.string.imported, R.string.import_error) {
        requireNotNull(resolver.openInputStream(uri)).use { store.import(it) }
    }

    private var pending = 0
    private var searchJob: kotlinx.coroutines.Job? = null
    private fun action(
        success: Int? = null, failure: Int = R.string.operation_error, allowBusy: Boolean = true,
        work: suspend () -> Unit,
    ) {
        if (allowBusy) {
            pending++
            _state.value = _state.value.copy(busy = true, status = null, error = false)
        } else searchJob?.cancel()
        val job = viewModelScope.launch {
            try {
                mutex.withLock {
                    val (rows, viewedQuery, viewedTrash) = withContext(Dispatchers.IO) {
                        work()
                        val settings = _state.value
                        Triple(store.list(settings.trash, settings.query), settings.query, settings.trash)
                    }
                    val latest = _state.value
                    _state.value = latest.copy(
                        rows = if (latest.query == viewedQuery && latest.trash == viewedTrash) rows else latest.rows,
                        status = success ?: latest.status, error = if (success != null) false else latest.error,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(status = failure, error = true)
            } finally {
                if (allowBusy) {
                    pending--
                    _state.value = _state.value.copy(busy = pending > 0)
                }
            }
        }
        if (!allowBusy) searchJob = job
    }
}

internal data class InboxState(
    val rows: List<Capture> = emptyList(), val query: String = "", val trash: Boolean = false,
    val busy: Boolean = true, val status: Int? = null, val error: Boolean = false,
)

/** One database and one filesystem transaction lock for every activity in this process. */
private object CaptureService {
    private var instance: CaptureStore? = null
    @Synchronized fun get(app: Application): CaptureStore = instance ?: CaptureStore(
        File(app.filesDir, "inbox"), CaptureDatabase.open(app).records(),
    ) { dir ->
        val fd = Os.open(dir.absolutePath, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }.also { instance = it }
}
