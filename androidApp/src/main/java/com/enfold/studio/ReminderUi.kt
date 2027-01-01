package com.enfold.studio

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldFilledTonalButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import java.text.DateFormat
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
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

@Composable
internal fun ReminderClock(row: Capture, modifier: Modifier = Modifier) =
    ReminderEntry(row, modifier, organizer = false)

@Composable
internal fun OrganizerReminderAction(row: Capture) =
    ReminderEntry(row, Modifier, organizer = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEntry(row: Capture, modifier: Modifier, organizer: Boolean) {
    if (row.trashed) return
    val context = LocalContext.current
    val service = remember(context) { LocalReminders.get(context) }
    val change by service.changes.collectAsState()
    var status by remember(row.id) { mutableStateOf<LocalReminders.Status?>(null) }
    var expanded by rememberSaveable(row.id) { mutableStateOf(false) }
    LaunchedEffect(row.id, change) { status = withContext(Dispatchers.IO) { service.status(row.id) } }
    if (organizer) {
        EnfoldTextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.reminder_organizer_action))
        }
    } else {
        IconButton(onClick = { expanded = true }, modifier = modifier) {
            Icon(painterResource(R.drawable.ic_reminder_clock), stringResource(
                if (status?.reminder == null) R.string.reminder_add else R.string.reminder_edit),
                tint = if (status?.reminder == null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary)
        }
    }
    if (expanded) {
        var command by rememberSaveable(row.id) { mutableStateOf("") }
        var pickerPage by rememberSaveable(row.id) { mutableStateOf(0) }
        var pickedDate by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
        var feedback by rememberSaveable(row.id) { mutableStateOf<Int?>(null) }
        val scope = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        fun submit(value: String) {
            val time = ReminderRequest.parse(value, Clock.systemDefaultZone())
            if (time == null) {
                feedback = R.string.reminder_invalid
                return
            }
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { service.schedule(row.id, time) }
                feedback = when (result) {
                    LocalReminders.SaveResult.Saved -> R.string.reminder_queued
                    LocalReminders.SaveResult.Full -> R.string.reminder_queue_full
                    LocalReminders.SaveResult.Unavailable -> R.string.reminder_invalid
                    LocalReminders.SaveResult.Failed -> R.string.reminder_storage_error
                }
                if (result == LocalReminders.SaveResult.Saved) command = ""
                busy = false
            }
        }
        val requestField: @Composable () -> Unit = {
            OutlinedTextField(value = command, onValueChange = { command = it.take(ReminderRequest.MAX_COMMAND_LENGTH + 1); feedback = null },
                singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.reminder_request)) },
                supportingText = { Text(stringResource(R.string.reminder_example)) })
            EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = !busy && command.isNotBlank(),
                onClick = { submit(command) }) { Text(stringResource(R.string.reminder_schedule)) }
        }
        val heading = when (pickerPage) {
            1 -> R.string.reminder_choose_date
            2 -> R.string.reminder_choose_time
            else -> if (organizer) R.string.reminder_organizer_action else R.string.reminder_setup_title
        }
        ScrollDialog(stringResource(heading), { expanded = false }, allowDismiss = { !busy }) {
            when (pickerPage) {
                1 -> {
                    val today = LocalDate.now()
                    val picker = rememberDatePickerState(
                        initialSelectedDateMillis = (pickedDate?.let(LocalDate::parse) ?: today)
                            .atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                        yearRange = today.year..today.plusYears(1).year,
                    )
                    DatePicker(state = picker, modifier = Modifier.fillMaxWidth())
                    EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(),
                        enabled = picker.selectedDateMillis != null, onClick = {
                            pickedDate = picker.selectedDateMillis?.let {
                                Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString()
                            }
                            pickerPage = 2
                        }) { Text(stringResource(R.string.reminder_choose_time)) }
                    EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { pickerPage = 0 }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
                2 -> {
                    val time = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
                    TimeInput(state = time)
                    EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        pickedDate?.let {
                            val local = LocalDate.parse(it).atTime(time.hour, time.minute)
                            submit(local.format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", java.util.Locale.ROOT)))
                        }
                        pickerPage = 0
                    }) { Text(stringResource(R.string.reminder_schedule)) }
                    EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { pickerPage = 1 }) {
                        Text(stringResource(R.string.reminder_choose_date))
                    }
                }
                else -> {
                    status?.reminder?.let { reminder ->
                        val whenText = DateFormat.getDateTimeInstance().format(Date(reminder.dueAt))
                        Text(stringResource(R.string.reminder_when, whenText), style = MaterialTheme.typography.titleSmall)
                        EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                feedback = if (withContext(Dispatchers.IO) { service.cancel(setOf(row.id)) })
                                    R.string.reminder_removed else R.string.reminder_storage_error
                                busy = false
                            }
                        }) { Text(stringResource(R.string.reminder_remove)) }
                    }
                    if (organizer) {
                        Text(stringResource(R.string.reminder_organizer_direct),
                            style = MaterialTheme.typography.bodyMedium)
                        requestField()
                    }
                    Text(stringResource(R.string.reminder_approximate), style = MaterialTheme.typography.bodySmall)
                    EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                        submit("remind me in 30 minutes")
                    }) { Text(stringResource(R.string.reminder_in_thirty)) }
                    EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { pickerPage = 1 }) {
                        Text(stringResource(R.string.reminder_choose_date))
                    }
                    if (!organizer) requestField()
                    feedback?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                    if (status?.reminder != null && status?.enabled != true) {
                        Text(stringResource(R.string.reminder_pending_off), style = MaterialTheme.typography.bodyMedium)
                    }
                    ReminderPreferences()
                }
            }
        }
    }
}
