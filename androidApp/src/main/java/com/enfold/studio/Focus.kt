package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime

internal enum class FocusTrigger(val label: Int) {
    Drafts(R.string.focus_trigger_drafts),
    Expired(R.string.focus_trigger_expired),
    RecognitionFailed(R.string.focus_trigger_ocr_failed);

    companion object {
        fun fromStored(value: String?) = if (value == null) Drafts else entries.find { it.name == value }
    }
}

internal fun focusRows(
    rows: List<Capture>,
    kind: String,
    trigger: FocusTrigger,
    today: LocalDate,
): List<Capture> {
    val filter = CaptureFilter.entries.find { it.name == kind } ?: return emptyList()
    return rows.filter { row ->
        if (row.trashed || row.excluded || !filter.accepts(row)) return@filter false
        val review = runCatching { reviewData(row.review) }.getOrNull() ?: return@filter false
        if (review.optString("zone") == "private") return@filter false
        when (trigger) {
            FocusTrigger.Drafts -> review.optString("state") == "draft"
            FocusTrigger.Expired -> runCatching {
                LocalDate.parse(review.optString("expires")).isBefore(today)
            }.getOrDefault(false)
            FocusTrigger.RecognitionFailed -> row.canRecognize() && row.ocrState == "failed"
        }
    }
}

internal fun focusPreviewCount(
    rows: List<Capture>,
    kind: String,
    trigger: FocusTrigger?,
    hour: Int,
    shown: String?,
    now: LocalDateTime,
): Int {
    if (hour !in 0..23 || now.hour < hour || trigger == null) return 0
    val today = now.toLocalDate()
    val last = runCatching { LocalDate.parse(shown) }.getOrNull()
    if (last != null && !today.isAfter(last)) return 0
    return focusRows(rows, kind, trigger, today).size
}

@Composable
internal fun FocusDigest(state: InboxState, snackbar: SnackbarHostState, visibleInbox: Boolean) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val prefs = remember(context) { context.getSharedPreferences("focus", 0) }
    LaunchedEffect(visibleInbox, state.rows, state.busy, state.trash, state.query) {
        if (!visibleInbox || state.busy || state.trash || state.query.isNotBlank() ||
            !prefs.getBoolean("enabled", false)) return@LaunchedEffect
        val now = LocalDateTime.now()
        val trigger = FocusTrigger.fromStored(prefs.getString("trigger", null))
        val count = focusPreviewCount(
            state.rows, prefs.getString("kind", null) ?: "All", trigger,
            prefs.getInt("hour", 9), prefs.getString("shown", null), now,
        )
        if (count > 0 && trigger != null) {
            prefs.edit().putString("shown", now.toLocalDate().toString())
                .putString("shownTrigger", trigger.name).putInt("count", count).apply()
            snackbar.showSnackbar(resources.getString(R.string.focus_digest_count, count, resources.getString(trigger.label)))
        }
    }
}

@Composable
internal fun FocusRules(rows: List<Capture>) {
    val prefs = LocalContext.current.getSharedPreferences("focus", 0)
    var open by remember { mutableStateOf(false) }
    WallAction(R.string.focus_title, { open = true })
    if (!open) return
    var hour by remember { mutableStateOf(prefs.getInt("hour", 9).toString()) }
    var kind by remember { mutableStateOf(prefs.getString("kind", null) ?: "All") }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    var trigger by remember { mutableStateOf(FocusTrigger.fromStored(prefs.getString("trigger", null)) ?: FocusTrigger.Drafts) }
    ScrollDialog(stringResource(R.string.focus_title), { open = false }) {
        Text(stringResource(R.string.focus_rule))
        ToggleLine(R.string.focus_enable, enabled) { enabled = it }
        EditLine(hour, R.string.focus_hour) { hour = it }
        Text(stringResource(R.string.focus_trigger), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FocusTrigger.entries.forEach { option ->
                FilterChip(trigger == option, { trigger = option }, { Text(stringResource(option.label)) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CaptureFilter.entries.forEach { option ->
                FilterChip(kind == option.name, { kind = option.name }, { Text(stringResource(option.label)) })
            }
        }
        val today = LocalDate.now()
        val matches = remember(rows, kind, trigger, today) { focusRows(rows, kind, trigger, today) }
        Text(stringResource(R.string.focus_preview_count, matches.size))
        matches.take(20).forEach { Text(it.title) }
        prefs.getString("shown", null)?.let { day ->
            val shownTrigger = FocusTrigger.fromStored(prefs.getString("shownTrigger", null))
            val history = listOfNotNull(day, shownTrigger?.let { stringResource(it.label) },
                prefs.getInt("count", 0).toString()).joinToString(" · ")
            Text(stringResource(R.string.focus_history, history))
        }
        WallAction(R.string.save, {
            val selectedHour = hour.toIntOrNull()
            if (selectedHour != null && selectedHour in 0..23) {
                prefs.edit().putBoolean("enabled", enabled).putInt("hour", selectedHour)
                    .putString("kind", kind).putString("trigger", trigger.name).apply()
                open = false
            }
        }, (hour.toIntOrNull() ?: -1) in 0..23)
        WallAction(R.string.cancel, { open = false })
    }
}
