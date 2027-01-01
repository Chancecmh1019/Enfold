package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.TrailingFormActions
import com.enfold.studio.design.EnfoldTextButton

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.SettingsDetailRow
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
    val eventZone = saved.optString("timezone").takeIf { it.isNotBlank() } ?: zoneId.id
    val candidate = CalendarProposal(subject, date, time, allDay, weekly, eventZone)
    val start = candidate.start()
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
        optBoolean("weekly"), optString("timezone"),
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
            .put("allDay", allDay).put("weekly", weekly).put("timezone", eventZone).put("state", decision)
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
            if (!allDay) Text(eventZone)
            if (date.isNotBlank()) {
                val eligible = sources.orEmpty().map { other -> other to reviewData(other.review) }
                    .filter { (_, data) -> data.optString("state") != "rejected" }
                    .map { (other, data) -> other to data.savedEvent() }
                val reported = reviewConflicts(candidate, eligible.map { it.second }, zoneId).toSet()
                eligible.filter { it.second in reported }.forEach { (other, event) ->
                    Text(stringResource(R.string.conflict, other.title, event.date, event.time))
                }
            }
            if (start == null) Text(stringResource(R.string.fill_ambiguous))
            if (!inline) WallAction(R.string.calendar_review, { confirm = true }, valid && start != null && subject.isNotBlank())
        }
        audit.filter { it.transcriptCorrection() == null }.forEach { savedAudit ->
            val item = JSONObject(savedAudit.payload)
            Text(item.optString("at") + " · " + item.optString("decision"), style = MaterialTheme.typography.bodySmall)
        }
        if (!excluded) TrailingFormActions {
            if (!inline) EnfoldTextButton(onClick = { opened = false }) { Text(stringResource(R.string.cancel)) }
            EnfoldTextButton(onClick = { persist("rejected") }, enabled = valid) { Text(stringResource(R.string.reject)) }
            EnfoldButton(onClick = { persist("draft") }, enabled = valid) { Text(stringResource(R.string.save)) }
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
            TrailingFormActions {
                if (!inline) EnfoldTextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) }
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
            }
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
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {}
            .toggleable(value = value, enabled = enabled, role = Role.Switch, onValueChange = update),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = null, enabled = enabled)
    }
}

/** Search always uses the active library, not the inbox's filtered projection. */
@Composable
internal fun MemorySettings(
    rows: List<Capture>, model: CaptureModel, busy: Boolean, showHeading: Boolean = true, openItem: ((String) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var localEdit by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val all by produceState<List<Capture>?>(null, model, rows, busy, refresh) {
        try {
            value = model.activeCaptures()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = null
            model.platformFailure(R.string.operation_error)
        }
    }
    Text(stringResource(R.string.privacy_item_help), style = MaterialTheme.typography.bodyMedium)
    EditLine(query, R.string.editorial_search) { query = it; page = 0 }
    val library = all
    if (library == null) {
        WallAction(R.string.privacy_reload, { refresh++ }, !busy)
        return
    }
    val matches = remember(library, query, today) { library.privacyMatches(query, today) }
    if (showHeading && query.isBlank()) Text(stringResource(R.string.privacy_affected_items), style = MaterialTheme.typography.titleMedium)
    if (matches.isEmpty()) Text(stringResource(if (query.isBlank()) R.string.privacy_affected_empty else R.string.no_matches))
    val lastPage = (matches.size - 1).coerceAtLeast(0) / 12
    val visiblePage = page.coerceIn(0, lastPage)
    matches.drop(visiblePage * 12).take(12).forEach { row ->
        val title = row.title.ifBlank { row.name.orEmpty().ifBlank { stringResource(R.string.untitled) } }
        val statuses = row.privacyReasons(today).map { reason ->
            stringResource(when (reason) {
                PrivacyReason.Private -> R.string.private_zone
                PrivacyReason.Excluded -> R.string.privacy_item_excluded
                PrivacyReason.SharedExcerpt -> R.string.privacy_excerpt_allowed
                PrivacyReason.Expired -> R.string.privacy_item_expired
            })
        }
        SettingsDetailRow(
            stringResource(R.string.privacy_open_detail, title), R.drawable.ic_settings_lock,
            detail = statuses.takeIf { it.isNotEmpty() }?.joinToString(" · "), onClick = {
                if (openItem == null) localEdit = row.id else openItem(row.id)
            },
        )
    }
    if (lastPage > 0) FlowRow {
        if (visiblePage > 0) WallAction(R.string.previous_page, { page = visiblePage - 1 })
        if (visiblePage < lastPage) WallAction(R.string.next_page, { page = visiblePage + 1 })
    }
    val selected = library.firstOrNull { it.id == localEdit }
    if (selected != null) ScrollDialog(stringResource(R.string.privacy_item_title), { localEdit = null }) {
        ItemPrivacyEditor(selected, model, busy) { localEdit = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemPrivacyEditor(row: Capture, model: CaptureModel, busy: Boolean, onSaved: () -> Unit) {
    val saved = remember(row.review) { reviewData(row.review) }
    var zone by rememberSaveable(row.id) { mutableStateOf(saved.optString("zone", "personal")) }
    var disabled by rememberSaveable(row.id) { mutableStateOf(row.excluded) }
    var pinned by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("pin")) }
    var mcp by rememberSaveable(row.id) { mutableStateOf(saved.optBoolean("mcp")) }
    var expiry by rememberSaveable(row.id) { mutableStateOf(saved.optString("expires")) }
    var picking by rememberSaveable(row.id) { mutableStateOf(false) }
    val token = itemPrivacyToken(row)
    val baseline = rememberSaveable(row.id) { token }
    val stale = token != baseline
    val excluded = disabled || zone == "private"
    val dirty = zone != saved.optString("zone", "personal") || excluded != row.excluded ||
        (pinned && !excluded) != saved.optBoolean("pin") || (mcp && !excluded) != saved.optBoolean("mcp") ||
        expiry != saved.optString("expires")
    val locale = LocalConfiguration.current.locales[0]
    val formattedExpiry = remember(expiry, locale) {
        runCatching { LocalDate.parse(expiry).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
            .getOrDefault(expiry)
    }
    Text(row.title.ifBlank { row.name.orEmpty().ifBlank { stringResource(R.string.untitled) } },
        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        listOf("personal" to R.string.personal_zone, "work" to R.string.work_zone, "private" to R.string.private_zone)
            .forEach { (id, label) ->
                FilterChip(selected = id == zone, onClick = { zone = id }, label = { Text(stringResource(label)) },
                    enabled = !busy, modifier = Modifier.testTag("privacy-zone-$id")
                        .semantics { testTagsAsResourceId = true })
            }
    }
    ToggleLine(R.string.privacy_exclude_control, excluded, !busy && zone != "private") { disabled = it }
    ToggleLine(R.string.privacy_excerpt_control, mcp && !excluded, !busy && !excluded) { mcp = it }
    ToggleLine(R.string.privacy_pin_control, pinned && !excluded, !busy && !excluded) { pinned = it }
    Text(stringResource(R.string.privacy_expiry_help), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        EnfoldTextButton(enabled = !busy, onClick = { picking = true }) {
            Text(if (expiry.isEmpty()) stringResource(R.string.privacy_choose_expiry)
                else stringResource(R.string.privacy_expiry_value, formattedExpiry))
        }
        if (expiry.isNotEmpty()) EnfoldTextButton(enabled = !busy, onClick = { expiry = "" }) {
            Text(stringResource(R.string.privacy_clear_expiry))
        }
    }
    if (stale) Text(stringResource(R.string.privacy_changed))
    TrailingFormActions {
        EnfoldButton(
            enabled = !busy && dirty && !stale,
            modifier = Modifier.testTag("privacy-save-action").semantics { testTagsAsResourceId = true },
            onClick = {
                val updated = JSONObject(row.review).put("zone", zone).put("pin", pinned && !excluded)
                    .put("mcp", mcp && !excluded).put("expires", expiry)
                model.review(row, updated.toString(), excluded, onSaved)
            },
        ) { Text(stringResource(R.string.save)) }
    }
    if (picking) {
        val millis = remember(expiry) { expiryPickerMillis(expiry) }
        val year = millis?.let { LocalDate.parse(expiry).year } ?: LocalDate.now().year
        val picker = rememberDatePickerState(initialSelectedDateMillis = millis,
            yearRange = minOf(1900, year)..maxOf(2100, year))
        DatePickerDialog(onDismissRequest = { picking = false },
            confirmButton = {
                EnfoldTextButton(enabled = picker.selectedDateMillis != null, onClick = {
                    picker.selectedDateMillis?.let { expiry = expiryFromPickerMillis(it) }
                    picking = false
                }) { Text(stringResource(R.string.privacy_apply_date)) }
            },
            dismissButton = {
                EnfoldTextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(state = picker) }
    }
}
