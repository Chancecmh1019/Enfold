package com.enfold.studio.roadmap.tables

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enfold.studio.Capture
import com.enfold.studio.R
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
@OptIn(ExperimentalLayoutApi::class)
internal fun TableReviewPanel(
    rows: List<TableRow>,
    latest: (String) -> Capture?,
    replace: (Int, TableRow) -> Unit,
    jump: (Citation) -> Unit,
    quote: Pair<Citation, String>? = null,
    enabled: Boolean = true,
) {
    if (rows.isEmpty() || rows.any { !it.current(latest(it.source.id)) }) {
        Text(stringResource(R.string.roadmap_tables_stale))
        return
    }
    Column(Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, row ->
            for (cell in row.cells) {
                OutlinedTextField(cell.value, { replace(index, row.edit(cell.field, it)) },
                    Modifier.fillMaxWidth(), enabled = enabled, label = { Text(stringResource(cell.field.label())) },
                    supportingText = { Text(stringResource(cell.state.label())) })
                FlowRow {
                    if (cell.state == Review.Suggested) {
                        EnfoldTextButton({ replace(index, row.accept(cell.field)) }, enabled = enabled) {
                            Text(stringResource(R.string.roadmap_tables_accept))
                        }
                    }
                    if (cell.value.isNotEmpty()) {
                        EnfoldTextButton({ replace(index, row.reject(cell.field)) }, enabled = enabled) {
                            Text(stringResource(R.string.roadmap_tables_reject))
                        }
                    }
                    cell.citation?.let { ref ->
                        EnfoldTextButton({ if (ref.resolve(latest(ref.source.id)) != null) jump(ref) }, enabled = enabled) {
                            Text(stringResource(R.string.roadmap_tables_source))
                        }
                    }
                }
                quote?.takeIf { (ref, value) ->
                    ref == cell.citation && ref.resolve(latest(row.source.id)) == value
                }?.let { (ref, value) ->
                    Text(stringResource(R.string.table_quote_range, ref.start, ref.end),
                        style = MaterialTheme.typography.labelMedium)
                    SelectionContainer { Text(value) }
                }
            }
        }
    }
}
