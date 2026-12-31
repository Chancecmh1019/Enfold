package com.enfold.studio

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import org.json.JSONException
import org.json.JSONObject

private const val MAX_MANIFEST_BYTES = 16 * 1024
private const val MAX_PACKAGE_BYTES = 2147483648L

internal val heavyJob = Mutex()
internal class ModelFiles(private val root: File) {
    /** A valid manifest is not proof that its payload is safe or compatible with a runtime. */
    data class Entry(val directory: File, val identity: String?, val size: Long?) {
        val indexed get() = identity != null && size != null
    }

    fun entries(): List<Entry> = root.listFiles().orEmpty()
        .filter { SHA.matches(it.name) && Files.isDirectory(it.toPath(), NOFOLLOW_LINKS) }
        .sortedByDescending { it.lastModified() }
        .map { directory ->
            try {
                readEntry(directory)
            } catch (_: IOException) {
                Entry(directory, null, null)
            } catch (_: IllegalArgumentException) {
                Entry(directory, null, null)
            } catch (_: JSONException) {
                Entry(directory, null, null)
            }
        }

    fun packages(): List<File> = entries().filter { it.indexed }.map { it.directory }

    private fun readEntry(directory: File): Entry {
        require(directory.parentFile == root && SHA.matches(directory.name))
        require(Files.isDirectory(directory.toPath(), NOFOLLOW_LINKS))
        val manifest = File(directory, "manifest.json")
        val packageFile = File(directory, "package")
        require(Files.isRegularFile(manifest.toPath(), NOFOLLOW_LINKS))
        require(Files.isRegularFile(packageFile.toPath(), NOFOLLOW_LINKS))
        val buffer = ByteArray(MAX_MANIFEST_BYTES + 1)
        var read = 0
        manifest.inputStream().use { input ->
            while (read < buffer.size) {
                val count = input.read(buffer, read, buffer.size - read)
                if (count < 0) break
                read += count
            }
        }
        require(read <= MAX_MANIFEST_BYTES)
        val meta = JSONObject(String(buffer, 0, read, Charsets.UTF_8))
        require(meta.opt("version") == 1 && meta.opt("network") == false)
        require(meta.opt("sha256") == directory.name)
        val identity = meta.opt("identity") as? String
        require(!identity.isNullOrBlank())
        val size = when (val value = meta.opt("bytes")) {
            is Int -> value.toLong()
            is Long -> value
            else -> throw IllegalArgumentException("Invalid model size")
        }
        require(size in 1..MAX_PACKAGE_BYTES && packageFile.length() == size)
        return Entry(directory, identity, size)
    }

    suspend fun verifiedPayload(directory: File): File {
        val entry = readEntry(directory)
        val packageFile = File(directory, "package")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        packageFile.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= requireNotNull(entry.size))
                digest.update(buffer, 0, count)
            }
        }
        require(total == entry.size && digest.digest().hex() == directory.name)
        return packageFile
    }

    suspend fun install(input: InputStream, checksum: String, identity: String): File {
        require(SHA.matches(checksum) && identity.isNotBlank())
        check(root.isDirectory || root.mkdirs())
        val stage = Files.createTempDirectory(root.toPath(), ".pending-").toFile()
        try {
            val md = MessageDigest.getInstance("SHA-256")
            var size = 0L
            File(stage, "package").outputStream().use { out ->
                val buffer = ByteArray(65536)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= MAX_PACKAGE_BYTES && root.usableSpace > 33554432L)
                    md.update(buffer, 0, count)
                    out.write(buffer, 0, count)
                }
                out.fd.sync()
            }
            require(size > 0 && md.digest().hex() == checksum)
            val target = File(root, checksum)
            require(!Files.exists(target.toPath(), NOFOLLOW_LINKS))
            val meta = JSONObject().put("version", 1).put("identity", identity)
                .put("sha256", checksum).put("bytes", size).put("network", false)
            val manifest = meta.toString().toByteArray(Charsets.UTF_8)
            require(manifest.size <= MAX_MANIFEST_BYTES)
            File(stage, "manifest.json").outputStream().use { out ->
                out.write(manifest)
                out.fd.sync()
            }
            currentCoroutineContext().ensureActive()
            Files.move(stage.toPath(), target.toPath(), ATOMIC_MOVE)
            return target
        } finally { stage.deleteRecursively() }
    }
}
