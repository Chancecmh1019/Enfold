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
    private companion object { val draftLock = Any() }
    private val resolver = app.contentResolver
    private val store = CaptureService.get(app)
    private val mutex = Mutex()
    private val draftFile = android.util.AtomicFile(File(app.filesDir, "text-capture.draft"))
    private val _state = MutableStateFlow(InboxState(draft = runCatching {
        draftFile.openRead().bufferedReader().use { it.readText() }
    }.getOrDefault("")))
    val state = _state.asStateFlow()
    private var pending = 0
    private var searchJob: kotlinx.coroutines.Job? = null

    init {
        action { store.recover() }
        viewModelScope.launch { store.changes.collect { refresh() } }
    }

    fun capture(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == ACTION_TEXT_CAPTURE) {
            openDraft()
            return
        }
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

    fun openDraft() {
        _state.value = _state.value.copy(writing = true, status = null, error = false, importResult = null)
    }

    fun closeDraft() {
        if (!_state.value.busy) _state.value = _state.value.copy(writing = false)
    }

    fun changeDraft(value: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(draft = value)
        try {
            persistDraft(value)
        } catch (_: java.io.IOException) {
            _state.value = _state.value.copy(status = R.string.operation_error, error = true)
        }
    }

    fun saveDraft() {
        val draft = _state.value.draft
        if (_state.value.busy || draft.isBlank()) return
        action(R.string.saved, onSuccess = {
            _state.value = _state.value.copy(writing = false, draft = "")
        }) {
            store.capture(listOf(textInput(draft, "entry")))
            persistDraft("")
        }
    }

    private fun persistDraft(value: String) = synchronized(draftLock) {
        val output = draftFile.startWrite()
        try {
            output.write(value.toByteArray(Charsets.UTF_8))
            draftFile.finishWrite(output)
        } catch (error: Throwable) {
            draftFile.failWrite(output)
            throw error
        }
    }

    fun files(uris: List<Uri>, source: String) = action(R.string.saved) {
        store.capture(uris.map { resolver.fileInput(it, source) })
    }

    fun refresh() = action(allowBusy = false) {}

    fun query(value: String) {
        _state.value = _state.value.copy(query = value)
        refresh()
    }

    fun showTrash(value: Boolean) {
        _state.value = _state.value.copy(trash = value)
        refresh()
    }

    fun edit(id: String, title: String, note: String) = action(R.string.saved) { store.edit(id, title, note) }
    fun trash(id: String) = action(R.string.moved_to_trash) { store.trash(id, true) }
    fun restore(id: String) = action(R.string.restored) { store.trash(id, false) }
    fun delete(id: String) = action(R.string.deleted) { store.destroy(id) }
    fun queueOcr(id: String) = action { store.queueOcr(id) }
    fun cancelOcr(id: String) = action { store.cancelOcr(id) }
    fun correctOcr(id: String, text: String) = action(R.string.saved) { store.correctOcr(id, text) }
    fun asset(hash: String): File = store.asset(hash)

    fun saveOriginal(uri: Uri, hash: String) = action(R.string.original_saved) {
        requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
            store.saveOriginal(out, hash)
        }
    }

    fun export(uri: Uri) = action(R.string.exported) {
        requireNotNull(resolver.openOutputStream(uri, "wt")).use { store.export(it) }
    }

    fun import(uri: Uri) {
        var result: ImportResult? = null
        action(failure = R.string.import_error, onSuccess = {
            _state.value = _state.value.copy(importResult = result)
        }) { result = requireNotNull(resolver.openInputStream(uri)).use { store.import(it) } }
    }

    private fun action(
        success: Int? = null, failure: Int = R.string.operation_error, allowBusy: Boolean = true,
        onSuccess: () -> Unit = {}, work: suspend () -> Unit,
    ) {
        if (allowBusy) {
            pending++
            _state.value = _state.value.copy(busy = true, status = null, error = false, importResult = null)
        } else searchJob?.cancel()
        val job = viewModelScope.launch {
            try {
                mutex.withLock {
                    withContext(Dispatchers.IO) { work() }
                    onSuccess()
                    val (rows, viewedQuery, viewedTrash) = withContext(Dispatchers.IO) {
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
            } catch (e: Exception) {
                val message = if (e is InsufficientImportSpace) R.string.import_no_space else failure
                _state.value = _state.value.copy(status = message, error = true)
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
    val writing: Boolean = false, val draft: String = "", val importResult: ImportResult? = null,
)

/** One database and one filesystem transaction lock for every activity in this process. */
private object CaptureService {
    private var instance: CaptureStore? = null
    @Synchronized fun get(app: Application): CaptureStore = instance ?: CaptureStore(
        File(app.filesDir, "inbox"), RoomRecords(CaptureDatabase.open(app)),
    ) { dir ->
        val fd = Os.open(dir.absolutePath, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }.also { instance = it; OfflineOcr(it).start() }
}
