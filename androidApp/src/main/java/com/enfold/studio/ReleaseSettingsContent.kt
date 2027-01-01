package com.enfold.studio

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.content.pm.PackageInfoCompat
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton

@Composable
internal fun SettingsSection(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
internal fun CaptureRecognitionSettings(model: CaptureModel, busy: Boolean, termsAvailable: Boolean) {
    val context = LocalContext.current
    val paused by model.ocrPaused.collectAsState()
    val automatic by model.autoImageOcr.collectAsState()
    val queue by model.ocrQueue.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    SettingsSection(R.string.release_ocr_section) {
        ToggleLine(R.string.release_auto_ocr, automatic == true, automatic != null && !busy, model::setAutoImageOcr)
        Text(stringResource(R.string.release_auto_ocr_description), style = MaterialTheme.typography.bodySmall)
        EnfoldOutlinedButton(onClick = model::recognizeAll, enabled = !busy,
            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ocr_all)) }
    }
    HorizontalDivider()
    SettingsSection(R.string.queue) {
        Text(stringResource(R.string.queue_hint, queue.pendingCount))
        paused?.let { state ->
            if (state) Text(stringResource(R.string.ocr_queue_paused), style = MaterialTheme.typography.bodySmall)
            EnfoldOutlinedButton(onClick = { model.setOcrPaused(!state) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (state) R.string.ocr_queue_resume else R.string.ocr_queue_pause))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            listOf(R.string.background_filter_pending, R.string.background_filter_failed,
                R.string.release_queue_unprocessed).forEachIndexed { i, label ->
                FilterChip(selected = i == tab, onClick = { tab = i; page = 0 }, label = { Text(stringResource(label)) })
            }
        }
        val tasks = when (tab) {
            1 -> queue.failed
            2 -> queue.unprocessed
            else -> queue.pending
        }
        val last = (tasks.size - 1).coerceAtLeast(0) / 12
        val current = page.coerceIn(0, last)
        if (tasks.isEmpty()) Text(stringResource(R.string.background_task_empty), style = MaterialTheme.typography.bodySmall)
        tasks.drop(current * 12).take(12).forEach { task ->
            Text(task.title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.labelLarge)
            EnfoldTextButton(enabled = !busy, onClick = {
                if (task.ocrState == "queued") model.cancelOcr(task.id) else model.queueOcr(task.id)
            }) {
                Text(stringResource(when (task.ocrState) {
                    "queued" -> R.string.ocr_cancel
                    "idle" -> R.string.release_queue_recognize
                    else -> R.string.ocr_retry
                }))
            }
        }
        if (last > 0) FlowRow {
            if (current > 0) EnfoldTextButton(onClick = { page = current - 1 }) {
                Text(stringResource(R.string.previous_page))
            }
            if (current < last) EnfoldTextButton(onClick = { page = current + 1 }) {
                Text(stringResource(R.string.next_page))
            }
        }
    }
    HorizontalDivider()
    SettingsSection(R.string.intro_access_web) { WebReadingPreference() }
    HorizontalDivider()
    SettingsSection(R.string.release_capture_shortcuts) {
        Text(stringResource(R.string.release_widget_help), style = MaterialTheme.typography.bodyMedium)
        if (captureWidgetPinSupported(context)) {
            EnfoldOutlinedButton(onClick = {
                if (!requestCaptureWidgetPin(context)) model.platformFailure(R.string.widget_pin_unavailable)
            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_capture_widget)) }
        }
        Text(stringResource(R.string.release_tile_help), style = MaterialTheme.typography.bodyMedium)
    }
    if (termsAvailable) {
        HorizontalDivider()
        PersonalTermsSettingsEntry()
    }
}

@Composable
internal fun MicrophoneSettings(model: CaptureModel) {
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val microphone = remember(focused, context) {
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val network = remember(context) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            info.requestedPermissions.orEmpty().contains(Manifest.permission.INTERNET)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
    SettingsSection(R.string.permissions_android_access) {
        PermissionExplanation(R.string.release_microphone,
            if (microphone) R.string.connection_mic_granted else R.string.connection_mic_not_granted)
        Text(stringResource(R.string.permissions_mic_usage), style = MaterialTheme.typography.bodySmall)
        EnfoldOutlinedButton(onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
            } catch (_: ActivityNotFoundException) {
                model.platformFailure(R.string.operation_error)
            } catch (_: SecurityException) {
                model.platformFailure(R.string.operation_error)
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.connection_android_settings)) }
        HorizontalDivider()
        PermissionExplanation(R.string.intro_access_photos, R.string.intro_access_photos_body)
        PermissionExplanation(R.string.intro_access_camera, R.string.intro_access_camera_body)
        PermissionExplanation(R.string.permissions_files, R.string.permissions_files_body)
        PermissionExplanation(R.string.permissions_contacts, R.string.permissions_contacts_body)
        PermissionExplanation(R.string.permissions_calendar, R.string.permissions_calendar_body)
        PermissionExplanation(R.string.permissions_notifications, R.string.permissions_notifications_body)
        PermissionExplanation(R.string.permissions_internet, when (network) {
            true -> R.string.permissions_internet_optional
            false -> R.string.permissions_internet_offline
            null -> R.string.permissions_internet_unknown
        })
    }
}

@Composable
private fun PermissionExplanation(title: Int, summary: Int) {
    Column(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.tiny),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(summary), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun AboutSettings(openPolicy: () -> Unit, openLicenses: () -> Unit) {
    val context = LocalContext.current
    val info = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }
    val version = info.versionName.orEmpty() + " (" + PackageInfoCompat.getLongVersionCode(info) + ")"
    Text(stringResource(R.string.enfold_version, version), style = MaterialTheme.typography.titleMedium)
    EnfoldOutlinedButton(onClick = openPolicy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.privacy_policy))
    }
    EnfoldOutlinedButton(onClick = openLicenses, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.third_party_licenses))
    }
    ReplayIntroPreference()
}
