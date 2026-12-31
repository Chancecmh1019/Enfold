package com.enfold.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class CompareCell(val source: String, val type: String, val fact: Fact?)
internal enum class Template(val label: Int, val columns: List<String>) {
    Ticket(R.string.ticket, listOf("date", "currency", "address")),
    Offer(R.string.offer, listOf("currency", "quantity", "url")),
    Meeting(R.string.meeting, listOf("date", "email", "phone", "address")),
}

internal fun Capture.allowsComparison(): Boolean =
    !trashed && !excluded &&
        runCatching { reviewData(review).optString("zone", "personal") != "private" }.getOrDefault(false)

internal suspend fun compare(rows: List<Capture>, template: Template): List<List<CompareCell>> =
    RuleEngine().use { engine ->
        rows.filter(Capture::allowsComparison).map { row ->
            val result = engine.run(row) as? Decision.Evidence
            template.columns.map { name ->
                CompareCell(row.id, name, result?.facts?.singleOrNull { it.type == name })
            }
        }
    }

internal fun tableCsv(rows: List<List<CompareCell>>, ignored: Set<CompareCell>): String = buildString {
    append((listOf("source_id") + rows.first().flatMap { listOf(it.type, it.type + "_span") }).csv())
    for (row in rows) {
        append((listOf(row.first().source) + row.flatMap { cell ->
            val item = cell.fact.takeUnless { cell in ignored }
            listOf(item?.value.orEmpty(), item?.span?.toString().orEmpty())
        }).csv())
    }
}

internal class ComparisonExport(
    captures: List<Capture>,
    table: List<List<CompareCell>>,
    ignored: Set<CompareCell>,
) {
    private val sources = table.map { row -> captures.first { it.id == row.first().source } }
    private val content = tableCsv(table, ignored)

    suspend fun validatedCsv(find: suspend (String) -> Capture?): String {
        for (source in sources) {
            val latest = find(source.id)
            check(latest != null && latest.allowsComparison() && latest.evidence() == source.evidence()) {
                "A comparison source changed or is no longer eligible"
            }
        }
        return content
    }
}

@Composable
internal fun Comparison(rows: List<Capture>, model: CaptureModel, close: () -> Unit, open: (String) -> Unit) {
    var template by remember { mutableStateOf(Template.Ticket) }
    var ignored by remember(rows, template) { mutableStateOf(emptySet<CompareCell>()) }
    var selected by remember(rows, template) { mutableStateOf<CompareCell?>(null) }
    var snapshot by remember { mutableStateOf<ComparisonExport?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) snapshot?.let { model.exportComparison(uri, it) } ?: model.platformFailure(R.string.export_restart)
        snapshot = null
    }
    val table by key(rows, template) {
        produceState(emptyList<List<CompareCell>>()) {
            value = withContext(Dispatchers.Default) { compare(rows, template) }
        }
    }
    val labels = mapOf("date" to R.string.date_col, "currency" to R.string.price_col,
        "address" to R.string.map_query, "quantity" to R.string.quantity_col,
        "phone" to R.string.phone_col, "email" to R.string.email_col, "url" to R.string.kind_link)
    ScrollDialog(stringResource(R.string.compare), close) {
        Text(stringResource(R.string.compare_help))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Template.entries.forEach { t ->
                FilterChip(t == template, { template = t }, { Text(stringResource(t.label)) })
            }
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                Text(stringResource(R.string.title), Modifier.width(148.dp))
                template.columns.forEach { Text(stringResource(labels.getValue(it)), Modifier.width(148.dp)) }
            }
            table.forEach { line ->
                val source = rows.first { it.id == line.first().source }
                Row {
                    TextButton({ open(source.id) }, Modifier.width(148.dp)) {
                        Text(source.title.ifBlank { stringResource(R.string.untitled) }, maxLines = 3)
                    }
                    line.forEach { cell ->
                        TextButton({ selected = cell }, Modifier.width(148.dp)) {
                            Text(cell.fact?.value?.takeUnless { cell in ignored } ?: stringResource(R.string.unknown), maxLines = 3)
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        WallAction(R.string.read_csv, {
            snapshot = ComparisonExport(rows, table, ignored)
            exporter.launch("Enfold-comparison.csv")
        }, table.isNotEmpty())
        WallAction(R.string.close, close)
    }
    selected?.let { cell ->
        val row = rows.first { it.id == cell.source }
        ScrollDialog(stringResource(R.string.source_quote), { selected = null }) {
            Text(row.title)
            val text = row.evidence()
            val pos = cell.fact?.span
            if (pos != null) {
                Text(pos.toString() + " · " + text.substring(pos))
                Text(text.substring(maxOf(0, pos.first-60), minOf(text.length, pos.last+60)))
                WallAction(if (cell in ignored) R.string.restore else R.string.mark_unknown, {
                    ignored = if (cell in ignored) ignored - cell else ignored + cell
                    selected = null
                })
            } else Text(stringResource(R.string.unknown))
            WallAction(R.string.original, { open(row.id) })
            WallAction(R.string.close, { selected = null })
        }
    }
}
