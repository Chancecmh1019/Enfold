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

internal enum class SmartModelProblem { Device, Space, Remove, Request, Integrity, Memory, Inference }

internal data class VerifiedOrganizerModel(val model: SmartOrganizerModel, val file: File)

internal class SmartModelRuntime private constructor(private val context: Context) {
    val play = createPlayAiDelivery(context)
    private val prefs = context.getSharedPreferences("smart-organizer", 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val desired = MutableStateFlow(readSelection())
    val selection = desired.asStateFlow()
    private val verifiedModel = MutableStateFlow<VerifiedOrganizerModel?>(null)
    val verified = verifiedModel.asStateFlow()
    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()
    private val lastProblem = MutableStateFlow<SmartModelProblem?>(null)
    val problem = lastProblem.asStateFlow()
    private var checked: CheckedPack? = null
    private val retryVerification = MutableStateFlow(0)
    private val checking = MutableStateFlow<SmartOrganizerModel?>(null)
    val checkingModel = checking.asStateFlow()

    init {
        if (play.available) scope.launch {
            launch { play.refresh() }
            combine(desired, play.states, working, retryVerification) { model, packs, changing, retry ->
                // Unrelated transfer updates must not cancel file verification or dry-run inference.
                model?.takeIf { !changing && packs[it.packId()]?.phase == PlayPackPhase.Completed }
                    ?.let { it to retry }
            }.distinctUntilChanged().collectLatest { request ->
                val model = request?.first
                if (model == null) {
                    verifiedModel.value = null
                } else {
                    val file = play.assetFile(model.packId(), model.asset)
                    if (file == null) {
                        verifiedModel.value = null
                        lastProblem.value = SmartModelProblem.Integrity
                    } else {
                        try {
                            val stamp = CheckedPack(model, file.absolutePath, file.lastModified(), file.length())
                            if (stamp != checked) {
                                verifiedModel.value = null
                                checking.value = model
                                if (!verifyModelBytes(file, model)) {
                                    lastProblem.value = SmartModelProblem.Integrity
                                    return@collectLatest
                                }
                                if (!LocalSummary.hasInferenceMemory(context)) {
                                    lastProblem.value = SmartModelProblem.Memory
                                    return@collectLatest
                                }
                                val workingRuntime = try { LocalSummary.smokeSmartModel(context, model, file) }
                                catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) { false }
                                catch (_: OutOfMemoryError) { false }
                                if (!workingRuntime) {
                                    lastProblem.value = SmartModelProblem.Inference
                                    return@collectLatest
                                }
                                checked = stamp
                            }
                            if (desired.value == model && !working.value) {
                                verifiedModel.value = VerifiedOrganizerModel(model, file)
                                if (lastProblem.value in setOf(SmartModelProblem.Integrity, SmartModelProblem.Memory, SmartModelProblem.Inference)) {
                                    lastProblem.value = null
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            verifiedModel.value = null
                            lastProblem.value = SmartModelProblem.Integrity
                        } finally {
                            checking.value = null
                        }
                    }
                }
            }
        }
    }

    /** A persisted OS job can start before this process has verified the selected pack. */
    fun hasInstalledSelectionAwaitingVerification(): Boolean {
        val model = selection.value ?: return false
        if (!play.available || problem.value != null) return false
        val file = play.assetFile(model.packId(), model.asset) ?: return false
        return file.isFile && file.length() == model.bytes && installedFile() == null
    }

    fun installedFile(): VerifiedOrganizerModel? = verifiedModel.value?.takeIf {
        play.available && !working.value && desired.value == it.model &&
            it.file.isFile && it.file.length() == it.model.bytes
    }

    fun onForeground() {
        if (!play.available) return
        scope.launch {
            play.refresh()
            if (lastProblem.value == SmartModelProblem.Memory && LocalSummary.hasInferenceMemory(context)) {
                desired.value?.let(::recheckInstalled)
            }
        }
    }

    fun recheckInstalled(model: SmartOrganizerModel) {
        if (desired.value != model || checking.value != null ||
            play.states.value[model.packId()]?.phase != PlayPackPhase.Completed) return
        lastProblem.value = null
        retryVerification.update { it + 1 }
    }

    fun select(model: SmartOrganizerModel, replaceConfirmed: Boolean) {
        scope.launch {
            mutex.withLock {
                if (!play.available || working.value) return@withLock
                if (!LocalSummary.supportsSmartModel(context)) {
                    lastProblem.value = SmartModelProblem.Device
                    return@withLock
                }
                val other = desired.value?.takeUnless { it == model }
                if (other != null && !replaceConfirmed) return@withLock
                val otherPacks = SmartOrganizerModel.entries.filter {
                    it != model && (play.assetFile(it.packId(), it.asset) != null ||
                        play.states.value[it.packId()]?.phase in endingNeedsAttention)
                }
                if (otherPacks.isNotEmpty() && !replaceConfirmed) return@withLock
                val ownInstall = play.assetFile(model.packId(), model.asset)
                val supportedSpace = StatFs(context.filesDir.absolutePath).availableBytes
                val reclaimable = otherPacks.sumOf { play.assetFile(it.packId(), it.asset)?.length() ?: 0L }
                if (ownInstall == null && supportedSpace + reclaimable < model.bytes + (256L shl 20)) {
                    lastProblem.value = SmartModelProblem.Space
                    return@withLock
                }
                working.value = true
                lastProblem.value = null
                try {
                    LocalSummary.whenInferenceIdle {
                        for (previous in otherPacks) {
                            if (!removeAndWait(previous)) {
                                lastProblem.value = SmartModelProblem.Remove
                                return@whenInferenceIdle
                            }
                        }
                        if (ownInstall != null && !verifyModelBytes(ownInstall, model) && !removeAndWait(model)) {
                            lastProblem.value = SmartModelProblem.Remove
                            return@whenInferenceIdle
                        }
                        persist(model)
                        if (play.assetFile(model.packId(), model.asset) == null && !play.fetch(model.packId())) {
                            lastProblem.value = SmartModelProblem.Request
                        }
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
        if (desired.value == model) play.cancel(model.packId())
    }

    fun remove(model: SmartOrganizerModel) {
        scope.launch {
            mutex.withLock {
                if (desired.value != model || !play.available) return@withLock
                working.value = true
                try {
                    LocalSummary.whenInferenceIdle {
                        if (removeAndWait(model)) {
                            persist(null)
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

    private suspend fun removeAndWait(model: SmartOrganizerModel): Boolean {
        play.cancel(model.packId())
        play.remove(model.packId())
        repeat(25) {
            play.refresh()
            val phase = play.states.value[model.packId()]?.phase
            if (play.assetFile(model.packId(), model.asset) == null && phase !in endingNeedsAttention) return true
            delay(400)
        }
        return false
    }

    private fun readSelection(): SmartOrganizerModel? =
        SmartOrganizerModel.entries.firstOrNull { prefs.getString("selection", null) == it.name }

    private fun persist(model: SmartOrganizerModel?) {
        check(prefs.edit().putString("selection", model?.name).commit())
        desired.value = model
    }

    private data class CheckedPack(val model: SmartOrganizerModel, val path: String, val modified: Long, val length: Long)

    companion object {
        private val pendingPhases = setOf(PlayPackPhase.Pending, PlayPackPhase.Downloading, PlayPackPhase.Transferring,
            PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)
        private val endingNeedsAttention = pendingPhases + PlayPackPhase.Completed
        private var instance: SmartModelRuntime? = null

        @Synchronized fun get(context: Context): SmartModelRuntime =
            instance ?: SmartModelRuntime(context.applicationContext).also { instance = it }
    }
}

internal fun SmartOrganizerModel.packId(): PlayOrganizerPack = PlayOrganizerPack.valueOf(name)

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
