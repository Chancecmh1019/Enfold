package com.enfold.studio

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val availableWork = scope.async(start = CoroutineStart.LAZY) { probeReleaseCapabilities(app) }
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val epoch = MutableStateFlow(0L)
    val updates = epoch.asStateFlow()
    private val disk = Any()
    private val titleObservers = mutableMapOf<String, MutableSet<MutableStateFlow<CaptureTitleProgress?>>>()
    private val active = MutableStateFlow<Map<String, OrganizerPhase>>(emptyMap())

    fun start() {
        scope.launch {
            val capabilities = availableWork.await()
            if (!capabilities.canOrganize && !capabilities.canTranscribe) return@launch
            launch { store.changes.collect { wake.trySend(Unit) } }
            for (signal in wake) {
                try {
                    val ids = directory.list().orEmpty()
                        .filter { it.endsWith(".json") }.sorted()
                        .map { it.removeSuffix(".json") }.filter(ID::matches)
                    forEachOrganizerJob(ids, organizerPipelineWidth(app)) { id ->
                        read(id)?.let { process(it, capabilities) }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    delay(2_000)
                    wake.trySend(Unit)
                }
            }
        }
    }

    // Staging is requested under the capture lock. Reopen committed rows after
    // capability probing; an unavailable engine does not create an unusable job.
    fun stage(rows: List<Capture>) {
        val ids = rows.map(Capture::id)
        scope.launch {
            val capabilities = availableWork.await()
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
                !availableWork.await().mayGenerate(row)) return@launch
            val old = read(id)
            // Never enqueue a second job for the same item.
            if (old?.status !in setOf("running", "queued", "transcribing")) {
                put(OrganizationJob(id, skipMemory = skipMemory, force = force,
                    edited = old?.edited, checked = old?.checked.orEmpty()))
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
        title = edited?.title ?: draft?.title?.takeIf { status == "done" && it.isNotBlank() },
        working = status == "queued" || status == "running" || status == "transcribing",
    )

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
                    if (ids == null) emptySet() else (0 until ids.length().coerceAtMost(24)).map(ids::getInt).toSet()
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

    fun discard(ids: List<String>) { ids.forEach(::remove) }

    private fun remove(id: String) = synchronized(disk) {
        entry(id).delete()
        titleObservers[id]?.forEach { it.value = null }
        epoch.update { it + 1 }
    }

    private suspend fun process(stored: OrganizationJob, capabilities: ReleaseCapabilities) {
        val row = store.findCurrentForOrganizer(stored.id)
        if (row == null || !row.allowsOrganization()) {
            remove(stored.id)
            return
        }
        if (row.kind == "url" && webText(row).isBlank()) return
        if (!capabilities.mayRunBackground(row.needsOrganizerTranscript())) return
        val job = if (stored.status in setOf("done", "empty", "ocr_failed", "unsupported", "abstained") &&
            stored.fingerprint != null && stored.fingerprint != fingerprint(row)) {
            OrganizationJob(stored.id, skipMemory = stored.skipMemory,
                edited = stored.edited, checked = stored.checked).also {
                if (!put(it, stored.ticket)) return
            }
        } else stored
        val runnable = when (job.status) {
            "queued", "running", "transcribing" -> true
            "text_model" -> LocalSummary.unavailable(app) == null
            "speech_model" -> BundledVoicePreview.available(app) ||
                ModelFiles(File(app.filesDir, "models")).packages().any { it.name == BundledVoicePreview.sha }
            else -> false
        }
        if (!runnable || row.canRecognize() && row.ocrState == "queued") return
        if (job.attempts >= 2 && job.status in setOf("queued", "running", "transcribing")) {
            put(job.copy(status = "failed"), job.ticket)
            return
        }
        val running = job.copy(
            status = if (row.voiceSource() != null && row.transcript().isNullOrBlank()) "transcribing" else "running",
            attempts = if (job.status in setOf("text_model", "speech_model")) 1 else job.attempts + 1,
        )
        if (!put(running, job.ticket)) return
        val finished = try {
            organize(row, running)
        } catch (_: TimeoutCancellationException) {
            running.copy(status = "timeout")
        } catch (cancelled: CancellationException) {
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
        val current = store.findCurrentForOrganizer(job.id)
        if (current == null || !current.allowsOrganization()) remove(job.id)
        else if (finished.fingerprint != null && finished.fingerprint != fingerprint(current)) {
            if (put(OrganizationJob(job.id, skipMemory = job.skipMemory), job.ticket)) wake.trySend(Unit)
        } else put(finished.copy(fingerprint = finished.fingerprint ?: fingerprint(current)), job.ticket)
    }

    suspend fun prepareSource(row: Capture, source: String): OrganizerSource = withContext(Dispatchers.IO) {
        val reference = java.time.Instant.ofEpochMilli(row.created).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val isOcr = row.canRecognize() && row.searchableOcr() != null
        val geometry = if (isOcr && row.text.isNullOrBlank() && row.transcript().isNullOrBlank()) {
            store.organizerLayout(row)
        } else null
        OrganizerSignals.prepare(source, row.name, isOcr, geometry, reference)
    }

    private suspend fun organize(initial: Capture, job: OrganizationJob): OrganizationJob {
        var row = initial
        if (row.voiceSource() != null && row.transcript().isNullOrBlank()) {
            val hash = store.transcriptionSource(row.id) ?: return job.copy(status = "empty")
            val installed = ModelFiles(File(app.filesDir, "models")).packages()
                .firstOrNull { it.name == BundledVoicePreview.sha }
            val speech = installed ?: if (BundledVoicePreview.available(app)) BundledVoicePreview.prepare(app)
                else return job.copy(status = "speech_model")
            val text = GeneratedChineseText.mandarinTranscript(transcribe(store.asset(hash), speech, app.cacheDir, budgetMs = 150_000L))
            if (text.isBlank()) return job.copy(status = "empty")
            store.saveRecognition(row.id, hash, text.take(MAX_TEXT), speech.name)
            row = store.findCurrentForOrganizer(row.id) ?: return job.copy(status = "empty")
        }
        if (!row.allowsOrganization()) return job.copy(status = "empty")
        val source = organizationSource(row)
        if (source.isBlank()) return job.copy(status = if (row.canRecognize() && row.ocrState == "failed") "ocr_failed"
            else if (row.kind == "file" && row.voiceSource() == null) "unsupported" else "empty")
        // Keep test-only model output opt-in while the controlled quality gate is open.
        val preview = BuildConfig.BUILD_TYPE == "preview"
        val structured = preview && app.getSharedPreferences("organizer_experiments", 0)
            .getBoolean("structured", false)
        val evidence = if (preview) prepareSource(row, source) else null
        val inputLines = if (evidence == null) null else when {
            evidence.lines.isNotEmpty() -> evidence.lines
            job.force -> OrganizerSignals.prepare(source, null, false, null,
                java.time.Instant.ofEpochMilli(row.created).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).lines
            else -> evidence.lines
        }
        if (evidence?.abstain == true && (!job.force || inputLines.isNullOrEmpty())) {
            return job.copy(status = "abstained", fingerprint = fingerprint(row), partial = evidence.partial)
        }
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
        val locale = RecoveredOrganizer.outputLocale(app.resources.configuration.locales[0])
        put(job.copy(status = "running"), job.ticket)
        val input = if (evidence != null && structured) {
            OrganizerInput(inputLines.orEmpty().map(OrganizerLine::text), evidence.partial)
        } else RecoveredOrganizer.prepare(inputLines?.joinToString("\n") { it.text } ?: source)
        val spellings = if (job.skipMemory) emptyList() else {
            val storedTerms = app.getSharedPreferences("voice", 0).getString("terms", "").orEmpty()
            organizerSpellings(personalTerms(storedTerms).map { it.text }, input.excerpts)
        }
        val draft = LocalSummary.summarize(app, input.excerpts, locale, context.copy(spellings = spellings),
            structure = inputLines.takeIf { structured }) { phase ->
            active.update { it + (job.ticket to phase) }
            epoch.update { it + 1 }
        }
        if (!job.skipMemory && saved != memory.state.value && memory.state.value != null) {
            wake.trySend(Unit)
            return job.copy(status = "queued", attempts = 0)
        }
        return job.copy(status = "done", draft = draft, fingerprint = fingerprint(row),
            preferences = context.preferences.size, references = context.relatedTitles.size,
            partial = input.partial || evidence?.partial == true)
    }

    private fun Capture.needsOrganizerTranscript(): Boolean = voiceSource() != null && transcript().isNullOrBlank()

    private fun organizationSource(row: Capture): String {
        if (row.kind == "url") return webText(row).take(RecoveredOrganizer.scanLimit + 1)
        val main = listOfNotNull(row.text, row.searchableOcr(), row.transcript())
            .filter(String::isNotBlank).distinct().joinToString("\n").take(RecoveredOrganizer.scanLimit + 1)
        if (main.isNotBlank()) return main
        if (row.asset == null || !(row.mime?.startsWith("text/") == true || row.mime in STRUCTURED_TEXT)) return ""
        return store.asset(row.asset).bufferedReader().use { reader ->
            val text = CharArray(RecoveredOrganizer.scanLimit + 1)
            var used = 0
            while (used < text.size) {
                val count = reader.read(text, used, text.size - used)
                if (count <= 0) break
                used += count
            }
            String(text, 0, used).takeUnless { it.any { char -> char == '\u0000' } }.orEmpty()
        }
    }

    private fun fingerprint(row: Capture): String = MessageDigest.getInstance("SHA-256")
        .digest(JSONArray(listOf(row.text, row.searchableOcr(), row.transcript(), row.asset, row.voiceSource()) +
            if (row.kind == "url") listOf(webText(row)) else emptyList())
            .toString().encodeToByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

    private companion object {
        val ID = Regex("[A-Za-z0-9_-]{1,128}")
        val STRUCTURED_TEXT = setOf("application/json", "application/xml")
    }
}

private suspend fun organizationContextFor(
    store: CaptureStore, memory: OrganizerMemory, row: Capture, source: String, skipMemory: Boolean,
): OrganizerContext {
    if (!memory.enabled || skipMemory) return OrganizerContext()
    fun reference(capture: Capture) = OrganizerReference(
        capture.id, capture.title, reviewData(capture.review).optString("zone", "personal"),
        reviewData(capture.review).optBoolean("pin"), capture.excluded, capture.trashed,
        capture.expired(), capture.created,
    )
    val related = if (memory.referencePinned) store.list(false, "").asSequence()
        .filterNot { it.trashed || it.excluded }.map(::reference).toList() else emptyList()
    return selectOrganizerContext(memory, skipMemory, reference(row), source, related)
}
