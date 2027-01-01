package com.enfold.studio.roadmap.tables

import com.enfold.studio.Capture
import com.enfold.studio.hex
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.UUID

internal data class TableKey(val id: String, val lane: Lane, val template: Template)
internal data class TableSession(val key: TableKey, val row: TableRow, val revision: String?, val stale: Boolean = false)
internal class TableConflict : IllegalStateException()

/** Called only while holding the capture-store lock, including opening the user's export destination. */
internal class SavedTables(private val directory: File, private val syncDirectory: (File) -> Unit) {
    private fun area(id: String) = File(directory,
        MessageDigest.getInstance("SHA-256").digest(id.encodeToByteArray()).hex())
    private fun file(key: TableKey) = File(area(key.id), "${key.lane.name}-${key.template.name}.json")
    private fun stored(key: TableKey): JSONObject? {
        val path = file(key)
        if (!path.isFile) return null
        check(path.length() in 1..64_000)
        return JSONObject(path.readText())
    }

    fun delete(id: String) {
        val path = area(id)
        if (path.exists()) {
            check(path.deleteRecursively())
            syncDirectory(directory)
        }
    }

    fun load(key: TableKey, capture: Capture?): TableSession? {
        val fresh = capture?.takeIf { it.id == key.id }?.let { TableRow.draft(it, key.lane, key.template) } ?: return null
        val stored = stored(key) ?: return TableSession(key, fresh, null)
        val revision = stored.getString("revision")
        if (stored.getString("source") != fresh.source.sha256 ||
            (stored.opt("asset") as? String) != fresh.source.asset) return TableSession(key, fresh, revision, stale = true)
        val cells = stored.getJSONObject("cells")
        var restored = fresh
        for (field in key.template.fields) {
            val cell = cells.getJSONObject(field.name)
            restored = when (Review.valueOf(cell.getString("review"))) {
                Review.Accepted -> restored.accept(field)
                Review.Rejected -> restored.reject(field)
                Review.Corrected -> restored.edit(field, cell.getString("value"))
                Review.Unknown -> restored.edit(field, "")
                Review.Suggested -> restored
            }
        }
        return TableSession(key, restored, revision)
    }

    fun save(session: TableSession, row: TableRow, capture: Capture?): TableSession {
        val current = load(session.key, capture) ?: throw TableConflict()
        if (current.revision != session.revision || current.row.source != session.row.source ||
            row.source != current.row.source || row.cells.map(Cell::field) != session.key.template.fields.toList() ||
            !row.ready() || !row.citationsMatch(capture)) throw TableConflict()
        val file = file(session.key)
        val area = requireNotNull(file.parentFile)
        if (!area.isDirectory) {
            check(area.mkdirs())
            syncDirectory(directory)
            syncDirectory(requireNotNull(directory.parentFile))
        }
        val revision = UUID.randomUUID().toString()
        val payload = JSONObject().put("revision", revision).put("source", row.source.sha256)
            .put("asset", row.source.asset)
            .put("cells", JSONObject().apply {
                row.cells.forEach { cell ->
                    put(cell.field.name, JSONObject().put("review", cell.state.name).apply {
                        if (cell.state == Review.Corrected) put("value", cell.value)
                    })
                }
            }).toString().encodeToByteArray()
        val temporary = File.createTempFile("review-", ".tmp", area)
        try {
            FileOutputStream(temporary).use { it.write(payload); it.fd.sync() }
            Files.move(temporary.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            syncDirectory(area)
        } finally {
            temporary.delete()
        }
        return TableSession(session.key, row, revision)
    }

    fun export(session: TableSession, format: Format, capture: Capture?, open: () -> OutputStream) {
        val current = load(session.key, capture) ?: throw TableConflict()
        if (current.stale || current.revision == null || current.revision != session.revision ||
            current.row.source != session.row.source || !current.row.citationsMatch(capture)) throw TableConflict()
        val output = renderReviewed(listOf(current.row), format) { capture } ?: throw TableConflict()
        open().use { it.write(output.encodeToByteArray()) }
    }
}

private fun TableRow.citationsMatch(capture: Capture?): Boolean = cells.all { cell ->
    cell.state != Review.Accepted || cell.citation?.resolve(capture) == cell.value
}
