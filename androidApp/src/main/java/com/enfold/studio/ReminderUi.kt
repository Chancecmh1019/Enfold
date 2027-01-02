package com.enfold.studio

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldFilledTonalButton
import com.enfold.studio.design.EnfoldOutlinedButton
import java.text.DateFormat
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ReminderPreferences(compact: Boolean = false) {
    val context = LocalContext.current
    val service = remember(context) { LocalReminders.get(context) }
    val change by service.changes.collectAsState()
    var status by remember { mutableStateOf<LocalReminders.Status?>(null) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { service.refresh() }
    LaunchedEffect(change) { status = withContext(Dispatchers.IO) { service.status() } }
    val current = status
    ToggleLine(R.string.reminder_setup_title, current?.enabled == true, current?.failed == false) { active ->
        scope.launch {
            error = !withContext(Dispatchers.IO) { service.setEnabled(active) }
            if (!error && active && Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Text(stringResource(if (compact) R.string.settings_reminders_note else R.string.reminder_setup_body),
        style = MaterialTheme.typography.bodySmall)
    if (error || current?.failed == true) {
        Text(stringResource(R.string.reminder_storage_error), color = MaterialTheme.colorScheme.error)
    }
    if (current?.enabled == true && !current.allowed) {
        Text(stringResource(R.string.reminder_os_disabled), style = MaterialTheme.typography.bodyMedium)
        EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            } catch (_: ActivityNotFoundException) {
                error = true
            } catch (_: SecurityException) {
                error = true
            }
        }) { Text(stringResource(R.string.reminder_android_settings)) }
    }
}

internal fun reminderScheduleMessage(result: LocalReminders.SaveResult): Int = when (result) {
    LocalReminders.SaveResult.Saved -> R.string.reminder_queued
    LocalReminders.SaveResult.Full -> R.string.reminder_queue_full
    LocalReminders.SaveResult.Unavailable -> R.string.reminder_invalid
    LocalReminders.SaveResult.Failed -> R.string.reminder_storage_error
}

@Composable
private fun ReminderSummary(title: String, supporting: String?) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = EnfoldDesign.pill, color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer) {
                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_reminder_clock), contentDescription = null,
                        modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                supporting?.let {
                    Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailReminderDialog(row: Capture, dismiss: () -> Unit) {
    if (row.trashed) return
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val service = remember(context) { LocalReminders.get(context) }
    val change by service.changes.collectAsState()
    var status by remember(row.id) { mutableStateOf<LocalReminders.Status?>(null) }
    LaunchedEffect(row.id, change) { status = withContext(Dispatchers.IO) { service.status(row.id) } }
    var pickerPage by rememberSaveable(row.id) { mutableStateOf(0) }
    var pickedDate by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var feedback by rememberSaveable(row.id) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    fun submit(time: Long?) {
        if (busy) return
        if (time == null) {
            feedback = R.string.reminder_invalid
            return
        }
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { service.schedule(row.id, time) }
            feedback = reminderScheduleMessage(result)
            if (result == LocalReminders.SaveResult.Saved) pickerPage = 0
            busy = false
        }
    }

    val heading = when (pickerPage) {
        1 -> R.string.reminder_choose_date
        2 -> R.string.reminder_choose_time
        else -> R.string.reminder_setup_title
    }
    ScrollDialog(stringResource(heading), dismiss, allowDismiss = { !busy }, centerTitle = true) {
        val existing = status?.reminder
        val existingLocal = existing?.let { Instant.ofEpochMilli(it.dueAt).atZone(ZoneId.systemDefault()) }
        when (pickerPage) {
            1 -> {
                val today = LocalDate.now()
                val picker = rememberDatePickerState(
                    initialSelectedDateMillis = (pickedDate?.let(LocalDate::parse) ?: existingLocal?.toLocalDate() ?: today)
                        .atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                    yearRange = today.year..today.plusYears(1).year,
                )
                DatePicker(state = picker, modifier = Modifier.fillMaxWidth())
                val date = picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate() }
                EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(),
                    enabled = date != null && !date.isBefore(today) && !date.isAfter(today.plusDays(366)),
                    onClick = {
                        pickedDate = date?.toString()
                        feedback = null
                        pickerPage = 2
                    }) { Text(stringResource(R.string.reminder_choose_time)) }
                EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { pickerPage = 0 }) {
                    Text(stringResource(R.string.cancel))
                }
            }
            2 -> {
                val time = rememberTimePickerState(initialHour = existingLocal?.hour ?: 9, initialMinute = existingLocal?.minute ?: 0,
                    is24Hour = android.text.format.DateFormat.is24HourFormat(context))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = time)
                }
                EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    val local = pickedDate?.let(LocalDate::parse)?.atTime(time.hour, time.minute)
                    submit(local?.let { ReminderRequest.futureLocalTime(it, Clock.systemDefaultZone()) })
                }) { Text(stringResource(R.string.reminder_schedule)) }
                EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    feedback = null
                    pickerPage = 1
                }) { Text(stringResource(R.string.reminder_choose_date)) }
            }
            else -> {
                val state = status
                val supporting = when {
                    state?.failed == true -> stringResource(R.string.reminder_storage_error)
                    existing != null && state?.enabled != true -> stringResource(R.string.reminder_pending_off)
                    existing != null && state?.allowed == false -> stringResource(R.string.reminder_os_disabled)
                    else -> stringResource(R.string.reminder_approximate)
                }
                val summary = existing?.let {
                    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(it.dueAt))
                    stringResource(R.string.reminder_when, date)
                } ?: stringResource(R.string.reminder_add)
                ReminderSummary(summary, supporting)
                val enabled = !busy && state?.failed == false
                EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = enabled, onClick = {
                    submit(System.currentTimeMillis() + 30L * 60_000L)
                }) { Text(stringResource(R.string.reminder_in_thirty)) }
                EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = enabled, onClick = {
                    feedback = null
                    pickerPage = 1
                }) { Text(stringResource(R.string.reminder_choose_date)) }
                if (existing != null) {
                    EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = enabled, onClick = {
                        busy = true
                        scope.launch {
                            feedback = if (withContext(Dispatchers.IO) { service.cancel(setOf(row.id)) })
                                R.string.reminder_removed else R.string.reminder_storage_error
                            busy = false
                        }
                    }) { Text(stringResource(R.string.reminder_remove)) }
                }
                Text(stringResource(R.string.reminder_capture_source), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        feedback?.let {
            Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = if (it == R.string.reminder_queued ||
                    it == R.string.reminder_removed) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.error)
        }
    }
}
