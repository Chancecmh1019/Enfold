package com.enfold.studio

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

internal fun createPlayAiDelivery(context: Context): PlayAiDelivery =
    SideloadAiDelivery(File(context.applicationContext.noBackupFilesDir, "sideload-organizer"))

/** Downloads only the exact organizer selected in the guide or Settings. */
internal class SideloadAiDelivery(
    private val directory: File,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlayAiDelivery {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val gate = Mutex()
    private val jobLock = Any()
    private var active: Pair<PlayOrganizerPack, Job>? = null
    private val progress = MutableStateFlow(PlayOrganizerPack.entries.associateWith {
        PlayPackProgress(PlayPackPhase.Unknown)
    })
    override val states = progress.asStateFlow()
    override val available = true

    private fun model(pack: PlayOrganizerPack) = SmartOrganizerModel.valueOf(pack.name)
    private fun destination(pack: PlayOrganizerPack) = directory.resolve(model(pack).asset)
    private fun partial(pack: PlayOrganizerPack) = directory.resolve("${model(pack).asset}.download")

    private fun report(pack: PlayOrganizerPack, status: PlayPackPhase, size: Long = 0) {
        progress.update { it + (pack to PlayPackProgress(status, size, model(pack).bytes)) }
    }

    override suspend fun refresh(): Boolean = gate.withLock {
        val runningPack = synchronized(jobLock) { active?.takeIf { !it.second.isCompleted }?.first }
        PlayOrganizerPack.entries.forEach { pack ->
            if (runningPack != pack) {
                if (!runCatching { Files.deleteIfExists(partial(pack).toPath()); true }.getOrDefault(false)) {
                    return@withLock false
                }
                val installed = assetFile(pack, model(pack).asset) != null
                if (installed) report(pack, PlayPackPhase.Completed, model(pack).bytes)
                else if (states.value[pack]?.phase !in setOf(PlayPackPhase.Failed, PlayPackPhase.Canceled)) {
                    report(pack, PlayPackPhase.NotInstalled)
                }
            }
        }
        true
    }

    override suspend fun fetch(pack: PlayOrganizerPack): Boolean = gate.withLock {
        if (synchronized(jobLock) { active?.second?.isCompleted == false }) return@withLock false
        if (PlayOrganizerPack.entries.any { it != pack && Files.exists(destination(it).toPath()) }) return@withLock false
        if (assetFile(pack, model(pack).asset) != null) return@withLock true
        if (!(directory.isDirectory || directory.mkdirs()) || Files.isSymbolicLink(directory.toPath())) {
            return@withLock false
        }
        report(pack, PlayPackPhase.Pending)
        val job = scope.launch(start = CoroutineStart.LAZY) { download(pack) }
        synchronized(jobLock) { active = pack to job }
        job.invokeOnCompletion { cause ->
            synchronized(jobLock) {
                if (active?.second === job) {
                    // A queued coroutine can be canceled before its body (and finally) run.
                    if (cause is CancellationException && progress.value[pack]?.phase == PlayPackPhase.Pending) {
                        report(pack, PlayPackPhase.Canceled)
                    }
                    active = null
                }
            }
        }
        job.start()
        true
    }

    private suspend fun download(pack: PlayOrganizerPack) {
        val selected = model(pack)
        val staged = partial(pack)
        var outcome = PlayPackPhase.Failed
        try {
            Files.deleteIfExists(staged.toPath())
            val finished = withTimeoutOrNull(30L * 60L * 1000L) {
                val copyContext = currentCoroutineContext()
                val first = pinnedModelUri(selected)
                openPinnedModel(first, selected.bytes, copyContext::ensureActive).use { response ->
                    report(pack, PlayPackPhase.Downloading)
                    staged.outputStream().use { out ->
                        var lastReported = 0L
                        copyPinnedModel(response.input, out, selected.bytes, selected.sha256, copyContext::ensureActive) { bytes ->
                            if (bytes - lastReported >= 1_048_576L || bytes == selected.bytes) {
                                report(pack, PlayPackPhase.Downloading, bytes)
                                lastReported = bytes
                            }
                        }
                        out.fd.sync()
                    }
                }
                true
            }
            if (finished != true) throw IOException("Model transfer timed out.")
            currentCoroutineContext().ensureActive()
            Files.move(staged.toPath(), destination(pack).toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            outcome = PlayPackPhase.Completed
        } catch (cancelled: CancellationException) {
            outcome = PlayPackPhase.Canceled
            throw cancelled
        } catch (_: Exception) {
            // Never log signed redirect URLs, local paths, or untrusted server errors.
        } finally {
            runCatching { Files.deleteIfExists(staged.toPath()) }
            report(pack, outcome, if (outcome == PlayPackPhase.Completed) selected.bytes else 0)
        }
    }

    override suspend fun remove(pack: PlayOrganizerPack): Boolean = gate.withLock {
        val job = synchronized(jobLock) { active?.takeIf { it.first == pack }?.second }
        job?.cancel()
        job?.join()
        val removed = runCatching {
            Files.deleteIfExists(partial(pack).toPath())
            Files.deleteIfExists(destination(pack).toPath())
            true
        }.getOrDefault(false)
        if (removed) report(pack, PlayPackPhase.NotInstalled)
        removed
    }

    override fun cancel(pack: PlayOrganizerPack) {
        synchronized(jobLock) { active?.takeIf { it.first == pack }?.second?.cancel() }
    }

    override fun confirm(launcher: ActivityResultLauncher<IntentSenderRequest>) = false

    override fun assetFile(pack: PlayOrganizerPack, filename: String): File? =
        destination(pack).takeIf {
            filename == model(pack).asset && it.isFile && !Files.isSymbolicLink(it.toPath())
        }

    override fun close() = scope.cancel()
}

private fun pinnedModelUri(model: SmartOrganizerModel): URI {
    check(model.asset.matches(Regex("[A-Za-z0-9._-]+")))
    return URI("https://huggingface.co/${model.repo}/resolve/${model.revision}/${model.asset}")
}
