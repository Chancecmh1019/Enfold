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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CaptureModel(app: Application) : AndroidViewModel(app) {
    private val resolver = app.contentResolver
    private val services = CaptureService.get(app)
    private val store = services.store
    val automaticOrganizer = services.organizer
    val organizerTextHistory = services.organizerTextHistory
    private val mutex = Mutex()
    private val drafts = DraftStore.get(app.filesDir)
    private val organizerMemoryStore = services.memory
    val organizerMemory = organizerMemoryStore.state
    val organizerMemoryReadFailed = organizerMemoryStore.readFailed
    private val _state = MutableStateFlow(InboxState(draft = drafts.snapshot.value?.text.orEmpty()))
    val state = _state.asStateFlow()
    private var pending = 0
    private data class EditKey(val id: String, val ocr: Boolean)
    private val detailEdits = mutableMapOf<EditKey, suspend () -> Unit>()
    private val detailJobs = mutableMapOf<EditKey, Job>()
    private var searchJob: kotlinx.coroutines.Job? = null

    private companion object {
        val cleanupScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    }

    init {
        action { store.recover() }
        loadOrganizerMemory()
        viewModelScope.launch { store.changes.collect { refresh() } }
        viewModelScope.launch { drafts.snapshot.collect { _state.value = _state.value.copy(draft = it?.text.orEmpty()) } }
        viewModelScope.launch { drafts.writeFailed.collect { _state.value = _state.value.copy(draftWriteFailed = it) } }
    }

    fun loadOrganizerMemory() = viewModelScope.launch {
        try { organizerMemoryStore.load() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { platformFailure(R.string.memory_read_failed) }
    }

    fun changeOrganizerMemory(onSaved: () -> Unit = {}, transform: (OrganizerMemory) -> OrganizerMemory) =
        action(failure = R.string.memory_write_failed, onSuccess = onSaved) {
            organizerMemoryStore.change(transform)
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

    fun manual(value: String, onSaved: () -> Unit = {}) =
        action(R.string.saved, onSuccess = onSaved) { store.capture(listOf(textInput(value, "entry"))) }

    fun saveViewedLink(url: String) = action(R.string.saved) {
        store.capture(listOf(CaptureInput("url", "share", text = url)))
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

    private val voiceFiles = CaptureService.get(app).voiceDrafts
    private val voiceConfirmation = VoiceConfirmation(store)
    val mic = Microphone(app, voiceFiles)
    private val _voiceCapture = MutableStateFlow(VoiceCapturePhase.Idle)
    val voiceCapture = _voiceCapture.asStateFlow()
    private val _voiceDraft = MutableStateFlow<File?>(null)
    val voiceDraft = _voiceDraft.asStateFlow()

    fun prepareVoiceCapture() {
        if (mic.busy || _voiceCapture.value in setOf(VoiceCapturePhase.Preparing, VoiceCapturePhase.Saving,
                VoiceCapturePhase.Discarding)) return
        if (_voiceDraft.value != null) {
            _voiceCapture.value = VoiceCapturePhase.Review
            return
        }
        _voiceCapture.value = VoiceCapturePhase.Preparing
        viewModelScope.launch {
            var candidate: File? = null
            try {
                val draft = withContext(Dispatchers.IO) {
                    while (true) {
                        val file = voiceFiles.takeLatest() ?: break
                        candidate = file
                        voiceFiles.finalize(file)
                        if (runCatching { voiceConfirmation.alreadySaved(file) }.getOrElse {
                            if (it is CancellationException) throw it
                            false
                        }) {
                            voiceFiles.remove(file)
                            candidate = null
                        } else break
                    }
                    candidate
                }
                _voiceDraft.value = draft
                _voiceCapture.value = if (draft == null) VoiceCapturePhase.Idle else VoiceCapturePhase.Review
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _voiceCapture.value = VoiceCapturePhase.Failed
                platformFailure(R.string.mic_failed)
            } finally {
                candidate?.takeUnless { it == _voiceDraft.value }?.let(voiceFiles::release)
            }
        }
    }

    fun record() {
        if (mic.busy || _voiceDraft.value != null ||
            _voiceCapture.value !in setOf(VoiceCapturePhase.Idle, VoiceCapturePhase.Failed)) return
        _voiceCapture.value = VoiceCapturePhase.Starting
        mic.begin(viewModelScope) { file ->
            _voiceDraft.value = file
            _voiceCapture.value = if (file == null) VoiceCapturePhase.Failed else VoiceCapturePhase.Review
            if (file == null) platformFailure(R.string.mic_failed)
        }
    }

    fun stopVoiceRecording() = mic.stop()

    fun sendVoiceDraft() {
        val file = _voiceDraft.value ?: return
        if (voiceDraftId(file) == null) return
        if (_voiceCapture.value != VoiceCapturePhase.Review || mic.busy) return
        _voiceCapture.value = VoiceCapturePhase.Saving
        action(R.string.saved, onSuccess = {
            _voiceDraft.value = null
            _voiceCapture.value = VoiceCapturePhase.Saved
        }, onFinally = {
            if (_voiceCapture.value == VoiceCapturePhase.Saving) _voiceCapture.value = VoiceCapturePhase.Review
            if (viewModelScope.coroutineContext[Job]?.isCancelled == true) voiceFiles.release(file)
        }) {
            voiceFiles.finalize(file)
            voiceConfirmation.send(file)
            // Once Room commits, recovery will not create a duplicate if cleanup gets interrupted.
            runCatching { voiceFiles.remove(file) }.onFailure { voiceFiles.release(file) }
        }
    }

    fun discardVoiceDraft() {
        val file = _voiceDraft.value ?: return
        if (_voiceCapture.value != VoiceCapturePhase.Review || mic.busy) return
        _voiceCapture.value = VoiceCapturePhase.Discarding
        action(onSuccess = {
            _voiceDraft.value = null
            _voiceCapture.value = VoiceCapturePhase.Idle
        }, onFinally = {
            if (_voiceCapture.value == VoiceCapturePhase.Discarding) {
                if (file.exists()) _voiceCapture.value = VoiceCapturePhase.Review
                else {
                    _voiceDraft.value = null
                    _voiceCapture.value = VoiceCapturePhase.Idle
                    voiceFiles.release(file)
                }
            }
            if (viewModelScope.coroutineContext[Job]?.isCancelled == true) voiceFiles.release(file)
        }) { voiceFiles.remove(file) }
    }

    val voice = VoiceWork(viewModelScope, store, { audio, packageDir ->
        val recognized = transcribe(audio, packageDir, app.cacheDir)
        withContext(Dispatchers.Default) { GeneratedChineseText.mandarinTranscript(recognized) }
    }) { issue ->
        platformFailure(if (issue == VoiceIssue.Unavailable) R.string.asr_unavailable else R.string.asr_error)
    }

    fun saveTranscript(id: String) {
        val draft = voice.drafts.value[id] ?: return
        action(R.string.saved, failure = R.string.asr_unavailable, onSuccess = { voice.clearSavedDraft(id, draft) }) {
            check(store.saveTranscript(id, draft.text))
        }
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

    fun createCollection(name: String, onCreated: (String) -> Unit) {
        var id: String? = null
        action(onSuccess = { onCreated(checkNotNull(id)) }) { id = store.createCollection(name) }
    }
    fun renameCollection(id: String, name: String, onRenamed: () -> Unit) =
        action(onSuccess = onRenamed) { store.renameCollection(id, name) }
    fun deleteCollection(id: String) = action { store.deleteCollection(id) }
    fun setCollectionItem(collectionId: String, captureId: String, included: Boolean) = action {
        store.setCollectionItem(collectionId, captureId, included)
    }


    fun addCollectionItems(collectionId: String, ids: Set<String>, onAdded: () -> Unit) =
        action(onSuccess = onAdded) { store.addCollectionItems(collectionId, ids) }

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

    fun correctOcr(id: String, text: String, sessionId: String) =
        debounceDetailEdit(EditKey(id, ocr = true)) { store.correctOcr(id, text, sessionId) }

    fun saveOcrCorrection(id: String, text: String, saved: () -> Unit) =
        action(R.string.saved, onSuccess = saved) {
            store.correctOcr(id, text, java.util.UUID.randomUUID().toString())
        }

    suspend fun ocrVersions(id: String, offset: Int = 0, limit: Int = 16): List<OcrVersion> =
        withContext(Dispatchers.IO) { store.ocrVersions(id, offset, limit) }

    suspend fun reviewAudit(id: String, offset: Int = 0, limit: Int = 32): List<ReviewAudit> =
        withContext(Dispatchers.IO) { store.reviewAudit(id, offset, limit) }

    suspend fun hasCalendarHandoff(eventKey: String): Boolean =
        withContext(Dispatchers.IO) { store.hasCalendarHandoff(eventKey) }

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
    fun trash(id: String) = action(R.string.moved_to_trash) {
        store.trash(id, true)
        LocalReminders.get(getApplication<Application>()).cancel(setOf(id))
    }
    fun trashSelected(ids: Set<String>, saved: () -> Unit) =
        action(R.string.moved_to_trash, onSuccess = saved) {
            store.trashSelected(ids)
            LocalReminders.get(getApplication<Application>()).cancel(ids)
        }
    fun restore(id: String, saved: () -> Unit = {}) = restoreSelected(setOf(id), saved)
    fun restoreSelected(ids: Set<String>, saved: () -> Unit = {}) =
        action(R.string.restored, onSuccess = saved) { store.restoreSelected(ids) }
    fun deleteSelected(ids: Set<String>, saved: () -> Unit = {}) =
        action(R.string.deleted, onSuccess = saved) {
            services.organizerHistoryGate.withLock {
                val deleted = store.destroySelected(ids)
                LocalReminders.get(getApplication<Application>()).cancel(deleted.toSet())
                automaticOrganizer.discard(deleted)
                organizerTextHistory.discard(deleted)
            }
        }
    fun saveOrganizedText(id: String, expected: Long?, original: String, text: String, saved: () -> Unit) =
        action(R.string.saved, onSuccess = saved) {
            services.organizerHistoryGate.withLock {
                check(store.findCurrentForOrganizer(id)?.allowsOrganization() == true) {
                    "Organizer text is not available for this capture"
                }
                organizerTextHistory.save(id, expected, original, text)
            }
        }

    fun review(row: Capture, data: String, excluded: Boolean, saved: () -> Unit = {}) =
        action(R.string.saved, onSuccess = saved) { store.saveReview(row, data, excluded) }

    fun recognizeAll() {
        var count = 0
        action(onSuccess = { _state.value = _state.value.copy(ocrQueuedCount = count) }) {
            count = store.queueUnprocessedOcr()
        }
    }
    val autoImageOcr = store.autoImageOcr
    fun setAutoImageOcr(enabled: Boolean) = action { store.setAutoImageOcr(enabled) }

    val ocrQueue = store.changes.map { store.ocrQueueSnapshot() }
        .retryWhen { cause, _ ->
            if (cause is CancellationException || cause !is Exception) false
            else {
                delay(5_000)
                true
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OcrQueueSnapshot())

    val ocrPaused = store.ocrPaused
    fun setOcrPaused(paused: Boolean) = action { store.setOcrPaused(paused) }
    fun queueOcr(id: String) = action { store.queueOcr(id) }
    fun cancelOcr(id: String) = action { store.cancelOcr(id) }
    fun asset(hash: String): File = store.asset(hash)

    fun saveOriginal(uri: Uri, hash: String) = action(R.string.original_saved) {
        requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
            store.saveOriginal(out, hash)
        }
    }

    fun readable(uri: Uri, format: Readable) = action(R.string.read_done) {
        requireNotNull(resolver.openOutputStream(uri, "wt")).use { store.readable(it, format) }
    }

    private var pendingExport: BackupScope? = null
    private var exportPassword: CharArray? = null
    private var preparedRestore: PreparedRestore? = null

    fun prepareExport(scope: BackupScope, password: CharArray? = null) {
        exportPassword?.fill('\u0000')
        exportPassword = password
        pendingExport = scope
    }

    fun finishExport(uri: Uri?, encrypted: Boolean) {
        val password = exportPassword
        val scope = pendingExport
        exportPassword = null
        pendingExport = null
        if (uri == null) {
            password?.fill('\u0000')
            return
        }
        if (scope == null || encrypted != (password != null)) {
            password?.fill('\u0000')
            platformFailure(if (encrypted) R.string.backup_enter_again else R.string.export_restart)
            return
        }
        action(R.string.exported) {
            try {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { out ->
                    if (password == null) store.export(out, scope)
                    else EncryptedBackup.encrypt(out, password) { store.export(it, scope) }
                }
            } finally { password?.fill('\u0000') }
        }
    }

    fun inspectBackup(uri: Uri, password: CharArray? = null) {
        if (_state.value.busy || preparedRestore != null) {
            password?.fill('\u0000')
            return
        }
        var prepared: PreparedRestore? = null
        var needsPassword = false
        var transferred = false
        action(failure = R.string.import_error, onSuccess = {
            preparedRestore = prepared
            transferred = true
            _state.value = _state.value.copy(
                restorePreview = prepared?.preview,
                encryptedImport = uri.takeIf { needsPassword },
            )
        }, onFinally = {
            password?.fill('\u0000')
            if (!transferred) prepared?.let(::disposePreview)
        }) {
            requireNotNull(resolver.openInputStream(uri)).buffered().use { input ->
                if (password == null && EncryptedBackup.isEncrypted(input)) needsPassword = true
                else prepared = store.prepareRestore(input, password)
            }
        }
    }

    fun cancelEncryptedImport() {
        if (!_state.value.busy) _state.value = _state.value.copy(encryptedImport = null)
    }

    fun cancelRestore() {
        if (_state.value.busy) return
        preparedRestore?.let(::disposePreview)
        preparedRestore = null
        _state.value = _state.value.copy(restorePreview = null)
    }

    fun confirmRestore() {
        if (_state.value.busy) return
        val prepared = preparedRestore ?: return
        preparedRestore = null
        _state.value = _state.value.copy(restorePreview = null)
        var result: ImportResult? = null
        action(failure = R.string.import_error, onSuccess = {
            _state.value = _state.value.copy(importResult = result)
        }, onFinally = { disposePreview(prepared) }) {
            result = store.importPrepared(prepared)
        }
    }

    private fun disposePreview(prepared: PreparedRestore) {
        cleanupScope.launch { prepared.close() }
    }

    suspend fun storageBreakdown(): StorageBreakdown = withContext(Dispatchers.IO) {
        StorageBreakdown.read(getApplication())
    }

    override fun onCleared() {
        mic.stop()
        if (_voiceCapture.value !in setOf(VoiceCapturePhase.Saving, VoiceCapturePhase.Discarding)) {
            _voiceDraft.value?.let(voiceFiles::release)
        }
        exportPassword?.fill('\u0000')
        exportPassword = null
        preparedRestore?.let(::disposePreview)
        preparedRestore = null
        super.onCleared()
    }

    private fun action(
        success: Int? = null, failure: Int = R.string.operation_error, allowBusy: Boolean = true,
        onSuccess: () -> Unit = {}, onFinally: () -> Unit = {}, work: suspend () -> Unit,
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
                    is UnsupportedCaptureFile -> R.string.capture_unsupported_document
                    is UnreadableCaptureFile -> R.string.capture_unreadable_document
                    is InsufficientImportSpace -> R.string.import_no_space
                    is EncryptedBackup.AuthenticationException -> R.string.backup_unlock_failed
                    else -> failure
                }
                _state.value = _state.value.copy(status = message, error = true)
            } finally {
                onFinally()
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
    val restorePreview: RestorePreview? = null,
)

internal fun sharedCaptureStore(app: Application): CaptureStore = CaptureService.get(app).store

/** One database and one derived-work dispatcher for every activity in this process. */
private object CaptureService {
    data class Services(
        val store: CaptureStore, val memory: OrganizerMemoryStore, val organizer: AutomaticOrganizer,
        val voiceDrafts: VoiceDraftFiles, val organizerTextHistory: OrganizerTextHistory,
        val organizerHistoryGate: Mutex = Mutex(),
    )

    private var instance: Services? = null
    @Synchronized fun get(app: Application): Services {
        instance?.let { return it }
        fun sync(dir: File) {
            val fd = Os.open(dir.absolutePath, OsConstants.O_RDONLY, 0)
            try { Os.fsync(fd) } finally { Os.close(fd) }
        }
        val store = CaptureStore(File(app.filesDir, "inbox"), RoomRecords(CaptureDatabase.open(app)), ::sync)
        val memory = OrganizerMemoryStore(app.noBackupFilesDir)
        val organizer = AutomaticOrganizer(app, store, memory)
        store.stageNewOrganization = organizer::stage
        val organizerTextHistory = OrganizerTextHistory(File(app.noBackupFilesDir, "organizer-text-history"), ::sync)
        return Services(store, memory, organizer, VoiceDraftFiles(app.filesDir, ::sync), organizerTextHistory).also {
            instance = it
            OfflineOcr(store).start()
            organizer.start()
        }
    }
}
