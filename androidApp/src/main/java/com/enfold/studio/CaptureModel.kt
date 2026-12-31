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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    private val drafts = DraftStore.get(app.filesDir)
    private val _state = MutableStateFlow(InboxState(draft = drafts.snapshot.value?.text.orEmpty()))
    val state = _state.asStateFlow()
    private var pending = 0
    private data class EditKey(val id: String, val ocr: Boolean)
    private val detailEdits = mutableMapOf<EditKey, suspend () -> Unit>()
    private val detailJobs = mutableMapOf<EditKey, Job>()
    private var searchJob: kotlinx.coroutines.Job? = null

    init {
        action { store.recover() }
        viewModelScope.launch { store.changes.collect { refresh() } }
        viewModelScope.launch { drafts.snapshot.collect { _state.value = _state.value.copy(draft = it?.text.orEmpty()) } }
        viewModelScope.launch { drafts.writeFailed.collect { _state.value = _state.value.copy(draftWriteFailed = it) } }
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
        drafts.edit(value)
        _state.value = _state.value.copy(draft = value)
    }

    fun flushDraft() = drafts.background()

    fun saveDraft() {
        val draft = drafts.snapshot.value ?: return
        if (_state.value.busy || draft.text.isBlank()) return
        action(R.string.saved, onSuccess = {
            _state.value = _state.value.copy(writing = false)
        }) {
            store.capture(listOf(textInput(draft.text, "entry")))
            drafts.clearIfUnchanged(draft)
        }
    }

    fun files(uris: List<Uri>, source: String) = action(R.string.saved) {
        store.capture(uris.map { resolver.fileInput(it, source) })
    }

    fun cameraPhoto(file: File) = action(R.string.saved) {
        try {
            require(file.isFile && file.length() in 1..MAX_ASSET)
            store.capture(listOf(CaptureInput("image", "camera", name = file.name, mime = "image/jpeg", open = file::inputStream)))
        } finally {
            file.delete()
        }
    }

    fun platformFailure(message: Int) {
        _state.value = _state.value.copy(status = message, error = true, importResult = null, ocrQueuedCount = null)
    }

    fun createCollection(name: String) = action {
        store.createCollection(name)
    }
    fun renameCollection(id: String, name: String) = action { store.renameCollection(id, name) }
    fun deleteCollection(id: String) = action { store.deleteCollection(id) }
    fun setCollectionItem(collectionId: String, captureId: String, included: Boolean) = action {
        store.setCollectionItem(collectionId, captureId, included)
    }

    suspend fun activeCaptures(): List<Capture> = withContext(Dispatchers.IO) { store.list(false, "") }

    fun refresh() = action(allowBusy = false) {}

    fun query(value: String) {
        _state.value = _state.value.copy(query = value)
        refresh()
    }

    fun showTrash(value: Boolean) {
        _state.value = _state.value.copy(trash = value)
        refresh()
    }

    fun edit(id: String, title: String, note: String) =
        debounceDetailEdit(EditKey(id, ocr = false)) { store.edit(id, title, note) }

    fun correctOcr(id: String, text: String) =
        debounceDetailEdit(EditKey(id, ocr = true)) { store.correctOcr(id, text) }

    private fun debounceDetailEdit(key: EditKey, work: suspend () -> Unit) {
        detailEdits[key] = work
        detailJobs.remove(key)?.cancel()
        detailJobs[key] = viewModelScope.launch {
            delay(350)
            flushDetailEdit(key)
        }
    }

    private fun flushDetailEdit(key: EditKey) {
        val work = detailEdits.remove(key) ?: return
        detailJobs.remove(key)?.cancel()
        // action serializes writes; the last edit always runs after an older in-flight edit.
        action(work = work)
    }

    fun flushDetailEdit(id: String) =
        detailEdits.keys.filter { it.id == id }.forEach(::flushDetailEdit)

    fun flushDetailEdits() = detailEdits.keys.toList().forEach(::flushDetailEdit)

    fun dismissNotice(presented: InboxState) {
        val latest = _state.value
        if (latest.status == presented.status && latest.error == presented.error &&
            latest.importResult == presented.importResult && latest.ocrQueuedCount == presented.ocrQueuedCount
        ) _state.value = latest.copy(status = null, error = false, importResult = null, ocrQueuedCount = null)
    }
    fun trash(id: String) = action(R.string.moved_to_trash) { store.trash(id, true) }
    fun restore(id: String) = action(R.string.restored) { store.trash(id, false) }
    fun delete(id: String) = action(R.string.deleted) { store.destroy(id) }
    fun recognizeAll() {
        var count = 0
        action(onSuccess = { _state.value = _state.value.copy(ocrQueuedCount = count) }) {
            count = store.queueUnprocessedOcr()
        }
    }
    fun queueOcr(id: String) = action { store.queueOcr(id) }
    fun cancelOcr(id: String) = action { store.cancelOcr(id) }
    fun asset(hash: String): File = store.asset(hash)

    fun saveOriginal(uri: Uri, hash: String) = action(R.string.original_saved) {
        requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
            store.saveOriginal(out, hash)
        }
    }

    fun export(uri: Uri) = action(R.string.exported) {
        requireNotNull(resolver.openOutputStream(uri, "wt")).use { store.export(it) }
    }

    private var exportPassword: CharArray? = null

    fun prepareEncryptedExport(password: CharArray) {
        exportPassword?.fill('\u0000')
        exportPassword = password
    }

    fun finishEncryptedExport(uri: Uri?) {
        val password = exportPassword
        exportPassword = null
        if (uri == null) {
            password?.fill('\u0000')
            return
        }
        if (password == null) {
            platformFailure(R.string.backup_enter_again)
            return
        }
        action(R.string.exported) {
            try {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use {
                    EncryptedBackup.encrypt(it, password, store::export)
                }
            } finally { password.fill('\u0000') }
        }
    }

    fun import(uri: Uri) {
        var result: ImportResult? = null
        var encrypted = false
        action(failure = R.string.import_error, onSuccess = {
            _state.value = _state.value.copy(importResult = result, encryptedImport = uri.takeIf { encrypted })
        }) {
            requireNotNull(resolver.openInputStream(uri)).buffered().use {
                encrypted = EncryptedBackup.isEncrypted(it)
                if (!encrypted) result = store.import(it)
            }
        }
    }

    fun cancelEncryptedImport() {
        _state.value = _state.value.copy(encryptedImport = null)
    }

    fun importEncrypted(uri: Uri, password: CharArray) {
        var result: ImportResult? = null
        action(failure = R.string.import_error, onSuccess = {
            _state.value = _state.value.copy(importResult = result, encryptedImport = null)
        }) {
            try {
                result = requireNotNull(resolver.openInputStream(uri)).use { store.importEncrypted(it, password) }
            } finally { password.fill('\u0000') }
        }
    }

    override fun onCleared() {
        exportPassword?.fill('\u0000')
        exportPassword = null
        super.onCleared()
    }

    private fun action(
        success: Int? = null, failure: Int = R.string.operation_error, allowBusy: Boolean = true,
        onSuccess: () -> Unit = {}, work: suspend () -> Unit,
    ) {
        if (allowBusy) {
            pending++
            _state.value = _state.value.copy(busy = true, status = null, error = false, importResult = null, ocrQueuedCount = null)
        } else searchJob?.cancel()
        val job = viewModelScope.launch {
            try {
                mutex.withLock {
                    withContext(Dispatchers.IO) { work() }
                    onSuccess()
                    val (snapshot, viewedQuery, viewedTrash) = withContext(Dispatchers.IO) {
                        val settings = _state.value
                        Triple(store.list(settings.trash, settings.query) to store.library(), settings.query, settings.trash)
                    }
                    val latest = _state.value
                    _state.value = latest.copy(
                        rows = if (latest.query == viewedQuery && latest.trash == viewedTrash) snapshot.first else latest.rows,
                        library = snapshot.second,
                        status = success ?: latest.status, error = if (success != null) false else latest.error,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                val message = when (e) {
                    is InsufficientImportSpace -> R.string.import_no_space
                    is EncryptedBackup.AuthenticationException -> R.string.backup_unlock_failed
                    else -> failure
                }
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
    val draftWriteFailed: Boolean = false, val writing: Boolean = false, val draft: String = "", val importResult: ImportResult? = null,
    val ocrQueuedCount: Int? = null, val library: CollectionBackup = CollectionBackup(),
    val encryptedImport: Uri? = null,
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
