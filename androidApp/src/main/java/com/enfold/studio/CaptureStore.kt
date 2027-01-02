package com.enfold.studio

import com.enfold.studio.shared.SearchText
import com.enfold.studio.roadmap.tables.Format
import com.enfold.studio.roadmap.tables.SavedTables
import com.enfold.studio.roadmap.tables.TableKey
import com.enfold.studio.roadmap.tables.TableRow
import com.enfold.studio.roadmap.tables.TableSession
import com.enfold.studio.roadmap.transcripts.Revision
import com.enfold.studio.roadmap.transcripts.TranscriptReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONObject

internal const val MAX_ASSET = 64L * 1024 * 1024
internal const val MAX_TEXT = 32_768
internal const val MAX_COLLECTION_NAME = 160
internal const val MAX_OCR = 131_072
internal val SHA = Regex("[0-9a-f]{64}")
internal val KINDS = setOf("text", "url", "image", "pdf", "file")
internal val SOURCES = setOf("share", "entry", "photo", "camera", "file")

internal data class CaptureInput(
    val kind: String, val source: String, val text: String? = null,
    val name: String? = null, val mime: String? = null,
    val verifyStaged: ((File) -> Unit)? = null,
    val open: (() -> InputStream)? = null,
)

internal sealed interface BackupScope {
    data object All : BackupScope
    data class Items(val ids: Set<String>) : BackupScope
    data class Collection(val id: String) : BackupScope
}

internal data class RestorePreview(
    val itemCount: Long,
    val collectionCount: Long,
    val itemCollisions: RestoreCollisions,
    val duplicateCollectionCount: Long,
    val assetBytes: Long,
    val contentBytes: Long,
) {
    val duplicateItemCount: Long get() = itemCollisions.total
}

/** A verified local snapshot. It can either be consumed once or abandoned. */
internal class PreparedRestore(
    val preview: RestorePreview,
    private val owner: CaptureStore,
    private val cleanup: () -> Unit,
    private val commit: suspend () -> ImportResult,
) : AutoCloseable {
    private var available = true

    @Synchronized
    private fun take(): Boolean = available.also { available = false }

    suspend fun importInto(store: CaptureStore): ImportResult {
        require(store === owner) { "Restore belongs to another library" }
        check(take()) { "Restore preview was already closed" }
        try {
            return commit()
        } finally {
            cleanup()
        }
    }

    override fun close() {
        if (take()) cleanup()
    }
}

internal data class ImportResult(val imported: Long, val skipped: Long)
internal class InsufficientImportSpace : IOException("Not enough free space to restore this backup")

internal class CaptureStore(
    private val root: File, private val records: Records, private val syncDirectory: (File) -> Unit,
) {
    private val lock = Mutex()
    internal var stageNewOrganization: (List<Capture>) -> Unit = {}
    internal var legacyOrganizerHistory: OrganizerTextHistory? = null
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    private fun changed() { revision.value++ }

    private val assets = File(root, "assets")
    private val ocrLayouts = File(root, "ocr-layouts")
    private val layoutId = Regex("[a-zA-Z0-9_-]{1,128}")
    private val staging = File(root, "staging")
    private val savedTables = SavedTables(File(root, "reviewed-tables"), syncDirectory)
    // Device-local setting, independent of the exported library and database schema.
    private val ocrCheckpoints = PdfOcrCheckpoints(root, staging, syncDirectory)
    private val ocrPauseMarker = File(root, "ocr-paused")
    private val imageOcrDisabledMarker = File(root, "new-image-ocr-disabled")
    private val _autoImageOcr = MutableStateFlow<Boolean?>(null)
    val autoImageOcr = _autoImageOcr.asStateFlow()
    private val _ocrPaused = MutableStateFlow<Boolean?>(null)
    val ocrPaused = _ocrPaused.asStateFlow()

    private fun dirs() {
        if (!root.isDirectory) {
            check(root.mkdir())
            syncDirectory(requireNotNull(root.parentFile))
        }
        if (!assets.isDirectory || !staging.isDirectory) {
            check(assets.isDirectory || assets.mkdir())
            check(staging.isDirectory || staging.mkdir())
            syncDirectory(root)
        }
    }

    private var recovered = false

    suspend fun recover() = lock.withLock { recoverLocked() }

    private suspend fun recoverLocked() {
        if (recovered) return
        dirs()
        readAutoImageOcrLocked()
        staging.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
        for (id in ocrCheckpoints.storedIds()) {
            val row = records.find(id)
            if (row?.kind != "pdf" || !row.canRunOcr()) ocrCheckpoints.remove(id)
        }
        reclaim()
        recovered = true
    }

    private suspend fun reclaim() {
        val used = records.assetHashes().toHashSet()
        assets.listFiles().orEmpty().filter { SHA.matches(it.name) && it.name !in used }
            .forEach { it.delete() }
    }

    fun asset(hash: String): File {
        require(SHA.matches(hash))
        return File(assets, hash)
    }

    private suspend fun stage(input: InputStream, max: Long, importing: Boolean = false): Pair<File, String> {
        val tmp = File.createTempFile("pending-", ".part", staging)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileOutputStream(tmp).use { out ->
                transfer(input, if (importing) spaceChecked(out) else out, max, digest)
                out.fd.sync()
            }
            return tmp to digest.digest().hex()
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
    }

    private fun ensureSpace(bytes: Long) {
        if (bytes > staging.usableSpace) throw InsufficientImportSpace()
    }

    private suspend fun spaceChecked(out: OutputStream): OutputStream {
        val context = currentCoroutineContext()
        return object : OutputStream() {
            override fun write(b: Int) {
                context.ensureActive()
                ensureSpace(1)
                out.write(b)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                context.ensureActive()
                ensureSpace(len.toLong())
                out.write(b, off, len)
            }
        }
    }

    private fun publish(tmp: File, hash: String) {
        val target = asset(hash)
        if (!target.exists()) Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE)
        syncDirectory(assets)
    }

    suspend fun capture(inputs: List<CaptureInput>, companionNote: String = "", companionVoice: File? = null) {
        captureAndReturn(inputs, companionNote, companionVoice)
    }

    internal suspend fun captureAndReturn(
        inputs: List<CaptureInput>, companionNote: String = "", companionVoice: File? = null,
    ): List<Capture> = lock.withLock {
        require(companionNote.length <= MAX_TEXT)
        require(companionNote.isEmpty() && companionVoice == null || inputs.singleOrNull()?.open != null)
        require(inputs.isNotEmpty() && inputs.size <= 64)
        dirs()
        val temporary = mutableListOf<File>()
        val autoRecognizeImages = readAutoImageOcrLocked()
        try {
            val staged = inputs.map { original ->
                require(original.kind in KINDS && original.source in SOURCES)
                require((original.text != null) != (original.open != null))
                val text = original.text
                val input = if (text != null && text.length > MAX_TEXT) {
                    CaptureInput("file", original.source, name = "captured-text.txt", mime = "text/plain") {
                        text.byteInputStream(Charsets.UTF_8)
                    }
                } else original
                val hash = input.open?.invoke()?.use { stream ->
                    val (tmp, sha) = stage(stream, MAX_ASSET)
                    temporary += tmp
                    input.verifyStaged?.invoke(tmp)
                    publish(tmp, sha)
                    sha
                }
                val voice = companionVoice?.inputStream()?.use { stream ->
                    val (tmp, sha) = stage(stream, MAX_ASSET)
                    temporary += tmp
                    publish(tmp, sha)
                    sha
                }
                Capture(UUID.randomUUID().toString(), input.kind, input.source, System.currentTimeMillis(),
                    text?.lineSequence()?.first()?.take(120)?.ifBlank { null } ?: input.name?.take(255).orEmpty(),
                    companionNote, input.text, input.name?.take(255), input.mime?.take(150), hash, voiceAsset = voice).let { row ->
                    if (row.kind == "pdf" || (row.kind == "image" && autoRecognizeImages)) {
                        row.queuedForOcr()
                    } else row
                }
            }
            // Even if the optional derived-work journal cannot be written, preserve the original.
            runCatching { stageNewOrganization(staged) }
            records.insert(staged)
            changed()
            staged
        } catch (e: Exception) {
            runCatching { reclaim() }
            throw e
        } finally {
            temporary.forEach { it.delete() }
        }
    }

    suspend fun attachVoice(id: String, input: InputStream) = lock.withLock {
        val parent = requireNotNull(records.find(id)) { "Target capture is missing" }
        require(parent.canRecognize() && !parent.trashed && parent.voiceAsset == null)
        dirs()
        val (tmp, hash) = stage(input, MAX_ASSET)
        try {
            publish(tmp, hash)
            records.atomically {
                check(records.attachVoice(id, hash) == 1) { "Target capture no longer accepts audio" }
            }
            changed()
        } catch (error: Exception) {
            runCatching { reclaim() }
            throw error
        } finally {
            tmp.delete()
        }
    }

    suspend fun list(trash: Boolean, query: String): List<Capture> = lock.withLock {
        val q = SearchText.normalize(query.trim())
        if (q.isEmpty()) return@withLock records.list(trash)
        val gram = SearchText.grams(q).firstOrNull()
        val candidates = gram?.let { records.match(trash, it) } ?: records.list(trash)
        val textAttachments = if (gram == null) emptyList() else
            records.list(trash).filter(Capture::isReadableTextDocument)
        (candidates + textAttachments).distinctBy(Capture::id).filter { row ->
            row.fields().any { q in SearchText.normalize(it) } ||
                (row.isReadableTextDocument() && row.asset?.let { asset(it).containsText(q) } == true)
        }.sortedWith(compareByDescending<Capture> { it.rank(q) }.thenByDescending { it.created }.thenByDescending { it.id })
    }

    private suspend fun File.containsText(query: String): Boolean = try {
        val context = currentCoroutineContext()
        bufferedReader().use { reader ->
            val buffer = CharArray(8192)
            var tail = ""
            var found = false
            while (!found) {
                context.ensureActive()
                val length = reader.read(buffer)
                if (length < 0) break
                val chunk = tail + String(buffer, 0, length)
                found = chunk.contains(query, ignoreCase = true)
                tail = chunk.takeLast(query.length)
            }
            found
        }
    } catch (_: IOException) {
        false
    }

    suspend fun edit(id: String, title: String, note: String) = lock.withLock {
        require(title.length <= 255 && note.length <= MAX_TEXT)
        records.edit(id, title, note)
        changed()
    }

    suspend fun trash(id: String, state: Boolean) = lock.withLock {
        records.atomically { setTrashedLocked(id, state) }
        if (state) ocrCheckpoints.remove(id)
        changed()
    }

    suspend fun trashSelected(ids: Set<String>) = lock.withLock {
        if (ids.isNotEmpty()) {
            records.atomically {
                for (id in ids) setTrashedLocked(id, true)
            }
            ids.forEach(ocrCheckpoints::remove)
            changed()
        }
    }

    private suspend fun setTrashedLocked(id: String, state: Boolean) {
        val row = records.find(id) ?: return
        if (row.trashed == state) return
        // Restoring can resume with a fresh ticket, never with a previously claimed lease.
        if (state && row.ocrState == "queued") records.updateOcr(row.queuedForOcr())
        records.trash(id, state)
    }

    suspend fun destroy(id: String) = lock.withLock {
        records.delete(id)
        ocrCheckpoints.remove(id)
        removeLayout(id)
        savedTables.delete(id)
        changed()
        reclaim()
    }

    suspend fun restoreSelected(ids: Set<String>) = lock.withLock {
        records.atomically {
            for (id in ids) {
                if (records.find(id)?.trashed == true) records.trash(id, false)
            }
        }
        changed()
    }

    suspend fun destroySelected(ids: Set<String>) = lock.withLock {
        val deleted = mutableListOf<String>()
        val originals = records.atomically {
            val hashes = linkedSetOf<String>()
            for (id in ids) {
                val row = records.find(id) ?: continue
                if (!row.trashed) continue
                hashes += row.assetReferences()
                records.delete(id)
                deleted += id
            }
            hashes
        }
        deleted.forEach { id ->
            removeLayout(id)
            savedTables.delete(id)
            ocrCheckpoints.remove(id)
        }
        changed()
        if (originals.isNotEmpty()) {
            val referenced = records.assetHashes().toHashSet()
            var removed = false
            try {
                for (hash in originals - referenced) {
                    val path = asset(hash)
                    if (!path.exists()) continue
                    if (!path.delete() && path.exists()) throw IOException("Could not remove an unreferenced original")
                    removed = true
                }
            } finally {
                if (removed) syncDirectory(assets)
            }
        }
        deleted
    }

    private fun Capture.queuedForOcr() = copy(ocrState = "queued", ocrTicket = UUID.randomUUID().toString(), ocrAttempts = 0)

    private fun readAutoImageOcrLocked(): Boolean =
        (!imageOcrDisabledMarker.exists()).also { _autoImageOcr.value = it }

    /** A device-local preference for future inputs only; never edits an existing queue entry. */
    suspend fun setAutoImageOcr(enabled: Boolean) = lock.withLock {
        if (readAutoImageOcrLocked() == enabled) return@withLock
        if (enabled) {
            check(imageOcrDisabledMarker.delete()) { "Could not enable automatic image recognition" }
        } else {
            dirs()
            check(imageOcrDisabledMarker.createNewFile()) { "Could not disable automatic image recognition" }
        }
        try {
            syncDirectory(root)
        } finally {
            readAutoImageOcrLocked()
        }
    }

    suspend fun ocrQueueSnapshot(): OcrQueueSnapshot = lock.withLock {
        summarizeOcrQueue(records.list(false))
    }

    suspend fun setOcrPaused(paused: Boolean) = lock.withLock {
        val wasPaused = ocrPauseMarker.exists()
        _ocrPaused.value = wasPaused
        if (wasPaused == paused) return@withLock
        if (paused) {
            dirs()
            check(ocrPauseMarker.createNewFile()) { "Could not pause text recognition" }
        } else {
            check(ocrPauseMarker.delete()) { "Could not resume text recognition" }
        }
        try {
            syncDirectory(root)
        } finally {
            _ocrPaused.value = paused
            // Resume must wake the worker even if no capture changed.
            changed()
        }
    }

    suspend fun beginNextOcr(): Capture? = lock.withLock {
        val paused = ocrPauseMarker.exists()
        _ocrPaused.value = paused
        if (paused) return@withLock null
        var candidate = records.nextOcr()
        while (candidate != null && (!candidate.canRunOcr() || candidate.ocrAttempts >= 2)) {
            records.updateOcr(candidate.copy(ocrState = if (candidate.canRunOcr()) "failed" else "cancelled", ocrTicket = null))
            ocrCheckpoints.remove(candidate.id)
            changed()
            candidate = records.nextOcr()
        }
        candidate?.let {
            it.copy(ocrAttempts = it.ocrAttempts + 1).also { started ->
                // Persist before opening or decoding the file: a hard crash consumes one attempt.
                records.updateOcr(started)
            }
        }
    }

    suspend fun queueUnprocessedOcr(): Int = lock.withLock {
        records.queueUnprocessedOcr(UUID.randomUUID().toString()).also { if (it > 0) changed() }
    }

    private fun Capture.canRunOcr() =
        canRecognize() && asset != null && ocrTicket != null && ocrState == "queued" &&
            !trashed && !excluded &&
            runCatching { reviewData(review).optString("zone") != "private" }.getOrDefault(false)

    private fun Capture.matchesOcrLease(lease: Capture) =
        canRunOcr() && id == lease.id && ocrTicket == lease.ocrTicket && asset == lease.asset &&
            ocrAttempts > 0 && ocrAttempts == lease.ocrAttempts

    suspend fun stillQueued(id: String, ticket: String): Boolean = lock.withLock {
        records.find(id)?.let { it.canRunOcr() && it.ocrTicket == ticket } ?: false
    }

    suspend fun ownsOcrLease(lease: Capture): Boolean = lock.withLock {
        records.find(lease.id)?.matchesOcrLease(lease) == true
    }

    suspend fun resumePdfOcr(lease: Capture, pageCount: Int): PdfOcrCheckpoint? = lock.withLock {
        val row = records.find(lease.id)
        if (row?.kind == "pdf" && row.matchesOcrLease(lease)) ocrCheckpoints.read(row, pageCount) else null
    }

    suspend fun checkpointPdfOcr(lease: Capture, pageCount: Int, checkpoint: PdfOcrCheckpoint): Boolean = lock.withLock {
        val row = records.find(lease.id)
        if (row?.kind != "pdf" || !row.matchesOcrLease(lease)) return@withLock false
        ocrCheckpoints.write(row, pageCount, checkpoint)
        true
    }

    suspend fun queueOcr(id: String) = changeOcr(id, afterCommit = { ocrCheckpoints.remove(id) }) {
        if (it.canRecognize() && !it.excluded && !it.trashed && it.ocrState != "queued") it.queuedForOcr() else it
    }

    suspend fun cancelOcr(id: String) = changeOcr(id, afterCommit = { ocrCheckpoints.remove(id) }) {
        if (it.ocrState == "queued") it.copy(ocrState = "cancelled", ocrTicket = null) else it
    }

    suspend fun completeOcr(
        id: String, ticket: String, text: String?, partial: Boolean = false,
        layout: List<OrganizerOcrLine>? = null, expectedAttempt: Int? = null,
    ) = changeOcr(id, preserveRecognition = true, afterCommit = {
        ocrCheckpoints.remove(id)
        reviseLayout(it, layout)
    }) {
        if (!it.canRunOcr() || it.ocrTicket != ticket || expectedAttempt != null && it.ocrAttempts != expectedAttempt) it
        else if (text == null) it.copy(ocrState = "failed", ocrTicket = null)
        else {
            require(text.length <= MAX_OCR)
            it.copy(ocrState = "done", ocrText = text, ocrTicket = null, ocrPartial = partial)
        }
    }

    suspend fun correctOcr(id: String, text: String, sessionId: String = UUID.randomUUID().toString()) =
        changeOcr(id, editSession = sessionId, afterCommit = { removeLayout(id) }) {
            require(text.length <= MAX_OCR)
            require(UUID.fromString(sessionId).toString() == sessionId)
            if (it.canRecognize() && !it.trashed) it.copy(ocrCorrection = text) else it
        }

    /** Returns geometry only for the exact, uncorrected raw result currently in the store. */
    suspend fun organizerLayout(row: Capture): List<OrganizerOcrLine>? = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = records.find(row.id) ?: return@withLock null
            val raw = current.ocrText ?: return@withLock null
            val hash = current.asset ?: return@withLock null
            if (!current.canUseLayout() || !row.canUseLayout() ||
                current.asset != row.asset || raw != row.ocrText
            ) return@withLock null
            val file = layoutFile(current.id) ?: return@withLock null
            try {
                if (file.length() !in 1L..OrganizerOcrLayout.maxBytes.toLong()) return@withLock null
                OrganizerOcrLayout.decode(raw, hash, file.readBytes())
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
    }

    private fun Capture.canUseLayout() =
        kind == "image" && ocrState == "done" && ocrCorrection == null && !trashed && !excluded &&
            runCatching { reviewData(review).optString("zone") != "private" }.getOrDefault(false)

    private fun layoutFile(id: String) = if (layoutId.matches(id)) File(ocrLayouts, "$id.bin") else null

    private fun removeLayout(id: String) {
        try { layoutFile(id)?.delete() } catch (_: SecurityException) { /* Optional geometry. */ }
    }

    // Invoked only after a matching OCR ticket commits, while the capture lock is held
    // and before the organizer is notified. A cache-write failure never loses raw OCR.
    private fun reviseLayout(row: Capture, layout: List<OrganizerOcrLine>?) {
        val target = layoutFile(row.id) ?: return
        val asset = row.asset
        val raw = row.ocrText
        if (layout == null || asset == null || raw == null || !row.canUseLayout()) {
            removeLayout(row.id)
            return
        }
        val bytes = OrganizerOcrLayout.encode(raw, asset, layout)
        if (bytes == null) {
            removeLayout(row.id)
            return
        }
        var temporary: File? = null
        try {
            if (!ocrLayouts.isDirectory && !ocrLayouts.mkdir()) {
                removeLayout(row.id)
                return
            }
            temporary = File.createTempFile("ocr-layout-", ".part", staging)
            // This cache is optional; an interrupted write can be discarded independently of OCR.
            temporary.writeBytes(bytes)
            Files.move(temporary.toPath(), target.toPath(), ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            removeLayout(row.id)
        } catch (_: SecurityException) {
            removeLayout(row.id)
        } finally {
            try { temporary?.delete() } catch (_: SecurityException) { /* Recovered with other staging files. */ }
        }
    }

    suspend fun ocrVersions(id: String, offset: Int, limit: Int): List<OcrVersion> = lock.withLock {
        require(offset >= 0 && limit in 1..64)
        records.ocrVersions(id, offset, limit)
    }

    suspend fun reviewAudit(id: String, offset: Int, limit: Int): List<ReviewAudit> = lock.withLock {
        require(offset >= 0 && limit in 1..64)
        records.actionAudit(id, offset, limit)
    }

    suspend fun hasCalendarHandoff(eventKey: String): Boolean = lock.withLock {
        val candidate = org.json.JSONArray(eventKey).let { array ->
            (0 until array.length()).map { array.optString(it) }
        }
        for (row in records.list(false)) {
            if (row.excluded || reviewData(row.review).optString("zone") == "private") continue
            var cursor = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val entries = records.reviewAuditAfter(row.id, cursor)
                if (entries.isEmpty()) break
                if (entries.any { entry ->
                    val payload = org.json.JSONObject(entry.payload)
                    payload.optString("destination") == "calendar-insert" &&
                        payload.optString("decision") == "confirmed" &&
                        payload.optJSONArray("event")?.let { prior ->
                            sameCalendarHandoff(candidate, (0 until prior.length()).map { prior.optString(it) })
                        } == true
                }) return@withLock true
                cursor = entries.last().position
            }
        }
        false
    }

    private suspend fun changeOcr(
        id: String, editSession: String? = null, preserveRecognition: Boolean = false,
        afterCommit: (Capture) -> Unit = {},
        transform: (Capture) -> Capture,
    ) = lock.withLock {
        val old = records.find(id) ?: return@withLock false
        val revised = transform(old)
        if (old == revised) return@withLock false
        records.atomically {
            val prior = when {
                editSession != null && !records.hasOcrVersion(id, editSession) -> old.searchableOcr().orEmpty()
                preserveRecognition && old.ocrText != revised.ocrText -> old.ocrText
                else -> null
            }
            if (prior != null) records.putOcrVersion(OcrVersion(
                id, records.lastOcrVersionPosition(id) + 1, editSession ?: UUID.randomUUID().toString(),
                prior, editSession != null, java.time.Instant.now().toString(),
            ))
            records.updateOcr(revised)
        }
        afterCommit(revised)
        changed()
        true
    }

    suspend fun saveReview(source: Capture, review: String, excluded: Boolean) = lock.withLock {
        val parts = splitCaptureHistory(source.id, review)
        require(parts.versions.isEmpty()) { "OCR revisions are not review metadata" }
        require(excluded || reviewData(parts.review).optString("zone") != "private")
        require(parts.audit.all { it.payload.length <= MAX_REVIEW })
        records.atomically {
            val current = requireNotNull(records.find(source.id))
            check(!current.trashed)
            if (!excluded) check(current.searchableOcr() == source.searchableOcr())
            val metadata = mergeReviewWithoutChangingVoice(source.review, current.review, parts.review)
            reviewData(metadata)
            if (excluded && current.ocrState == "queued") {
                records.updateOcr(current.copy(ocrTicket = null, ocrState = "cancelled"))
            }
            if (parts.audit.isNotEmpty()) {
                val last = records.lastReviewAuditPosition(source.id)
                records.putReviewAudit(parts.audit.map { it.copy(position = last + it.position) })
            }
            records.writeReview(source.id, metadata, excluded)
        }
        if (excluded) {
            removeLayout(source.id)
            ocrCheckpoints.remove(source.id)
        }
        changed()
    }

    suspend fun transcriptionSource(id: String): String? = lock.withLock {
        records.find(id)?.takeIf(Capture::allowsTranscription)?.voiceSource()
    }

    suspend fun saveRecognition(id: String, original: String, text: String, model: String): Boolean {
        require(text.isNotBlank() && text.length <= MAX_TEXT && SHA.matches(model))
        return patchVoiceReview(id, original) { data ->
            if (data.has("asr")) false else {
                data.put("asr", text).put("asrModel", model)
                true
            }
        }
    }

    suspend fun saveTranscript(id: String, text: String, expected: TranscriptReview, at: Long): Boolean =
        lock.withLock {
            val saved = records.atomically {
                val current = records.find(id)
                val reviewed = expected.edit(current, text, at) ?: return@atomically false
                val revision = reviewed.history(current)?.lastOrNull() ?: return@atomically false
                val row = requireNotNull(current)
                val data = reviewData(row.review)
                val existing = data.opt("transcript") as? String
                var position = records.lastReviewAuditPosition(id)
                val additions = buildList {
                    fun append(value: String, time: Long?) {
                        val payload = org.json.JSONObject().put("kind", TRANSCRIPT_CORRECTION).put("text", value)
                        if (time != null) payload.put("recordedAt", time)
                        add(ReviewAudit(id, ++position, payload.toString()))
                    }
                    if (!existing.isNullOrBlank() && !data.optBoolean("transcriptRevisionLogged")) append(existing, null)
                    append(revision.text, revision.recordedAt)
                }
                data.put("transcript", revision.text).put("transcriptRevisionLogged", true)
                records.putReviewAudit(additions)
                records.writeReview(id, data.toString().also { require(it.length <= MAX_REVIEW) }, row.excluded)
                true
            }
            if (saved) changed()
            saved
        }

    suspend fun transcriptCorrections(id: String, skip: Int = 0): List<Revision> = lock.withLock {
        require(skip >= 0)
        if (records.find(id)?.allowsTranscription() != true) return@withLock emptyList()
        val pageSize = 32
        val answer = mutableListOf<Revision>()
        var offset = 0
        var remainingSkip = skip
        while (answer.size < pageSize) {
            val page = records.reviewAudit(id, offset, pageSize)
            for (item in page) {
                val revision = item.transcriptCorrection() ?: continue
                if (remainingSkip > 0) remainingSkip-- else answer.add(revision)
                if (answer.size == pageSize) break
            }
            if (page.size < pageSize) break
            offset += page.size
        }
        answer
    }

    private suspend fun patchVoiceReview(
        id: String, original: String? = null, patch: (org.json.JSONObject) -> Boolean,
    ): Boolean = lock.withLock {
        val saved = records.atomically {
            val row = records.find(id) ?: return@atomically false
            if (!row.allowsTranscription() || original != null && row.voiceSource() != original) return@atomically false
            val data = reviewData(row.review)
            if (!patch(data)) return@atomically false
            val updated = data.toString()
            require(updated.length <= MAX_REVIEW)
            records.writeReview(id, updated, row.excluded)
            true
        }
        if (saved) changed()
        saved
    }

    suspend fun saveOriginal(out: OutputStream, hash: String) = lock.withLock {
        asset(hash).inputStream().use { transfer(it, out, MAX_ASSET) }
    }

    suspend fun library(): CollectionBackup = lock.withLock {
        CollectionBackup(records.collections(), records.collectionItems())
    }

    suspend fun previewDesktopExcerpts(collectionId: String): DesktopExcerptSnapshot = lock.withLock {
        desktopExcerptsLocked(collectionId)
    }

    suspend fun writeDesktopExcerpts(approved: DesktopExcerptSnapshot, open: () -> OutputStream) = lock.withLock {
        require(approved.items.isNotEmpty() && desktopExcerptsLocked(approved.collectionId) == approved)
        // Keep eligibility stable until the approved bytes have been handed to the selected provider.
        val bytes = approved.encode().encodeToByteArray()
        open().use { it.write(bytes) }
    }

    private suspend fun desktopExcerptsLocked(collectionId: String): DesktopExcerptSnapshot {
        require(records.collections().any { it.id == collectionId })
        val members = records.collectionItems().asSequence().filter { it.collectionId == collectionId }
            .map { it.captureId }.take(10_001).toSet()
        require(members.size <= 10_000)
        val rows = members.mapNotNull { records.find(it) }.sortedWith(compareByDescending<Capture> { it.created }.thenBy { it.id })
        return desktopExcerptSnapshot(collectionId, members, rows)
    }

    private fun validatedName(name: String) = name.trim().also {
        require(it.isNotEmpty() && it.length <= MAX_COLLECTION_NAME)
    }

    suspend fun createCollection(name: String): String = lock.withLock {
        val clean = validatedName(name)
        val id = UUID.randomUUID().toString()
        records.atomically {
            require(records.collections().none { it.name.trim().equals(clean, ignoreCase = true) })
            records.putCollection(ManualCollection(id, clean))
        }
        changed()
        id
    }

    suspend fun renameCollection(id: String, name: String) = lock.withLock {
        val clean = validatedName(name)
        records.atomically {
            require(records.collections().none { it.id != id && it.name.trim().equals(clean, ignoreCase = true) })
            records.renameCollection(id, clean)
        }
        changed()
    }

    suspend fun deleteCollection(id: String) = deleteCollections(setOf(id))

    suspend fun deleteCollections(ids: Set<String>) = lock.withLock {
        records.atomically {
            // Only collection rows and their memberships are removed; captures do not belong to the collection.
            ids.forEach { records.deleteCollection(it) }
        }
        changed()
    }

    suspend fun setCollectionItem(collectionId: String, captureId: String, included: Boolean) = lock.withLock {
        if (included) {
            if (records.find(captureId)?.trashed != false) return@withLock
            records.putCollectionItem(CollectionItem(collectionId, captureId))
        } else records.removeCollectionItem(collectionId, captureId)
        changed()
    }

    suspend fun previewCollectionRule(id: String, collectionId: String, signal: com.enfold.studio.roadmap.automation.Signal,
        test: Boolean, today: java.time.LocalDate = java.time.LocalDate.now(),
    ): CollectionRulePreview? = lock.withLock {
        val row = records.find(id) ?: return@withLock null
        val collection = records.collections().firstOrNull { it.id == collectionId } ?: return@withLock null
        collectionRulePreview(row, collection, signal, today, test)
    }

    suspend fun decideCollectionRule(shown: CollectionRulePreview, choice: com.enfold.studio.roadmap.automation.Choice,
        today: java.time.LocalDate = java.time.LocalDate.now(),
    ): com.enfold.studio.roadmap.automation.Reason = lock.withLock {
        records.applyCollectionRule(shown, choice, today).also {
            if (it == com.enfold.studio.roadmap.automation.Reason.Confirmed ||
                it == com.enfold.studio.roadmap.automation.Reason.Vetoed) changed()
        }
    }

    suspend fun findCurrentForOrganizer(id: String): Capture? = lock.withLock { records.find(id) }

    suspend fun loadTable(key: TableKey): TableSession? = lock.withLock {
        savedTables.load(key, records.find(key.id))
    }

    suspend fun saveTable(session: TableSession, row: TableRow): TableSession = lock.withLock {
        savedTables.save(session, row, records.find(session.key.id))
    }

    suspend fun resolveTableCitation(citation: com.enfold.studio.roadmap.tables.Citation): String? = lock.withLock {
        citation.resolve(records.find(citation.source.id))
    }

    suspend fun exportTable(session: TableSession, format: Format, open: () -> OutputStream) = lock.withLock {
        currentCoroutineContext().ensureActive()
        savedTables.export(session, format, records.find(session.key.id), open)
    }

    /** Publish under the same lock as edits and revocation. Callback must not re-enter the store. */
    suspend fun withCurrentOrganizerRow(id: String, publish: (Capture?) -> Unit) = lock.withLock {
        publish(records.find(id))
    }

    suspend fun addCollectionItems(collectionId: String, ids: Set<String>) = lock.withLock {
        records.atomically {
            require(records.collections().any { it.id == collectionId })
            ids.forEach { id ->
                if (records.find(id)?.trashed == false) records.putCollectionItem(CollectionItem(collectionId, id))
            }
        }
        changed()
    }

    /** Add to all requested folders under one lock and one transaction. */
    suspend fun addCollectionDestinations(destinations: Map<String, Set<String>>) = lock.withLock {
        val requests = destinations.filterValues { it.isNotEmpty() }
        if (requests.isEmpty()) return@withLock
        records.atomically {
            val collectionIds = records.collections().mapTo(hashSetOf(), ManualCollection::id)
            require(collectionIds.containsAll(requests.keys))
            val activeCaptures = requests.values.flatten().toSet().filterTo(hashSetOf()) { id ->
                records.find(id)?.trashed == false
            }
            val existing = records.collectionItems().filterTo(hashSetOf()) { row ->
                row.collectionId in requests && row.captureId in activeCaptures
            }
            requests.forEach { (collection, ids) ->
                ids.filter { it in activeCaptures }.forEach { id ->
                    val row = CollectionItem(collection, id)
                    if (existing.add(row)) records.putCollectionItem(row)
                }
            }
        }
        changed()
    }

    suspend fun organizedTextLatest(id: String): OrganizerTextRevision? = lock.withLock {
        if (records.find(id)?.allowsOrganization() != true) return@withLock null
        migrateOrganizerHistoryLocked(id)
        latestOrganizerRevisionLocked(id)
    }

    suspend fun organizedTextPage(id: String, offset: Int, limit: Int): OrganizerTextPage = lock.withLock {
        require(offset >= 0 && limit in 1..64)
        if (records.find(id)?.allowsOrganization() != true) return@withLock OrganizerTextPage(null, null, emptyList())
        migrateOrganizerHistoryLocked(id)
        val page = mutableListOf<OrganizerTextRevision>()
        var current: OrganizerTextRevision? = null
        var remainingSkip = offset
        visitOrganizerRevisionsLocked(id) { value ->
            if (current == null) current = value
            if (remainingSkip > 0) remainingSkip-- else page += value
            page.size < limit
        }
        OrganizerTextPage(organizerOriginalLocked(id), current, page)
    }

    suspend fun saveOrganizedText(id: String, expected: Long?, machine: String, text: String) = lock.withLock {
        check(records.find(id)?.allowsOrganization() == true) { "Organizer review is unavailable for this capture" }
        require(text.isNotBlank())
        migrateOrganizerHistoryLocked(id)
        val current = latestOrganizerRevisionLocked(id)
        check(expected == current?.number) { "Organized text changed while editing" }
        val previous = current?.text ?: machine
        require(text.length <= maxOf(OrganizerTextHistory.MAX_EDIT, previous.length))
        if (text == previous) return@withLock current
        val next = OrganizerTextRevision(Math.addExact(current?.number ?: 0L, 1L), text,
            java.time.Instant.now().toString())
        records.atomically {
            var audit = records.lastReviewAuditPosition(id)
            if (current == null) audit = writeOrganizerParts(id, audit, 0L, null, machine)
            writeOrganizerParts(id, audit, next.number, next.recordedAt, next.text)
        }
        changed()
        next
    }

    /** The legacy sidecar is a read-only source; migration, including the original, is atomic. */
    private suspend fun migrateOrganizerHistoryLocked(id: String) {
        val legacy = legacyOrganizerHistory ?: return
        if (!legacy.hasCommittedRevisions(id) ||
            records.hasOrganizerHistory(id, includeLegacyBlock = true)
        ) return
        val (original, edits) = legacy.migrationSnapshot(id) ?: return
        records.atomically {
            var position = writeOrganizerParts(id, records.lastReviewAuditPosition(id), 0L, null, original)
            var next = 1L
            for (edit in edits) {
                currentCoroutineContext().ensureActive()
                require(edit.number == next++)
                position = writeOrganizerParts(id, position, edit.number, edit.recordedAt, edit.text)
            }
        }
    }

    private suspend fun writeOrganizerParts(
        id: String, previous: Long, number: Long, at: String?, text: String,
    ): Long {
        var cursor = previous
        for (part in organizerHistoryParts(number, at, text)) {
            cursor = Math.addExact(cursor, 1L)
            require(cursor < Long.MAX_VALUE)
            records.putReviewAudit(listOf(ReviewAudit(id, cursor, part.payload())))
        }
        return cursor
    }

    private suspend fun organizerOriginalLocked(id: String): String? = records.readOrganizerOriginal(id)

    private suspend fun latestOrganizerRevisionLocked(id: String): OrganizerTextRevision? {
        var latest: OrganizerTextRevision? = null
        visitOrganizerRevisionsLocked(id) {
            latest = it
            false
        }
        return latest
    }

    private suspend fun visitOrganizerRevisionsLocked(id: String, visit: (OrganizerTextRevision) -> Boolean) {
        val pieces = ArrayList<OrganizerHistoryPart>()
        records.visitAuditNewest(id) { entry ->
            val part = JSONObject(entry.payload).organizerHistoryPart() ?: return@visitAuditNewest true
            if (part.number == 0L) {
                check(pieces.isEmpty())
                return@visitAuditNewest false
            }
            val group = pieces.firstOrNull()
            check(group == null || part.number == group.number && part.total == group.total && part.recordedAt == group.recordedAt)
            check(part.index == part.total - pieces.size - 1)
            pieces += part
            if (part.index == 0) {
                val value = OrganizerTextRevision(part.number, pieces.asReversed().joinToString("") { it.text },
                    checkNotNull(part.recordedAt))
                pieces.clear()
                visit(value)
            } else true
        }
        check(pieces.isEmpty())
    }

    private suspend fun exportOrganizerSectionsLocked(id: String, emit: (String, String) -> Unit): Boolean {
        migrateOrganizerHistoryLocked(id)
        var first = true
        visitOrganizerRevisionsLocked(id) { item ->
            val title = if (first) "Organized text (current)" else
                "Organized text revision ${item.number} (${item.recordedAt})"
            first = false
            emit(title, item.text)
            true
        }
        if (!first) organizerOriginalLocked(id)?.let { emit("Organized text before editing", it) }
        return !first
    }

    private suspend fun archiveAuditAfterLocked(id: String, position: Long): List<ReviewAudit> {
        if (position == 0L) migrateOrganizerHistoryLocked(id)
        return records.reviewAuditAfter(id, position)
    }

    suspend fun readable(
        out: OutputStream,
        format: Readable,
        organizerMarkdown: ((Capture, (String, String) -> Unit) -> Unit)? = null,
    ) = lock.withLock {
        ReadableWriter(out, format).use { writer ->
            var cursor = ""
            while (true) {
                currentCoroutineContext().ensureActive()
                val page = records.pageAfter(cursor)
                if (page.isEmpty()) break
                page.filterNot { it.trashed }.forEach { row ->
                    writer.append(row, ::asset) { item, emit ->
                        if (!exportOrganizerSectionsLocked(item.id, emit)) organizerMarkdown?.invoke(item, emit)
                    }
                }
                cursor = page.last().id
            }
        }
    }

    suspend fun export(out: OutputStream) = export(out, BackupScope.All)

    suspend fun export(out: OutputStream, scope: BackupScope) = lock.withLock {
        if (scope == BackupScope.All) {
            Archive.write(out, records.count(), records::pageAfter, ::asset,
                CollectionBackup(records.collections(), records.collectionItems()),
                records::ocrVersionsAfter, ::archiveAuditAfterLocked)
            return@withLock
        }

        val scopedLibrary: CollectionBackup
        val ids: List<String>
        when (scope) {
            BackupScope.All -> error("Full backup is handled separately")
            is BackupScope.Items -> {
                require(scope.ids.isNotEmpty()) { "No items were selected" }
                ids = scope.ids.sorted()
                require(ids.all { records.find(it) != null }) { "A selected item is no longer available" }
                scopedLibrary = CollectionBackup()
            }
            is BackupScope.Collection -> {
                val collection = requireNotNull(records.collections().find { it.id == scope.id }) {
                    "The selected collection is no longer available"
                }
                // Match the collection as shown in the library, without exposing hidden Trash items.
                val members = records.collectionItems().filter {
                    it.collectionId == scope.id && records.find(it.captureId)?.trashed == false
                }
                ids = members.map(CollectionItem::captureId).sorted()
                scopedLibrary = CollectionBackup(listOf(collection), members)
            }
        }
        Archive.write(out, ids.size.toLong(), { cursor ->
            val found = ids.binarySearch(cursor)
            val start = if (found >= 0) found + 1 else -found - 1
            ids.subList(start, start + minOf(32, ids.size - start)).map { checkNotNull(records.find(it)) }
        }, ::asset, scopedLibrary, records::ocrVersionsAfter, ::archiveAuditAfterLocked)
    }

    suspend fun prepareRestore(input: InputStream, password: CharArray? = null): PreparedRestore = lock.withLock {
        recoverLocked()
        if (password == null) return@withLock stageRestoreLocked(input)
        val verified = File.createTempFile("authenticated-", ".part", staging)
        try {
            verified.outputStream().use { EncryptedBackup.decrypt(input, spaceChecked(it), password) }
            verified.inputStream().use { stageRestoreLocked(it) }
        } finally {
            verified.delete()
        }
    }

    suspend fun importPrepared(prepared: PreparedRestore): ImportResult = prepared.importInto(this)

    // Keep the original store entry points for callers that do not present a UI preview.
    suspend fun importEncrypted(input: InputStream, password: CharArray): ImportResult =
        prepareRestore(input, password).use { importPrepared(it) }

    suspend fun import(input: InputStream): ImportResult =
        prepareRestore(input).use { importPrepared(it) }

    private suspend fun stageRestoreLocked(input: InputStream): PreparedRestore {
        val staged = linkedMapOf<String, File>()
        val spool = File.createTempFile("records-", ".part", staging)
        val historySpool = try {
            File.createTempFile("history-", ".part", staging)
        } catch (error: Exception) {
            spool.delete()
            throw error
        }
        fun cleanup() {
            spool.delete()
            historySpool.delete()
            staged.values.forEach { it.delete() }
        }
        try {
            var count = 0L
            val collisions = RestoreCollisionCounter()
            var assetBytes = 0L
            var contentBytes = 0L
            val library = spool.outputStream().use { output ->
                historySpool.outputStream().use { historyOutput ->
                    val checked = spaceChecked(output).buffered()
                    val history = spaceChecked(historyOutput).buffered()
                    val collectionBackup = Archive.read(input, checked, history, onRecord = { row ->
                        currentCoroutineContext().ensureActive()
                        count++
                        val local = records.find(row.id)
                        if (local != null || records.exists(row.id)) collisions.add(row, local)
                    }, onEntrySize = { contentBytes = Math.addExact(contentBytes, it) }) { hash, stream, declared ->
                        if (declared >= 0) ensureSpace(declared)
                        val (tmp, actual) = stage(stream, MAX_ASSET, importing = true)
                        staged[hash] = tmp
                        require(hash == actual) { "Asset checksum mismatch" }
                        assetBytes += tmp.length()
                    }
                    checked.flush()
                    history.flush()
                    collectionBackup
                }
            }
            val existingCollections = records.collections().mapTo(hashSetOf(), ManualCollection::id)
            val preview = RestorePreview(count, library.collections.size.toLong(), collisions.snapshot(),
                library.collections.count { it.id in existingCollections }.toLong(), assetBytes,
                contentBytes)
            return PreparedRestore(preview, this, ::cleanup) {
                lock.withLock { importStagedLocked(spool, historySpool, staged, library) }
            }
        } catch (e: Throwable) {
            cleanup()
            throw e
        }
    }

    private suspend fun importStagedLocked(
        spool: File, historySpool: File, staged: Map<String, File>, library: CollectionBackup,
    ): ImportResult {
        val newAssets = linkedSetOf<String>()
        try {
            var imported = 0L
            var skipped = 0L
            // Publish only the assets used by accepted rows. A failed DB write rolls back
            // all inserted rows; filesystem cleanup reclaims newly unreferenced assets.
            records.atomically {
                val batch = ArrayList<Capture>(32)
                val published = hashSetOf<String>()
                val importedIds = hashSetOf<String>()
                val legacyCollisionIds = mutableSetOf<String>()
                spool.inputStream().use { rows ->
                    Archive.forEachRecord(rows) { row ->
                        if (records.exists(row.id)) {
                            skipped++
                        } else {
                            for (hash in row.assetReferences().filter(published::add)) {
                                val tmp = staged.getValue(hash)
                                val current = asset(hash)
                                if (current.exists()) {
                                    val digest = MessageDigest.getInstance("SHA-256")
                                    current.inputStream().use { transfer(it, NullOutput, MAX_ASSET, digest) }
                                    require(digest.digest().hex() == hash) { "Existing asset checksum mismatch" }
                                } else {
                                    // A move can succeed before directory sync throws.
                                    newAssets += hash
                                }
                                publish(tmp, hash)
                            }
                            importedIds += row.id
                            if (legacyOrganizerHistory?.hasCommittedRevisions(row.id) == true) legacyCollisionIds += row.id
                            batch += row
                            imported++
                            if (batch.size == 32) {
                                records.insert(batch)
                                batch.clear()
                            }
                        }
                    }
                }
                if (batch.isNotEmpty()) records.insert(batch)
                historySpool.inputStream().use { history ->
                    Archive.forEachHistory(history,
                        onVersion = { if (it.captureId in importedIds) records.putOcrVersion(it) },
                        onAudit = { if (it.captureId in importedIds) records.putReviewAudit(listOf(it)) },
                    )
                }
                // A sidecar left behind by an interrupted permanent deletion belongs to the
                // deleted capture, not to a restored record with the same ID. Keep it intact.
                for (id in legacyCollisionIds) {
                    if (!records.hasOrganizerHistory(id)) {
                        val position = Math.addExact(records.lastReviewAuditPosition(id), 1L)
                        require(position < Long.MAX_VALUE)
                        val payload = JSONObject().put("kind", ORGANIZER_LEGACY_BLOCK_KIND).toString()
                        records.putReviewAudit(listOf(ReviewAudit(id, position, payload)))
                    }
                }
                val existingCollections = records.collections().mapTo(hashSetOf()) { it.id }
                val importedCollections = library.collections.filterNot { it.id in existingCollections }
                importedCollections.forEach { records.putCollection(it) }
                val accepted = importedCollections.mapTo(hashSetOf()) { it.id }
                library.items.filter { it.collectionId in accepted }.forEach { records.putCollectionItem(it) }
            }
            if (imported > 0 || library.collections.isNotEmpty()) changed()
            return ImportResult(imported, skipped)
        } catch (failure: Throwable) {
            // The database has unwound. Never reclaim files outside this restore.
            if (newAssets.isNotEmpty()) withContext(NonCancellable) {
                runCatching {
                    val referenced = records.assetHashes().toHashSet()
                    var removed = false
                    for (hash in newAssets - referenced) {
                        if (asset(hash).delete()) removed = true
                    }
                    if (removed) syncDirectory(assets)
                }
            }
            throw failure
        }
    }
}

internal fun transfer(input: InputStream, output: OutputStream, limit: Long, digest: MessageDigest? = null): Long {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buffer)
        if (n == -1) return total
        total += n
        require(total <= limit) { "Input exceeds size limit" }
        digest?.update(buffer, 0, n)
        output.write(buffer, 0, n)
    }
}

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }

private object NullOutput : OutputStream() {
    override fun write(b: Int) = Unit
    override fun write(b: ByteArray, off: Int, len: Int) = Unit
}
