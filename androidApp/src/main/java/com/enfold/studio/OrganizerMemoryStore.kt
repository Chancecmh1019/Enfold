package com.enfold.studio

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** User-authored organizer preferences, kept outside capture backups and Android auto backup. */
internal class OrganizerMemoryStore(directory: File) {
    private val file = AtomicFile(File(directory, "organizer-memory.json"))
    private val lock = Mutex()
    private val current = MutableStateFlow<OrganizerMemory?>(null)
    val state = current.asStateFlow()
    private val failed = MutableStateFlow(false)
    val readFailed = failed.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            failed.value = false
            try {
                getOrLoad()
            } catch (failure: Exception) {
                failed.value = true
                throw failure
            }
        }
    }

    suspend fun change(transform: (OrganizerMemory) -> OrganizerMemory) = withContext(Dispatchers.IO) {
        lock.withLock {
            val next = transform(getOrLoad())
            require(next.saved.size <= MAX_SAVED_MEMORIES && next.saved.map { it.id }.distinct().size == next.saved.size)
            require(next.saved.all { it.id.length in 1..64 && it.text.isNotBlank() && it.text.length <= MAX_MEMORY_CHARS })
            val json = JSONObject().put("version", 1).put("enabled", next.enabled)
                .put("referencePinned", next.referencePinned)
                .put("deadlinesFirst", next.deadlinesFirst)
                .put("referenceSources", JSONArray(next.referenceSources.map { it.name }.sorted()))
                .put("saved", JSONArray().apply {
                    next.saved.forEach { put(JSONObject().put("id", it.id).put("text", it.text)) }
                })
            val stream = file.startWrite()
            try {
                stream.write(json.toString().encodeToByteArray())
                file.finishWrite(stream)
            } catch (failure: Exception) {
                file.failWrite(stream)
                throw failure
            }
            current.value = next
        }
    }

    private fun getOrLoad(): OrganizerMemory {
        current.value?.let { return it }
        val loaded = try {
            val text = file.openRead().bufferedReader().use { it.readText() }
            decodeOrganizerMemory(JSONObject(text))
        } catch (_: FileNotFoundException) {
            OrganizerMemory()
        }
        current.value = loaded
        return loaded
    }
}

internal fun decodeOrganizerMemory(json: JSONObject): OrganizerMemory {
    require(json.getInt("version") == 1)
    val saved = json.getJSONArray("saved")
    require(saved.length() <= MAX_SAVED_MEMORIES)
    val defaults = OrganizerMemory()
    return OrganizerMemory(json.optBoolean("enabled", defaults.enabled),
        json.optBoolean("referencePinned", defaults.referencePinned),
        (0 until saved.length()).map { index ->
            saved.getJSONObject(index).let { item ->
                SavedMemory(item.getString("id"), item.getString("text")).also {
                    require(it.id.length in 1..64 && it.text.isNotBlank() && it.text.length <= MAX_MEMORY_CHARS)
                }
            }
        }.also { require(it.map(SavedMemory::id).distinct().size == it.size) },
        json.optBoolean("deadlinesFirst", defaults.deadlinesFirst),
        json.optJSONArray("referenceSources")?.let { list ->
            (0 until list.length().coerceAtMost(MemorySource.entries.size)).mapNotNull { index ->
                MemorySource.entries.find { source -> source.name == list.optString(index) }
            }.toSet()
        }.orEmpty())
}
