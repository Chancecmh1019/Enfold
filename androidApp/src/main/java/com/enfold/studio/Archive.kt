package com.enfold.studio

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal object Archive {
    private const val MAX_ROWS = 10_000
    private const val MAX_RECORD_BYTES = 16L * 1024 * 1024
    private const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
    private const val MANIFEST = "manifest.json"
    private const val RECORDS = "records.jsonl"

    fun write(out: OutputStream, rows: List<Capture>, asset: (String) -> File) {
        val hashes = rows.mapNotNull(Capture::asset).toSortedSet()
        require(rows.size <= MAX_ROWS && hashes.size <= MAX_ROWS)
        val encoded = ByteArrayOutputStream()
        rows.forEach { row ->
            val line = (row.encode().toString() + "\n").toByteArray()
            require(encoded.size().toLong() + line.size <= MAX_RECORD_BYTES)
            encoded.write(line)
        }
        val total = hashes.sumOf {
            val f = asset(it)
            require(f.isFile && f.length() <= MAX_ASSET)
            f.length()
        }
        require(total + encoded.size() + 256 <= MAX_ARCHIVE_BYTES)
        ZipOutputStream(out).use { zip ->
            zip.entry(MANIFEST) {
                write(JSONObject().put("schemaVersion", 1).put("recordCount", rows.size).toString().toByteArray())
            }
            zip.entry(RECORDS) { encoded.writeTo(this) }
            hashes.forEach { hash ->
                zip.entry("assets/$hash") {
                    asset(hash).inputStream().use { transfer(it, this, MAX_ASSET) }
                }
            }
        }
    }

    fun read(input: InputStream, stage: (String, InputStream, Long) -> Long): List<Capture> {
        val seen = mutableSetOf<String>()
        val hashes = mutableSetOf<String>()
        var remaining = MAX_ARCHIVE_BYTES
        var manifest: JSONObject? = null
        var rows: List<Capture>? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(!entry.isDirectory && seen.size < MAX_ROWS + 2 && seen.add(name))
                when (name) {
                    MANIFEST, RECORDS -> {
                        val buffer = ByteArrayOutputStream()
                        remaining -= transfer(zip, buffer, minOf(remaining, if (name == MANIFEST) 4096 else MAX_RECORD_BYTES))
                        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(buffer.toByteArray())).toString()
                        if (name == MANIFEST) manifest = JSONObject(text)
                        else {
                            val decoded = mutableListOf<Capture>()
                            text.lineSequence().filter { it.isNotBlank() }.forEach {
                                require(decoded.size < MAX_ROWS)
                                decoded += JSONObject(it).decode()
                            }
                            rows = decoded
                        }
                    }
                    else -> {
                        require(name.startsWith("assets/"))
                        val hash = name.removePrefix("assets/")
                        require(SHA.matches(hash))
                        remaining -= stage(hash, zip, minOf(MAX_ASSET, remaining))
                        hashes += hash
                    }
                }
                zip.closeEntry()
            }
        }
        val records = requireNotNull(rows)
        val info = requireNotNull(manifest)
        require(info.getInt("schemaVersion") == 1 && info.getInt("recordCount") == records.size)
        require(records.map(Capture::id).toSet().size == records.size)
        require(records.mapNotNull(Capture::asset).toSet() == hashes)
        return records
    }

    private inline fun ZipOutputStream.entry(name: String, body: ZipOutputStream.() -> Unit) {
        putNextEntry(ZipEntry(name))
        body()
        closeEntry()
    }

    private fun Capture.encode() = JSONObject()
        .put("id", id).put("kind", kind).put("source", source).put("created", created)
        .put("title", title).put("note", note).put("text", text ?: JSONObject.NULL)
        .put("name", name ?: JSONObject.NULL).put("mime", mime ?: JSONObject.NULL)
        .put("asset", asset ?: JSONObject.NULL).put("trashed", trashed)

    private fun JSONObject.string(key: String, max: Int, nullable: Boolean = false): String? {
        val raw = get(key)
        if (nullable && raw == JSONObject.NULL) return null
        require(raw is String && raw.length <= max)
        return raw
    }

    private fun JSONObject.decode(): Capture {
        val id = string("id", 36)!!
        require(UUID.fromString(id).toString() == id)
        val kind = string("kind", 8)!!
        val source = string("source", 8)!!
        require(kind in KINDS && source in SOURCES)
        val text = string("text", MAX_TEXT, true)
        val hash = string("asset", 64, true)
        require(if (kind == "text" || kind == "url") text != null && hash == null
            else text == null && hash != null && SHA.matches(hash))
        val stamp = get("created")
        val trashed = get("trashed")
        require((stamp is Int || stamp is Long) && trashed is Boolean)
        val created = (stamp as Number).toLong()
        require(created in 0..253_402_300_799_999L)
        return Capture(id, kind, source, created, string("title", 255)!!, string("note", MAX_TEXT)!!,
            text, string("name", 255, true), string("mime", 150, true), hash, trashed)
    }
}
