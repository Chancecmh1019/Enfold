package com.enfold.studio

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import java.io.File
import kotlinx.coroutines.flow.StateFlow

internal enum class PlayOrganizerPack(val module: String, val legacyAsset: String? = null) {
    Lfm25_26b("play_lfm25_26b"),
    GraniteDense("play_granite_dense"),
    Lfm2_700m("play_lfm2_700m"),
    Gemma3_1b("play_gemma3_1b"),
    Lfm2_12b("play_lfm2_12b"),
    Lfm("play_lfm", "LFM2.5-1.2B-Instruct-Q4_K_M.gguf"),
    Granite("play_granite", "granite-4.0-h-1b-Q4_K_M.gguf"),
    ReAligned("play_realigned", "ReAligned-Qwen3.5-0.8B-Q4_K.gguf");

    val model: SmartOrganizerModel? get() = SmartOrganizerModel.fromId(name)
    val filename: String get() = model?.asset ?: checkNotNull(legacyAsset)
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
