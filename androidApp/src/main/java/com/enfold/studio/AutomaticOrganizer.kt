package com.enfold.studio

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

internal data class OrganizationJob(
    val id: String, val ticket: String = UUID.randomUUID().toString(),
    val status: String = "queued", val attempts: Int = 0, val skipMemory: Boolean = false,
    val draft: OrganizerDraft? = null, val fingerprint: String? = null,
    val preferences: Int = 0, val references: Int = 0, val partial: Boolean = false,
    val phase: OrganizerPhase? = null, val force: Boolean = false,
    val edited: OrganizedDoc? = null, val checked: Set<Int> = emptySet(),
    val coverage: OrganizerCoverage? = null,
)

internal fun organizerPipelineWidth(context: Context): Int {
    val manager = context.getSystemService(ActivityManager::class.java) ?: return 1
    val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    return organizerPipelineWidth(manager.isLowRamDevice || memory.lowMemory, memory.totalMem,
        memory.availMem, Runtime.getRuntime().availableProcessors())
}

internal fun Capture.allowsOrganization() =
    !trashed && !excluded && !expired() && reviewData(review).optString("zone") != "private"

/** Durable, device-local drafts. Neither queue state nor generated content changes the backup format. */
internal class AutomaticOrganizer(
    private val app: Application, private val store: CaptureStore, private val memory: OrganizerMemoryStore,
    private val webText: (Capture) -> String = { "" },
) {
    private val directory = File(app.noBackupFilesDir, "organizer-jobs")
    private val windowStore = OrganizerWindowStore(File(app.noBackupFilesDir, "organizer-window-checkpoints"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val models = SmartModelRuntime.get(app)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val epoch = MutableStateFlow(0L)
    val updates = epoch.asStateFlow()
    private val disk = Any()
    private val titleObservers = mutableMapOf<String, MutableSet<MutableStateFlow<CaptureTitleProgress?>>>()
    private val active = MutableStateFlow<Map<String, OrganizerPhase>>(emptyMap())

    private val passGate = Mutex()

    fun start() {
        scope.launch {
            launch { store.changes.collect { wake.trySend(Unit) } }
            launch { models.verified.collect { wake.trySend(Unit) } }
            wake.trySend(Unit)
            for (signal in wake) {
                try {
                    if (!OrganizerJobService.isScheduled(app) && hasWork()) {
                        if (!OrganizerJobService.schedule(app)) {
                            // A scheduler rejection must not lose the durable queue.
                            delay(10_000)
                            wake.trySend(Unit)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    delay(10_000)
                    wake.trySend(Unit)
                }
            }
        }
    }

    private fun jobIds(): List<String> = directory.list().orEmpty().filter { it.endsWith(".json") }
        .map { it.removeSuffix(".json") }.filter(ID::matches)

    private suspend fun hasWork(): Boolean {
        val capabilities = probeReleaseCapabilities(app)
        if (!capabilities.canOrganize && !capabilities.canTranscribe) return false
        for (id in jobIds()) {
            val job = read(id) ?: continue
            val row = store.findCurrentForOrganizer(id)
            if (row == null || !row.allowsOrganization()) {
                remove(id, job.ticket)
                continue
            }
            if ((row.kind != "url" || webText(row).isNotBlank()) &&
                capabilities.mayRunBackground(row.needsOrganizerTranscript()) && (runnable(job, capabilities) ||
                job.status in SOURCE_CHANGE_STATES && job.fingerprint != null && job.fingerprint != fingerprint(row))
            ) return true
        }
        return false
    }

    /** Android owns the execution lifetime; activities are observers, not workers. */
    suspend fun runScheduledPass(): OrganizerPassResult = passGate.withLock {
        if (models.hasInstalledSelectionAwaitingVerification()) {
            withTimeoutOrNull(90_000) {
                combine(models.verified, models.problem) { ready, issue -> ready != null || issue != null }
                    .first { it }
            }
        }
        val capabilities = probeReleaseCapabilities(app)
        if (!capabilities.canOrganize && !capabilities.canTranscribe) {
            return@withLock if (models.hasInstalledSelectionAwaitingVerification()) OrganizerPassResult.RETRY else OrganizerPassResult.DONE
        }
        val ids = jobIds().sorted()
        val attemptedTickets = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val yielded = AtomicBoolean(false)
        forEachOrganizerJob(ids, organizerPipelineWidth(app)) { id ->
            read(id)?.let { job ->
                // Queued OCR is deliberately not marked attempted.
                val row = store.findCurrentForOrganizer(id)
                if (row == null || !row.canRecognize() || row.ocrState != "queued") {
                    attemptedTickets.add(job.ticket)
                    process(job, capabilities) { yielded.set(true) }
                }
            }
        }
        // The job lets upstream image recognition outlive the Activity too.
        // An unusually long OCR queue is retried with scheduler backoff.
        for (attempt in 0 until 20) {
            val waitingForOcr = ids.any { id ->
                val job = read(id)
                val row = if (job != null && job.status in PENDING_STATES) store.findCurrentForOrganizer(id) else null
                row != null && row.allowsOrganization() && row.canRecognize() && row.ocrState == "queued"
            }
            if (!waitingForOcr) break
            delay(500)
        }
        forEachOrganizerJob(ids, organizerPipelineWidth(app)) { id ->
            val current = read(id)
            if (current != null && !attemptedTickets.contains(current.ticket)) {
                process(current, capabilities) { yielded.set(true) }
            }
        }
        // A completed batch is progress, not a failure that merits exponential backoff.
        if (yielded.get()) return@withLock OrganizerPassResult.CONTINUE
        return@withLock if (hasWork() || models.hasInstalledSelectionAwaitingVerification()) {
            OrganizerPassResult.RETRY
        } else OrganizerPassResult.DONE
    }

    fun reconsiderScheduledWork() {
        scope.launch {
            // jobFinished is posted back to Android; check for new tickets after the old job is released.
            delay(500)
            wake.trySend(Unit)
        }
    }

    // Staging is requested under the capture lock. Reopen committed rows after
    // capability probing; an unavailable engine does not create an unusable job.
    fun stage(rows: List<Capture>) {
        val ids = rows.map(Capture::id)
        scope.launch {
            val capabilities = probeReleaseCapabilities(app)
            if (!capabilities.canOrganize && !capabilities.canTranscribe) return@launch
            for (id in ids) {
                val row = store.findCurrentForOrganizer(id) ?: continue
                if (row.kind == "url" && webText(row).isBlank()) continue
                if (!row.allowsOrganization() || !capabilities.mayRunBackground(row.needsOrganizerTranscript())) continue
                synchronized(disk) {
                    if (read(id) == null) put(OrganizationJob(id))
                }
            }
            wake.trySend(Unit)
        }
    }

    fun request(id: String, skipMemory: Boolean, force: Boolean = false) {
        scope.launch {
            val row = store.findCurrentForOrganizer(id)
            if (row == null || (row.kind == "url" && webText(row).isBlank()) ||
                !probeReleaseCapabilities(app).mayGenerate(row)) return@launch
            val old = read(id)
            // Never enqueue a second job for the same item.
            if (old?.status !in PENDING_STATES) {
                windowStore.discard(id)
                put(OrganizationJob(id, skipMemory = skipMemory, force = force,
                    draft = old?.draft, edited = old?.edited, checked = old?.checked.orEmpty()))
            }
            wake.trySend(Unit)
        }
    }

    fun editDocument(id: String, ticket: String, document: OrganizedDoc) = updateDocument(id, ticket) { job ->
        val current = job.edited ?: job.draft?.document ?: return@updateDocument job
        val allowed = current.sections.flatMap(OrganizedSection::items).associateBy(OrganizedItem::sourceLineId)
        val proposed = document.sections.flatMap(OrganizedSection::items)
        if (proposed.any { allowed[it.sourceLineId] != it } ||
            proposed.map(OrganizedItem::sourceLineId).distinct().size != proposed.size ||
            document.title.isBlank() || document.title.codePointCount(0, document.title.length) > 24 ||
            document.title.any(Char::isISOControl)) return@updateDocument job
        job.copy(edited = document, checked = job.checked.intersect(proposed.map { it.sourceLineId }.toSet()))
    }

    fun checkDocumentItem(id: String, ticket: String, line: Int, checked: Boolean) = updateDocument(id, ticket) { job ->
        val doc = job.edited ?: job.draft?.document ?: return@updateDocument job
        if (doc.sections.none { section ->
            section.heading == OrganizedHeading.Todo.token && section.items.any { it.sourceLineId == line }
        }) return@updateDocument job
        job.copy(edited = doc, checked = if (checked) job.checked + line else job.checked - line)
    }

    fun replaceEditedDocument(id: String, ticket: String) = updateDocument(id, ticket) { job ->
        if (job.draft?.document == null) job else job.copy(edited = null, checked = emptySet())
    }

    private fun updateDocument(id: String, ticket: String, transform: (OrganizationJob) -> OrganizationJob) {
        scope.launch {
            val row = store.findCurrentForOrganizer(id) ?: return@launch
            if (!row.allowsOrganization()) return@launch
            synchronized(disk) {
                val old = read(id)?.takeIf { it.ticket == ticket } ?: return@synchronized
                val next = transform(old)
                if (next != old) put(next, ticket)
            }
        }
    }

    suspend fun snapshot(id: String): OrganizationJob? = withContext(Dispatchers.IO) {
        read(id)?.let { job -> job.copy(phase = active.value[job.ticket]) }
    }

    /** Only visible consumers request an initial disk read and receive changes for their item. */
    fun observeTitle(id: String): Flow<CaptureTitleProgress?> = flow {
        val updates = MutableStateFlow<CaptureTitleProgress?>(null)
        try {
            withContext(Dispatchers.IO) {
                synchronized(disk) {
                    updates.value = read(id)?.titleProgress()
                    titleObservers.getOrPut(id) { mutableSetOf() }.add(updates)
                }
            }
            updates.collect { emit(it) }
        } finally {
            synchronized(disk) {
                titleObservers[id]?.let { observers ->
                    observers.remove(updates)
                    if (observers.isEmpty()) titleObservers.remove(id)
                }
            }
        }
    }

    private fun OrganizationJob.titleProgress() = CaptureTitleProgress(
        title = edited?.title ?: draft?.title?.takeIf { (status == "done" || status == "running" || status == "queued") && it.isNotBlank() },
        working = status == "queued" || status == "running" || status == "transcribing",
    )

    // Called off the main thread under the library export lock; read only this job file.
    fun markdownExportText(id: String): String = organizedTransferText(read(id), emptyMap())

    private fun entry(id: String): AtomicFile {
        require(ID.matches(id))
        return AtomicFile(File(directory, "$id.json"))
    }

    private fun read(id: String): OrganizationJob? = synchronized(disk) {
        try {
            val data = JSONObject(entry(id).openRead().bufferedReader().use { it.readText() })
            val result = data.optJSONObject("draft")?.let { stored ->
                val evidence = stored.getJSONArray("evidence")
                OrganizerDraft(stored.getString("title"), stored.getString("category"),
                    List(evidence.length()) { evidence.getString(it) },
                    stored.optJSONObject("document")?.let { OrganizedDoc.decode(it) })
            }
            OrganizationJob(id, data.getString("ticket"), data.getString("status"),
                data.getInt("attempts"), data.getBoolean("skipMemory"), result,
                data.optString("fingerprint").takeIf { it.isNotBlank() },
                data.optInt("preferences"), data.optInt("references"), data.optBoolean("partial"),
                force = data.optBoolean("force"),
                edited = data.optJSONObject("edited")?.let { OrganizedDoc.decode(it) },
                checked = data.optJSONArray("checked").let { ids ->
                    if (ids == null) emptySet() else (0 until ids.length().coerceAtMost(CoverageOrganizer.SOURCE_LINE_LIMIT)).map(ids::getInt).toSet()
                },
                coverage = data.optJSONObject("coverage")?.let {
                    OrganizerCoverage(it.getInt("lines"), it.getInt("chunks"), it.getInt("completed"))
                })
        } catch (_: FileNotFoundException) { null }
        catch (_: org.json.JSONException) { null }
    }

    private fun put(job: OrganizationJob, expected: String? = null): Boolean = synchronized(disk) {
        if (expected != null && read(job.id)?.ticket != expected) return@synchronized false
        check(directory.isDirectory || directory.mkdirs())
        val data = JSONObject().put("ticket", job.ticket).put("status", job.status)
            .put("attempts", job.attempts).put("skipMemory", job.skipMemory)
            .put("fingerprint", job.fingerprint).put("preferences", job.preferences)
            .put("references", job.references).put("partial", job.partial).put("force", job.force)
            .put("edited", job.edited?.encode()).put("checked", JSONArray(job.checked.toList()))
        job.coverage?.let { data.put("coverage", JSONObject().put("lines", it.lines)
            .put("chunks", it.chunks).put("completed", it.completed)) }
        job.draft?.let { data.put("draft", JSONObject().put("title", it.title)
            .put("category", it.category).put("evidence", JSONArray(it.evidence))
            .put("document", it.document?.encode())) }
        val file = entry(job.id)
        val stream = file.startWrite()
        try {
            stream.write(data.toString().encodeToByteArray())
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
        titleObservers[job.id]?.forEach { it.value = job.titleProgress() }
        epoch.update { it + 1 }
        true
    }

    private fun putAfterRun(job: OrganizationJob, expected: String): Boolean = synchronized(disk) {
        val latest = read(job.id)?.takeIf { it.ticket == expected } ?: return@synchronized false
        put(job.copy(edited = latest.edited, checked = latest.checked), expected)
    }

    fun discard(ids: List<String>) { ids.forEach { remove(it) } }

    private fun remove(id: String, expected: String? = null): Unit = synchronized(disk) {
        if (expected != null && read(id)?.ticket != expected) return@synchronized
        entry(id).delete()
        windowStore.discard(id)
        titleObservers[id]?.forEach { it.value = null }
        epoch.update { it + 1 }
    }

    private fun runnable(job: OrganizationJob, capabilities: ReleaseCapabilities): Boolean = when (job.status) {
        in PENDING_STATES -> true
        "text_model" -> capabilities.canOrganize
        "speech_model" -> capabilities.canTranscribe
        else -> false
    }

    private suspend fun process(
        stored: OrganizationJob, capabilities: ReleaseCapabilities, onYield: () -> Unit,
    ) {
        val row = store.findCurrentForOrganizer(stored.id)
        if (row == null || !row.allowsOrganization()) {
            remove(stored.id, stored.ticket)
            return
        }
        if (row.kind == "url" && webText(row).isBlank()) return
        if (!capabilities.mayRunBackground(row.needsOrganizerTranscript())) return
        val job = if (stored.status in SOURCE_CHANGE_STATES &&
            stored.fingerprint != null && stored.fingerprint != fingerprint(row)) {
            OrganizationJob(stored.id, skipMemory = stored.skipMemory,
                draft = stored.draft, edited = stored.edited, checked = stored.checked).also {
                if (!put(it, stored.ticket)) return
            }
        } else stored
        if (!runnable(job, capabilities) || row.canRecognize() && row.ocrState == "queued") return
        // A stale running ticket means the previous process disappeared before it
        // reported an outcome. It must not consume a failure attempt.
        val running = job.copy(
            status = if (row.voiceSource() != null && row.transcript().isNullOrBlank()) "transcribing" else "running",
            attempts = 0,
        )
        if (!putAfterRun(running, job.ticket)) return
        var sourceAtRun = fingerprint(row)
        var coverage: OrganizerCoverage? = null
        val finished = try {
            organize(row, running, { coverage = it }) { sourceAtRun = fingerprint(it) }
        } catch (_: OrganizerBatchYield) {
            onYield()
            running.copy(status = "queued")
        } catch (_: IncompleteOrganizerSource) {
            running.copy(status = "source_incomplete")
        } catch (_: TimeoutCancellationException) {
            running.copy(status = "timeout")
        } catch (cancelled: CancellationException) {
            // Android quota stops are not inference failures. Keep the existing
            // ticket and draft, and let the next OS job recover this item.
            putAfterRun(running.copy(status = "queued", coverage = coverage ?: job.coverage), job.ticket)
            throw cancelled
        } catch (failure: OrganizerFailure) {
            running.copy(status = when (failure.label) {
                R.string.organizer_model_read_failed -> "model_read_failed"
                R.string.organizer_engine_failed -> "engine_failed"
                R.string.organizer_output_failed -> "output_failed"
                R.string.organizer_memory -> "memory"
                R.string.organizer_timeout -> "timeout"
                R.string.local_ai_cpu_unsupported -> "cpu"
                else -> "failed"
            })
        } catch (_: OutOfMemoryError) {
            running.copy(status = "memory")
        } catch (_: Exception) {
            running.copy(status = "failed")
        } finally {
            active.update { it - job.ticket }
        }
        store.withCurrentOrganizerRow(job.id) { current ->
            if (current == null || !current.allowsOrganization()) {
                remove(job.id, job.ticket)
            } else {
                if (sourceAtRun != fingerprint(current)) {
                    if (putAfterRun(OrganizationJob(job.id, skipMemory = job.skipMemory,
                            force = job.force, draft = job.draft, coverage = job.coverage), job.ticket)
                    ) wake.trySend(Unit)
                } else {
                    val committed = putAfterRun(finished.copy(fingerprint = sourceAtRun, coverage = coverage ?: job.coverage), job.ticket)
                    if (committed && finished.status !in PENDING_STATES) windowStore.discard(job.id)
                }
            }
        }
    }

    suspend fun prepareSource(row: Capture, source: String): OrganizerSource = withContext(Dispatchers.IO) {
        val reference = java.time.Instant.ofEpochMilli(row.created).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val isOcr = row.canRecognize() && row.searchableOcr() != null
        val geometry = if (isOcr && row.text.isNullOrBlank() && row.transcript().isNullOrBlank()) {
            store.organizerLayout(row)
        } else null
        OrganizerSignals.prepare(source, row.name, isOcr, geometry, reference)
    }

    private suspend fun organize(
        initial: Capture, job: OrganizationJob, reportCoverage: (OrganizerCoverage) -> Unit,
        useSource: (Capture) -> Unit,
    ): OrganizationJob {
        var row = initial
        if (row.voiceSource() != null && row.transcript().isNullOrBlank()) {
            val hash = store.transcriptionSource(row.id) ?: return job.copy(status = "empty")
            val installed = ModelFiles(File(app.filesDir, "models")).packages()
                .firstOrNull { it.name == BundledVoicePreview.sha }
            val speech = installed ?: if (BundledVoicePreview.available(app)) BundledVoicePreview.prepare(app)
                else return job.copy(status = "speech_model")
            val text = transcribe(store.asset(hash), speech, app.cacheDir, budgetMs = 150_000L)
            if (text.isBlank()) return job.copy(status = "empty")
            if (text.length > MAX_TEXT) throw IncompleteOrganizerSource()
            store.saveRecognition(row.id, hash, text, speech.name)
            row = store.findCurrentForOrganizer(row.id) ?: return job.copy(status = "empty")
        }
        if (!row.allowsOrganization()) return job.copy(status = "empty")
        useSource(row)
        if (row.canRecognize() && row.ocrCorrection == null) {
            if (row.ocrState == "failed") return job.copy(status = "ocr_failed")
            if (row.ocrState != "done" || row.ocrPartial) throw IncompleteOrganizerSource()
        }
        val source = organizationSource(row)
        if (source.isBlank()) return job.copy(status = if (row.kind == "file" && row.voiceSource() == null) "unsupported"
            else "empty")
        // Geometry belongs only to pristine OCR, never to user-edited or combined text.
        val layoutMask = if (row.kind == "image" && source == row.ocrText) {
            store.organizerLayout(row)?.let { OrganizerImageChrome.anchors(source, row.name, it) }.orEmpty()
        } else emptySet()
        val input = CoverageOrganizer.prepare(source, webDocument = row.kind == "url", knownChrome = layoutMask)
        reportCoverage(input.coverage(0))
        LocalSummary.unavailable(app)?.let {
            return job.copy(status = when (it) {
                R.string.local_ai_device -> "device"
                R.string.local_ai_cpu_unsupported -> "cpu"
                else -> "text_model"
            })
        }
        val saved = try { memory.load() } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { OrganizerMemory() }
        val context = organizationContextFor(store, saved, row, source, job.skipMemory)
        val locale = RecoveredOrganizer.outputLocale(EnfoldAppLanguages.effective(app))
        if (!putAfterRun(job.copy(status = "running"), job.ticket)) return job
        val terms = if (job.skipMemory) emptyList() else {
            val storedTerms = app.getSharedPreferences("voice", 0).getString("terms", "").orEmpty()
            personalTerms(storedTerms).map { it.text }
        }
        val expectedFingerprint = fingerprint(row)
        val referenceDate = java.time.Instant.ofEpochMilli(row.created)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        suspend fun currentSource(): Capture {
            currentCoroutineContext().ensureActive()
            val current = store.findCurrentForOrganizer(job.id)
            if (current == null || !current.allowsOrganization() || fingerprint(current) != expectedFingerprint) {
                throw IncompleteOrganizerSource()
            }
            return current
        }
        val modelKey = models.installedFile()?.model?.name
        // Only cache immutable slices from one version, model, source, and prompt context.
        val windowKey = modelKey?.let {
            organizationDigest(JSONArray(listOf(BuildConfig.VERSION_CODE, job.ticket, expectedFingerprint,
                locale.toString(), context.toString(), terms, job.force, it, input.decorations.sorted())).toString())
        }
        val windows = input.windows.withIndex().associate { it.value to it.index }
        val batch = OrganizerBatchBudget(android.os.SystemClock::elapsedRealtime)
        val organized = CoverageOrganizer.run(input, app.getString(R.string.organizer_coverage_title),
            context.deadlinesFirst, reportCoverage, referenceDate, photoText = row.canRecognize(), synthesizeTitle = titlePass@{ evidence ->
                val current = currentSource()
                if (read(job.id)?.edited != null || userCaptureTitle(current.title, current.name, current.text) != null) {
                    return@titlePass null
                }
                LocalSummary.overallTitle(app, evidence, locale) { phase ->
                    active.update { it + (job.ticket to phase) }
                    epoch.update { it + 1 }
                }
            }) { window ->
            currentSource()
            val index = windows.getValue(window)
            val cached = windowKey?.let { windowStore.read(job.id, it, index) }
            if (cached != null && models.installedFile()?.model?.name == modelKey) return@run cached
            val excerpts = window.core.map(OrganizerSlice::raw)
            if (modelKey != null && models.installedFile()?.model?.name != modelKey) {
                throw OrganizerFailure(R.string.organizer_model_read_failed)
            }
            if (modelKey != null && batch.shouldYield()) throw OrganizerBatchYield()
            val result = requireNotNull(LocalSummary.summarize(app, excerpts, locale,
                context.copy(spellings = organizerSpellings(terms, excerpts)), coverage = input to window, force = job.force) { phase ->
                active.update { it + (job.ticket to phase) }
                epoch.update { it + 1 }
            }.document)
            val checkpointed = if (windowKey != null && models.installedFile()?.model?.name == modelKey) {
                currentSource()
                synchronized(disk) {
                    read(job.id)?.ticket == job.ticket && windowStore.write(job.id, windowKey, index, result)
                }
            } else false
            batch.record(checkpointed)
            result
        }
        val draft = OrganizerDraft(organized.title, "general", organized.evidence, organized)
        if (!job.skipMemory && (context.relatedTitles.isNotEmpty() ||
                saved != memory.state.value && memory.state.value != null)) {
            val latestMemory = memory.state.value ?: OrganizerMemory()
            val latestRow = store.findCurrentForOrganizer(row.id)
            val latestContext = latestRow?.let { organizationContextFor(store, latestMemory, it, source, false) }
            if (latestContext != context) {
                wake.trySend(Unit)
                return job.copy(status = "queued", attempts = 0)
            }
        }
        if (organized.sections.isEmpty()) return job.copy(status = "abstained", fingerprint = fingerprint(row))
        return job.copy(status = "done", draft = draft, fingerprint = fingerprint(row),
            preferences = context.preferences.take(2).size, references = 0, partial = false)
    }

    private fun Capture.needsOrganizerTranscript(): Boolean = voiceSource() != null && transcript().isNullOrBlank()

    private fun organizationSource(row: Capture): String {
        if (row.kind == "url") {
            val text = webText(row)
            if (text.isBlank()) return ""
            val source = listOfNotNull(text, row.note).joinToString("\n")
            if (source.length > CoverageOrganizer.SOURCE_CHAR_LIMIT) throw IncompleteOrganizerSource()
            return source
        }
        val sources = mutableListOf<String>()
        row.text?.let(sources::add)
        if (row.asset != null && (row.mime?.startsWith("text/") == true || row.mime in STRUCTURED_TEXT)) {
            val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            try {
                val asset = InputStreamReader(store.asset(row.asset).inputStream(), decoder).buffered().use {
                    CoverageOrganizer.readText(it)
                }
                sources += asset
            } catch (_: java.nio.charset.CharacterCodingException) {
                throw IncompleteOrganizerSource()
            }
        }
        sources += listOfNotNull(row.searchableOcr(), row.transcript(), row.note)
        val size = sources.sumOf { it.length.toLong() } + sources.size.coerceAtLeast(1) - 1
        if (size > CoverageOrganizer.SOURCE_CHAR_LIMIT) throw IncompleteOrganizerSource()
        return sources.joinToString("\n")
    }

    private fun fingerprint(row: Capture): String = MessageDigest.getInstance("SHA-256")
        .digest(JSONArray(listOf(row.text, row.searchableOcr(), row.transcript(), row.asset, row.voiceSource(),
            row.note, row.ocrState, row.ocrPartial) + if (row.kind == "url") listOf(webText(row)) else emptyList())
            .toString().encodeToByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

    private companion object {
        val PENDING_STATES = setOf("queued", "running", "transcribing")
        val SOURCE_CHANGE_STATES = setOf("done", "empty", "ocr_failed", "unsupported", "abstained", "source_incomplete")
        val ID = Regex("[A-Za-z0-9_-]{1,128}")
        val STRUCTURED_TEXT = setOf("application/json", "application/xml")
    }
}

internal suspend fun organizationContextFor(
    store: CaptureStore, memory: OrganizerMemory, row: Capture, source: String, skipMemory: Boolean,
): OrganizerContext {
    if (!memory.enabled || skipMemory) return OrganizerContext()
    fun reference(capture: Capture) = OrganizerReference(
        capture.id, capture.title, reviewData(capture.review).optString("zone", "personal"),
        reviewData(capture.review).optBoolean("pin"), capture.excluded, capture.trashed,
        capture.expired(), capture.created,
    )
    val related = if (memory.referencePinned) store.list(false, "").asSequence()
        .filter { mayReferenceForMemory(memory, row, it) }.map(::reference).toList() else emptyList()
    return selectOrganizerContext(memory, skipMemory, reference(row), source, related)
}
