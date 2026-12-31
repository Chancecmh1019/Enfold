package com.enfold.studio

import android.Manifest
import android.media.MediaPlayer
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

@Composable
internal fun Recording(model: CaptureModel, dismiss: () -> Unit) {
    val mic by model.mic.state.collectAsState()
    val context = LocalContext.current
    var denial by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) model.record() else denial = true
    }
    ScrollDialog(stringResource(R.string.voice), { model.mic.stop(); dismiss() }) {
        Text(stringResource(R.string.mic_notice))
        if (mic.recording) {
            Text(stringResource(R.string.live_recording, mic.ms / 1000), style = MaterialTheme.typography.headlineMedium)
            LinearProgressIndicator(progress = { mic.peak }, modifier = Modifier.fillMaxWidth().height(16.dp))
            Button(onClick = { model.mic.stop(); dismiss() }) { Text(stringResource(R.string.finish_audio)) }
        } else {
            if (denial) Text(stringResource(R.string.no_mic))
            WallAction(R.string.start_audio, { permission.launch(Manifest.permission.RECORD_AUDIO) })
            val state by model.state.collectAsState()
            val drafts = remember(state.busy, mic.recording) {
                context.filesDir.listFiles().orEmpty().filter { it.name.startsWith("voice-") && it.extension == "wav" && it.length() > 44 }
            }
            drafts.forEach { draft ->
                Text(draft.name)
                WallAction(R.string.recover_audio, { model.saveVoice(draft) }, !state.busy)
            }
            WallAction(R.string.close, { dismiss() })
        }
    }
}

@Composable
internal fun VoicePanel(row: Capture, model: CaptureModel) {
    val context = LocalContext.current
    val audio = model.asset(requireNotNull(row.asset))
    var player by remember(row.id) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(row.id) {
        onDispose { player?.release(); player = null }
    }
    WallAction(if (player == null) R.string.play_audio else R.string.stop_audio, {
        val current = player
        if (current != null) {
            current.release()
            player = null
        } else {
            val next = MediaPlayer()
            try {
                player = next
                next.setDataSource(audio.absolutePath)
                next.setOnPreparedListener { it.start() }
                next.setOnCompletionListener { it.release(); player = null }
                next.setOnErrorListener { p, _, _ ->
                    p.release()
                    player = null
                    model.platformFailure(R.string.operation_error)
                    true
                }
                next.prepareAsync()
            } catch (_: Exception) {
                next.release()
                player = null
                model.platformFailure(R.string.operation_error)
            }
        }
    })
    if (row.trashed || row.excluded || row.mime != "audio/wav") return
    val data = remember(row.review) { reviewData(row.review) }
    val files = remember { ModelFiles(File(context.filesDir, "models")).packages() }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    var terms by remember { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    var corrected by remember(row.id, row.review) { mutableStateOf(data.optString("transcript", data.optString("asr"))) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val status by model.state.collectAsState()
    Text(stringResource(R.string.asr_hint))
    if (job != null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        WallAction(R.string.cancel, { job?.cancel() })
    } else if (!data.has("asr")) files.forEach { file ->
        WallActionWithHash(file.name, !status.busy) {
            job = scope.launch {
                try {
                    val raw = transcribe(audio, file, context.cacheDir)
                    val updated = reviewData(row.review).put("asr", raw).put("asrModel", file.name)
                    model.review(row, updated.toString(), false)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { model.platformFailure(R.string.asr_error) }
                catch (_: OutOfMemoryError) { model.platformFailure(R.string.asr_error) }
                finally { job = null }
            }
        }
    }
    if (data.has("asr")) {
        Text(data.optString("asr"))
        OutlinedTextField(corrected, { if (it.length <= 32768) corrected = it },
            label = { Text(stringResource(R.string.transcript)) }, modifier = Modifier.fillMaxWidth())
        EditLine(terms, R.string.dictionary) { terms = it }
        FlowRow {
            TextButton(onClick = { preferences.edit().putString("terms", terms).apply() }) {
                Text(stringResource(R.string.save_terms))
            }
            terms.split(',', '，').filter { it.isNotBlank() }.forEach { word ->
                TextButton(onClick = { corrected = (corrected + word.trim()).take(32768) }) { Text(word) }
            }
        }
        WallAction(R.string.save, {
            model.review(row, reviewData(row.review).put("transcript", corrected).toString(), false)
        }, !status.busy)
    }
}

@Composable
private fun WallActionWithHash(hash: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.transcribe_with, hash.take(12)))
    }
}
