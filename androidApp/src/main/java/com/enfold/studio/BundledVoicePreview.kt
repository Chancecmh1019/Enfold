package com.enfold.studio

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The pinned test asset is staged only when the user requests transcription. */
internal object BundledVoicePreview {
    private const val asset = "vosk-model-small-cn-0.22.zip"
    const val sha = "3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba"
    private val staging = Mutex()

    suspend fun available(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching { context.assets.open(asset).use { true } }.getOrDefault(false)
    }

    suspend fun prepare(context: Context): File = withContext(Dispatchers.IO) {
        staging.withLock {
            val models = ModelFiles(File(context.filesDir, "models"))
            models.packages().firstOrNull { it.name == sha && File(it, "package").isFile }
                ?: context.assets.open(asset).use { models.install(it, sha, asset) }
        }
    }
}
