package com.enfold.studio

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal object Archive {
    // A valid record fits even if every UTF-16 unit is JSON-escaped.
    // This bounds a malformed line, not the number of records in the archive.
    private const val MAX_LINE = 6 * (2 * MAX_TEXT + 2 * MAX_OCR + 1024) + 4096
    private const val MAX_MANIFEST_BYTES = 4096L
    private const val MANIFEST = "manifest.json"
    private const val RECORDS = "records.jsonl"

    suspend fun write(
        out: OutputStream, count: Long, page: suspend (String) -> List<Capture>, asset: (String) -> File,
    ) {
        val hashes = linkedSetOf<String>()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(JSONObject().put("schemaVersion", 2).put("recordCount", count).toString().toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(RECORDS))
            var cursor = ""
            while (true) {
                val rows = page(cursor)
                if (rows.isEmpty()) break
                for (row in rows) {
                    zip.write(row.encode().toString().toByteArray(Charsets.UTF_8))
                    zip.write('\n'.code)
                    row.asset?.let { hashes.add(it) }
                }
                cursor = rows.last().id
            }
            zip.closeEntry()
            for (hash in hashes) {
                zip.putNextEntry(ZipEntry("assets/$hash"))
                asset(hash).inputStream().use { transfer(it, zip, MAX_ASSET) }
                zip.closeEntry()
            }
        }
    }

    suspend fun read(
        input: InputStream, spool: OutputStream, stage: (String, InputStream, Long) -> Unit,
    ) {
        val seen = mutableSetOf<String>()
        val hashes = mutableSetOf<String>()
        val required = mutableSetOf<String>()
        val ids = mutableSetOf<String>()
        var manifest: JSONObject? = null
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(!entry.isDirectory && seen.add(name)) { "Invalid or repeated ZIP entry" }
                when (name) {
                    MANIFEST -> {
                        val buffer = ByteArrayOutputStream()
                        transfer(zip, buffer, MAX_MANIFEST_BYTES)
                        manifest = JSONObject(Charsets.UTF_8.newDecoder()
                            .decode(java.nio.ByteBuffer.wrap(buffer.toByteArray())).toString())
                    }
                    RECORDS -> forEachRecord(zip) { row ->
                        require(ids.add(row.id)) { "Repeated record ID within backup" }
                        row.asset?.let { required.add(it) }
                        spool.write(row.encode().toString().toByteArray(Charsets.UTF_8))
                        spool.write('\n'.code)
                    }
                    else -> {
                        require(name.startsWith("assets/"))
                        val hash = name.removePrefix("assets/")
                        require(SHA.matches(hash))
                        require(entry.size <= MAX_ASSET)
                        stage(hash, zip, entry.size)
                        hashes += hash
                    }
                }
                zip.closeEntry()
            }
        }
        val info = requireNotNull(manifest)
        require(RECORDS in seen && info.getInt("schemaVersion") in 1..2 && info.getLong("recordCount") == ids.size.toLong())
        require(required == hashes) { "Backup contents do not match record references" }
    }

    // The reader is scoped to an entry. Closing it here would close the whole ZIP.
    suspend fun forEachRecord(input: InputStream, consume: suspend (Capture) -> Unit) {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8.newDecoder()))
        val line = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            for (i in 0 until read) {
                val ch = buffer[i]
                if (ch == '\n') {
                    if (line.isNotBlank()) consume(JSONObject(line.toString()).decode())
                    line.setLength(0)
                } else {
                    require(line.length < MAX_LINE) { "Backup record exceeds maximum field encoding" }
                    line.append(ch)
                }
            }
        }
        if (line.isNotBlank()) consume(JSONObject(line.toString()).decode())
    }

    private fun Capture.encode() = JSONObject()
        .put("id", id).put("kind", kind).put("source", source).put("created", created)
        .put("title", title).put("note", note).put("text", text ?: JSONObject.NULL)
        .put("name", name ?: JSONObject.NULL).put("mime", mime ?: JSONObject.NULL)
        .put("asset", asset ?: JSONObject.NULL).put("trashed", trashed)
        .put("ocrText", ocrText ?: JSONObject.NULL)
        .put("ocrCorrection", ocrCorrection ?: JSONObject.NULL)
        .put("ocrPartial", ocrPartial)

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
        // Version 1 did not have OCR fields. Work tickets are device-local and never exported.
        val ocrText = if (has("ocrText")) string("ocrText", MAX_OCR, true) else null
        val ocrCorrection = if (has("ocrCorrection")) string("ocrCorrection", MAX_OCR, true) else null
        require((ocrText == null && ocrCorrection == null) || kind in setOf("image", "pdf"))
        val partial = if (has("ocrPartial")) get("ocrPartial").let {
            require(it is Boolean)
            it
        } else false
        require(!partial || ocrText != null)
        return Capture(id, kind, source, created, string("title", 255)!!, string("note", MAX_TEXT)!!,
            text, string("name", 255, true), string("mime", 150, true), hash, trashed,
            ocrText = ocrText, ocrCorrection = ocrCorrection,
            ocrState = if (ocrText != null) "done" else "idle", ocrPartial = partial)
    }
}
