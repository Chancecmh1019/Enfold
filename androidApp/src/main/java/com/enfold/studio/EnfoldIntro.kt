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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*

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

private enum class IntroStage(val title: Int, val body: Int, val icon: Int) {
    Welcome(R.string.intro_headline, R.string.intro_body, R.drawable.ic_nav_inbox),
    Permissions(R.string.intro_permissions, R.string.intro_permissions_body, R.drawable.ic_mic),
    Restore(R.string.intro_restore, R.string.intro_restore_body, R.drawable.ic_restore),
    Ready(R.string.intro_ready, R.string.intro_ready_body, R.drawable.ic_widget_text),
}

@Composable
internal fun EnfoldIntro(model: CaptureModel, onDismiss: () -> Unit, onFirstNote: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    val state by model.state.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var backwards by rememberSaveable { mutableStateOf(false) }
    fun turn(delta: Int) {
        backwards = delta < 0
        page = (page + delta).coerceIn(IntroStage.entries.indices)
    }
    var microphone by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { microphone = it }
    val stage = IntroStage.entries[page]
    val restoreActive = state.busy || state.encryptedImport != null || state.restorePreview != null
    BackHandler(page > 0 && !restoreActive) { turn(-1) }
    EnfoldTheme(dynamic = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
                contentAlignment = Alignment.TopCenter) {
                val wide = maxWidth >= 760.dp && LocalDensity.current.fontScale < 1.6f
                val short = maxHeight < 530.dp
                Column(Modifier.widthIn(max = if (wide) 880.dp else 520.dp).fillMaxWidth().fillMaxHeight()
                    .padding(horizontal = Editorial.edge, vertical = EnfoldDesign.small)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        if (page > 0) WallIconAction(R.drawable.ic_wall_back, R.string.back) {
                            if (!restoreActive) turn(-1)
                        } else Spacer(Modifier.width(ReferenceChrome.target))
                        Text(stringResource(R.string.intro_progress, page + 1, IntroStage.entries.size),
                            style = MaterialTheme.typography.labelLarge)
                        val useNext = stage == IntroStage.Permissions || stage == IntroStage.Restore
                        EnfoldTextButton(enabled = !restoreActive, onClick = {
                            if (useNext) turn(1) else onDismiss()
                        }) {
                            Text(stringResource(if (useNext) R.string.intro_next else R.string.intro_skip))
                        }
                    }
                    LinearProgressIndicator(progress = { (page + 1f) / IntroStage.entries.size },
                        modifier = Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.small))
                    key(stage) {
                        val actions: @Composable () -> Unit = {
                            Column(Modifier.fillMaxWidth().enfoldPageEnter(stage, reverse = backwards),
                                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                Text(stringResource(stage.title), Modifier.semantics { heading() },
                                    style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
                                if (stage != IntroStage.Ready) {
                                    Text(stringResource(stage.body), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge)
                                }
                                val primary = Modifier.align(Alignment.CenterHorizontally)
                                    .widthIn(max = 304.dp).fillMaxWidth(0.84f).heightIn(min = 56.dp)
                                when (stage) {
                                    IntroStage.Welcome -> EnfoldButton(onClick = { turn(1) }, modifier = primary) {
                                        Text(stringResource(R.string.intro_begin_setup))
                                    }
                                    IntroStage.Permissions -> {
                                        IntroAccessRow(R.drawable.ic_mic, R.string.intro_access_voice,
                                            if (microphone) R.string.intro_microphone_allowed else R.string.intro_access_voice_body)
                                        if (!microphone) {
                                            EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                                permission.launch(Manifest.permission.RECORD_AUDIO)
                                            }) { Text(stringResource(R.string.intro_allow_microphone)) }
                                        }
                                        HorizontalDivider()
                                        IntroAccessRow(R.drawable.ic_photo, R.string.intro_access_photos,
                                            R.string.intro_access_photos_body)
                                        HorizontalDivider()
                                        IntroAccessRow(R.drawable.ic_take_photo, R.string.intro_access_camera,
                                            R.string.intro_access_camera_body)
                                        HorizontalDivider()
                                        IntroAccessRow(R.drawable.ic_editorial_link, R.string.intro_access_web,
                                            R.string.intro_access_web_body)
                                        WebReadingPreference()
                                        HorizontalDivider()
                                        IntroAccessRow(R.drawable.ic_editorial_document, R.string.intro_access_other,
                                            R.string.intro_access_other_body)
                                    }
                                    IntroStage.Restore -> {
                                        state.importResult?.let {
                                            Text(stringResource(R.string.imported_counts, it.imported, it.skipped))
                                        }
                                        if (state.error && state.status == R.string.import_error) {
                                            Text(stringResource(R.string.import_error), color = MaterialTheme.colorScheme.error)
                                        }
                                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                        EnfoldOutlinedButton(enabled = !restoreActive, onClick = onRestore, modifier = primary) {
                                            Text(stringResource(R.string.import_zip))
                                        }
                                    }
                                    IntroStage.Ready -> {
                                        EnfoldButton(onClick = onDismiss, modifier = primary) { Text(stringResource(R.string.intro_enter_inbox)) }
                                        EnfoldTextButton(onClick = onFirstNote, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.intro_first_note)) }
                                    }
                                }
                            }
                        }
                        if (wide) Row(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(vertical = EnfoldDesign.section),
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.section),
                            verticalAlignment = Alignment.CenterVertically) {
                            SetupIllustration(stage, Modifier.weight(1f).aspectRatio(1.3f))
                            Box(Modifier.weight(1f)) { actions() }
                        } else Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(vertical = EnfoldDesign.large),
                            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.section)) {
                            SetupIllustration(stage, Modifier.fillMaxWidth().height(if (short) 84.dp else 148.dp))
                            actions()
                        }
                    }
                }
            }
        }
        ImportBackupDialogs(state, model)
    }
}

@Composable
private fun SetupIllustration(stage: IntroStage, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val background = when (stage) {
        IntroStage.Welcome, IntroStage.Ready -> colors.primaryContainer
        IntroStage.Permissions -> colors.tertiaryContainer
        IntroStage.Restore -> colors.secondaryContainer
    }
    val foreground = when (stage) {
        IntroStage.Welcome, IntroStage.Ready -> colors.onPrimaryContainer
        IntroStage.Permissions -> colors.onTertiaryContainer
        IntroStage.Restore -> colors.onSecondaryContainer
    }
    Surface(modifier.enfoldReveal(stage, lift = EnfoldDesign.small), shape = Editorial.featureShape,
        color = background, contentColor = foreground) {
        Box(contentAlignment = Alignment.Center) {
            Surface(Modifier.size(88.dp), shape = CaptureWheelShape, color = foreground.copy(alpha = 0.10f)) {}
            Icon(painterResource(stage.icon), contentDescription = null, modifier = Modifier.size(48.dp), tint = foreground)
        }
    }
}
