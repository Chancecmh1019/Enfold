package com.enfold.studio

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTheme
import java.io.File
import java.text.DateFormat
import java.time.Clock
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScreenCaptureActivity : ComponentActivity() {
    private val model: ScreenReviewModel by viewModels()
    private val authorize = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            finish()
        } else {
            try {
                startForegroundService(Intent(this, ScreenCaptureService::class.java)
                    .putExtra(ScreenCaptureService.EXTRA_ID, model.id)
                    .putExtra(ScreenCaptureService.EXTRA_GRANT, data))
            } catch (_: Exception) {
                ScreenCaptureExchange.complete(model.id, ScreenFrame.Failed)
            }
        }
    }
    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) model.record() else model.error = R.string.no_mic
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(EnfoldAppLanguages.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        lifecycleScope.launch {
            ScreenCaptureExchange.results.collect { result ->
                val frame = result[model.id] ?: return@collect
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                setContent {
                    EnfoldTheme(dynamic = true) {
                        ScreenReview(frame, model, microphone = ::toggleMic, exit = ::finish)
                    }
                }
            }
        }
        if (!model.requested) {
            model.requested = true
            val stagedToken = intent.getStringExtra(EXTRA_STAGED)
            if (stagedToken != null) {
                val staged = AttachmentReviewHandoff.take(stagedToken)
                if (staged != null) model.initializeNote(staged.note)
                ScreenCaptureExchange.complete(model.id, staged ?: ScreenFrame.Failed)
                return
            }
            // No review chrome or overlay is drawn before the frame is captured.
            val manager = requireNotNull(getSystemService(MediaProjectionManager::class.java))
            try {
                val request = if (Build.VERSION.SDK_INT >= 34)
                    manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                else manager.createScreenCaptureIntent()
                authorize.launch(request)
            } catch (_: Exception) {
                ScreenCaptureExchange.complete(model.id, ScreenFrame.Failed)
            }
            lifecycleScope.launch {
                delay(120_000)
                if (ScreenCaptureExchange.isActive(model.id) && ScreenCaptureExchange.results.value[model.id] == null)
                    finish()
            }
        }
    }

    private fun toggleMic() {
        if (model.mic.busy) {
            model.mic.stop()
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            model.record()
        } else microphone.launch(Manifest.permission.RECORD_AUDIO)
    }

    companion object {
        internal const val EXTRA_STAGED = "screenReviewStagedToken"
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.mic.stop()
    }
}

internal class ScreenReviewModel(app: Application) : AndroidViewModel(app) {
    val id = ScreenCaptureExchange.open()
    private val directory = File(app.cacheDir, "screen-audio/$id").apply { mkdirs() }
    private val drafts = VoiceDraftFiles(directory) { }
    val mic = Microphone(app, drafts)
    var requested = false
    private var importedNote = ""
    var note by mutableStateOf("")
        private set
    var voice by mutableStateOf<File?>(null)
    var starting by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var sent by mutableStateOf(false)
    var error by mutableStateOf<Int?>(null)
    var reminderNotice by mutableStateOf<Int?>(null)
        private set

    fun initializeNote(value: String) {
        importedNote = value
        note = value
    }

    fun editNote(value: String) {
        if (!saving && !sent && value.length <= MAX_TEXT) note = value
    }

    fun reminderProposal(clock: Clock = Clock.systemDefaultZone()) =
        ReminderRequest.fromCaptureNote(note, importedNote, clock)

    fun record() {
        if (voice != null || starting || saving) return
        error = null
        starting = true
        mic.begin(viewModelScope) { file ->
            starting = false
            voice = file
            if (file == null) error = R.string.mic_failed
        }
    }

    fun discardVoice() {
        val file = voice ?: return
        if (saving || mic.busy) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { drafts.remove(file) }
                if (voice == file) voice = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = R.string.voice_review_failed
            }
        }
    }

    fun save(frame: ScreenFrame.Ready) {
        if (sent || saving || starting || mic.busy) return
        saving = true
        error = null
        val submittedNote = note.trim()
        val submittedVoice = voice
        val reminder = reminderProposal()
        viewModelScope.launch {
            try {
                reminderNotice = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val saved = sharedCaptureStore(app).captureAndReturn(
                        listOf(CaptureInput(frame.kind, frame.source, name = frame.name, mime = frame.mime,
                            open = frame.file::inputStream)),
                        companionNote = submittedNote, companionVoice = submittedVoice,
                    ).single()
                    // Schedule after release of the store lock and only after the attachment commits.
                    when (reminder) {
                        CaptureReminderInstruction.None -> null
                        CaptureReminderInstruction.Unclear -> R.string.reminder_capture_ambiguous
                        is CaptureReminderInstruction.At -> {
                            val service = LocalReminders.get(app)
                            when (val result = service.schedule(saved.id, reminder.dueAt)) {
                                LocalReminders.SaveResult.Saved -> {
                                    val state = service.status(saved.id)
                                    when {
                                        !state.failed && !state.enabled -> R.string.reminder_pending_off
                                        !state.failed && !state.allowed -> R.string.reminder_os_disabled
                                        else -> R.string.reminder_queued
                                    }
                                }
                                else -> reminderScheduleMessage(result)
                            }
                        }
                    }
                }
                sent = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = R.string.operation_error
            } finally {
                saving = false
            }
        }
    }

    override fun onCleared() {
        mic.stop()
        ScreenCaptureExchange.close(id)
        directory.deleteRecursively()
        super.onCleared()
    }
}

@Composable
private fun ScreenReview(frame: ScreenFrame, model: ScreenReviewModel, microphone: () -> Unit, exit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val light = colors.surface.luminance() > 0.4f
    val backdrop = if (light) colors.inverseSurface else colors.surface
    val ink = if (light) colors.inverseOnSurface else colors.onSurface
    val bitmap by produceState<android.graphics.Bitmap?>(null, frame) {
        value = withContext(Dispatchers.IO) {
            val asset = frame as? ScreenFrame.Ready ?: return@withContext null
            if (asset.kind != "image") return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(asset.file.path, bounds)
            val edge = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (edge / sample > 1800) sample *= 2
            BitmapFactory.decodeFile(asset.file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
    val status by model.mic.state.collectAsState()
    var peaks by remember { mutableStateOf(emptyList<Float>()) }
    LaunchedEffect(status.ms) {
        if (status.recording) peaks = (peaks + status.peak).takeLast(48)
    }
    val outward = remember { Animatable(0f) }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val proposal = remember(model.note) { model.reminderProposal() }
    LaunchedEffect(model.sent) {
        if (model.sent) {
            model.reminderNotice?.let { notice ->
                Toast.makeText(context.applicationContext, context.getString(notice), Toast.LENGTH_LONG).show()
            }
            outward.animateTo(1f)
            exit()
        }
    }
    // Explicitly finish the review even when it is the root of a launcher shortcut task.
    BackHandler {
        if (!model.saving && !model.sent) exit()
    }
    Surface(color = backdrop, contentColor = ink, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = exit, enabled = !model.saving && !model.sent) {
                    Icon(painterResource(R.drawable.ic_wall_close), stringResource(R.string.cancel))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                if (frame == ScreenFrame.Failed) {
                    Text(stringResource(R.string.screen_capture_failed),
                        style = MaterialTheme.typography.bodyLarge)
                } else if (frame is ScreenFrame.Ready) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        translationX = size.width * outward.value
                        alpha = 1f - outward.value
                    }, contentAlignment = Alignment.Center) {
                        when (frame.kind) {
                            "image" -> bitmap?.let {
                                Image(it.asImageBitmap(), stringResource(R.string.screen_capture_preview),
                                    Modifier.aspectRatio(it.width.toFloat() / it.height)
                                        .clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Fit)
                            } ?: CircularProgressIndicator()
                            "pdf" -> EnfoldMediaPreview(frame.file, frame.kind, frame.name,
                                Modifier.widthIn(max = 540.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)),
                                previewHeightLimit = 420.dp)
                            else -> {
                                val text by produceState("", frame) {
                                    if (frame.mime?.startsWith("text/") == true) value = withContext(Dispatchers.IO) {
                                        frame.file.bufferedReader().use { reader ->
                                            val preview = CharArray(3600)
                                            val length = reader.read(preview).coerceAtLeast(0)
                                            String(preview, 0, length)
                                        }
                                    }
                                }
                                if (frame.mime?.startsWith("audio/") == true) {
                                    RecordingPreview(frame.file, onDiscard = exit)
                                } else {
                                    Text(text.ifBlank { frame.name }, style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 10, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            model.voice?.let { RecordingPreview(it, onDiscard = model::discardVoice) }
            if (status.recording) RecordingWave(peaks, 1f, Modifier.fillMaxWidth().height(30.dp), colors.primary)
            model.error?.let { Text(stringResource(it), color = colors.errorContainer) }
            if (frame is ScreenFrame.Ready) {
                if (proposal != CaptureReminderInstruction.None) {
                    val label = when (proposal) {
                        is CaptureReminderInstruction.At -> stringResource(R.string.reminder_capture_detected,
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                                .format(Date(proposal.dueAt)))
                        else -> stringResource(R.string.reminder_capture_ambiguous)
                    }
                    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface, modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(painterResource(R.drawable.ic_reminder_clock), contentDescription = null,
                                modifier = Modifier.size(20.dp), tint = colors.primary)
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Surface(shape = EnfoldDesign.pill, color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface, modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = microphone, enabled = !model.saving && !model.sent &&
                            model.voice == null && (!model.starting || status.recording)) {
                            val label = if (status.recording) R.string.voice_finish_recording else R.string.start_audio
                            Icon(painterResource(if (status.recording) R.drawable.ic_voice_stop else R.drawable.ic_mic),
                                stringResource(label))
                        }
                        val hint = stringResource(R.string.screen_capture_note)
                        BasicTextField(model.note, model::editNote,
                            enabled = !model.saving && !model.sent,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = hint },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary), maxLines = 3,
                            decorationBox = { field ->
                                Box(contentAlignment = Alignment.Center) {
                                    if (model.note.isEmpty()) Text(hint, color = colors.onSurfaceVariant)
                                    field()
                                }
                            })
                        FilledIconButton(onClick = { model.save(frame) }, enabled =
                            !model.saving && !model.sent && !model.starting && !status.recording && (frame.kind != "image" || bitmap != null)) {
                            if (model.saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(painterResource(R.drawable.ic_voice_send), stringResource(R.string.screen_capture_save_item))
                        }
                    }
                }
            }
        }
    }
}
