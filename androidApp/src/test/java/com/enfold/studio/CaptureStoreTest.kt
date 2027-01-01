package com.enfold.studio

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CaptureStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    internal class MemoryRecords : Records {
        private val ocrHistory = mutableListOf<OcrVersion>()
        private val auditHistory = mutableListOf<ReviewAudit>()
        override suspend fun ocrVersions(captureId: String, offset: Int, limit: Int) =
            ocrHistory.filter { it.captureId == captureId }.sortedByDescending { it.position }.drop(offset).take(limit)
        override suspend fun reviewAudit(captureId: String, offset: Int, limit: Int) =
            auditHistory.filter { it.captureId == captureId }.sortedByDescending { it.position }.drop(offset).take(limit)
        override suspend fun ocrVersionsAfter(captureId: String, position: Long) =
            ocrHistory.filter { it.captureId == captureId && it.position > position }.sortedBy { it.position }.take(16)
        override suspend fun reviewAuditAfter(captureId: String, position: Long) =
            auditHistory.filter { it.captureId == captureId && it.position > position }.sortedBy { it.position }.take(16)
        override suspend fun lastOcrVersionPosition(captureId: String) =
            ocrHistory.filter { it.captureId == captureId }.maxOfOrNull { it.position } ?: 0L
        override suspend fun lastReviewAuditPosition(captureId: String) =
            auditHistory.filter { it.captureId == captureId }.maxOfOrNull { it.position } ?: 0L
        override suspend fun hasOcrVersion(captureId: String, id: String) =
            ocrHistory.any { it.captureId == captureId && it.id == id }
        override suspend fun putOcrVersion(version: OcrVersion) {
            check(version.captureId in rows && ocrHistory.none {
                it.captureId == version.captureId && (it.position == version.position || it.id == version.id)
            })
            ocrHistory += version
        }
        override suspend fun putReviewAudit(entries: List<ReviewAudit>) {
            entries.forEach { entry ->
                check(entry.captureId in rows && auditHistory.none {
                    it.captureId == entry.captureId && it.position == entry.position
                })
                auditHistory += entry
            }
        }

        override suspend fun writeReview(id: String, review: String, excluded: Boolean) {
            rows[id] = rows.getValue(id).copy(review = review, excluded = excluded)
        }
        override suspend fun updateOcr(row: Capture) {
            rows[row.id] = row
            index[row.id] = row.grams().map(SearchGram::gram).toSet()
        }
        val rows = linkedMapOf<String, Capture>()
        val index = mutableMapOf<String, Set<String>>()
        private val named = linkedMapOf<String, ManualCollection>()
        private val membership = linkedSetOf<CollectionItem>()
        override suspend fun collections() = named.values.toList()
        override suspend fun collectionItems() = membership.toList()
        override suspend fun putCollection(collection: ManualCollection) {
            check(named.putIfAbsent(collection.id, collection) == null)
        }
        override suspend fun renameCollection(id: String, name: String) {
            named.computeIfPresent(id) { _, old -> old.copy(name = name) }
        }
        override suspend fun deleteCollection(id: String) {
            named.remove(id)
            membership.removeAll { it.collectionId == id }
        }
        override suspend fun putCollectionItem(item: CollectionItem) {
            require(item.captureId in rows && item.collectionId in named)
            membership.add(item)
        }
        override suspend fun removeCollectionItem(collectionId: String, captureId: String) {
            membership.remove(CollectionItem(collectionId, captureId))
        }
        override suspend fun list(trashed: Boolean) = rows.values.filter { it.trashed == trashed }
        override suspend fun match(trashed: Boolean, gram: String) =
            list(trashed).filter { gram in index[it.id].orEmpty() }
        override suspend fun count() = rows.size.toLong()
        override suspend fun pageAfter(id: String) =
            rows.values.asSequence().filter { it.id > id }.sortedBy(Capture::id).take(32).toList()
        override suspend fun assetHashes() = rows.values.flatMap(Capture::assetReferences).distinct()
        override suspend fun attachVoice(id: String, hash: String): Int {
            val row = rows[id]?.takeIf { it.canRecognize() && !it.trashed && it.voiceAsset == null } ?: return 0
            rows[id] = row.copy(voiceAsset = hash)
            return 1
        }
        override suspend fun exists(id: String) = id in rows
        override suspend fun <T> atomically(work: suspend () -> T): T {
            val previousOcrHistory = ocrHistory.toList()
            val previousAuditHistory = auditHistory.toList()
            val previousRows = rows.toMap()
            val previousIndex = index.toMap()
            val previousNamed = named.toMap()
            val previousMembership = membership.toSet()
            try {
                return work()
            } catch (failure: Throwable) {
                ocrHistory.clear()
                ocrHistory.addAll(previousOcrHistory)
                auditHistory.clear()
                auditHistory.addAll(previousAuditHistory)
                rows.clear()
                rows.putAll(previousRows)
                index.clear()
                index.putAll(previousIndex)
                named.clear()
                named.putAll(previousNamed)
                membership.clear()
                membership.addAll(previousMembership)
                throw failure
            }
        }
        override suspend fun insert(rows: List<Capture>) {
            require(rows.none { it.id in this.rows })
            rows.forEach {
                this.rows[it.id] = it
                index[it.id] = it.grams().map(SearchGram::gram).toSet()
            }
        }
        override suspend fun edit(id: String, title: String, note: String) {
            val row = rows.getValue(id).copy(title = title, note = note)
            rows[id] = row
            index[id] = row.grams().map(SearchGram::gram).toSet()
        }
        override suspend fun trash(id: String, trashed: Boolean) {
            rows[id] = rows.getValue(id).copy(trashed = trashed)
        }
        override suspend fun delete(id: String) {
            if (rows[id]?.trashed == true) {
                rows.remove(id); index.remove(id)
                ocrHistory.removeAll { it.captureId == id }
                auditHistory.removeAll { it.captureId == id }
                membership.removeAll { it.captureId == id }
            }
        }
    }

    @Test fun trashOperationsRestoreAndUnlinkOnlyUnreferencedFiles() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(file("shared"), file("shared"), file("unique")))
        val (first, second, third) = records.rows.values.toList()
        val shared = store.asset(first.asset!!)
        val unique = store.asset(third.asset!!)
        assertEquals(second.asset, first.asset)
        store.trashSelected(setOf(first.id, third.id))
        store.restoreSelected(setOf(third.id))
        assertFalse(records.rows.getValue(third.id).trashed)
        assertTrue(unique.isFile)

        assertEquals(listOf(first.id), store.destroySelected(setOf(first.id, second.id, third.id)))
        assertFalse(first.id in records.rows)
        assertTrue(shared.isFile)
        assertTrue(unique.isFile)

        store.trashSelected(setOf(second.id, third.id))
        assertEquals(setOf(second.id, third.id), store.destroySelected(setOf(second.id, third.id)).toSet())
        assertFalse(shared.exists())
        assertFalse(unique.exists())
        assertTrue(records.rows.isEmpty())
    }

    @Test fun stagesOrganizerForEveryNewCaptureButNeverDropsAnOriginalOnQueueFailure() = runBlocking {
        val (_, records, store) = fixture()
        val staged = mutableListOf<Capture>()
        store.stageNewOrganization = { rows ->
            check(rows.none { it.id in records.rows })
            staged += rows
            throw IOException("Organizer journal unavailable")
        }
        store.capture(listOf(
            CaptureInput("text", "entry", text = "Meeting"),
            CaptureInput("url", "entry", text = "https://example.com/"),
            CaptureInput("image", "photo", name = "photo.jpg", mime = "image/jpeg") { byteArrayOf(1).inputStream() },
            CaptureInput("pdf", "file", name = "letter.pdf", mime = "application/pdf") { byteArrayOf(2).inputStream() },
            CaptureInput("file", "entry", name = "voice.wav", mime = "audio/wav") { byteArrayOf(3).inputStream() },
        ))
        assertEquals(5, staged.size)
        assertEquals(staged.map(Capture::id).toSet(), records.rows.keys)
        assertEquals(listOf("queued", "queued"), staged.filter(Capture::canRecognize).map(Capture::ocrState))
    }

    @Test fun batchTrashMovesOnlySelectedItemsAndKeepsTheirAttachments() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(
            CaptureInput("text", "entry", text = "first"),
            CaptureInput("file", "entry", name = "note.txt", mime = "text/plain",
                open = { "original".byteInputStream() }),
            CaptureInput("text", "entry", text = "keep"),
        ))
        val kept = records.rows.values.single { it.text == "keep" }
        val attachment = records.rows.values.single { it.asset != null }
        val moved = records.rows.keys - kept.id
        store.trashSelected(moved)
        assertEquals(moved, store.list(true, "").map(Capture::id).toSet())
        assertEquals(listOf(kept.id), store.list(false, "").map(Capture::id))
        assertEquals("original", store.asset(requireNotNull(attachment.asset)).readText())
        store.trash(attachment.id, false)
        assertTrue(store.list(false, "").any { it.id == attachment.id })
    }

    @Test fun readableExportPagesAndEscapesCellsWithoutChangingOriginals() = runBlocking {
        val (_, records, store) = fixture()
        repeat(4) { page ->
            store.capture(List(50) { CaptureInput("text", "entry", text = "  =SUM($page,$it)") })
        }
        store.trash(records.rows.keys.first(), true)
        val csv = ByteArrayOutputStream()
        store.readable(csv, Readable.Csv)
        assertEquals(200, csv.toString("UTF-8").lineSequence().count { it.isNotEmpty() })
        assertTrue(csv.toString("UTF-8").contains("\"'  =SUM("))
        val original = ByteArrayOutputStream()
        store.readable(original, Readable.Originals)
        ZipInputStream(original.toByteArray().inputStream()).use { zip ->
            repeat(199) {
                assertTrue(zip.nextEntry.name.endsWith(".txt"))
                assertTrue(zip.readBytes().decodeToString().startsWith("  =SUM("))
            }
            assertNull(zip.nextEntry)
        }
    }

    @Test fun markdownExportIncludesEveryOrganizedRevisionButKeepsPrivateDraftsLocal() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(CaptureInput("text", "entry", text = "Original capture"),
            CaptureInput("text", "entry", text = "Private capture")))
        val (row, privateRow) = records.rows.values.toList()
        records.rows[privateRow.id] = privateRow.copy(review = """{"zone":"private"}""")
        val history = OrganizerTextHistory(temporary.newFolder())
        val first = checkNotNull(history.save(row.id, null, "Machine draft", "First edit"))
        history.save(row.id, first.number, "Machine draft", "Last edit\n    Indented")
        history.save(privateRow.id, null, "Private baseline", "Private organized draft")
        val output = ByteArrayOutputStream()
        store.readable(output, Readable.Markdown) { capture, emit -> history.exportSections(capture.id, emit) }
        val text = output.toString("UTF-8")
        listOf("Original capture", "Machine draft", "First edit", "Last edit", "        Indented")
            .forEach { assertTrue(it, it in text) }
        assertFalse("Private organized draft" in text)
        assertEquals("Original capture", records.rows[row.id]?.text)
        assertEquals("Private capture", records.rows[privateRow.id]?.text)
    }

    @Test fun evidenceCsvLinksExactUtf16SpansAndOmitsPrivateCaptures() = runBlocking {
        val (_, records, store) = fixture()
        fun text(value: String) = CaptureInput("text", "entry", text = value)
        val original = "𠀀one\r\n\n =SUM(1,2)\rfinal"
        store.capture(listOf(text(original), text("Private input"), text("Excluded input"), text("Trashed input")))
        val (item, privateRow, excluded, trashed) = records.rows.values.toList()
        records.rows[privateRow.id] = privateRow.copy(review = """{"zone":"private"}""")
        records.rows[excluded.id] = excluded.copy(excluded = true)
        store.trash(trashed.id, true)
        // The OCR and human correction must keep their own coordinates and content.
        store.capture(listOf(CaptureInput("image", "photo", name = "page.png") { "image".byteInputStream() }))
        val image = records.rows.values.last()
        records.rows[image.id] = image.copy(ocrText = "Amount: NT$30", ocrCorrection = "Amount: NT$32")

        val bytes = ByteArrayOutputStream()
        store.readable(bytes, Readable.Evidence)
        val lines = bytes.toString("UTF-8").lineSequence().filter(String::isNotBlank).toList()
        assertEquals(6, lines.size)
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(original.toByteArray()).hex()
        val prefix = listOf(item.id, java.time.Instant.ofEpochMilli(item.created).toString(), "text", "entry",
            "", "original", digest)
        val expected = listOf(
            listOf("0", "5", "𠀀one"),
            listOf("8", "18", " =SUM(1,2)"),
            listOf("19", "24", "final"),
        )
        expected.forEach { tail -> assertTrue((prefix + tail).csv().trimEnd() in lines) }
        assertTrue(lines.any { it.contains("\"ocr\"") && it.contains("\"Amount: NT\$30\"") })
        assertTrue(lines.any { it.contains("\"ocr_correction\"") && it.contains("\"Amount: NT\$32\"") })
        assertFalse(lines.any { it.contains(privateRow.id) || it.contains(excluded.id) || it.contains(trashed.id) })
        assertEquals(original, records.rows.getValue(item.id).text)
    }

    @Test fun reviewBackupRoundTripAndLegacyVersions() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(CaptureInput("text", "entry", text = "明天 14:35")))
        val item = records.rows.values.single()
        store.saveReview(item, """{"zone":"private"}""", true)
        assertTrue(runCatching { store.saveReview(item, "{}", false) }.isFailure)
        val zip = ByteArrayOutputStream()
        store.export(zip)
        val (_, copy, target) = fixture()
        target.import(zip.toByteArray().inputStream())
        assertEquals(records.rows, copy.rows)
        for (v in 2..3) {
            val old = ByteArrayOutputStream()
            ZipOutputStream(old).use { out ->
                fun entry(name: String, data: String) {
                    out.putNextEntry(ZipEntry(name))
                    out.write(data.toByteArray())
                    out.closeEntry()
                }
                entry("manifest.json", """{"schemaVersion":$v,"recordCount":1}""")
                entry("records.jsonl", """{"id":"${item.id}","kind":"text","source":"entry","created":1,"title":"a","note":"","text":"saved","asset":null,"name":null,"mime":null,"trashed":false,"ocrText":null,"ocrCorrection":null}""")
                if (v == 3) {
                    entry("collections.jsonl", "")
                    entry("collection-items.jsonl", "")
                }
            }
            val (_, legacy, previous) = fixture()
            previous.import(old.toByteArray().inputStream())
            assertEquals("saved", legacy.rows.getValue(item.id).text)
            assertEquals("{}", legacy.rows.getValue(item.id).review)
        }
    }

    @Test fun localDatesRequireUnambiguousInput() {
        val day = java.time.LocalDate.of(2026, 12, 31)
        assertEquals(day.plusDays(1), LocaleParser.parse("明天 09:00", day).date)
        assertEquals(day, LocaleParser.parse("民國115年12月31日", day).date)
        assertEquals("14:30", LocaleParser.parse("明天下午2:30", day).time.toString())
        assertNull(LocaleParser.parse("明天或後天", day).date)
        assertNull(LocaleParser.parse("2026-02-29", day).date)
        assertEquals("14:00", LocaleParser.parse("tomorrow 2:00 PM", day).time.toString())
    }

    private fun fixture(): Triple<File, MemoryRecords, CaptureStore> {
        val root = temporary.newFolder()
        val records = MemoryRecords()
        return Triple(root, records, CaptureStore(root, records) {})
    }

    private fun file(content: String = "original bytes") =
        CaptureInput("file", "file", name = "臺灣備忘.txt", mime = "text/plain") { content.byteInputStream() }

    @Test fun compoundCaptureKeepsOriginalOcrNoteAndVoiceThroughBackup() = runBlocking {
        val (_, records, source) = fixture()
        val original = byteArrayOf(1, 2, 3)
        val voice = wavHeader(4) + byteArrayOf(9, 8, 7, 6)
        source.capture(listOf(CaptureInput("image", "share", name = "screen.png", mime = "image/png") {
            original.inputStream()
        }))
        val parent = records.rows.values.single()
        source.edit(parent.id, "Screen", "A local note")
        records.updateOcr(records.rows.getValue(parent.id).copy(ocrText = "Recognized text", ocrState = "done"))
        source.attachVoice(parent.id, voice.inputStream())
        val attached = records.rows.values.single()
        assertArrayEquals(original, source.asset(requireNotNull(attached.asset)).readBytes())
        assertArrayEquals(voice, source.asset(requireNotNull(attached.voiceAsset)).readBytes())
        assertEquals(attached.voiceAsset, source.transcriptionSource(parent.id))
        assertTrue(runCatching { source.attachVoice(parent.id, voice.inputStream()) }.isFailure)

        val backup = ByteArrayOutputStream()
        source.export(backup, BackupScope.Items(setOf(parent.id)))
        val (_, restoredRecords, restored) = fixture()
        restored.import(backup.toByteArray().inputStream())
        val imported = restoredRecords.rows.values.single()
        assertEquals("A local note", imported.note)
        assertEquals("Recognized text", imported.ocrText)
        assertEquals(attached.voiceAsset, imported.voiceAsset)
        assertArrayEquals(voice, restored.asset(requireNotNull(imported.voiceAsset)).readBytes())
        restored.trash(parent.id, true)
        restored.destroy(parent.id)
        assertFalse(restored.asset(requireNotNull(imported.voiceAsset)).exists())
    }

    @Test fun sharedVoiceBytesStayUntilTheLastParentIsRemoved() = runBlocking {
        val (_, records, source) = fixture()
        val voice = wavHeader(4) + byteArrayOf(5, 4, 3, 2)
        source.capture(List(2) { n ->
            CaptureInput("image", "share", name = "screen-$n.png") { byteArrayOf(n.toByte()).inputStream() }
        })
        val ids = records.rows.keys.toList()
        ids.forEach { source.attachVoice(it, voice.inputStream()) }
        val hash = records.rows.getValue(ids[1]).voiceAsset!!
        source.trash(ids[0], true)
        source.destroy(ids[0])
        assertArrayEquals(voice, source.asset(hash).readBytes())
        source.trash(ids[1], true)
        assertTrue(runCatching { source.attachVoice(ids[1], voice.inputStream()) }.isFailure)
        source.destroy(ids[1])
        assertFalse(source.asset(hash).exists())
    }

    @Test fun interruptedRestoreRollsBackPublishedAssetsAndCanBeRetried() = runBlocking {
        val (_, sourceRows, source) = fixture()
        source.capture(listOf(file("already present"), file("new restore asset")))
        val (shared, incoming) = sourceRows.rows.values.toList()
        val collection = source.createCollection("Restored collection")
        source.setCollectionItem(collection, incoming.id, true)
        val bytes = ByteArrayOutputStream().also { source.export(it) }.toByteArray()

        val root = temporary.newFolder()
        val records = MemoryRecords()
        val interruption = AssertionError("Simulated failure after restoring collection membership")
        var interrupt = true
        val failingRecords = object : Records by records {
            override suspend fun putCollectionItem(item: CollectionItem) {
                records.putCollectionItem(item)
                if (interrupt) throw interruption
            }
        }
        val destination = CaptureStore(root, failingRecords) {}
        destination.capture(listOf(file("already present")))
        val before = records.rows.toMap()
        val stableRevision = destination.changes.value
        val sharedAsset = destination.asset(checkNotNull(shared.asset))
        val incomingAsset = destination.asset(checkNotNull(incoming.asset))

        val preview = destination.prepareRestore(bytes.inputStream())
        assertEquals(2L, preview.preview.itemCount)
        assertFalse(incomingAsset.exists())
        assertSame(interruption, runCatching { destination.importPrepared(preview) }.exceptionOrNull())
        assertEquals(before, records.rows)
        assertTrue(destination.library().collections.isEmpty())
        assertTrue(destination.library().items.isEmpty())
        assertEquals(stableRevision, destination.changes.value)
        assertEquals("already present", sharedAsset.readText())
        assertFalse("Failed restore must not leave its published asset behind", incomingAsset.exists())
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
        assertTrue(runCatching { destination.importPrepared(preview) }.exceptionOrNull() is IllegalStateException)

        interrupt = false
        destination.prepareRestore(bytes.inputStream()).use { retry ->
            assertEquals(ImportResult(2, 0), destination.importPrepared(retry))
        }
        assertEquals(before + sourceRows.rows, records.rows)
        assertEquals(source.library(), destination.library())
        assertEquals("new restore asset", incomingAsset.readText())
        assertEquals("already present", sharedAsset.readText())
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    @Test fun reviewedAttachmentSavesNoteAndAudioInTheSameRecord() = runBlocking {
        val (root, rows, store) = fixture()
        val voice = File(root, "review.wav").apply { writeText("voice fixture") }
        store.capture(listOf(CaptureInput("image", "entry", name = "Screenshot.png", mime = "image/png") {
            "frame fixture".byteInputStream()
        }), companionNote = "Capture annotation", companionVoice = voice)
        val saved = rows.rows.values.single()
        assertEquals("Capture annotation", saved.note)
        assertEquals("frame fixture", store.asset(requireNotNull(saved.asset)).readText())
        assertEquals("voice fixture", store.asset(requireNotNull(saved.voiceAsset)).readText())
        assertTrue(saved.canRecognize())
    }

    @Test fun failedCompanionAudioDoesNotSaveHalfAnAttachment() = runBlocking {
        val (root, rows, store) = fixture()
        val missing = File(root, "missing.wav")
        val attempt = runCatching {
            store.capture(listOf(CaptureInput("image", "entry", name = "Screenshot.png", mime = "image/png") {
                "frame fixture".byteInputStream()
            }), companionVoice = missing)
        }
        assertTrue(attempt.isFailure)
        assertTrue(rows.rows.isEmpty())
        assertTrue(File(root, "assets").listFiles().orEmpty().isEmpty())
    }

    @Test fun unreadableDocumentDoesNotPublishARecordOrAsset() = runBlocking {
        val (root, records, store) = fixture()
        val rejected = CaptureInput("pdf", "share", name = "renamed.pdf", mime = "application/pdf",
            verifyStaged = { throw UnreadableCaptureFile() }) { "not a PDF".byteInputStream() }
        assertTrue(runCatching { store.capture(listOf(rejected)) }.exceptionOrNull() is UnreadableCaptureFile)
        assertTrue(records.rows.isEmpty())
        assertTrue(File(root, "assets").listFiles().orEmpty().isEmpty())
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    @Test fun markdownIsSearchableWithoutChangingItsBytes() = runBlocking {
        val (_, records, store) = fixture()
        val original = "# 行程\n\n抵達臺南"
        store.capture(listOf(CaptureInput("file", "file", name = "travel.md", mime = "text/markdown") {
            original.byteInputStream()
        }))
        val saved = records.rows.values.single()
        assertEquals(listOf(saved.id), store.list(false, "臺南").map { it.id })
        assertEquals(original, store.asset(requireNotNull(saved.asset)).readText())
    }

    @Test fun interruptedSaveLeavesNoRecordOrPublishedAsset() = runBlocking {
        val (root, records, store) = fixture()
        val broken = CaptureInput("file", "file", name = "broken.txt") {
            object : InputStream() {
                private var n = 0
                override fun read(): Int = if (n++ < 50) 42 else throw IOException("Interruption")
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (n++ > 0) throw IOException("Interruption")
                    b[off] = 42
                    return 1
                }
            }
        }
        assertTrue(runCatching { store.capture(listOf(file(), broken)) }.exceptionOrNull() is IOException)
        assertTrue(records.rows.isEmpty())
        assertTrue(File(root, "assets").listFiles().orEmpty().isEmpty())
        File(root, "staging").resolve("leftover.part").writeText("partial")
        store.recover()
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    @Test fun backupRoundTripSkipsDuplicateIdsWithoutOverwriting() = runBlocking {
        val (_, original, source) = fixture()
        val (_, restored, dest) = fixture()
        source.capture(listOf(file(), file(), textInput("https://example.org", "entry")))
        source.trash(original.rows.values.first().id, true)
        val output = ByteArrayOutputStream()
        source.export(output)
        val bytes = output.toByteArray()
        val originalRow = original.rows.values.first()
        val existing = originalRow.copy(title = "Local edit wins", note = "Keep this note")
        // Give the destination one conflicting ID but no files from the backup.
        restored.insert(listOf(existing.copy(kind = "text", text = "Keep this original", asset = null)))
        val local = restored.rows.getValue(existing.id)
        val expected = original.rows + (local.id to local)
        assertEquals(ImportResult(2, 1), dest.import(ByteArrayInputStream(bytes)))
        assertEquals(expected, restored.rows)
        val asset = originalRow.asset!!
        assertEquals("original bytes", dest.asset(asset).readText())
        assertEquals(ImportResult(0, 3), dest.import(ByteArrayInputStream(bytes)))
        assertEquals(expected, restored.rows)

        val (_, rejected, fresh) = fixture()
        fun modified(traversal: Boolean): ByteArray {
            val result = ByteArrayOutputStream()
            ZipInputStream(bytes.inputStream()).use { input ->
                ZipOutputStream(result).use { zip ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        val assetEntry = entry.name.startsWith("assets/")
                        zip.putNextEntry(ZipEntry(if (assetEntry && traversal) "../escape" else entry.name))
                        if (assetEntry && !traversal) zip.write("tampered bytes".toByteArray()) else input.copyTo(zip)
                        zip.closeEntry()
                    }
                }
            }
            return result.toByteArray()
        }
        assertTrue(runCatching { fresh.import(modified(traversal = false).inputStream()) }.isFailure)
        assertTrue(runCatching { fresh.import(modified(traversal = true).inputStream()) }.isFailure)
        assertTrue(rejected.rows.isEmpty())
    }

    @Test fun backupStreamsPastOldLimits() = runBlocking {
        verifyBackupBeyondLegacyCaps(maxRows = 3, maxRecordBytes = 256, maxArchiveBytes = 512)
    }

    private suspend fun verifyBackupBeyondLegacyCaps(maxRows: Int, maxRecordBytes: Int, maxArchiveBytes: Int) {
        val (_, original, source) = fixture()
        val (_, restored, dest) = fixture()
        val text = "Backup streaming ".repeat(18)
        source.capture(List(36) { textInput("$it: $text", "entry") } +
            file("payload".repeat(200)))
        val output = ByteArrayOutputStream()
        source.export(output)
        val bytes = output.toByteArray()
        val expandedSizes = linkedMapOf<String, Int>()
        ZipInputStream(bytes.inputStream()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                expandedSizes[entry.name] = input.readBytes().size
                input.closeEntry()
            }
        }
        assertTrue(original.rows.size > maxRows)
        assertTrue(expandedSizes.getValue("records.jsonl") > maxRecordBytes)
        assertTrue(expandedSizes.values.sum() > maxArchiveBytes)
        assertEquals(ImportResult(original.rows.size.toLong(), 0), dest.import(bytes.inputStream()))
        assertEquals(original.rows, restored.rows)
        val asset = original.rows.values.last().asset!!
        assertArrayEquals(source.asset(asset).readBytes(), dest.asset(asset).readBytes())
    }

    @Test fun oversizedSharedAndPastedTextBecomesUtf8Attachment() = runBlocking {
        val (_, records, store) = fixture()
        val inline = "臺".repeat(MAX_TEXT)
        val oversized = inline + "灣\n𠀀"
        store.capture(listOf(textInput(inline, "entry"), textInput(oversized, "share"), textInput(oversized, "entry")))
        val (short, shared, pasted) = records.rows.values.toList()
        assertEquals(inline, short.text)
        assertNull(short.asset)
        for (row in listOf(shared, pasted)) {
            assertEquals("file", row.kind)
            assertEquals("text/plain", row.mime)
            assertTrue(row.name!!.endsWith(".txt"))
            assertNull(row.text)
            assertArrayEquals(oversized.toByteArray(Charsets.UTF_8), store.asset(row.asset!!).readBytes())
        }
        assertEquals("share", shared.source)
        assertEquals("entry", pasted.source)
        assertEquals(shared.asset, pasted.asset)
        assertNotEquals(shared.id, pasted.id)
    }

    @Test fun chineseSearchUsesBigramsAndSingleCharacterFallback() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(file(), textInput("今日整理臺灣資料", "entry")))
        val textId = records.rows.values.last().id
        store.edit(textId, "閱讀清單", "明早備忘")
        assertEquals(2, store.list(false, "臺灣").size)
        assertEquals(2, store.list(false, "臺").size)
        assertEquals(listOf(textId), store.list(false, "閱讀").map(Capture::id))
        assertEquals(listOf(textId), store.list(false, "明早").map(Capture::id))
        assertTrue(store.list(false, "備忘讀").isEmpty())
    }

    @Test fun sharedAssetSurvivesUntilLastTrashedReferenceIsDeleted() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(file(), file()))
        val (first, second) = records.rows.values.toList()
        assertNotEquals(first.id, second.id)
        assertEquals(first.asset, second.asset)
        val asset = store.asset(first.asset!!)
        store.trash(first.id, true)
        store.trash(second.id, true)
        store.destroy(first.id)
        assertTrue(asset.exists())
        store.trash(second.id, false)
        store.destroy(second.id)
        assertTrue(asset.exists())
        store.trash(second.id, true)
        store.destroy(second.id)
        assertFalse(asset.exists())
    }

    @Test fun importsVersionOneBackupWithoutOcrFields() = runBlocking {
        val (_, records, dest) = fixture()
        val id = "63738e37-932e-4f1c-b4c2-d330b5aa752f"
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { out ->
            out.putNextEntry(ZipEntry("manifest.json"))
            out.write("""{"schemaVersion":1,"recordCount":1}""".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("records.jsonl"))
            out.write("""{"id":"$id","kind":"text","source":"entry","created":1,"title":"小記","note":"","text":"原始內容","name":null,"mime":null,"asset":null,"trashed":false}""".toByteArray())
            out.closeEntry()
        }
        assertEquals(ImportResult(1, 0), dest.import(zip.toByteArray().inputStream()))
        assertEquals("原始內容", records.rows.getValue(id).text)
        assertNull(records.rows.getValue(id).searchableOcr())
        assertTrue(dest.library().collections.isEmpty())
    }

    @Test fun collectionsAndMembershipSurviveBackupWithoutOverwritingExistingIds() = runBlocking {
        val (_, rows, source) = fixture()
        val (_, restored, destination) = fixture()
        source.capture(listOf(textInput("Field note", "entry"), textInput("Keep this", "entry")))
        val id = rows.rows.values.first().id
        val collection = source.createCollection("Research")
        source.renameCollection(collection, "Field work")
        source.setCollectionItem(collection, id, true)
        source.createCollection("Empty collection")
        val zip = ByteArrayOutputStream()
        source.export(zip)
        val backup = zip.toByteArray()
        assertEquals(ImportResult(2, 0), destination.import(backup.inputStream()))
        assertEquals(source.library(), destination.library())
        assertEquals(rows.rows, restored.rows)

        destination.renameCollection(collection, "Local name")
        destination.setCollectionItem(collection, id, false)
        assertEquals(ImportResult(0, 2), destination.import(backup.inputStream()))
        assertEquals("Local name", destination.library().collections.first { it.id == collection }.name)
        assertTrue(destination.library().items.isEmpty())

        source.deleteCollection(collection)
        assertTrue(source.library().items.isEmpty())
        assertNotNull(rows.rows[id])
    }

    @Test fun deletingSelectedCollectionsLeavesCapturesAndUnselectedMemberships() = runBlocking {
        val (_, rows, store) = fixture()
        store.capture(listOf(textInput("Shared capture", "entry"), textInput("Another capture", "entry")))
        val (first, second) = rows.rows.values.toList()
        val left = store.createCollection("Left collection")
        val middle = store.createCollection("Middle collection")
        val keep = store.createCollection("Keep this collection")
        store.setCollectionItem(left, first.id, true)
        store.setCollectionItem(middle, second.id, true)
        store.setCollectionItem(keep, first.id, true)
        val before = rows.rows.toMap()

        store.deleteCollections(setOf(left, middle))

        assertEquals(listOf(ManualCollection(keep, "Keep this collection")), store.library().collections)
        assertEquals(listOf(CollectionItem(keep, first.id)), store.library().items)
        assertEquals(before, rows.rows)
    }

    @Test fun selectedItemAndCollectionExportsContainOnlyTheirVisibleScope() = runBlocking {
        val (_, original, source) = fixture()
        source.capture(listOf(file("Shared payload"), file("Shared payload"), file("Outside scope")))
        val (first, trashed, other) = original.rows.values.toList()
        val collection = source.createCollection("Field notes")
        val another = source.createCollection("Unrelated collection")
        val empty = source.createCollection("Empty collection")
        source.setCollectionItem(collection, first.id, true)
        source.setCollectionItem(collection, trashed.id, true)
        source.setCollectionItem(another, other.id, true)
        source.trash(trashed.id, true)

        suspend fun restore(scope: BackupScope): Pair<MemoryRecords, CaptureStore> {
            val bytes = ByteArrayOutputStream().also { source.export(it, scope) }.toByteArray()
            val (_, copied, destination) = fixture()
            destination.import(bytes.inputStream())
            return copied to destination
        }

        val (items, itemDestination) = restore(BackupScope.Items(setOf(first.id, other.id)))
        assertEquals(setOf(first.id, other.id), items.rows.keys)
        assertTrue(itemDestination.library().collections.isEmpty())
        assertEquals("Shared payload", itemDestination.asset(checkNotNull(first.asset)).readText())

        val (members, collectionDestination) = restore(BackupScope.Collection(collection))
        assertEquals(setOf(first.id), members.rows.keys)
        assertEquals(
            CollectionBackup(listOf(ManualCollection(collection, "Field notes")), listOf(CollectionItem(collection, first.id))),
            collectionDestination.library(),
        )
        assertFalse(collectionDestination.asset(checkNotNull(other.asset)).exists())

        val (emptyRows, emptyDestination) = restore(BackupScope.Collection(empty))
        assertTrue(emptyRows.rows.isEmpty())
        assertEquals(listOf(ManualCollection(empty, "Empty collection")), emptyDestination.library().collections)
    }

    @Test fun restorePreviewCountsVerifiedContentWithoutChangingLibraryBeforeConfirmation() = runBlocking {
        val (_, original, source) = fixture()
        val (root, copied, destination) = fixture()
        source.capture(listOf(file("Shared payload"), file("Shared payload"), textInput("Last note", "entry")))
        val (first, second, third) = original.rows.values.toList()
        val collection = source.createCollection("Field notes")
        val otherCollection = source.createCollection("Unrelated collection")
        source.setCollectionItem(collection, second.id, true)
        source.setCollectionItem(otherCollection, third.id, true)
        // A matching record ID and collection ID have their own destination metadata.
        val local = first.copy(kind = "text", title = "Local title", text = "Local original", asset = null)
        copied.insert(listOf(local))
        copied.putCollection(ManualCollection(collection, "Local collection name"))
        val bytes = ByteArrayOutputStream().also { source.export(it) }.toByteArray()
        val staged = File(root, "staging")
        val expectedAssetBytes = "Shared payload".toByteArray().size.toLong()
        val preview = destination.prepareRestore(bytes.inputStream())
        val expectedContentBytes = ZipInputStream(bytes.inputStream()).use { zip ->
            var total = 0L
            while (zip.nextEntry != null) total += zip.readBytes().size
            total
        }
        assertEquals(RestorePreview(3, 2, RestoreCollisions(originalChanged = 1), 1, expectedAssetBytes, expectedContentBytes), preview.preview)
        assertEquals(mapOf(local.id to local), copied.rows)
        assertEquals(listOf(ManualCollection(collection, "Local collection name")), destination.library().collections)
        assertFalse(destination.asset(checkNotNull(second.asset)).exists())

        // Starting another activity must not invalidate an in-flight preview.
        destination.recover()
        assertTrue(staged.listFiles().orEmpty().isNotEmpty())
        preview.close()
        assertTrue(staged.listFiles().orEmpty().isEmpty())
        assertTrue(runCatching { destination.importPrepared(preview) }.isFailure)

        destination.prepareRestore(bytes.inputStream()).use { confirmed ->
            assertEquals(ImportResult(2, 1), destination.importPrepared(confirmed))
            assertTrue(runCatching { destination.importPrepared(confirmed) }.isFailure)
        }
        assertEquals(local, copied.rows[local.id])
        assertEquals("Shared payload", destination.asset(checkNotNull(second.asset)).readText())
        assertEquals(
            CollectionBackup(
                listOf(ManualCollection(collection, "Local collection name"), ManualCollection(otherCollection, "Unrelated collection")),
                listOf(CollectionItem(otherCollection, third.id)),
            ),
            destination.library(),
        )
        assertTrue(staged.listFiles().orEmpty().isEmpty())
    }

    @Test fun restorePreviewSeparatesCollisionKindsAndNeverOverwritesLiveRecords() = runBlocking {
        val (_, sourceRecords, source) = fixture()
        val (_, local, destination) = fixture()
        source.capture((1..6).map { textInput("Source $it", "entry") })
        val (same, changedOriginal, changedMetadata, restricted, lateDuplicate) = sourceRecords.rows.values.toList()
        val newRow = sourceRecords.rows.values.last()
        val originals = listOf(
            same.copy(ocrAttempts = 2),
            changedOriginal.copy(text = "Local original"),
            changedMetadata.copy(note = "Local note"),
            restricted.copy(review = """{"zone":"private"}""", excluded = true),
        )
        local.insert(originals)
        val bytes = ByteArrayOutputStream().also { source.export(it) }.toByteArray()

        destination.prepareRestore(bytes.inputStream()).use { prepared ->
            assertEquals(6L, prepared.preview.itemCount)
            assertEquals(4L, prepared.preview.duplicateItemCount)
            assertEquals(RestoreCollisions(1, 1, 1, 1), prepared.preview.itemCollisions)
            assertEquals(originals.associateBy(Capture::id), local.rows)

            // Live state may change before the owner confirms; skipped IDs are checked again.
            destination.edit(same.id, "Updated after preview", "Keep this edit")
            val arrivedDuringPreview = lateDuplicate.copy(title = "Added locally while reviewing")
            local.insert(listOf(arrivedDuringPreview))
            assertEquals(ImportResult(1, 5), destination.importPrepared(prepared))
            assertEquals("Keep this edit", local.rows.getValue(same.id).note)
            originals.drop(1).forEach { assertEquals(it, local.rows.getValue(it.id)) }
            assertEquals(arrivedDuringPreview, local.rows.getValue(lateDuplicate.id))
            assertEquals(newRow, local.rows.getValue(newRow.id))
        }
    }

    @Test fun recognizedTextIsSearchableAfterBackupRoundTrip() = runBlocking {
        val (_, input, source) = fixture()
        val (_, output, destination) = fixture()
        source.capture(listOf(CaptureInput("image", "photo", name = "original.png", mime = "image/png") {
            "fixture".byteInputStream()
        }))
        val row = input.rows.values.single()
        source.completeOcr(row.id, checkNotNull(row.ocrTicket), "港邊的船 Dock")
        assertEquals(row.id, source.list(false, "港邊").single().id)
        assertEquals(row.id, source.list(false, "dock").single().id)
        source.correctOcr(row.id, "舊校正")
        source.correctOcr(row.id, "港邊的漁船")
        val previous = source.ocrVersions(row.id, 0, 16)
        assertEquals("舊校正", previous.first().text)
        assertEquals("港邊的船 Dock", previous.last().text)
        val bytes = ByteArrayOutputStream()
        source.export(bytes)
        assertEquals(ImportResult(1, 0), destination.import(bytes.toByteArray().inputStream()))
        assertEquals("港邊的船 Dock", output.rows.getValue(row.id).ocrText)
        assertEquals("港邊的漁船", output.rows.getValue(row.id).ocrCorrection)
        assertEquals(previous, destination.ocrVersions(row.id, 0, 16))
        assertTrue(destination.list(false, "Dock").isEmpty())
        assertEquals(row.id, destination.list(false, "船").single().id)
        assertEquals("fixture", destination.asset(checkNotNull(row.asset)).readText())
    }

    @Test fun retryDoesNotOverwriteCorrectionsOrAcceptStaleJobs() = runBlocking {
        val (_, rows, store) = fixture()
        store.capture(listOf(CaptureInput("pdf", "file", name = "original.pdf", mime = "application/pdf") {
            "fixture".byteInputStream()
        }))
        val initial = rows.rows.values.single()
        val first = checkNotNull(initial.ocrTicket)
        store.cancelOcr(initial.id)
        store.queueOcr(initial.id)
        val row = rows.rows.getValue(initial.id)
        val second = checkNotNull(row.ocrTicket)
        assertNotEquals(first, second)
        store.correctOcr(row.id, "人工校正")
        store.completeOcr(row.id, first, "舊的文字")
        assertEquals(second, rows.rows.getValue(row.id).ocrTicket)
        store.completeOcr(row.id, second, "辨識原文")
        val final = rows.rows.getValue(row.id)
        assertEquals("人工校正", final.ocrCorrection)
        assertEquals("辨識原文", final.ocrText)
        assertEquals(final.id, store.list(false, "校正").single().id)
        assertTrue(store.list(false, "原文").isEmpty())
    }

    @Test fun pdfKeepsBoundedPrefixWithoutSplittingASurrogatePair() = runBlocking {
        val bounded = BoundedOcrText(limit = 7)
        assertTrue(bounded.appendPage("一二三四"))
        assertFalse(bounded.appendPage("𠀀尾"))
        assertFalse(bounded.appendPage("ignored"))
        val result = bounded.result()
        assertEquals("一二三四\n\n", result.text)
        assertTrue(result.partial)

        val (_, rows, source) = fixture()
        source.capture(listOf(CaptureInput("pdf", "file", name = "sample.pdf") { "pdf".byteInputStream() }))
        val job = checkNotNull(source.beginNextOcr())
        source.completeOcr(job.id, checkNotNull(job.ocrTicket), result.text, result.partial)
        assertTrue(rows.rows.getValue(job.id).ocrPartial)
        assertEquals(job.id, source.list(false, "二三").single().id)
        val zip = ByteArrayOutputStream()
        source.export(zip)
        val (_, copied, destination) = fixture()
        destination.import(zip.toByteArray().inputStream())
        assertEquals(result.text, copied.rows.getValue(job.id).ocrText)
        assertTrue(copied.rows.getValue(job.id).ocrPartial)
    }

    @Test fun automaticImageRecognitionDefaultsOnAndOnlyChangesNewImagesAfterReopen() = runBlocking {
        val (root, records, store) = fixture()
        fun original(kind: String, name: String) = CaptureInput(kind, "file", name = name) { name.byteInputStream() }
        store.recover()
        assertEquals(true, store.autoImageOcr.value)
        store.capture(listOf(original("image", "already-queued.png")))
        val queued = records.rows.values.single()

        val synchronized = mutableListOf<File>()
        val reopened = CaptureStore(root, records) { synchronized += it }
        reopened.setAutoImageOcr(false)
        assertEquals(listOf(root), synchronized)
        assertEquals(false, reopened.autoImageOcr.value)
        assertEquals(queued, records.rows.getValue(queued.id))

        val retest = CaptureStore(root, records) {}
        retest.recover()
        assertEquals(false, retest.autoImageOcr.value)
        retest.capture(listOf(original("image", "manual.png"), original("pdf", "automatic.pdf")))
        val manual = records.rows.values.single { it.name == "manual.png" }
        val pdf = records.rows.values.single { it.name == "automatic.pdf" }
        assertEquals("idle", manual.ocrState)
        assertNull(manual.ocrTicket)
        assertEquals("queued", pdf.ocrState)
        assertEquals(setOf(queued.id, pdf.id), retest.ocrQueueSnapshot().pending.map { it.id }.toSet())
        retest.queueOcr(manual.id)
        assertEquals("queued", records.rows.getValue(manual.id).ocrState)

        retest.capture(listOf(original("image", "not-backfilled.png")))
        retest.setAutoImageOcr(true)
        val restarted = CaptureStore(root, records) {}
        restarted.capture(listOf(original("image", "auto.png")))
        assertEquals("idle", records.rows.values.single { it.name == "not-backfilled.png" }.ocrState)
        assertEquals("queued", records.rows.values.single { it.name == "auto.png" }.ocrState)
        assertEquals(1, restarted.queueUnprocessedOcr())
    }

    @Test fun ocrQueueUsesTheSamePendingRowsForCountAndListRegardlessOfSearch() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(CaptureInput("text", "entry", text = "search result")))
        fun image(name: String) = CaptureInput("image", "file", name = name) { name.byteInputStream() }
        store.capture(listOf(image("pending"), image("cancelled"), image("failed"), image("trash"), image("excluded")))
        assertEquals(1, store.list(false, "search result").size)
        val imageRows = records.rows.values.filter(Capture::canRecognize).associateBy { it.name }
        fun testImage(name: String) = checkNotNull(imageRows[name])
        store.trash(testImage("trash").id, true)
        store.saveReview(testImage("excluded"), """{"zone":"private"}""", excluded = true)
        store.cancelOcr(testImage("cancelled").id)
        testImage("failed").let { store.completeOcr(it.id, checkNotNull(it.ocrTicket), null) }
        store.setAutoImageOcr(false)
        store.capture(listOf(image("unprocessed")))

        val queue = store.ocrQueueSnapshot()
        assertEquals(1, queue.pendingCount)
        assertEquals(listOf("pending"), queue.pending.map { it.title })
        assertEquals(setOf("cancelled", "failed"), queue.failed.map { it.title }.toSet())
        assertEquals(listOf("unprocessed"), queue.unprocessed.map { it.title })
        assertEquals(setOf("cancelled", "failed"), queue.failed.map { it.ocrState }.toSet())
    }

    @Test fun organizerPublicationReadsFreshSourceAndPrivacyUnderTheStoreLock() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(CaptureInput("image", "photo", name = "capture.png") { "original".byteInputStream() }))
        val captured = checkNotNull(store.beginNextOcr())
        store.completeOcr(captured.id, checkNotNull(captured.ocrTicket), "recognized")
        store.correctOcr(captured.id, "corrected")
        store.saveReview(records.rows.getValue(captured.id), """{"zone":"private"}""", excluded = true)
        store.withCurrentOrganizerRow(captured.id) { current ->
            assertEquals("corrected", current?.searchableOcr())
            assertEquals(true, current?.excluded)
        }
        store.trash(captured.id, true)
        store.destroy(captured.id)
        store.withCurrentOrganizerRow(captured.id) { current -> assertNull(current) }
    }

    @Test fun livePdfOcrResumesOnlyCompletedPagesAndRejectsThePreviousAttempt() = runBlocking {
        val (root, records, store) = fixture()
        store.capture(listOf(CaptureInput("pdf", "file", name = "sample.pdf") { "original".byteInputStream() }))
        val lease = checkNotNull(store.beginNextOcr())
        val visited = mutableListOf<Int>()
        try {
            recognizePdfPages(store, lease, 3) { page ->
                visited += page
                if (page == 2) throw kotlinx.coroutines.CancellationException("simulated process interruption")
                "page $page"
            }
            fail("Expected an interruption")
        } catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(listOf(0, 1, 2), visited)
        assertNull(records.rows.getValue(lease.id).ocrText)
        assertTrue(File(root, "ocr-checkpoints").list().orEmpty().isNotEmpty())

        val reopened = CaptureStore(root, records) {}
        val resumed = checkNotNull(reopened.beginNextOcr())
        assertEquals(lease.ocrTicket, resumed.ocrTicket)
        assertEquals(2, resumed.ocrAttempts)
        assertFalse(reopened.checkpointPdfOcr(lease, 3, PdfOcrCheckpoint(3, OcrResult("stale", false))))
        assertFalse(reopened.completeOcr(lease.id, checkNotNull(lease.ocrTicket), "stale", expectedAttempt = 1))
        val result = checkNotNull(recognizePdfPages(reopened, resumed, 3) { page ->
            assertEquals(2, page)
            "page $page"
        })
        val ticket = checkNotNull(resumed.ocrTicket)
        assertTrue(reopened.completeOcr(resumed.id, ticket, result.text, result.partial, expectedAttempt = 2))
        assertFalse(reopened.completeOcr(resumed.id, ticket, "duplicate", expectedAttempt = 2))
        assertEquals("page 0\n\npage 1\n\npage 2", records.rows.getValue(lease.id).ocrText)
        assertTrue(File(root, "ocr-checkpoints").list().orEmpty().isEmpty())
        assertEquals("original", reopened.asset(checkNotNull(lease.asset)).readText())
    }

    @Test fun trashAndReviewRevocationFenceLivePdfWorkAndDiscardCheckpoints() = runBlocking {
        val (root, records, store) = fixture()
        store.capture(listOf(CaptureInput("pdf", "file", name = "sample.pdf") { "original".byteInputStream() }))
        val first = checkNotNull(store.beginNextOcr())
        val stopped = recognizePdfPages(store, first, 2) { page ->
            if (page == 1) {
                store.trash(first.id, true)
                store.restoreSelected(setOf(first.id))
            }
            "page $page"
        }
        assertNull(stopped)
        assertFalse(store.completeOcr(first.id, checkNotNull(first.ocrTicket), "stale", expectedAttempt = first.ocrAttempts))
        val restored = checkNotNull(store.beginNextOcr())
        assertNotEquals(first.ocrTicket, restored.ocrTicket)
        assertNull(store.resumePdfOcr(restored, 2))
        assertTrue(store.checkpointPdfOcr(restored, 2, PdfOcrCheckpoint(1, OcrResult("new page", false))))
        store.saveReview(records.rows.getValue(first.id), """{"zone":"private"}""", excluded = true)
        assertFalse(store.ownsOcrLease(restored))
        assertNull(store.resumePdfOcr(restored, 2))
        assertTrue(File(root, "ocr-checkpoints").list().orEmpty().isEmpty())
        assertNull(store.beginNextOcr())
        assertNull(records.rows.getValue(first.id).ocrText)
    }

    @Test fun pausedRecognitionLetsInFlightWorkFinishAndPreservesTheQueueAcrossReopen() = runBlocking {
        val (root, records, store) = fixture()
        fun image(name: String) = CaptureInput("image", "photo", name = "$name.png") { name.byteInputStream() }
        store.capture(listOf(image("active")))
        val active = checkNotNull(store.beginNextOcr())
        val activeTicket = checkNotNull(active.ocrTicket)

        store.setOcrPaused(true)
        store.capture(listOf(image("waiting")))
        val waiting = records.rows.values.single { it.id != active.id }
        assertEquals(true, store.ocrPaused.value)
        assertTrue(store.stillQueued(active.id, activeTicket))
        store.completeOcr(active.id, activeTicket, "Recognized active item")
        assertNull(store.beginNextOcr())

        val syncedDirectories = mutableListOf<File>()
        val reopened = CaptureStore(root, records) { syncedDirectories += it }
        assertNull(reopened.beginNextOcr())
        assertEquals(true, reopened.ocrPaused.value)
        assertEquals(0, records.rows.getValue(waiting.id).ocrAttempts)
        assertEquals(waiting.ocrTicket, records.rows.getValue(waiting.id).ocrTicket)
        assertEquals("Recognized active item", records.rows.getValue(active.id).ocrText)
        assertEquals("waiting", reopened.asset(checkNotNull(waiting.asset)).readText())

        val priorRevision = reopened.changes.value
        reopened.setOcrPaused(false)
        assertEquals(listOf(root), syncedDirectories)
        assertTrue(reopened.changes.value > priorRevision)
        assertEquals(false, reopened.ocrPaused.value)
        val resumed = checkNotNull(CaptureStore(root, records) {}.beginNextOcr())
        assertEquals(waiting.id, resumed.id)
        assertEquals(waiting.ocrTicket, resumed.ocrTicket)
        assertEquals(1, resumed.ocrAttempts)
    }

    @Test fun twoUnfinishedOcrAttemptsFailAndManualRetryResetsTheCounter() = runBlocking {
        val (root, records, store) = fixture()
        store.capture(listOf(CaptureInput("image", "photo", name = "sample.png") { "image".byteInputStream() }))
        val first = checkNotNull(store.beginNextOcr())
        assertEquals(1, first.ocrAttempts)
        val reopened = CaptureStore(root, records) {}
        assertEquals(2, reopened.beginNextOcr()?.ocrAttempts)
        assertNull(CaptureStore(root, records) {}.beginNextOcr())
        val failed = records.rows.getValue(first.id)
        assertEquals("failed", failed.ocrState)
        assertNull(failed.ocrTicket)
        assertEquals("image", reopened.asset(checkNotNull(failed.asset)).readText())
        reopened.queueOcr(first.id)
        val retried = checkNotNull(reopened.beginNextOcr())
        assertEquals(1, retried.ocrAttempts)
        assertNotEquals(first.ocrTicket, retried.ocrTicket)
        reopened.completeOcr(first.id, checkNotNull(first.ocrTicket), "Stale")
        assertEquals(retried.ocrTicket, records.rows.getValue(first.id).ocrTicket)
    }
}
