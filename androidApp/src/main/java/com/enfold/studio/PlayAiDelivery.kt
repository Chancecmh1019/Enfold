package com.enfold.studio

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import java.io.File
import kotlinx.coroutines.flow.StateFlow

internal enum class PlayOrganizerPack(val module: String) {
    Lfm("play_lfm"), Granite("play_granite"), ReAligned("play_realigned"),
}

internal enum class PlayPackPhase {
    Unavailable, Unknown, NotInstalled, Pending, Downloading, Transferring, WaitingForWifi,
    RequiresConfirmation, Completed, Failed, Canceled,
}

internal data class PlayPackProgress(
    val phase: PlayPackPhase,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val errorCode: Int? = null,
)

/** Neither status checks nor constructing this adapter request a download. */
internal interface PlayAiDelivery : AutoCloseable {
    val available: Boolean
    val states: StateFlow<Map<PlayOrganizerPack, PlayPackProgress>>
    suspend fun refresh(): Boolean
    suspend fun fetch(pack: PlayOrganizerPack): Boolean
    suspend fun remove(pack: PlayOrganizerPack): Boolean
    fun cancel(pack: PlayOrganizerPack)
    fun confirm(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean
    /** A fresh Play path only; the inference caller must verify the catalog SHA-256 and size. */
    fun assetFile(pack: PlayOrganizerPack, filename: String): File?
}

internal fun disabledPlayAiDelivery(): PlayAiDelivery = object : PlayAiDelivery {
    override val available = false
    override val states = kotlinx.coroutines.flow.MutableStateFlow(
        PlayOrganizerPack.entries.associateWith { PlayPackProgress(PlayPackPhase.Unavailable) },
    )
    override suspend fun refresh() = false
    override suspend fun fetch(pack: PlayOrganizerPack) = false
    override suspend fun remove(pack: PlayOrganizerPack) = false
    override fun cancel(pack: PlayOrganizerPack) = Unit
    override fun confirm(launcher: ActivityResultLauncher<IntentSenderRequest>) = false
    override fun assetFile(pack: PlayOrganizerPack, filename: String): File? = null
    override fun close() = Unit
}
