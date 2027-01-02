package com.enfold.studio

import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.SettingsDetailHeading
import com.enfold.studio.design.SettingsToggleRow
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
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton

@Composable
internal fun SettingsSection(title: Int, icon: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        SettingsDetailHeading(title, icon)
        content()
    }
}

@Composable
internal fun CaptureRecognitionSettings(model: CaptureModel, busy: Boolean, termsAvailable: Boolean) {
    val paused by model.ocrPaused.collectAsState()
    val automatic by model.autoImageOcr.collectAsState()
    val queue by model.ocrQueue.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    SettingsSection(R.string.release_ocr_section, R.drawable.ic_settings_scan) {
        SettingsListGroup(2) { index, shape ->
            if (index == 0) SettingsToggleRow(R.string.release_auto_ocr, R.drawable.ic_settings_scan, automatic == true,
                enabled = automatic != null && !busy, detail = R.string.settings_auto_ocr_note,
                shape = shape, onChange = model::setAutoImageOcr)
            else SettingsDetailRow(stringResource(R.string.ocr_all), R.drawable.ic_settings_scan,
                enabled = !busy && queue.unprocessed.isNotEmpty(), shape = shape, onClick = model::recognizeAll)
        }
    }
    SettingsSection(R.string.queue, R.drawable.ic_reminder_clock) {
        Text(stringResource(R.string.queue_hint, queue.pendingCount), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.recognition_queue_counts, queue.failed.size, queue.unprocessed.size),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        paused?.let { state ->
            if (state) Text(stringResource(R.string.ocr_queue_paused), style = MaterialTheme.typography.bodySmall)
            SettingsDetailRow(stringResource(if (state) R.string.ocr_queue_resume else R.string.ocr_queue_pause),
                if (state) R.drawable.ic_voice_play else R.drawable.ic_voice_pause,
                enabled = !busy, onClick = { model.setOcrPaused(!state) })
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
        val visible = tasks.drop(current * 12).take(12)
        SettingsListGroup(visible.size) { index, shape ->
            val task = visible[index]
            val action = when (task.ocrState) {
                "queued" -> R.string.ocr_cancel
                "idle" -> R.string.release_queue_recognize
                else -> R.string.ocr_retry
            }
            SettingsDetailRow(
                task.title.ifBlank { stringResource(R.string.untitled) }, R.drawable.ic_editorial_document,
                detail = stringResource(action), enabled = !busy, shape = shape, onClick = {
                    if (task.ocrState == "queued") model.cancelOcr(task.id) else model.queueOcr(task.id)
                },
            )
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
    if (BuildConfig.SIDELOAD_AI_DELIVERY) {
        SettingsSection(R.string.intro_access_web, R.drawable.ic_editorial_link) { WebReadingPreference() }
    }
    if (termsAvailable) PersonalTermsSettingsEntry()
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
    SettingsSection(R.string.permissions_android_access, R.drawable.ic_settings_privacy) {
        val access = listOf(
            Triple(R.string.release_microphone, R.drawable.ic_mic,
                if (microphone) R.string.connection_mic_granted else R.string.connection_mic_not_granted),
            Triple(R.string.intro_access_photos, R.drawable.ic_photo, R.string.settings_picker_note),
            Triple(R.string.intro_access_camera, R.drawable.ic_take_photo, R.string.settings_camera_note),
            Triple(R.string.permissions_files, R.drawable.ic_editorial_document, R.string.settings_picker_note),
            Triple(R.string.permissions_calendar, R.drawable.ic_reminder_clock, R.string.settings_calendar_note),
            Triple(R.string.permissions_internet, R.drawable.ic_editorial_link, when (network) {
                true -> R.string.permissions_internet_optional
                false -> R.string.permissions_internet_offline
                null -> R.string.permissions_internet_unknown
            }),
        )
        SettingsListGroup(access.size) { index, shape ->
            val (title, icon, summary) = access[index]
            SettingsDetailRow(stringResource(title), icon, detail = stringResource(summary), shape = shape)
        }
        Text(stringResource(R.string.settings_mic_note), style = MaterialTheme.typography.bodySmall)
        SettingsDetailRow(stringResource(R.string.connection_android_settings), R.drawable.ic_nav_settings, onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
            } catch (_: ActivityNotFoundException) {
                model.platformFailure(R.string.operation_error)
            } catch (_: SecurityException) {
                model.platformFailure(R.string.operation_error)
            }
        })
    }
    SettingsSection(R.string.settings_notifications, R.drawable.ic_reminder_clock) {
        ReminderPreferences(compact = true)
    }
}
