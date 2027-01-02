package com.enfold.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun RecoveredEvidencePanel(row: Capture) {
    val source = row.evidence()
    if (source.isBlank()) return
    val evidence = remember(row.id, source, row.created) {
        val reference = Instant.ofEpochMilli(row.created).atZone(ZoneId.systemDefault()).toLocalDate()
        RecoveredEvidence.from(source, reference)
    }
    var showBranches by remember(row.id, source) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (evidence.actions.isNotEmpty()) {
            Text(stringResource(R.string.source_actions), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            RecoveredTextList(evidence.actions)
        }
        if (evidence.table.isNotEmpty()) {
            Text(stringResource(R.string.source_table), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                evidence.table.forEachIndexed { index, cells ->
                    Row(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        cells.forEach { value ->
                            Text(value, Modifier.width(144.dp).padding(vertical = EnfoldDesign.tiny),
                                style = if (index == 0) MaterialTheme.typography.labelLarge
                                else MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
        if (evidence.branches.isNotEmpty()) {
            EnfoldTextButton(onClick = { showBranches = !showBranches }) {
                Text(stringResource(if (showBranches) R.string.hide_source_outline else R.string.source_outline))
            }
            if (showBranches) evidence.branches.forEach { (heading, items) ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                    Text(heading, Modifier.padding(start = EnfoldDesign.medium).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RecoveredTextList(items)
                }
            }
        }
    }
}

@Composable
private fun RecoveredTextList(items: List<String>) {
    GroupedEvidenceList(items) { item, shape ->
        EvidenceListRow(shape, icon = R.drawable.ic_editorial_document) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
