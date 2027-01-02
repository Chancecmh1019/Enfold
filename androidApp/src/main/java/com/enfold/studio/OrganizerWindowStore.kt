package com.enfold.studio

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

internal fun organizationDigest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.encodeToByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }

/** Private, bounded derived state; never included in backups or the capture database. */
internal class OrganizerWindowStore(private val directory: File) {
    @Synchronized fun read(id: String, key: String, index: Int): OrganizedDoc? {
        val file = file(id, index) ?: return null
        return try {
            val stored = JSONObject(file.openRead().bufferedReader().use { it.readText() })
            if (stored.getString("key") != key) null else OrganizedDoc.decode(stored.getJSONObject("document"))
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    @Synchronized fun write(id: String, key: String, index: Int, document: OrganizedDoc): Boolean {
        val file = file(id, index) ?: return false
        val parent = file.baseFile.parentFile ?: return false
        if (!parent.isDirectory && !parent.mkdirs()) return false
        return try {
            val bytes = JSONObject().put("key", key).put("document", document.encode()).toString().encodeToByteArray()
            if (bytes.size > 262_144) return false
            val stream = file.startWrite()
            try {
                stream.write(bytes)
                file.finishWrite(stream)
                true
            } catch (_: IOException) {
                file.failWrite(stream)
                false
            }
        } catch (_: IOException) {
            // Failure to retain an optimization must not prevent a valid draft.
            false
        }
    }

    @Synchronized fun discard(id: String) {
        if (SAFE_ID.matches(id)) File(directory, id).deleteRecursively()
    }

    private fun file(id: String, index: Int): AtomicFile? =
        if (SAFE_ID.matches(id) && index in 0 until 512) AtomicFile(File(directory, "$id/$index.json")) else null

    private companion object { val SAFE_ID = Regex("[A-Za-z0-9_-]{1,128}") }
}
