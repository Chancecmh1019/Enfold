package com.enfold.studio

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.*
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun ReviewPanel(row: Capture, model: CaptureModel, state: InboxState) {
    val context = LocalContext.current
    val saved = remember(row.review) { reviewData(row.review) }
    var opened by rememberSaveable(row.id) { mutableStateOf(false) }
    val status = saved.optString("state")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WallAction(R.string.review_source, { opened = true })
        if (row.expired()) Text(stringResource(R.string.stale))
        androidx.compose.animation.AnimatedVisibility(status.isNotEmpty()) {
            Text(stringResource(when (status) {
                "confirmed" -> R.string.was_confirmed
                "rejected" -> R.string.was_rejected
                else -> R.string.draft_action
            }), Modifier.padding(8.dp))
        }
    }
    if (!opened) return
    val zoneId = ZoneId.systemDefault()
    val suggestion = remember(row, zoneId) { if (row.excluded) null else row.proposal(zoneId) }
    var zone by rememberSaveable(row.id) { mutableStateOf(saved.optString("zone", "personal")) }
    var disabled by rememberSaveable(row.id) { mutableStateOf(row.excluded) }
    var mcp by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("mcp")) }
    var pinned by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("pin")) }
    var expires by rememberSaveable(row.id) { mutableStateOf(saved.optString("expires")) }
    var date by rememberSaveable(row.id) { mutableStateOf(saved.optString("date", suggestion?.date?.toString().orEmpty())) }
    var time by rememberSaveable(row.id) { mutableStateOf(saved.optString("time", suggestion?.time?.toString().orEmpty())) }
    var subject by rememberSaveable(row.id) { mutableStateOf(saved.optString("subject", row.title)) }
    var allDay by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("allDay")) }
    var weekly by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("weekly")) }
    var confirm by remember { mutableStateOf(false) }
    val excluded = disabled || zone == "private"
    val valid = !state.busy && (expires.isBlank() || runCatching { LocalDate.parse(expires) }.isSuccess)
    val localDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val start = runCatching {
        val local = requireNotNull(localDate)
        require(local.year in 1..9999)
        if (allDay) local.atStartOfDay(ZoneOffset.UTC) else {
            val dt = local.atTime(LocalTime.parse(time))
            require(zoneId.rules.getValidOffsets(dt).size == 1)
            dt.atZone(zoneId)
        }
    }.getOrNull()
    fun persist(decision: String, then: () -> Unit = {}) {
        val next = JSONObject(row.review).put("zone", zone).put("pin", pinned && !excluded)
            .put("mcp", mcp && !excluded).put("expires", expires).put("subject", subject).put("date", date).put("time", time)
            .put("allDay", allDay).put("weekly", weekly).put("timezone", zoneId.id).put("state", decision)
        val log = next.optJSONArray("audit") ?: JSONArray()
        log.put(JSONObject().put("at", Instant.now().toString()).put("decision", decision)
            .put("destination", if (decision == "confirmed") "calendar-insert" else "local")
            .put("start", start?.toString()).put("weekly", weekly).put("allDay", allDay))
        model.review(row, next.put("audit", log).toString(), excluded) { opened = false; then() }
    }
    ScrollDialog(stringResource(R.string.review_source), { opened = false }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("personal" to R.string.personal_zone, "work" to R.string.work_zone, "private" to R.string.private_zone)
                .forEach { (id, label) ->
                    FilterChip(selected = id == zone, onClick = { zone = id }, label = { Text(stringResource(label)) })
                }
        }
        ToggleLine(R.string.exclude_item, excluded, zone != "private") { disabled = it }
        ToggleLine(R.string.allow_mcp, mcp && !excluded, !excluded) { mcp = it }
        ToggleLine(R.string.pin_memory, pinned && !excluded, !excluded) { pinned = it }
        EditLine(expires, R.string.expires_on) { expires = it }
        if (!excluded) {
            val evidence = row.evidence()
            val range = suggestion?.span
            Text(stringResource(R.string.source_quote))
            Text(if (range == null) evidence.take(360).ifBlank { row.name.orEmpty() }
                else evidence.substring((range.first-60).coerceAtLeast(0), minOf(evidence.length, range.last+80)))
            EditLine(subject, R.string.title) { subject = it }
            EditLine(date, R.string.action_date) { date = it }
            ToggleLine(R.string.all_day, allDay) { allDay = it }
            if (!allDay) EditLine(time, R.string.action_time) { time = it }
            ToggleLine(R.string.repeat_week, weekly) { weekly = it }
            Text(zoneId.id)
            if (date.isNotBlank()) state.rows.filter { it.id != row.id && !it.excluded && !it.trashed }.forEach { other ->
                val data = reviewData(other.review)
                if (data.optString("state") != "rejected" && data.optString("date").isNotBlank() &&
                    (data.optString("subject") == subject || (data.optString("date") == date && (allDay ||
                        data.optBoolean("allDay") || data.optString("time") == time)))) {
                    Text(stringResource(R.string.conflict, other.title, data.optString("date"), data.optString("time")))
                }
            }
            if (start == null) Text(stringResource(R.string.fill_ambiguous))
            WallAction(R.string.calendar_review, { confirm = true }, valid && start != null && subject.isNotBlank())
        }
        FlowRow {
            Button(onClick = { persist(if (excluded) "" else "draft") }, enabled = valid) { Text(stringResource(R.string.save)) }
            if (!excluded) TextButton(onClick = { persist("rejected") }, enabled = valid) { Text(stringResource(R.string.reject)) }
            TextButton(onClick = { opened = false }) { Text(stringResource(R.string.cancel)) }
        }
        saved.optJSONArray("audit")?.let { log ->
            for (i in log.length()-1 downTo maxOf(0, log.length()-10)) {
                val item = log.optJSONObject(i) ?: continue
                Text(item.optString("at") + " · " + item.optString("decision"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (confirm && start != null && !excluded) {
        ScrollDialog(stringResource(R.string.calendar_review), { confirm = false }) {
            Text(subject)
            Text(start.toString())
            Text(stringResource(if (allDay) R.string.all_day else R.string.calendar_time))
            if (weekly) Text(stringResource(R.string.repeat_week))
            Text(stringResource(R.string.external_confirm))
            WallAction(R.string.calendar_open, {
                confirm = false
                val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
                    putExtra(CalendarContract.Events.TITLE, subject)
                    putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                    putExtra(CalendarContract.Events.EVENT_TIMEZONE, start.zone.id)
                    if (weekly) putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY")
                }
                persist("confirmed") {
                    runCatching { context.startActivity(intent) }.onFailure { model.platformFailure(R.string.operation_error) }
                }
            }, valid)
            WallAction(R.string.cancel, { confirm = false })
        }
    }
}

@Composable
internal fun EditLine(value: String, label: Int, update: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 255) update(it) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(label)) })
}

@Composable
internal fun ToggleLine(label: Int, value: Boolean, enabled: Boolean = true, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(value, update, enabled = enabled)
    }
}
