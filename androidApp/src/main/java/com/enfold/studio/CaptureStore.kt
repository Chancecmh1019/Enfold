package com.enfold.studio

import com.enfold.studio.shared.SearchText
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
    val duplicateItemCount: Long,
    val duplicateCollectionCount: Long,
    val assetBytes: Long,
    val contentBytes: Long,
)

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
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    private fun changed() { revision.value++ }

    private val assets = File(root, "assets")
    private val staging = File(root, "staging")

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
        staging.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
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

    suspend fun capture(inputs: List<CaptureInput>) = lock.withLock {
        require(inputs.isNotEmpty() && inputs.size <= 64)
        dirs()
        val temporary = mutableListOf<File>()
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
                    publish(tmp, sha)
                    sha
                }
                Capture(UUID.randomUUID().toString(), input.kind, input.source, System.currentTimeMillis(),
                    text?.lineSequence()?.first()?.take(120)?.ifBlank { null } ?: input.name?.take(255).orEmpty(),
                    "", input.text, input.name?.take(255), input.mime?.take(150), hash).let { row ->
                    if (row.canRecognize()) row.queuedForOcr() else row
                }
            }
            records.insert(staged)
            changed()
        } catch (e: Exception) {
            runCatching { reclaim() }
            throw e
        } finally {
            temporary.forEach { it.delete() }
        }
    }

    suspend fun list(trash: Boolean, query: String): List<Capture> = lock.withLock {
        val q = SearchText.normalize(query.trim())
        if (q.isEmpty()) return@withLock records.list(trash)
        val gram = SearchText.grams(q).firstOrNull()
        val candidates = gram?.let { records.match(trash, it) } ?: records.list(trash)
        val textAttachments = if (gram == null) emptyList() else records.textAttachments(trash)
        (candidates + textAttachments).distinctBy(Capture::id).filter { row ->
            row.fields().any { q in SearchText.normalize(it) } ||
                (row.isTextAttachment() && row.asset?.let { asset(it).containsText(q) } == true)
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
        records.trash(id, state)
        changed()
    }

    suspend fun destroy(id: String) = lock.withLock {
        records.delete(id)
        changed()
        reclaim()
    }

    private fun Capture.queuedForOcr() = copy(ocrState = "queued", ocrTicket = UUID.randomUUID().toString(), ocrAttempts = 0)

    suspend fun beginNextOcr(): Capture? = lock.withLock {
        var candidate = records.nextOcr()
        while (candidate != null && candidate.ocrAttempts >= 2) {
            records.updateOcr(candidate.copy(ocrState = "failed", ocrTicket = null))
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

    suspend fun stillQueued(id: String, ticket: String): Boolean = lock.withLock {
        records.find(id)?.let { !it.trashed && it.ocrTicket == ticket && it.ocrState == "queued" } ?: false
    }

    suspend fun queueOcr(id: String) = changeOcr(id) {
        if (it.canRecognize() && !it.excluded && !it.trashed && it.ocrState != "queued") it.queuedForOcr() else it
    }

    suspend fun cancelOcr(id: String) = changeOcr(id) {
        if (it.ocrState == "queued") it.copy(ocrState = "cancelled", ocrTicket = null) else it
    }

    suspend fun completeOcr(id: String, ticket: String, text: String?, partial: Boolean = false) = changeOcr(id) {
        if (it.ocrTicket != ticket || it.ocrState != "queued") it
        else if (text == null) it.copy(ocrState = "failed", ocrTicket = null)
        else {
            require(text.length <= MAX_OCR)
            it.copy(ocrState = "done", ocrText = text, ocrTicket = null, ocrPartial = partial)
        }
    }

    suspend fun correctOcr(id: String, text: String) = changeOcr(id) {
        require(text.length <= MAX_OCR)
        if (it.canRecognize() && !it.trashed) it.copy(ocrCorrection = text) else it
    }

    private suspend fun changeOcr(id: String, transform: (Capture) -> Capture) = lock.withLock {
        val old = records.find(id) ?: return@withLock
        val revised = transform(old)
        if (old != revised) {
            val manual = old.ocrCorrection != revised.ocrCorrection
            val prior = if (manual) old.ocrCorrection else old.ocrText.takeIf { it != revised.ocrText }
            if (prior == null) records.updateOcr(revised) else {
                val data = reviewData(old.review)
                val history = data.optJSONArray("versions") ?: org.json.JSONArray()
                history.put(org.json.JSONObject().put("text", prior).put("manual", manual)
                    .put("time", java.time.Instant.now().toString()))
                val review = data.put("versions", history).toString()
                require(review.length <= MAX_REVIEW)
                records.atomically {
                    records.updateOcr(revised)
                    records.writeReview(id, review, old.excluded)
                }
            }
            changed()
        }
    }

    suspend fun saveReview(source: Capture, review: String, excluded: Boolean) = lock.withLock {
        val data = reviewData(review)
        require(excluded || data.optString("zone") != "private")
        records.atomically {
            val current = requireNotNull(records.find(source.id))
            check(!current.trashed && current.review == source.review && current.searchableOcr() == source.searchableOcr())
            if (excluded && current.ocrState == "queued") {
                records.updateOcr(current.copy(ocrTicket = null, ocrState = "cancelled"))
            }
            records.writeReview(source.id, review, excluded)
        }
        changed()
    }

    suspend fun saveOriginal(out: OutputStream, hash: String) = lock.withLock {
        asset(hash).inputStream().use { transfer(it, out, MAX_ASSET) }
    }

    suspend fun library(): CollectionBackup = lock.withLock {
        CollectionBackup(records.collections(), records.collectionItems())
    }

    private fun validatedName(name: String) = name.trim().also {
        require(it.isNotEmpty() && it.length <= MAX_COLLECTION_NAME)
    }

    suspend fun createCollection(name: String): String = lock.withLock {
        val id = UUID.randomUUID().toString()
        records.putCollection(ManualCollection(id, validatedName(name)))
        changed()
        id
    }

    suspend fun renameCollection(id: String, name: String) = lock.withLock {
        records.renameCollection(id, validatedName(name))
        changed()
    }

    suspend fun deleteCollection(id: String) = lock.withLock {
        records.deleteCollection(id)
        changed()
    }

    suspend fun setCollectionItem(collectionId: String, captureId: String, included: Boolean) = lock.withLock {
        if (included) {
            if (records.find(captureId)?.trashed != false) return@withLock
            records.putCollectionItem(CollectionItem(collectionId, captureId))
        } else records.removeCollectionItem(collectionId, captureId)
        changed()
    }

    suspend fun readable(out: OutputStream, format: Readable) = lock.withLock {
        ReadableWriter(out, format).use { writer ->
            var cursor = ""
            while (true) {
                currentCoroutineContext().ensureActive()
                val page = records.pageAfter(cursor)
                if (page.isEmpty()) break
                page.filterNot { it.trashed }.forEach { writer.append(it, ::asset) }
                cursor = page.last().id
            }
        }
    }

    suspend fun export(out: OutputStream) = export(out, BackupScope.All)

    suspend fun export(out: OutputStream, scope: BackupScope) = lock.withLock {
        if (scope == BackupScope.All) {
            Archive.write(out, records.count(), records::pageAfter, ::asset,
                CollectionBackup(records.collections(), records.collectionItems()))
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
        }, ::asset, scopedLibrary)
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
        fun cleanup() {
            spool.delete()
            staged.values.forEach { it.delete() }
        }
        try {
            var count = 0L
            var duplicates = 0L
            var assetBytes = 0L
            var contentBytes = 0L
            val library = spool.outputStream().use { output ->
                val checked = spaceChecked(output).buffered()
                val collectionBackup = Archive.read(input, checked, onRecord = { row ->
                    currentCoroutineContext().ensureActive()
                    count++
                    if (records.exists(row.id)) duplicates++
                }, onEntrySize = { contentBytes = Math.addExact(contentBytes, it) }) { hash, stream, declared ->
                    if (declared >= 0) ensureSpace(declared)
                    val (tmp, actual) = stage(stream, MAX_ASSET, importing = true)
                    staged[hash] = tmp
                    require(hash == actual) { "Asset checksum mismatch" }
                    assetBytes += tmp.length()
                }
                checked.flush()
                collectionBackup
            }
            val existingCollections = records.collections().mapTo(hashSetOf(), ManualCollection::id)
            val preview = RestorePreview(count, library.collections.size.toLong(), duplicates,
                library.collections.count { it.id in existingCollections }.toLong(), assetBytes,
                contentBytes)
            return PreparedRestore(preview, this, ::cleanup) {
                lock.withLock { importStagedLocked(spool, staged, library) }
            }
        } catch (e: Throwable) {
            cleanup()
            throw e
        }
    }

    private suspend fun importStagedLocked(
        spool: File, staged: Map<String, File>, library: CollectionBackup,
    ): ImportResult {
        try {
            var imported = 0L
            var skipped = 0L
            // Publish only the assets used by accepted rows. A failed DB write rolls back
            // all inserted rows; filesystem cleanup reclaims newly unreferenced assets.
            records.atomically {
                val batch = ArrayList<Capture>(32)
                val published = hashSetOf<String>()
                spool.inputStream().use { rows ->
                    Archive.forEachRecord(rows) { row ->
                        if (records.exists(row.id)) {
                            skipped++
                        } else {
                            val hash = row.asset
                            if (hash != null && published.add(hash)) {
                                val tmp = staged.getValue(hash)
                                val current = asset(hash)
                                if (current.exists()) {
                                    val digest = MessageDigest.getInstance("SHA-256")
                                    current.inputStream().use { transfer(it, NullOutput, MAX_ASSET, digest) }
                                    require(digest.digest().hex() == hash) { "Existing asset checksum mismatch" }
                                }
                                publish(tmp, hash)
                            }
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
                val existingCollections = records.collections().mapTo(hashSetOf()) { it.id }
                val importedCollections = library.collections.filterNot { it.id in existingCollections }
                importedCollections.forEach { records.putCollection(it) }
                val accepted = importedCollections.mapTo(hashSetOf()) { it.id }
                library.items.filter { it.collectionId in accepted }.forEach { records.putCollectionItem(it) }
            }
            if (imported > 0 || library.collections.isNotEmpty()) changed()
            return ImportResult(imported, skipped)
        } catch (e: Exception) {
            withContext(NonCancellable) { runCatching { reclaim() } }
            throw e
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
