package com.enfold.studio

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*

internal enum class IntroStage(val title: Int, val body: Int) {
    Language(R.string.app_language_title, R.string.app_language_intro_body),
    Welcome(R.string.intro_headline, R.string.intro_stage_welcome_body),
    Capture(R.string.intro_stage_capture_title, R.string.intro_stage_capture_body),
    Permissions(R.string.intro_permissions, R.string.intro_stage_permissions_body),
    Appearance(R.string.appearance, R.string.intro_stage_appearance_body),
    Models(R.string.models, R.string.intro_stage_models_body),
    Restore(R.string.intro_restore, R.string.intro_stage_restore_body),
    Ready(R.string.intro_ready, R.string.intro_stage_ready_body),
}

@Composable
internal fun EnfoldIntro(model: CaptureModel, onDismiss: () -> Unit, onFirstNote: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    val state by model.state.collectAsState()
    val autoOcr by model.autoImageOcr.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var backwards by rememberSaveable { mutableStateOf(false) }
    fun turn(delta: Int) {
        backwards = delta < 0
        page = (page + delta).coerceIn(IntroStage.entries.indices)
    }
    val focused = LocalWindowInfo.current.isWindowFocused
    fun microphoneGranted() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var microphone by remember { mutableStateOf(microphoneGranted()) }
    LaunchedEffect(focused) { if (focused) microphone = microphoneGranted() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { microphone = it }
    val stage = IntroStage.entries[page.coerceIn(IntroStage.entries.indices)]
    val restoreActive = stage == IntroStage.Restore &&
        (state.busy || state.encryptedImport != null || state.restorePreview != null)
    val permissionStage = stage == IntroStage.Permissions
    val skipVisible = !permissionStage || !microphone
    val footerVisible = !permissionStage || microphone
    val ready = stage == IntroStage.Ready

    BackHandler(page > 0 && !restoreActive) { turn(-1) }
    EnfoldTheme(dynamic = true) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
                contentAlignment = Alignment.TopCenter) {
                val wide = maxWidth >= 760.dp && LocalDensity.current.fontScale < 1.6f
                val short = maxHeight < 530.dp
                val narrowHero = (maxHeight * 0.37f).coerceIn(if (short) 102.dp else 192.dp, 322.dp)
                Column(Modifier.widthIn(max = if (wide) 956.dp else 560.dp).fillMaxSize()
                    .padding(horizontal = if (short) EnfoldDesign.medium else Editorial.edge)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        if (page > 0) WallIconAction(R.drawable.ic_wall_back, R.string.back) {
                            if (!restoreActive) turn(-1)
                        } else Spacer(Modifier.width(ReferenceChrome.target))
                        Text(stringResource(R.string.intro_progress, page + 1, IntroStage.entries.size),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = colors.onSurfaceVariant)
                        if (skipVisible) EnfoldTextButton(enabled = !restoreActive, onClick = {
                            if (permissionStage || stage == IntroStage.Models || stage == IntroStage.Language) turn(1) else onDismiss()
                        }) { Text(stringResource(R.string.intro_skip)) }
                        else Spacer(Modifier.width(ReferenceChrome.target))
                    }
                    LinearProgressIndicator(progress = { (page + 1f) / IntroStage.entries.size },
                        modifier = Modifier.fillMaxWidth().padding(bottom = EnfoldDesign.small))
                    key(stage) {
                        val copy: @Composable () -> Unit = {
                            Column(Modifier.fillMaxWidth().enfoldPageEnter(stage, reverse = backwards),
                                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                Text(stringResource(stage.title), Modifier.semantics { heading() },
                                    style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
                                Text(stringResource(stage.body), color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge)
                                when (stage) {
                                    IntroStage.Language -> AppLanguagePreference(showTitle = false)
                                    IntroStage.Welcome, IntroStage.Ready -> Unit
                                    IntroStage.Capture -> {
                                        HorizontalDivider(color = colors.outlineVariant)
                                        ToggleLine(R.string.release_auto_ocr, autoOcr == true,
                                            autoOcr != null && !state.busy, model::setAutoImageOcr)
                                        Text(stringResource(R.string.release_auto_ocr_description),
                                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        if (BuildConfig.SIDELOAD_AI_DELIVERY) {
                                            HorizontalDivider(color = colors.outlineVariant)
                                            WebReadingPreference()
                                        }
                                    }
                                    IntroStage.Permissions -> {
                                        IntroAccessRow(R.drawable.ic_mic, R.string.intro_access_voice,
                                            if (microphone) R.string.intro_microphone_allowed else R.string.intro_stage_microphone_note)
                                        if (!microphone) {
                                            EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                                permission.launch(Manifest.permission.RECORD_AUDIO)
                                            }) { Text(stringResource(R.string.intro_allow_microphone)) }
                                        }
                                        HorizontalDivider(color = colors.outlineVariant)
                                        IntroAccessRow(R.drawable.ic_photo, R.string.intro_system_access, R.string.intro_system_files)
                                        IntroAccessRow(R.drawable.ic_take_photo, R.string.intro_stage_system_apps,
                                            R.string.intro_system_camera_calendar)
                                        HorizontalDivider(color = colors.outlineVariant)
                                        ScreenLaunchControls()
                                        HorizontalDivider(color = colors.outlineVariant)
                                        ReminderPreferences()
                                    }
                                    IntroStage.Appearance -> {
                                        AppearancePreferencesControls()
                                        HorizontalDivider(color = colors.outlineVariant)
                                        PrivacyWindowPreferencesControls()
                                    }
                                    IntroStage.Models -> ModelPanel()
                                    IntroStage.Restore -> {
                                        state.importResult?.let {
                                            Text(stringResource(R.string.imported_counts, it.imported, it.skipped))
                                        }
                                        if (state.error && state.status == R.string.import_error) {
                                            Text(stringResource(R.string.import_error), color = colors.error)
                                        }
                                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                        EnfoldOutlinedButton(enabled = !restoreActive, onClick = onRestore,
                                            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.import_zip)) }
                                    }
                                }
                            }
                        }
                        val scroll = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(vertical = EnfoldDesign.medium)
                        if (wide) {
                            Row(scroll, horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.section),
                                verticalAlignment = Alignment.Top) {
                                IntroHero(stage, Modifier.weight(1.05f).heightIn(min = 224.dp, max = 350.dp).aspectRatio(1.22f))
                                Box(Modifier.weight(1f)) { copy() }
                            }
                        } else {
                            Column(scroll, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                                if (stage != IntroStage.Language) IntroHero(stage, Modifier.fillMaxWidth().height(narrowHero))
                                copy()
                            }
                        }
                    }
                    if (footerVisible) {
                        Column(Modifier.fillMaxWidth().padding(top = EnfoldDesign.small, bottom = EnfoldDesign.medium),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            EnfoldButton(enabled = !restoreActive, onClick = { if (ready) onDismiss() else turn(1) },
                                modifier = Modifier.widthIn(max = 388.dp).fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(if (ready) R.string.intro_enter_inbox else R.string.intro_next))
                            }
                            if (ready) EnfoldTextButton(onClick = onFirstNote) {
                                Text(stringResource(R.string.intro_first_note))
                            }
                        }
                    }
                }
            }
        }
        ImportBackupDialogs(state, model)
    }
}

@Composable
private fun IntroAccessRow(icon: Int, title: Int, body: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
        verticalAlignment = Alignment.Top) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
