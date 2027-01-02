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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.enfold.studio.design.*

internal enum class IntroStage(val title: Int, val body: Int, val icon: Int) {
    Language(R.string.app_language_title, R.string.app_language_intro_body, R.drawable.ic_intro_language),
    Welcome(R.string.intro_headline, R.string.intro_stage_welcome_body, R.drawable.ic_nav_inbox),
    Capture(R.string.intro_stage_capture_title, R.string.intro_stage_capture_body, R.drawable.ic_capture_tile),
    Permissions(R.string.intro_permissions, R.string.intro_stage_permissions_body, R.drawable.ic_settings_privacy),
    Appearance(R.string.appearance, R.string.intro_stage_appearance_body, R.drawable.ic_nav_settings),
    Models(R.string.models, R.string.intro_stage_models_body, R.drawable.ic_intro_chip),
    Restore(R.string.intro_restore, R.string.intro_stage_restore_body, R.drawable.ic_restore),
    Ready(R.string.intro_ready, R.string.intro_stage_ready_body, R.drawable.ic_ocr_confirm),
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
                val largeType = LocalDensity.current.fontScale >= 1.5f
                val stackedFooter = largeType || maxWidth < 350.dp || ready
                val short = maxHeight < 530.dp
                val sideInset = if (maxWidth >= 360.dp) 28.dp else EnfoldDesign.large
                Column(Modifier.widthIn(max = 516.dp).fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.medium)
                        .heightIn(min = ReferenceChrome.target), verticalAlignment = Alignment.CenterVertically) {
                        if (page > 0) WallIconAction(R.drawable.ic_wall_back, R.string.back) {
                            if (!restoreActive) turn(-1)
                        }
                        Spacer(Modifier.weight(1f))
                        if (skipVisible) EnfoldTextButton(enabled = !restoreActive, onClick = {
                            if (permissionStage || stage == IntroStage.Models || stage == IntroStage.Language) turn(1) else onDismiss()
                        }) { Text(stringResource(R.string.intro_skip)) }
                    }
                    key(stage) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = sideInset)
                                .padding(top = if (short) EnfoldDesign.small else EnfoldDesign.section,
                                    bottom = EnfoldDesign.large)
                                .enfoldPageEnter(stage, reverse = backwards),
                            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large),
                        ) {
                            IntroHeading(stage, short || largeType)
                            OnboardingPeep(stage, compact = short || largeType)
                            when (stage) {
                                IntroStage.Language -> AppLanguagePreference(showTitle = false)
                                IntroStage.Welcome, IntroStage.Ready -> Unit
                                IntroStage.Capture -> {
                                    ToggleLine(R.string.release_auto_ocr, autoOcr == true,
                                        autoOcr != null && !state.busy, model::setAutoImageOcr)
                                    if (BuildConfig.SIDELOAD_AI_DELIVERY) {
                                        IntroSectionDivider()
                                        WebReadingPreference()
                                    }
                                }
                                IntroStage.Permissions -> {
                                    IntroAccessRow(R.drawable.ic_mic, R.string.intro_access_voice,
                                        if (microphone) R.string.intro_microphone_allowed else R.string.intro_compact_mic)
                                    if (!microphone) {
                                        EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                            permission.launch(Manifest.permission.RECORD_AUDIO)
                                        }) { Text(stringResource(R.string.intro_allow_microphone)) }
                                    }
                                    IntroSectionDivider()
                                    IntroAccessRow(R.drawable.ic_photo, R.string.intro_system_access, R.string.intro_compact_picker)
                                    IntroAccessRow(R.drawable.ic_take_photo, R.string.intro_stage_system_apps,
                                        R.string.intro_compact_system_apps)
                                    IntroSectionDivider()
                                    ScreenLaunchControls()
                                    IntroSectionDivider()
                                    ReminderPreferences()
                                }
                                IntroStage.Appearance -> {
                                    AppearancePreferencesControls()
                                    IntroSectionDivider()
                                    PrivacyWindowPreferencesControls()
                                }
                                IntroStage.Models -> ModelPanel(inOnboarding = true)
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
                    IntroFooter(
                        page = page,
                        stacked = stackedFooter,
                        ready = ready,
                        showNext = footerVisible,
                        enabled = !restoreActive,
                        sideInset = sideInset,
                        onNext = { if (ready) onDismiss() else turn(1) },
                        onFirstNote = onFirstNote,
                    )
                }
            }
        }
        ImportBackupDialogs(state, model)
    }
}

@Composable
private fun IntroHeading(stage: IntroStage, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(stage.icon), contentDescription = null, modifier = Modifier.size(24.dp),
                tint = colors.primary)
            Text(stringResource(stage.title), Modifier.weight(1f).semantics { heading() },
                style = if (compact) MaterialTheme.typography.headlineSmall
                else MaterialTheme.typography.headlineLarge.copy(fontSize = 38.sp, lineHeight = 46.sp))
        }
        Text(stringResource(stage.body), color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun IntroSectionDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun IntroFooter(
    page: Int,
    stacked: Boolean,
    ready: Boolean,
    showNext: Boolean,
    enabled: Boolean,
    sideInset: androidx.compose.ui.unit.Dp,
    onNext: () -> Unit,
    onFirstNote: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val progress: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            Text(stringResource(R.string.intro_progress, page + 1, IntroStage.entries.size),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            LinearProgressIndicator(progress = { (page + 1f) / IntroStage.entries.size },
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                color = colors.primary, trackColor = colors.surfaceContainerHighest)
        }
    }
    val next: @Composable (Modifier) -> Unit = { modifier ->
        EnfoldButton(
            onClick = onNext, enabled = enabled, modifier = modifier.heightIn(min = 64.dp),
            shape = EnfoldDesign.pill, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(stringResource(if (ready) R.string.intro_enter_inbox else R.string.intro_next),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold))
            if (!stacked) {
                Spacer(Modifier.width(EnfoldDesign.small))
                Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null,
                    modifier = Modifier.size(21.dp))
            }
        }
    }
    val insets = Modifier.fillMaxWidth().padding(horizontal = sideInset)
        .padding(top = EnfoldDesign.medium, bottom = EnfoldDesign.section)
    if (stacked || !showNext) {
        Column(insets, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            horizontalAlignment = Alignment.CenterHorizontally) {
            progress(Modifier.fillMaxWidth())
            if (showNext) next(Modifier.fillMaxWidth())
            if (ready) EnfoldTextButton(onClick = onFirstNote) { Text(stringResource(R.string.intro_first_note)) }
        }
    } else {
        Row(insets, horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.large),
            verticalAlignment = Alignment.CenterVertically) {
            progress(Modifier.weight(1f))
            next(Modifier.widthIn(min = 128.dp))
        }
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
