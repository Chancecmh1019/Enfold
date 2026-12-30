package com.enfold.studio

import com.enfold.studio.shared.SearchText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
internal val SHA = Regex("[0-9a-f]{64}")
internal val KINDS = setOf("text", "url", "image", "pdf", "file")
internal val SOURCES = setOf("share", "entry", "photo", "file")

internal data class CaptureInput(
    val kind: String, val source: String, val text: String? = null,
    val name: String? = null, val mime: String? = null,
    val open: (() -> InputStream)? = null,
)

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

    suspend fun recover() = lock.withLock {
        dirs()
        staging.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
        reclaim()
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

    private fun stage(input: InputStream, max: Long, importing: Boolean = false): Pair<File, String> {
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

    private fun spaceChecked(out: OutputStream) = object : OutputStream() {
        override fun write(b: Int) {
            ensureSpace(1)
            out.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            ensureSpace(len.toLong())
            out.write(b, off, len)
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
                    input.name?.take(255) ?: input.text.orEmpty().lineSequence().first().take(120),
                    "", input.text, input.name?.take(255), input.mime?.take(150), hash)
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
        val candidates = SearchText.grams(q).firstOrNull()
            ?.let { records.match(trash, it) } ?: records.list(trash)
        if (q.isEmpty()) candidates else candidates.filter { row ->
            row.fields().any { q in SearchText.normalize(it) }
        }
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

    suspend fun saveOriginal(out: OutputStream, hash: String) = lock.withLock {
        asset(hash).inputStream().use { transfer(it, out, MAX_ASSET) }
    }

    suspend fun export(out: OutputStream) = lock.withLock {
        Archive.write(out, records.count(), records::pageAfter, ::asset)
    }

    suspend fun import(input: InputStream): ImportResult = lock.withLock {
        dirs()
        val staged = linkedMapOf<String, File>()
        val spool = File.createTempFile("records-", ".part", staging)
        try {
            spool.outputStream().use { output ->
                val checked = spaceChecked(output).buffered()
                Archive.read(input, checked) { hash, stream, declared ->
                    if (declared >= 0) ensureSpace(declared)
                    val (tmp, actual) = stage(stream, MAX_ASSET, importing = true)
                    staged[hash] = tmp
                    require(hash == actual) { "Asset checksum mismatch" }
                }
                checked.flush()
            }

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
            }
            if (imported > 0) changed()
            ImportResult(imported, skipped)
        } catch (e: Exception) {
            runCatching { reclaim() }
            throw e
        } finally {
            spool.delete()
            staged.values.forEach { it.delete() }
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
