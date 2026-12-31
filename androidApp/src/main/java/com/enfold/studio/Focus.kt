package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime

internal fun focusRows(rows: List<Capture>, kind: String): List<Capture> {
    val filter = CaptureFilter.entries.find { it.name == kind } ?: return emptyList()
    return rows.filter { row ->
        if (row.trashed || row.excluded || !filter.accepts(row)) return@filter false
        val review = reviewData(row.review)
        review.optString("zone") != "private" && review.optString("state") == "draft"
    }
}

@Composable
internal fun FocusDigest(state: InboxState, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val prefs = remember { context.getSharedPreferences("focus", 0) }
    LaunchedEffect(state.rows, state.busy, state.trash, state.query) {
        if (!state.busy && !state.trash && state.query.isBlank() && prefs.getBoolean("enabled", false)) {
            val now = LocalDateTime.now()
            val day = now.toLocalDate().toString()
            val matches = focusRows(state.rows, prefs.getString("kind", null) ?: "All")
            if (now.hour >= prefs.getInt("hour", 9) && prefs.getString("shown", "") != day && matches.isNotEmpty()) {
                prefs.edit().putString("shown", day).putInt("count", matches.size).apply()
                snackbar.showSnackbar(resources.getString(R.string.focus_digest, matches.size))
            }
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
    ScrollDialog(stringResource(R.string.focus_title), { open = false }) {
        Text(stringResource(R.string.focus_rule))
        ToggleLine(R.string.focus_enable, enabled) { enabled = it }
        EditLine(hour, R.string.focus_hour) { hour = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CaptureFilter.entries.forEach { option ->
                FilterChip(kind == option.name, { kind = option.name }, { Text(stringResource(option.label)) })
            }
        }
        val matches = remember(rows, kind) { focusRows(rows, kind) }
        Text(stringResource(R.string.focus_preview, matches.size))
        matches.take(20).forEach { Text(it.title) }
        prefs.getString("shown", null)?.let { Text(stringResource(R.string.focus_history, it + " · " + prefs.getInt("count", 0))) }
        WallAction(R.string.save, {
            prefs.edit().putBoolean("enabled", enabled).putInt("hour", hour.toInt()).putString("kind", kind).apply()
            open = false
        }, (hour.toIntOrNull() ?: -1) in 0..23)
        WallAction(R.string.cancel, { open = false })
    }
}
