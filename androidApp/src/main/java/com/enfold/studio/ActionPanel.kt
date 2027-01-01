package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.enfold.studio.design.EnfoldDesign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun ReviewPanel(row: Capture, model: CaptureModel, state: InboxState, inline: Boolean = false) {
    val context = LocalContext.current
    val saved = remember(row.review) { reviewData(row.review) }
    var opened by rememberSaveable(row.id) { mutableStateOf(false) }
    val status = saved.optString("state")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!inline) WallAction(R.string.review_source, { opened = true })
        if (row.expired()) Text(stringResource(R.string.stale))
        androidx.compose.animation.AnimatedVisibility(status.isNotEmpty()) {
            Text(stringResource(when (status) {
                "confirmed" -> R.string.was_confirmed
                "rejected" -> R.string.was_rejected
                else -> R.string.draft_action
            }), Modifier.padding(8.dp))
        }
    }
    if (!opened && !inline) return
    val zoneId = ZoneId.systemDefault()
    val suggestion = remember(row, zoneId) { if (row.excluded) null else row.proposal(zoneId) }
    val zone = saved.optString("zone", "personal")
    val prefilledDate = suggestion?.takeUnless { it.requiresYearConfirmation }?.date
    var date by rememberSaveable(row.id) { mutableStateOf(saved.optString("date", prefilledDate?.toString().orEmpty())) }
    var time by rememberSaveable(row.id) { mutableStateOf(saved.optString("time", suggestion?.time?.toString().orEmpty())) }
    var subject by rememberSaveable(row.id) { mutableStateOf(saved.optString("subject", row.title)) }
    var allDay by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("allDay")) }
    var weekly by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("weekly")) }
    var confirm by remember { mutableStateOf(false) }
    val excluded = row.excluded || zone == "private"
    val valid = !state.busy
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
    val candidate = CalendarProposal(subject, date, time, allDay, weekly, zoneId.id)
    val sources by produceState<List<Capture>?>(null, model, state.rows, state.busy, row.id) {
        value = null
        try {
            value = model.activeCaptures().filter { other ->
                other.id != row.id && !other.excluded && !other.trashed &&
                    reviewData(other.review).optString("zone") != "private"
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            model.platformFailure(R.string.operation_error)
        }
    }
    fun JSONObject.savedEvent() = CalendarProposal(
        optString("subject"), optString("date"), optString("time"), optBoolean("allDay"),
        optBoolean("weekly"), optString("timezone", zoneId.id),
    )
    val duplicate by produceState<Boolean?>(null, confirm, inline, start, candidate, sources) {
        value = null
        if ((!inline && !confirm) || start == null || sources == null) return@produceState
        val latestHandedOff = listOf(saved) + sources.orEmpty().map { reviewData(it.review) }
        val legacyKeys = latestHandedOff.filter { it.optString("state") == "confirmed" }
            .map { it.savedEvent().key() }
        try {
            value = duplicateCalendarEvent(candidate, legacyKeys) ||
                model.hasCalendarHandoff(JSONArray(candidate.key()).toString())
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            model.platformFailure(R.string.operation_error)
        }
    }
    val audit by produceState(emptyList<ReviewAudit>(), row.id, row.review) {
        try {
            value = model.reviewAudit(row.id, limit = 10)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            model.platformFailure(R.string.operation_error)
        }
    }
    fun persist(decision: String) {
        val next = JSONObject(row.review).put("subject", subject).put("date", date).put("time", time)
            .put("allDay", allDay).put("weekly", weekly).put("timezone", zoneId.id).put("state", decision)
        val entry = JSONObject().put("at", Instant.now().toString()).put("decision", decision)
            .put("destination", if (decision == "confirmed") "calendar-insert" else "local")
            .put("start", start?.toString()).put("weekly", weekly).put("allDay", allDay)
        if (decision == "confirmed") entry.put("event", JSONArray(candidate.key()))
        model.review(row, next.put("audit", JSONArray().put(entry)).toString(), excluded) { opened = false }
    }
    val fields: @Composable () -> Unit = {
        if (!excluded) {
            val evidence = row.evidence()
            val range = suggestion?.span
            Text(stringResource(R.string.source_quote))
            Text(if (range == null) evidence.take(360).ifBlank { row.name.orEmpty() }
                else evidence.substring((range.first-60).coerceAtLeast(0), minOf(evidence.length, range.last+80)))
            EditLine(subject, R.string.title) { subject = it }
            InferredDateOption(suggestion, date) { date = it }
            if (suggestion?.ambiguous == true) Text(stringResource(R.string.multiple_date_time_options))
            EditLine(date, R.string.action_date) { date = it }
            ToggleLine(R.string.all_day, allDay) { allDay = it }
            if (!allDay) EditLine(time, R.string.action_time) { time = it }
            ToggleLine(R.string.repeat_week, weekly) { weekly = it }
            Text(zoneId.id)
            if (date.isNotBlank()) {
                val eligible = sources.orEmpty().map { other -> other to reviewData(other.review) }
                    .filter { (_, data) -> data.optString("state") != "rejected" }
                    .map { (other, data) -> other to data.savedEvent() }
                val reported = reviewConflicts(candidate, eligible.map { it.second }).toSet()
                eligible.filter { it.second in reported }.forEach { (other, event) ->
                    Text(stringResource(R.string.conflict, other.title, event.date, event.time))
                }
            }
            if (start == null) Text(stringResource(R.string.fill_ambiguous))
            if (!inline) WallAction(R.string.calendar_review, { confirm = true }, valid && start != null && subject.isNotBlank())
        }
        if (!excluded) FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
            EnfoldButton(onClick = { persist("draft") }, enabled = valid) { Text(stringResource(R.string.save)) }
            EnfoldTextButton(onClick = { persist("rejected") }, enabled = valid) { Text(stringResource(R.string.reject)) }
            if (!inline) EnfoldTextButton(onClick = { opened = false }) { Text(stringResource(R.string.cancel)) }
        }
        audit.forEach { savedAudit ->
            val item = JSONObject(savedAudit.payload)
            Text(item.optString("at") + " · " + item.optString("decision"), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (inline) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { fields() }
    else ScrollDialog(stringResource(R.string.review_source), { opened = false }) { fields() }
    if ((inline || confirm) && start != null && !excluded) {
        val external: @Composable () -> Unit = {
            Text(subject)
            Text(start.toString())
            Text(stringResource(if (allDay) R.string.all_day else R.string.calendar_time))
            if (weekly) Text(stringResource(R.string.repeat_week))
            Text(stringResource(R.string.external_confirm))
            if (duplicate == true) Text(stringResource(R.string.calendar_duplicate))
            WallAction(if (duplicate == true) R.string.calendar_open_again else R.string.calendar_open, {
                val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
                    putExtra(CalendarContract.Events.TITLE, subject)
                    putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                    putExtra(CalendarContract.Events.EVENT_TIMEZONE, start.zone.id)
                    if (weekly) putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY")
                }
                val openedCalendar = launchAndConfirm({ context.startActivity(intent) }) {
                    confirm = false
                    persist("confirmed")
                }
                if (!openedCalendar) {
                    model.platformFailure(R.string.operation_error)
                }
            }, valid && subject.isNotBlank() && duplicate != null)
            if (!inline) WallAction(R.string.cancel, { confirm = false })
        }
        if (inline) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { external() }
        else ScrollDialog(stringResource(R.string.calendar_review), { confirm = false }) { external() }
    }
}

@Composable
private fun InferredDateOption(proposal: ProposedDate?, date: String, confirm: (String) -> Unit) {
    val proposedDate = proposal?.date ?: return
    if (!proposal.requiresYearConfirmation || proposedDate.toString() == date) return
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    EnfoldTextButton(onClick = { confirm(proposedDate.toString()) }) {
        Text(stringResource(R.string.confirm_inferred_date, proposedDate.format(formatter)))
    }
}

@Composable
internal fun EditLine(value: String, label: Int, update: (String) -> Unit) {
    TextField(value, { if (it.length <= 255) update(it) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, shape = EnfoldDesign.input,
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent))
}

@Composable
internal fun ToggleLine(label: Int, value: Boolean, enabled: Boolean = true, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(value, update, enabled = enabled)
    }
}

/** Memory and visibility are settings, not part of the capture's action form. */
@Composable
internal fun MemorySettings(rows: List<Capture>, model: CaptureModel, busy: Boolean) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val active = remember(rows) { rows.filterNot(Capture::trashed) }
    val selected = active.firstOrNull { it.id == selectedId }
    Text(stringResource(R.string.memory_item_scope_help), style = MaterialTheme.typography.bodyMedium)
    EditLine(query, R.string.editorial_search) { query = it; selectedId = null }
    if (active.isEmpty()) {
        Text(stringResource(R.string.wall_empty_title), style = MaterialTheme.typography.bodySmall)
        return
    }
    if (selected == null) {
        if (query.isBlank()) return
        val matches = remember(active, query) {
            active.filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
        }
        if (matches.isEmpty()) Text(stringResource(R.string.no_matches))
        matches.take(8).forEach { row ->
            EnfoldTextButton(onClick = { selectedId = row.id }) {
                Text(row.title.ifBlank { stringResource(R.string.untitled) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    } else key(selected.id) {
        val saved = remember(selected.review) { reviewData(selected.review) }
        var zone by rememberSaveable { mutableStateOf(saved.optString("zone", "personal")) }
        var disabled by rememberSaveable { mutableStateOf(selected.excluded) }
        var pinned by rememberSaveable { mutableStateOf(saved.optBoolean("pin")) }
        var mcp by rememberSaveable { mutableStateOf(saved.optBoolean("mcp")) }
        var expiry by rememberSaveable { mutableStateOf(saved.optString("expires")) }
        val excluded = disabled || zone == "private"
        val dirty = zone != saved.optString("zone", "personal") || excluded != selected.excluded ||
            (pinned && !excluded) != saved.optBoolean("pin") || (mcp && !excluded) != saved.optBoolean("mcp") ||
            expiry != saved.optString("expires")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(selected.title.ifBlank { stringResource(R.string.untitled) }, Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (dirty) EnfoldButton(enabled = !busy && (expiry.isBlank() || runCatching { LocalDate.parse(expiry) }.isSuccess),
                onClick = {
                    val updated = JSONObject(selected.review).put("zone", zone).put("pin", pinned && !excluded)
                        .put("mcp", mcp && !excluded).put("expires", expiry)
                    model.review(selected, updated.toString(), excluded) { selectedId = null }
                }) { Text(stringResource(R.string.save)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            listOf("personal" to R.string.personal_zone, "work" to R.string.work_zone, "private" to R.string.private_zone)
                .forEach { (id, label) ->
                    FilterChip(selected = id == zone, onClick = { zone = id }, label = { Text(stringResource(label)) })
                }
        }
        ToggleLine(R.string.exclude_item, excluded, zone != "private") { disabled = it }
        ToggleLine(R.string.allow_mcp, mcp && !excluded, !excluded) { mcp = it }
        ToggleLine(R.string.pin_memory, pinned && !excluded, !excluded) { pinned = it }
        EditLine(expiry, R.string.expires_on) { expiry = it }

    }
}
