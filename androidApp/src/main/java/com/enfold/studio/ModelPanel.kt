package com.enfold.studio

import android.app.ActivityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

@Composable
internal fun ModelPanel() {
    var open by remember { mutableStateOf(false) }
    WallAction(R.string.models, { open = true })
    if (!open) return
    val context = LocalContext.current
    val models = remember { ModelFiles(File(context.filesDir, "models")) }
    var sha by remember { mutableStateOf("") }
    var identity by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val files by produceState(emptyList<ModelFiles.Entry>(), refresh) {
        value = withContext(Dispatchers.IO) { models.entries() }
    }
    val memory = remember(refresh) {
        ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    heavyJob.withLock {
                        requireNotNull(context.contentResolver.openInputStream(uri)).use { models.install(it, sha, identity) }
                    }
                }
                message = R.string.hash_ok
                refresh++
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = R.string.package_error }
            finally { job = null }
        }
    }
    ScrollDialog(stringResource(R.string.models), { open = false }) {
        Text(stringResource(R.string.memory_report, memory.availMem shr 20, memory.totalMem shr 20,
            context.filesDir.usableSpace shr 20))
        Text(stringResource(R.string.model_guidance))
        EditLine(identity, R.string.model_identity) { if (job == null) identity = it }
        EditLine(sha, R.string.checksum) { if (job == null) sha = it.trim().lowercase() }
        if (job == null) WallAction(R.string.add_model, { picker.launch(arrayOf("*/*")) },
            SHA.matches(sha) && identity.isNotBlank())
        else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            WallAction(R.string.cancel, { job?.cancel() })
        }
        if (message != 0) Text(stringResource(message))
        files.forEach { entry ->
            val file = entry.directory
            Text(entry.identity ?: stringResource(R.string.model_index_error))
            Text(file.name)
            entry.size?.let { Text(stringResource(R.string.model_size_bytes, it)) }
            if (entry.indexed) {
                WallAction(R.string.verify_model, {
                    job = scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                heavyJob.withLock { models.verifiedPayload(file) }
                            }
                            message = R.string.hash_ok
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            message = R.string.model_integrity_error
                        } finally {
                            refresh++
                            job = null
                        }
                    }
                }, job == null)
            }
            TextButton(enabled = job == null, onClick = {
                job = scope.launch {
                    val ok = withContext(Dispatchers.IO) { heavyJob.withLock { file.deleteRecursively() } }
                    message = if (ok) R.string.deleted else R.string.operation_error
                    refresh++
                    job = null
                }
            }) { Text(stringResource(R.string.remove_model)) }
        }
        WallAction(R.string.close, { open = false })
    }
}

@Composable
internal fun ExtractPanel(row: Capture) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(stringResource(R.string.inspect_facts)) }
    if (open) {
        val decision by produceState<Decision?>(null, row) {
            value = withContext(Dispatchers.Default) { RuleEngine().use { it.run(row) } }
        }
        when (val result = decision) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is Decision.Evidence -> result.facts.forEach {
                Text("${it.span.first}–${it.span.last}  ·  ${it.value}")
            }
            else -> Text(stringResource(R.string.no_facts))
        }
    }
}
