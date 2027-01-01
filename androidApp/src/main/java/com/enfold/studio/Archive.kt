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

internal data class CollectionBackup(
    val collections: List<ManualCollection> = emptyList(),
    val items: List<CollectionItem> = emptyList(),
)

internal object Archive {
    // A valid record fits even if every UTF-16 unit is JSON-escaped.
    // This bounds a malformed line, not the number of records in the archive.
    private const val MAX_LINE = 6 * (2 * MAX_TEXT + 2 * MAX_OCR + MAX_REVIEW + 1024) + 4096
    private const val MAX_MANIFEST_BYTES = 4096L
    private const val MANIFEST = "manifest.json"
    private const val RECORDS = "records.jsonl"
    private const val COLLECTIONS = "collections.jsonl"
    private const val ITEMS = "collection-items.jsonl"
    private const val OCR_VERSIONS = "ocr-versions.jsonl"
    private const val REVIEW_AUDIT = "review-audit.jsonl"
    private const val MAX_HISTORY_LINE = 6 * MAX_REVIEW + 4096

    suspend fun write(
        out: OutputStream, count: Long, page: suspend (String) -> List<Capture>, asset: (String) -> File,
        library: CollectionBackup = CollectionBackup(),
        ocr: suspend (String, Long) -> List<OcrVersion>,
        audit: suspend (String, Long) -> List<ReviewAudit>,
    ) {
        val hashes = linkedSetOf<String>()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(JSONObject().put("schemaVersion", 6).put("recordCount", count).toString().toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(RECORDS))
            var cursor = ""
            while (true) {
                val rows = page(cursor)
                if (rows.isEmpty()) break
                for (row in rows) {
                    zip.write(row.encode().toString().toByteArray(Charsets.UTF_8))
                    zip.write('\n'.code)
                    hashes.addAll(row.assetReferences())
                }
                cursor = rows.last().id
            }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(COLLECTIONS))
            library.collections.forEach { zip.line(JSONObject().put("id", it.id).put("name", it.name)) }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(ITEMS))
            library.items.forEach {
                zip.line(JSONObject().put("collectionId", it.collectionId).put("captureId", it.captureId))
            }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(OCR_VERSIONS))
            forEachCapture(page) { row ->
                var historyPosition = 0L
                while (true) {
                    val revisions = ocr(row.id, historyPosition)
                    if (revisions.isEmpty()) break
                    revisions.forEach { zip.line(it.encode()) }
                    historyPosition = revisions.last().position
                }
            }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(REVIEW_AUDIT))
            forEachCapture(page) { row ->
                var historyPosition = 0L
                while (true) {
                    val entries = audit(row.id, historyPosition)
                    if (entries.isEmpty()) break
                    entries.forEach { entry ->
                        if (JSONObject(entry.payload).optString("kind") != ORGANIZER_LEGACY_BLOCK_KIND) zip.line(entry.encode())
                    }
                    historyPosition = entries.last().position
                }
            }
            zip.closeEntry()
            for (hash in hashes) {
                zip.putNextEntry(ZipEntry("assets/$hash"))
                asset(hash).inputStream().use { transfer(it, zip, MAX_ASSET) }
                zip.closeEntry()
            }
        }
    }

    private suspend fun forEachCapture(page: suspend (String) -> List<Capture>, use: suspend (Capture) -> Unit) {
        var cursor = ""
        while (true) {
            val rows = page(cursor)
            if (rows.isEmpty()) return
            rows.forEach { use(it) }
            cursor = rows.last().id
        }
    }

    private fun ZipOutputStream.line(value: JSONObject) {
        write(value.toString().toByteArray(Charsets.UTF_8))
        write('\n'.code)
    }

    suspend fun read(
        input: InputStream,
        spool: OutputStream, historySpool: OutputStream,
        onRecord: suspend (Capture) -> Unit = {},
        onEntrySize: (Long) -> Unit = {},
        stage: suspend (String, InputStream, Long) -> Unit,
    ): CollectionBackup {
        val seen = mutableSetOf<String>()
        val hashes = mutableSetOf<String>()
        val required = mutableSetOf<String>()
        val ids = mutableSetOf<String>()
        val collections = linkedMapOf<String, ManualCollection>()
        val versions = hashMapOf<String, Long>()
        val audit = hashMapOf<String, Long>()
        val organizerHistory = hashMapOf<String, OrganizerArchiveSequence>()
        var embeddedHistoryFound = false
        var voiceReferenceFound = false
        fun writeHistory(kind: String, value: JSONObject, captureId: String, position: Long) {
            val preceding = if (kind == OCR_VERSIONS) versions else audit
            require(position > preceding.getOrDefault(captureId, 0L)) { "Repeated or unordered history position" }
            preceding[captureId] = position
            historySpool.write(value.put("stream", kind).toString().toByteArray(Charsets.UTF_8))
            historySpool.write('\n'.code)
        }
        fun stageAudit(row: ReviewAudit) {
            val data = JSONObject(row.payload)
            require(data.optString("kind") != ORGANIZER_LEGACY_BLOCK_KIND) { "Unexpected device-local history marker" }
            data.organizerHistoryPart()?.let { part ->
                organizerHistory.getOrPut(row.captureId, ::OrganizerArchiveSequence).accept(part)
            }
            writeHistory(REVIEW_AUDIT, row.encode(), row.captureId, row.position)
        }
        val items = linkedSetOf<CollectionItem>()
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
                        required.addAll(row.assetReferences())
                        if (row.voiceAsset != null) voiceReferenceFound = true
                        val parts = splitCaptureHistory(row.id, row.review)
                        if (parts.review != row.review) embeddedHistoryFound = true
                        parts.versions.forEach { writeHistory(OCR_VERSIONS, it.encode(), it.captureId, it.position) }
                        parts.audit.forEach(::stageAudit)
                        val normalized = row.copy(review = parts.review)
                        onRecord(normalized)
                        spool.write(normalized.encode().toString().toByteArray(Charsets.UTF_8))
                        spool.write('\n'.code)
                    }
                    OCR_VERSIONS -> forEachJson(zip, MAX_HISTORY_LINE) {
                        val row = it.decodeVersion()
                        writeHistory(OCR_VERSIONS, row.encode(), row.captureId, row.position)
                    }
                    REVIEW_AUDIT -> forEachJson(zip, MAX_HISTORY_LINE) {
                        stageAudit(it.decodeAudit())
                    }
                    COLLECTIONS -> forEachJson(zip, 2048) { value ->
                        val id = value.uuid("id")
                        val label = requireNotNull(value.string("name", MAX_COLLECTION_NAME))
                        require(label.isNotBlank() && id !in collections) { "Invalid collection" }
                        collections[id] = ManualCollection(id, label)
                    }
                    ITEMS -> forEachJson(zip, 512) { value ->
                        require(items.add(CollectionItem(value.uuid("collectionId"), value.uuid("captureId")))) {
                            "Repeated collection membership"
                        }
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
                check(entry.size >= 0L) { "Unknown uncompressed entry size" }
                onEntrySize(entry.size)
            }
        }
        val info = requireNotNull(manifest)
        val version = info.getInt("schemaVersion")
        require(RECORDS in seen && version in 1..6 && info.getLong("recordCount") == ids.size.toLong())
        require(if (version >= 3) COLLECTIONS in seen && ITEMS in seen else COLLECTIONS !in seen && ITEMS !in seen)
        require(if (version >= 5) OCR_VERSIONS in seen && REVIEW_AUDIT in seen && !embeddedHistoryFound
            else OCR_VERSIONS !in seen && REVIEW_AUDIT !in seen)
        organizerHistory.values.forEach(OrganizerArchiveSequence::finish)
        require(versions.keys.all { it in ids } && audit.keys.all { it in ids }) {
            "History refers to an absent capture"
        }
        require(items.all { it.collectionId in collections && it.captureId in ids }) {
            "Collection membership refers to an absent record"
        }
        require(!voiceReferenceFound || version >= 6) { "Voice attachments require backup version 6" }
        require(required == hashes) { "Backup contents do not match record references" }
        return CollectionBackup(collections.values.toList(), items.toList())
    }

    // The reader is scoped to an entry. Closing it here would close the whole ZIP.
    suspend fun forEachRecord(input: InputStream, consume: suspend (Capture) -> Unit) =
        forEachJson(input, MAX_LINE) { consume(it.decode()) }

    suspend fun forEachHistory(
        input: InputStream, onVersion: suspend (OcrVersion) -> Unit, onAudit: suspend (ReviewAudit) -> Unit,
    ) = forEachJson(input, MAX_HISTORY_LINE) {
        when (it.getString("stream")) {
            OCR_VERSIONS -> onVersion(it.decodeVersion())
            REVIEW_AUDIT -> onAudit(it.decodeAudit())
            else -> error("Unknown staged history stream")
        }
    }

    private fun JSONObject.position(): Long = get("position").let {
        require(it is Int || it is Long)
        (it as Number).toLong().also { position -> require(position > 0 && position < Long.MAX_VALUE) }
    }

    private fun OcrVersion.encode() = JSONObject().put("captureId", captureId).put("position", position)
        .put("id", id).put("text", text).put("manual", manual).put("recordedAt", recordedAt)

    private fun JSONObject.decodeVersion(): OcrVersion {
        val manual = get("manual")
        require(manual is Boolean)
        val time = string("recordedAt", 64)!!
        java.time.Instant.parse(time)
        return OcrVersion(uuid("captureId"), position(), uuid("id"), string("text", MAX_OCR)!!, manual, time)
    }

    private fun ReviewAudit.encode() = JSONObject().put("captureId", captureId).put("position", position)
        .put("payload", payload)

    private fun JSONObject.decodeAudit(): ReviewAudit = ReviewAudit(uuid("captureId"), position(),
        string("payload", MAX_REVIEW)!!.also { JSONObject(it) })

    private suspend fun forEachJson(input: InputStream, maxLine: Int, consume: suspend (JSONObject) -> Unit) {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8.newDecoder()))
        val line = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            for (i in 0 until read) {
                val ch = buffer[i]
                if (ch == '\n') {
                    if (line.isNotBlank()) consume(JSONObject(line.toString()))
                    line.setLength(0)
                } else {
                    require(line.length < maxLine) { "Backup record exceeds maximum field encoding" }
                    line.append(ch)
                }
            }
        }
        if (line.isNotBlank()) consume(JSONObject(line.toString()))
    }

    private fun Capture.encode() = JSONObject()
        .put("id", id).put("kind", kind).put("source", source).put("created", created)
        .put("title", title).put("note", note).put("text", text ?: JSONObject.NULL)
        .put("name", name ?: JSONObject.NULL).put("mime", mime ?: JSONObject.NULL)
        .put("asset", asset ?: JSONObject.NULL).put("trashed", trashed)
        .put("voiceAsset", voiceAsset ?: JSONObject.NULL)
        .put("ocrText", ocrText ?: JSONObject.NULL)
        .put("ocrCorrection", ocrCorrection ?: JSONObject.NULL)
        .put("ocrPartial", ocrPartial)
        .put("review", review).put("excluded", excluded)

    private fun JSONObject.string(key: String, max: Int, nullable: Boolean = false): String? {
        val raw = get(key)
        if (nullable && raw == JSONObject.NULL) return null
        require(raw is String && raw.length <= max)
        return raw
    }

    private fun JSONObject.uuid(key: String): String {
        val value = requireNotNull(string(key, 36))
        require(UUID.fromString(value).toString() == value)
        return value
    }

    private fun JSONObject.decode(): Capture {
        val id = uuid("id")
        val kind = string("kind", 8)!!
        val source = string("source", 8)!!
        require(kind in KINDS && source in SOURCES)
        val text = string("text", MAX_TEXT, true)
        val hash = string("asset", 64, true)
        require(if (kind == "text" || kind == "url") text != null && hash == null
            else text == null && hash != null && SHA.matches(hash))
        val voiceHash = if (has("voiceAsset")) string("voiceAsset", 64, true) else null
        require(voiceHash == null || kind in setOf("image", "pdf") && SHA.matches(voiceHash))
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
        val review = if (has("review")) requireNotNull(string("review", MAX_REVIEW)) else "{}"
        val excluded = if (has("excluded")) get("excluded") as Boolean else false
        val details = reviewData(review)
        require(details.optString("zone") != "private" || excluded)
        return Capture(id, kind, source, created, string("title", 255)!!, string("note", MAX_TEXT)!!,
            text, string("name", 255, true), string("mime", 150, true), hash, trashed,
            ocrText = ocrText, ocrCorrection = ocrCorrection,
            ocrState = if (ocrText != null) "done" else "idle", ocrPartial = partial, review = review, excluded = excluded, voiceAsset = voiceHash)
    }
}
