package com.enfold.studio

import android.content.Context
import android.os.StatFs
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class SmartModelProblem { Device, Space, Remove, Request, Integrity, Memory, Inference, Terms }

internal data class VerifiedOrganizerModel(val model: SmartOrganizerModel, val file: File)

internal class SmartModelRuntime private constructor(private val context: Context) {
    val play = createPlayAiDelivery(context)
    private val prefs = context.getSharedPreferences("smart-organizer", 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val active = MutableStateFlow(SmartOrganizerModel.fromId(prefs.getString("selection", null)))
    private val pending = MutableStateFlow(SmartOrganizerModel.fromId(prefs.getString("pending-selection", null)))
    val selection = active.asStateFlow()
    val downloadSelection = pending.asStateFlow()
    private val gemmaAccepted = MutableStateFlow(prefs.getBoolean(GEMMA_TERMS, false))
    val gemmaTermsAccepted = gemmaAccepted.asStateFlow()
    private val verifiedModel = MutableStateFlow<VerifiedOrganizerModel?>(null)
    val verified = verifiedModel.asStateFlow()
    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()
    private val lastProblem = MutableStateFlow<SmartModelProblem?>(null)
    val problem = lastProblem.asStateFlow()
    private val revalidate = MutableStateFlow(0)
    private val checking = MutableStateFlow<SmartOrganizerModel?>(null)
    val checkingModel = checking.asStateFlow()

    init {
        if (play.available) scope.launch {
            launch { play.refresh() }
            val targets = combine(active, pending) { current, requested -> current to requested }
            combine(targets, play.states, working, revalidate) { (current, requested), packs, changing, retry ->
                if (changing) null
                else listOfNotNull(current, requested).distinct().filter {
                    packs[it.packId()]?.phase == PlayPackPhase.Completed
                }.let { it to retry }
            }.distinctUntilChanged().collectLatest { request ->
                if (request == null) return@collectLatest
                if (active.value?.let { it in request.first } != true) verifiedModel.value = null
                for (model in request.first) {
                    if (installedFile()?.model == model && pending.value != model) continue
                    try {
                        checking.value = model
                        val file = play.assetFile(model.packId(), model.asset)
                        val error = when {
                            !hasTerms(model) -> SmartModelProblem.Terms
                            file == null || !verifyModelBytes(file, model) -> SmartModelProblem.Integrity
                            !LocalSummary.hasInferenceMemory(context) -> SmartModelProblem.Memory
                            !LocalSummary.smokeSmartModel(context, model, file) -> SmartModelProblem.Inference
                            else -> null
                        }
                        if (error != null || file == null) {
                            lastProblem.value = error ?: SmartModelProblem.Integrity
                            continue
                        }
                        if (pending.value == model) {
                            mutex.withLock {
                                if (pending.value != model || working.value) return@withLock
                                val previous = active.value?.takeUnless { it == model }
                                // Promote the verified file atomically. Keep prior captures and model data
                                // intact if download, verification, or activation fails.
                                persist(model, null)
                                verifiedModel.value = VerifiedOrganizerModel(model, file)
                                lastProblem.value = null
                                if (previous != null) {
                                    // Publish the new selection first. Its flow cancels this collector,
                                    // so defer old-file cleanup to a sibling coroutine.
                                    scope.launch {
                                        mutex.withLock cleanup@{
                                            if (previous == active.value || previous == pending.value) return@cleanup
                                            LocalSummary.whenInferenceIdle {
                                                if (!removeAndWait(previous.packId())) {
                                                    lastProblem.value = SmartModelProblem.Remove
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (active.value == model) {
                            verifiedModel.value = VerifiedOrganizerModel(model, file)
                            if (pending.value == null) lastProblem.value = null
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: OutOfMemoryError) {
                        lastProblem.value = SmartModelProblem.Memory
                    } catch (_: Exception) {
                        lastProblem.value = SmartModelProblem.Integrity
                    } finally {
                        checking.value = null
                    }
                }
            }
        }
    }

    private fun hasTerms(model: SmartOrganizerModel): Boolean =
        !model.requiresGemmaTerms || gemmaAccepted.value

    fun hasInstalledSelectionAwaitingVerification(): Boolean {
        if (!play.available || problem.value != null || installedFile() != null) return false
        return listOfNotNull(active.value, pending.value).any {
            hasTerms(it) && play.assetFile(it.packId(), it.asset)?.length() == it.bytes
        }
    }

    fun installedFile(): VerifiedOrganizerModel? = verifiedModel.value?.takeIf {
        play.available && active.value == it.model && hasTerms(it.model) &&
            it.file.isFile && it.file.length() == it.model.bytes
    }

    fun onForeground() {
        if (!play.available) return
        scope.launch {
            play.refresh()
            if (lastProblem.value == SmartModelProblem.Memory && LocalSummary.hasInferenceMemory(context)) {
                (pending.value ?: active.value)?.let(::recheckInstalled)
            }
        }
    }

    fun recheckInstalled(model: SmartOrganizerModel) {
        if (model !in listOf(active.value, pending.value) || checking.value != null ||
            play.states.value[model.packId()]?.phase != PlayPackPhase.Completed) return
        lastProblem.value = null
        revalidate.update { it + 1 }
    }

    fun select(model: SmartOrganizerModel, replaceConfirmed: Boolean, acceptGemmaTerms: Boolean = false) {
        scope.launch {
            mutex.withLock {
                if (!play.available || working.value) return@withLock
                if (!LocalSummary.supportsSmartModel(context)) {
                    lastProblem.value = SmartModelProblem.Device
                    return@withLock
                }
                if (active.value != null && active.value != model && !replaceConfirmed) return@withLock
                if (model.requiresGemmaTerms && !gemmaAccepted.value) {
                    if (!acceptGemmaTerms || !prefs.edit().putBoolean(GEMMA_TERMS, true).commit()) {
                        lastProblem.value = SmartModelProblem.Terms
                        return@withLock
                    }
                    gemmaAccepted.value = true
                }
                val ownInstall = play.assetFile(model.packId(), model.asset)
                if (ownInstall == null &&
                    StatFs(context.filesDir.absolutePath).availableBytes < model.bytes + (256L shl 20)) {
                    lastProblem.value = SmartModelProblem.Space
                    return@withLock
                }
                working.value = true
                try {
                    lastProblem.value = null
                    play.refresh()
                    // Keep an installed old model while a new file is downloading. Stop only transfers:
                    // there can be one transfer at a time, independent of which model is active.
                    for ((otherPack, phase) in play.states.value) {
                        if (otherPack == model.packId() || phase.phase !in pendingPhases) continue
                        if (!replaceConfirmed) return@withLock
                        play.cancel(otherPack)
                        if (!waitForTransferToStop(otherPack)) {
                            lastProblem.value = SmartModelProblem.Request
                            return@withLock
                        }
                    }
                    if (ownInstall != null && !verifyModelBytes(ownInstall, model)) {
                        LocalSummary.whenInferenceIdle {
                            if (active.value == model) verifiedModel.value = null
                            if (!removeAndWait(model.packId())) {
                                lastProblem.value = SmartModelProblem.Remove
                            }
                        }
                        if (lastProblem.value != null) return@withLock
                    }
                    persist(active.value, model)
                    if (play.assetFile(model.packId(), model.asset) == null && !play.fetch(model.packId())) {
                        lastProblem.value = SmartModelProblem.Request
                    } else {
                        revalidate.update { it + 1 }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    lastProblem.value = SmartModelProblem.Request
                } finally {
                    working.value = false
                }
            }
        }
    }

    fun cancel(model: SmartOrganizerModel) {
        scope.launch {
            mutex.withLock {
                if (pending.value != model) return@withLock
                play.cancel(model.packId())
                persist(active.value, null)
                lastProblem.value = null
            }
        }
    }

    fun remove(pack: PlayOrganizerPack) {
        scope.launch {
            mutex.withLock {
                if (!play.available) return@withLock
                val model = pack.model
                working.value = true
                try {
                    LocalSummary.whenInferenceIdle {
                        if (removeAndWait(pack)) {
                            val current = active.value?.takeUnless { it == model }
                            val next = pending.value?.takeUnless { it == model }
                            if (current != active.value) verifiedModel.value = null
                            if (current != active.value || next != pending.value) persist(current, next)
                            lastProblem.value = null
                        } else lastProblem.value = SmartModelProblem.Remove
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    lastProblem.value = SmartModelProblem.Remove
                } finally {
                    working.value = false
                }
            }
        }
    }

    private suspend fun waitForTransferToStop(pack: PlayOrganizerPack): Boolean {
        repeat(25) {
            play.refresh()
            if (play.states.value[pack]?.phase !in pendingPhases) return true
            delay(400)
        }
        return false
    }

    private suspend fun removeAndWait(pack: PlayOrganizerPack): Boolean {
        play.cancel(pack)
        if (!play.remove(pack)) return false
        repeat(25) {
            play.refresh()
            val phase = play.states.value[pack]?.phase
            if (play.assetFile(pack, pack.filename) == null && phase !in pendingPhases) return true
            delay(400)
        }
        return false
    }

    private fun persist(current: SmartOrganizerModel?, requested: SmartOrganizerModel?) {
        check(prefs.edit().putString("selection", current?.name)
            .putString("pending-selection", requested?.name).commit())
        active.value = current
        pending.value = requested
    }

    companion object {
        private const val GEMMA_TERMS = "gemma-terms-v1"
        private val pendingPhases = setOf(PlayPackPhase.Pending, PlayPackPhase.Downloading, PlayPackPhase.Transferring,
            PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)
        private var instance: SmartModelRuntime? = null

        @Synchronized fun get(context: Context): SmartModelRuntime =
            instance ?: SmartModelRuntime(context.applicationContext).also { instance = it }
    }
}
 
private suspend fun verifyModelBytes(file: File, model: SmartOrganizerModel): Boolean = withContext(Dispatchers.IO) {
    if (!file.isFile || file.length() != model.bytes) return@withContext false
    val md = MessageDigest.getInstance("SHA-256")
    var bytes = 0L
    file.inputStream().use { stream ->
        val block = ByteArray(128 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = stream.read(block)
            if (count < 0) break
            bytes += count
            if (bytes > model.bytes) return@withContext false
            md.update(block, 0, count)
        }
    }
    bytes == model.bytes && md.digest().hex() == model.sha256
}
