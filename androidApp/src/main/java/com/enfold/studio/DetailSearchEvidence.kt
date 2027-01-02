package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.enfold.studio.design.EnfoldDesign

@Composable
internal fun DetailSearchEvidence(hits: List<EvidenceHit>) {
    Surface(Modifier.fillMaxWidth().testTag("source-search-evidence"),
        shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Text(stringResource(R.string.evidence_matches), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            GroupedEvidenceList(hits) { hit, shape ->
                EvidenceListRow(shape, icon = R.drawable.ic_wall_search) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                        Text(stringResource(hit.lane.label), style = MaterialTheme.typography.titleSmall)
                        SelectionContainer {
                            Column {
                                Text(hit.quote, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.evidence_offsets, hit.start, hit.endExclusive),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(R.string.evidence_revision, hit.revision),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
