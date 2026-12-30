package com.enfold.studio

import com.enfold.studio.shared.SearchText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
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

internal class CaptureStore(
    private val root: File, private val records: Records, private val syncDirectory: (File) -> Unit,
) {
    private val lock = Mutex()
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
        val used = records.all().mapNotNull(Capture::asset).toHashSet()
        assets.listFiles().orEmpty().filter { SHA.matches(it.name) && it.name !in used }
            .forEach { it.delete() }
    }

    fun asset(hash: String): File {
        require(SHA.matches(hash))
        return File(assets, hash)
    }

    private fun stage(input: InputStream, max: Long): Pair<File, String> {
        val tmp = File.createTempFile("pending-", ".part", staging)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileOutputStream(tmp).use { out ->
                transfer(input, out, max, digest)
                out.fd.sync()
            }
            return tmp to digest.digest().hex()
        } catch (e: Throwable) {
            tmp.delete()
            throw e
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
            val staged = inputs.map { input ->
                require(input.kind in KINDS && input.source in SOURCES)
                require(input.text != null || input.open != null)
                require((input.text?.length ?: 0) <= MAX_TEXT)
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
    }

    suspend fun trash(id: String, state: Boolean) = lock.withLock { records.trash(id, state) }

    suspend fun destroy(id: String) = lock.withLock {
        records.delete(id)
        reclaim()
    }

    suspend fun saveOriginal(out: OutputStream, hash: String) = lock.withLock {
        asset(hash).inputStream().use { transfer(it, out, MAX_ASSET) }
    }

    suspend fun export(out: OutputStream) = lock.withLock {
        Archive.write(out, records.all(), ::asset)
    }

    suspend fun import(input: InputStream) = lock.withLock {
        dirs()
        val staged = linkedMapOf<String, File>()
        try {
            val rows = Archive.read(input) { hash, stream, cap ->
                val (tmp, actual) = stage(stream, cap)
                staged[hash] = tmp
                require(hash == actual) { "Asset checksum mismatch" }
                tmp.length()
            }
            val existing = records.all().map { it.id }.toHashSet()
            require(rows.none { it.id in existing }) { "Capture identifiers already exist" }
            staged.forEach { (hash, tmp) ->
                val current = asset(hash)
                if (current.exists()) {
                    val digest = MessageDigest.getInstance("SHA-256")
                    current.inputStream().use { transfer(it, NullOutput, MAX_ASSET, digest) }
                    require(digest.digest().hex() == hash) { "Existing asset checksum mismatch" }
                }
                publish(tmp, hash)
            }
            records.insert(rows)
        } catch (e: Exception) {
            runCatching { reclaim() }
            throw e
        } finally {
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
