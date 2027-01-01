package com.enfold.studio

import android.content.Context
import java.io.File

internal data class StorageBreakdown(
    val originals: Long,
    val database: Long,
    val temporary: Long,
    val modelCache: Long,
    val available: Long,
) {
    companion object {
        fun read(context: Context): StorageBreakdown {
            val inbox = File(context.filesDir, "inbox")
            val database = context.getDatabasePath("enfold.db")
            return StorageBreakdown(
                originals = File(inbox, "assets").bytes(),
                database = listOf("", "-wal", "-shm", "-journal").sumOf {
                    File(database.parentFile, database.name + it).length()
                },
                temporary = File(inbox, "staging").bytes() +
                    File(context.filesDir, "camera-output").bytes() + context.cacheDir.bytes(),
                modelCache = LocalSummary.cacheBytes(context),
                available = context.filesDir.usableSpace,
            )
        }

        private fun File.bytes(): Long = walkTopDown().filter { it.isFile }.sumOf(File::length)
    }
}
