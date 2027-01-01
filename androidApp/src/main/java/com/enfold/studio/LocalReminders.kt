package com.enfold.studio

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class LocalReminders private constructor(private val app: Application) {
    private val alarm = requireNotNull(app.getSystemService(AlarmManager::class.java))
    private val notifications = requireNotNull(app.getSystemService(NotificationManager::class.java))
    private val lock = Mutex()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val revision = MutableStateFlow(0)
    val changes = revision.asStateFlow()
    private val file = AtomicFile(File(app.noBackupFilesDir, "local-reminders-v1.tsv"))
    private val ledger by lazy {
        ReminderLedger(
            persist = { data ->
                val stream = file.startWrite()
                try {
                    stream.write(data.toByteArray(Charsets.UTF_8))
                    file.finishWrite(stream)
                } catch (failure: Exception) {
                    file.failWrite(stream)
                    throw failure
                }
            },
            initial = if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists())
                file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() } else "",
        )
    }

    data class Status(val enabled: Boolean, val allowed: Boolean, val reminder: Reminder?, val failed: Boolean)
    enum class SaveResult { Saved, Full, Unavailable, Failed }

    suspend fun status(id: String? = null): Status = lock.withLock {
        runCatching { Status(ledger.enabled, allowed(), id?.let(ledger::get), false) }
            .getOrElse { Status(false, false, null, true) }
    }

    suspend fun setEnabled(enabled: Boolean): Boolean = lock.withLock {
        runCatching {
            if (enabled) channel()
            ledger.setEnabled(enabled)
            if (!enabled) {
                notifications.activeNotifications.filter { it.notification.channelId == CHANNEL_ID }.forEach {
                    notifications.cancel(it.tag, it.id)
                }
            }
            reconcile()
            true
        }.getOrDefault(false).also { revision.value++ }
    }

    suspend fun schedule(id: String, dueAt: Long): SaveResult = lock.withLock {
        val now = System.currentTimeMillis()
        if (dueAt <= now || dueAt - now > ReminderRequest.MAX_DELAY_MS) return@withLock SaveResult.Unavailable
        runCatching {
            val row = sharedCaptureStore(app).findCurrentForOrganizer(id)
            if (row == null || row.trashed) return@runCatching SaveResult.Unavailable
            if (!ledger.put(Reminder(id, dueAt))) return@runCatching SaveResult.Full
            reconcile()
            SaveResult.Saved
        }.getOrDefault(SaveResult.Failed).also { revision.value++ }
    }

    suspend fun cancel(ids: Set<String>): Boolean = lock.withLock {
        runCatching {
            ledger.cancel(ids)
            for (id in ids) notifications.cancel(id, NOTIFICATION_ID)
            reconcile()
            true
        }.getOrDefault(false).also { revision.value++ }
    }

    fun refresh(finish: () -> Unit = {}) {
        scope.launch {
            try { lock.withLock { runCatching { reconcile() }; revision.value++ } }
            finally { finish() }
        }
    }

    @SuppressLint("MissingPermission")
    fun receiveAlarm(finish: () -> Unit) {
        scope.launch {
            try {
                lock.withLock {
                    runCatching {
                        if (!ledger.enabled || !allowed()) return@runCatching
                        // Arm the retry before posting, so process death between posts cannot strand the queue.
                        reconcile(retryDelayMs = 60_000L)
                        val due = ledger.due(System.currentTimeMillis(), 32)
                        val completed = mutableSetOf<String>()
                        for (reminder in due) {
                            val row = sharedCaptureStore(app).findCurrentForOrganizer(reminder.captureId)
                            if (!allowed()) break
                            if (row != null && !row.trashed) {
                                val genericText = EnfoldAppLanguages.wrap(app).getString(R.string.reminder_notification_body)
                                val open = PendingIntent.getActivity(app, 0,
                                    Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                                val note = Notification.Builder(app, CHANNEL_ID)
                                    .setSmallIcon(R.drawable.ic_reminder_clock)
                                    .setContentTitle(EnfoldAppLanguages.wrap(app).getString(R.string.reminder_notification_title))
                                    .setContentText(genericText)
                                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                                    .setContentIntent(open)
                                    .setOnlyAlertOnce(true)
                                    .setAutoCancel(true)
                                    .build()
                                notifications.notify(reminder.captureId, NOTIFICATION_ID, note)
                            }
                            completed += reminder.captureId
                        }
                        ledger.cancel(completed)
                    }
                    runCatching { reconcile(retryDelayMs = 60_000L) }
                    revision.value++
                }
            } finally { finish() }
        }
    }

    private fun allowed(): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun channel() {
        val channel = NotificationChannel(CHANNEL_ID, EnfoldAppLanguages.wrap(app).getString(R.string.reminder_notification_title),
            NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = EnfoldAppLanguages.wrap(app).getString(R.string.reminder_setup_body)
        notifications.createNotificationChannel(channel)
    }

    private fun reconcile(retryDelayMs: Long = 0L) {
        val pending = PendingIntent.getBroadcast(app, 0,
            Intent(app, ReminderAlarmReceiver::class.java).setAction(ACTION_DUE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val earliest = if (ledger.enabled && allowed()) ledger.earliest() else null
        if (earliest == null) alarm.cancel(pending)
        else {
            channel()
            // One inexact alarm for the whole ledger; no exact-alarm special access is requested.
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                maxOf(earliest, System.currentTimeMillis() + retryDelayMs), pending)
        }
    }

    companion object {
        const val ACTION_DUE = "com.enfold.studio.action.REMINDER_DUE"
        private const val CHANNEL_ID = "local_reminders"
        private const val NOTIFICATION_ID = 1
        @Volatile private var instance: LocalReminders? = null

        fun get(context: Context): LocalReminders = instance ?: synchronized(this) {
            instance ?: LocalReminders(context.applicationContext as Application).also { instance = it }
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LocalReminders.ACTION_DUE) return
        val result = goAsync()
        LocalReminders.get(context).receiveAlarm(result::finish)
    }
}

class ReminderRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
                NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
                NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)) return
        val result = goAsync()
        LocalReminders.get(context).refresh(result::finish)
    }
}
