package com.enfold.studio.roadmap.tables

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enfold.studio.Capture
import com.enfold.studio.R
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

private fun Field.label() = when (this) {
    Field.Vendor -> R.string.roadmap_tables_vendor
    Field.Total -> R.string.roadmap_tables_total
    Field.Quantity -> R.string.roadmap_tables_quantity
    Field.Event -> R.string.roadmap_tables_event
    Field.Date -> R.string.roadmap_tables_date
    Field.Place -> R.string.roadmap_tables_place
    Field.Task -> R.string.roadmap_tables_task
    Field.Deadline -> R.string.roadmap_tables_deadline
    Field.Status -> R.string.roadmap_tables_status
}

private fun Review.label() = when (this) {
    Review.Unknown -> R.string.roadmap_tables_unknown
    Review.Suggested -> R.string.roadmap_tables_suggested
    Review.Accepted -> R.string.roadmap_tables_accepted
    Review.Corrected -> R.string.roadmap_tables_corrected
    Review.Rejected -> R.string.roadmap_tables_rejected
}

@Composable
internal fun TableReviewPanel(
    rows: List<TableRow>,
    latest: (String) -> Capture?,
    replace: (Int, TableRow) -> Unit,
    jump: (Citation) -> Unit,
    requestExport: (Format, List<TableRow>) -> Unit,
) {
    if (rows.isEmpty() || rows.any { !it.current(latest(it.source.id)) }) {
        Text(stringResource(R.string.roadmap_tables_stale))
        return
    }
    Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, row ->
            Text(row.source.id)
            for (cell in row.cells) {
                OutlinedTextField(cell.value, { replace(index, row.edit(cell.field, it)) },
                    Modifier.fillMaxWidth(), label = { Text(stringResource(cell.field.label())) },
                    supportingText = { Text(stringResource(cell.state.label())) })
                FlowRow {
                    if (cell.state == Review.Suggested) {
                        EnfoldTextButton({ replace(index, row.accept(cell.field)) }) {
                            Text(stringResource(R.string.roadmap_tables_accept))
                        }
                    }
                    if (cell.value.isNotEmpty()) {
                        EnfoldTextButton({ replace(index, row.reject(cell.field)) }) {
                            Text(stringResource(R.string.roadmap_tables_reject))
                        }
                    }
                    cell.citation?.let { ref ->
                        EnfoldTextButton({ if (ref.resolve(latest(ref.source.id)) != null) jump(ref) }) {
                            Text(stringResource(R.string.roadmap_tables_source))
                        }
                    }
                }
            }
        }
        for (format in Format.entries) {
            EnfoldButton({ requestExport(format, rows.toList()) }, enabled = rows.all { it.ready() }) {
                Text(stringResource(if (format == Format.Csv) R.string.roadmap_tables_csv
                    else R.string.roadmap_tables_markdown))
            }
        }
    }
}
