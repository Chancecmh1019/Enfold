package com.enfold.studio

import android.content.Context
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.tasks.Task
import com.google.android.play.core.aipacks.AiPackManager
import com.google.android.play.core.aipacks.AiPackManagerFactory
import com.google.android.play.core.aipacks.AiPackState
import com.google.android.play.core.aipacks.AiPackStateUpdateListener
import com.google.android.play.core.aipacks.model.AiPackStatus
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Suppress("DEPRECATION")
internal fun createPlayAiDelivery(context: Context): PlayAiDelivery {
    val app = context.applicationContext
    val installer = runCatching {
        if (Build.VERSION.SDK_INT >= 30) app.packageManager.getInstallSourceInfo(app.packageName).installingPackageName
        else app.packageManager.getInstallerPackageName(app.packageName)
    }.getOrNull()
    if (!BuildConfig.PLAY_AI_DELIVERY || installer != "com.android.vending") return disabledPlayAiDelivery()
    return runCatching { StorePlayAiDelivery(AiPackManagerFactory.getInstance(app)) }
        .getOrElse { disabledPlayAiDelivery() }
}

private class StorePlayAiDelivery(private val manager: AiPackManager) : PlayAiDelivery {
    private val requested = Mutex()
    private val packs = PlayOrganizerPack.entries
    private val selectablePacks = packs.filter { it.model != null }
    private val updates = MutableStateFlow(packs.associateWith { PlayPackProgress(PlayPackPhase.Unknown) })
    override val states = updates.asStateFlow()
    override val available = true
    private val listener = AiPackStateUpdateListener(::publish)

    init { manager.registerListener(listener) }

    private fun publish(state: AiPackState) {
        val pack = packs.firstOrNull { it.module == state.name() } ?: return
        val phase = if (manager.getPackLocation(pack.module) != null) PlayPackPhase.Completed
        else when (state.status()) {
            AiPackStatus.NOT_INSTALLED -> PlayPackPhase.NotInstalled
            AiPackStatus.PENDING -> PlayPackPhase.Pending
            AiPackStatus.DOWNLOADING -> PlayPackPhase.Downloading
            AiPackStatus.TRANSFERRING -> PlayPackPhase.Transferring
            AiPackStatus.WAITING_FOR_WIFI -> PlayPackPhase.WaitingForWifi
            AiPackStatus.REQUIRES_USER_CONFIRMATION -> PlayPackPhase.RequiresConfirmation
            AiPackStatus.COMPLETED -> PlayPackPhase.Completed
            AiPackStatus.FAILED -> PlayPackPhase.Failed
            AiPackStatus.CANCELED -> PlayPackPhase.Canceled
            else -> PlayPackPhase.Unknown
        }
        updates.update { it + (pack to PlayPackProgress(phase, state.bytesDownloaded(),
            state.totalBytesToDownload(), state.errorCode().takeIf { code -> code != 0 })) }
    }

    override suspend fun refresh(): Boolean = playRequest {
        for (legacy in packs.filter { it.model == null }) {
            val installed = manager.getPackLocation(legacy.module) != null
            updates.update { it + (legacy to PlayPackProgress(
                if (installed) PlayPackPhase.Completed else PlayPackPhase.NotInstalled,
            )) }
        }
        manager.getPackStates(selectablePacks.map(PlayOrganizerPack::module)).awaitResult()?.let { result ->
            result.packStates().values.forEach(::publish)
            true
        } ?: false
    }

    override suspend fun fetch(pack: PlayOrganizerPack): Boolean = requested.withLock {
        playRequest {
            if (pack.model == null || !refresh()) return@playRequest false
            val active = setOf(PlayPackPhase.Pending, PlayPackPhase.Downloading, PlayPackPhase.Transferring,
                PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)
            // Allow a staged replacement next to the installed model, never a second transfer.
            if (selectablePacks.any { it != pack && updates.value[it]?.phase in active }) return@playRequest false
            manager.fetch(listOf(pack.module)).awaitResult()?.let { result ->
                result.packStates().values.forEach(::publish)
                true
            } ?: false
        }
    }

    override suspend fun remove(pack: PlayOrganizerPack): Boolean = requested.withLock {
        playRequest {
            if (!manager.removePack(pack.module).awaitCompleted()) return@playRequest false
            updates.update { it + (pack to PlayPackProgress(PlayPackPhase.NotInstalled)) }
            true
        }
    }

    override fun cancel(pack: PlayOrganizerPack) {
        runCatching { manager.cancel(listOf(pack.module)).packStates().values.forEach(::publish) }
    }

    override fun confirm(launcher: ActivityResultLauncher<IntentSenderRequest>) =
        runCatching { manager.showConfirmationDialog(launcher) }.getOrDefault(false)

    override fun assetFile(pack: PlayOrganizerPack, filename: String): File? = runCatching {
        if (!filename.matches(Regex("[A-Za-z0-9._-]+"))) return null
        val folder = manager.getPackLocation(pack.module)?.assetsPath() ?: return null
        val base = File(folder).canonicalFile
        val actual = base.resolve(filename).canonicalFile
        actual.takeIf { it.parentFile == base && it.isFile }
    }.getOrNull()

    override fun close() { manager.unregisterListener(listener) }
}

private suspend fun playRequest(block: suspend () -> Boolean): Boolean = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    false
}

private suspend fun <T> Task<T>.awaitResult(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { result -> continuation.resume(if (result.isSuccessful) result.result else null) }
}

private suspend fun Task<*>.awaitCompleted(): Boolean = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { continuation.resume(it.isSuccessful) }
}
