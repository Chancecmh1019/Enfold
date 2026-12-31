package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun chronologicalInbox(rows: List<Capture>): List<Capture> =
    rows.sortedWith(compareByDescending<Capture> { it.created }.thenByDescending { it.id })

@Composable
internal fun EditorialHome(
    rows: List<Capture>, list: LazyListState, short: Boolean, busy: Boolean, activeId: String?,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit,
    note: () -> Unit, photo: () -> Unit, voice: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val date = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    val time = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    val days = remember(rows, zone) {
        chronologicalInbox(rows).groupBy { Instant.ofEpochMilli(it.created).atZone(zone).toLocalDate() }
    }
    val floatingInset = LocalFloatingChromeInset.current
    var actions by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Editorial.edge, vertical = EnfoldDesign.small),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(stringResource(R.string.inbox), Modifier.weight(1f).semantics { heading() },
                    style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold)
                WallIconAction(R.drawable.ic_wall_search, R.string.editorial_search, openSearch)
                Box {
                    WallIconAction(R.drawable.ic_wall_more, R.string.more) { actions = true }
                    DropdownMenu(actions, onDismissRequest = { actions = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.select_for_export)) },
                            enabled = rows.isNotEmpty() && !busy,
                            onClick = { actions = false; selectForExport(null) })
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = Editorial.edge, end = Editorial.edge,
                    top = EnfoldDesign.small, bottom = Editorial.section + floatingInset),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                item("quick-capture") { QuickCapturePanel(!busy, note, photo, voice) }
                if (rows.isEmpty() && !busy) item("empty") { Column(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.section),
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(stringResource(R.string.wall_empty_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.quick_capture_empty), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                } }
                days.forEach { (day, entries) ->
                    item("day/$day") {
                        Text(date.format(day), Modifier.padding(top = EnfoldDesign.medium, bottom = EnfoldDesign.tiny)
                            .semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                    }
                    items(entries.size, key = { "capture/" + entries[it].id }) { index ->
                        val row = entries[index]
                        InboxRow(row, row.id == activeId, index, entries.lastIndex,
                            time.format(Instant.ofEpochMilli(row.created).atZone(zone)),
                            { selectForExport(row.id) }) { open(row.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxRow(
    row: Capture, active: Boolean, index: Int, last: Int, time: String,
    onLongClick: () -> Unit, open: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val icon = when (row.kind) {
        "image" -> R.drawable.ic_photo
        "url" -> R.drawable.ic_editorial_link
        "text" -> R.drawable.ic_widget_text
        else -> R.drawable.ic_editorial_document
    }
    Surface(
        shape = Editorial.rowShape(index, last),
        color = if (active) colors.primaryContainer else colors.surface,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(Modifier.fillMaxWidth().combinedClickable(
            role = androidx.compose.ui.semantics.Role.Button,
            onLongClickLabel = stringResource(R.string.select_for_export), onLongClick = onLongClick, onClick = open,
        ).heightIn(min = ReferenceChrome.target)
            .padding(horizontal = ReferenceChrome.rowHorizontal, vertical = ReferenceChrome.rowVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReferenceChrome.rowIconGap)) {
            Icon(painterResource(icon), contentDescription = null,
                tint = colors.primary, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(row.title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.wall_meta, stringResource(kindLabel(row)), time),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}
