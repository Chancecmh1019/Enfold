package com.enfold.studio

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class OrganizerTextRevision(val number: Long, val text: String, val recordedAt: String)
internal data class OrganizerTextPage(
    val original: String?, val current: OrganizerTextRevision?, val versions: List<OrganizerTextRevision>,
)

/** The machine draft and original capture are read-only inputs, not stored here by reference. */
internal class OrganizerTextHistory(
    private val directory: File,
    private val syncDirectory: (File) -> Unit = { folder ->
        FileChannel.open(folder.toPath(), StandardOpenOption.READ).use { it.force(true) }
    },
) {
    private val epoch = MutableStateFlow(0L)
    val updates = epoch.asStateFlow()

    @Synchronized
    fun latest(id: String): OrganizerTextRevision? =
        entries(itemDirectory(id)).firstOrNull()?.let(::read)

    @Synchronized
    fun page(id: String, offset: Int, limit: Int): OrganizerTextPage {
        require(offset >= 0 && limit > 0)
        val folder = itemDirectory(id)
        val all = entries(folder)
        return OrganizerTextPage(
            original = File(folder, "original.txt").takeIf(File::isFile)?.readText(),
            current = all.firstOrNull()?.let(::read),
            versions = all.drop(offset).take(limit).map(::read),
        )
    }

    /** Stream all committed revisions, newest first, without retaining their text in memory. */
    @Synchronized
    fun exportSections(id: String, emit: (String, String) -> Unit): Boolean {
        val folder = itemDirectory(id)
        val files = entries(folder)
        if (files.isEmpty()) return false
        files.forEachIndexed { index, file ->
            val revision = read(file)
            val heading = if (index == 0) "Organized text (current)" else
                "Organized text revision ${revision.number} (${revision.recordedAt})"
            emit(heading, revision.text)
        }
        File(folder, "original.txt").takeIf(File::isFile)?.let {
            emit("Organized text before editing", it.readText())
        }
        return true
    }

    // The new store copies the immutable committed files within its DB transaction.
    // No sidecar is removed by migration, including incomplete/orphaned folders.
    @Synchronized
    fun migrationSnapshot(id: String): Pair<String, Sequence<OrganizerTextRevision>>? {
        val folder = itemDirectory(id)
        val committed = entries(folder)
        if (committed.isEmpty()) return null
        val original = File(folder, "original.txt").readText()
        return original to committed.asReversed().asSequence().map(::read)
    }

    @Synchronized
    fun hasCommittedRevisions(id: String): Boolean = entries(itemDirectory(id)).isNotEmpty()

    /** Commit exactly one revision on explicit Save; regeneration does not write here. */
    @Synchronized
    fun save(id: String, expected: Long?, original: String, text: String): OrganizerTextRevision? {
        require(text.isNotBlank())
        val folder = itemDirectory(id)
        val current = entries(folder).firstOrNull()?.let(::read)
        check(expected == current?.number) { "Organized text changed while editing" }
        val before = current?.text ?: original
        require(text.length <= maxOf(MAX_EDIT, before.length))
        if (before == text) return current
        if (!directory.isDirectory) {
            if (!directory.mkdir()) throw IOException("Cannot create organizer history")
            syncDirectory(checkNotNull(directory.parentFile))
        }
        if (!folder.isDirectory) {
            if (!folder.mkdir()) throw IOException("Cannot create organizer history for the capture")
            syncDirectory(directory)
        }
        if (current == null) {
            write(folder, "original.txt", original)
        }
        val next = (current?.number ?: 0L) + 1L
        val at = Instant.now().toString()
        write(folder, "$next.$at.txt", text)
        epoch.update { it + 1 }
        return OrganizerTextRevision(next, text, at)
    }

    @Synchronized
    fun discard(ids: List<String>) {
        for (id in ids) {
            val folder = itemDirectory(id)
            if (folder.exists() && !folder.deleteRecursively()) throw IOException("Cannot delete organizer history")
        }
        if (ids.isNotEmpty() && directory.isDirectory) {
            syncDirectory(directory)
            epoch.update { it + 1 }
        }
    }

    private fun itemDirectory(id: String): File {
        require(ID.matches(id))
        return File(directory, id)
    }

    private fun entries(folder: File): List<File> {
        if (!folder.exists()) return emptyList()
        return (folder.listFiles() ?: throw IOException("Cannot list organizer history"))
            .filter { it.isFile && number(it) != null && it.name.endsWith(".txt") }
            .sortedByDescending { number(it) }
    }

    private fun number(file: File): Long? = file.name.substringBefore('.').toLongOrNull()

    private fun read(file: File): OrganizerTextRevision = OrganizerTextRevision(
        checkNotNull(number(file)),
        file.readText(),
        file.name.substringAfter('.').removeSuffix(".txt"),
    )

    private fun write(folder: File, name: String, text: String) {
        val temp = File.createTempFile("text-", ".tmp", folder)
        try {
            FileOutputStream(temp).use { output ->
                output.write(text.encodeToByteArray())
                output.fd.sync()
            }
            Files.move(temp.toPath(), File(folder, name).toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            syncDirectory(folder)
        } finally {
            temp.delete()
        }
    }

    companion object {
        const val MAX_EDIT = 50_000
        private val ID = Regex("[A-Za-z0-9_-]{1,128}")
    }
}
