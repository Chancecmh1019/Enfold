package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldFilledTonalIconButton

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTooltip
import com.enfold.studio.design.ReferenceMotion
import com.enfold.studio.design.enfoldReveal
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
internal fun Recording(model: CaptureModel, target: String? = null, dismiss: () -> Unit) {
    val mic by model.mic.state.collectAsState()
    val phase by model.voiceCapture.collectAsState()
    val context = LocalContext.current
    var issued by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var stopIssued by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) model.record(target)
    }
    fun start() {
        denied = false
        stopIssued = false
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            model.record(target)
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(Unit) {
        if (!issued && phase == VoiceCapturePhase.Idle) {
            issued = true
            start()
        }
    }
    LaunchedEffect(phase) {
        if (phase == VoiceCapturePhase.Saved) dismiss()
    }
    val working = mic.recording || phase == VoiceCapturePhase.Starting || phase == VoiceCapturePhase.Saving
    ScrollDialog(stringResource(R.string.voice), dismiss, allowDismiss = { !working }) {
        val colors = MaterialTheme.colorScheme
        if (mic.recording && !stopIssued) {
            val level by animateFloatAsState(mic.peak, animationSpec = ReferenceMotion.meter(), label = "Recording input level")
            Surface(shape = EnfoldDesign.pill, color = colors.errorContainer, contentColor = colors.onErrorContainer,
                modifier = Modifier.fillMaxWidth().enfoldReveal(Unit)) {
                Column(Modifier.padding(horizontal = EnfoldDesign.section, vertical = EnfoldDesign.large),
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(stringResource(R.string.live_recording, mic.ms / 1000), style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { level }, modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = colors.onErrorContainer, trackColor = colors.onErrorContainer.copy(alpha = 0.25f))
                }
            }
            Text(stringResource(R.string.mic_notice), color = colors.onSurfaceVariant)
            EnfoldButton(onClick = { stopIssued = true; model.mic.stop() }, shape = EnfoldDesign.pill,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)) {
                Text(stringResource(R.string.finish_audio))
            }
        } else if (working || phase == VoiceCapturePhase.Saved) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(if (stopIssued || phase == VoiceCapturePhase.Saving) R.string.voice_saving
                else R.string.voice_starting))
            if (!stopIssued && phase == VoiceCapturePhase.Starting) {
                EnfoldTextButton(onClick = { stopIssued = true; model.mic.stop() }) { Text(stringResource(R.string.cancel)) }
            }
        } else {
            if (denied) Text(stringResource(R.string.no_mic))
            if (phase == VoiceCapturePhase.Failed) Text(stringResource(R.string.mic_failed))
            if (denied || phase == VoiceCapturePhase.Failed ||
                (issued && phase == VoiceCapturePhase.Idle)) {
                WallAction(R.string.start_audio, ::start)
            }
            val drafts by produceState(emptyList<File>(), phase) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.filesDir.listFiles().orEmpty().filter {
                        it.name.startsWith("voice-") && it.extension == "wav" && it.length() > 44
                    }
                }
            }
            drafts.forEach { draft ->
                Text(draft.name)
                WallAction(R.string.recover_audio, { model.saveVoice(draft, target) })
            }
            WallAction(R.string.close, dismiss)
        }
    }
}

@Composable
internal fun VoicePanel(row: Capture, model: CaptureModel) {
    val context = LocalContext.current
    val audio = model.asset(requireNotNull(row.voiceAsset ?: row.asset))
    var player by remember(row.id) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(row.id) {
        onDispose { player?.release(); player = null }
    }
    val playbackLabel = stringResource(if (player == null) R.string.play_audio else R.string.stop_audio)
    val togglePlayback: () -> Unit = {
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
    }
    Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(EnfoldDesign.large), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Icon(painterResource(R.drawable.ic_mic), null)
            Text(stringResource(R.string.voice), modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium)
            EnfoldTooltip(playbackLabel) {
                EnfoldFilledTonalIconButton(onClick = togglePlayback) {
                    Icon(painterResource(if (player == null) R.drawable.ic_voice_play else R.drawable.ic_voice_stop),
                        contentDescription = playbackLabel)
                }
            }
        }
    }
    if (!row.allowsTranscription()) return
    val data = remember(row.review) { reviewData(row.review) }
    val files = remember { ModelFiles(File(context.filesDir, "models")).packages() }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    var terms by remember { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    val drafts by model.voice.drafts.collectAsState()
    val active by model.voice.active.collectAsState()
    val corrected = drafts[row.id]?.text ?: data.optString("transcript", data.optString("asr"))
    val status by model.state.collectAsState()
    Text(stringResource(R.string.asr_hint))
    if (row.id in active) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        WallAction(R.string.cancel, { model.voice.cancel(row.id) })
    } else if (!data.has("asr")) files.forEach { file ->
        WallActionWithHash(file.name, !status.busy) { model.voice.start(row.id, file) }
    }
    if (data.has("asr")) {
        Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().enfoldReveal(row.id)) {
            Text(data.optString("asr"), modifier = Modifier.padding(EnfoldDesign.large),
                style = MaterialTheme.typography.bodyLarge)
        }
        TextField(corrected, { model.voice.edit(row.id, it) },
            label = { Text(stringResource(R.string.transcript)) },
            shape = EnfoldDesign.input, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ))
        EditLine(terms, R.string.dictionary) { terms = it }
        FlowRow {
            EnfoldTextButton(onClick = { preferences.edit().putString("terms", terms).apply() }) {
                Text(stringResource(R.string.save_terms))
            }
            terms.split(',', '，').filter { it.isNotBlank() }.forEach { word ->
                EnfoldTextButton(onClick = { model.voice.edit(row.id, (corrected + word.trim()).take(MAX_TEXT)) }) { Text(word) }
            }
        }
        WallAction(R.string.save, { model.saveTranscript(row.id) }, !status.busy && row.id in drafts)
    }
}

@Composable
private fun WallActionWithHash(hash: String, enabled: Boolean, onClick: () -> Unit) {
    EnfoldOutlinedButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.transcribe_with, hash.take(12)))
    }
}
