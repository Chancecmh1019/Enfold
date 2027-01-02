package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.ReferenceChrome
import com.enfold.studio.design.SettingsGlyph

internal data class CollectionDestination(val collection: ManualCollection, val missing: Set<String>)

internal fun collectionDestinations(
    collections: List<ManualCollection>, items: List<CollectionItem>, captureIds: Set<String>,
): List<CollectionDestination> {
    val includedByCollection = items.asSequence().filter { it.captureId in captureIds }
        .groupBy(CollectionItem::collectionId, CollectionItem::captureId)
    return collections.map { entry ->
        CollectionDestination(entry, captureIds - includedByCollection[entry.id].orEmpty().toSet())
    }
}

/** Pick a destination from the same full-width inset layout used by Settings. */
@Composable
internal fun CollectionDestinationPicker(
    choices: List<CollectionDestination>, busy: Boolean,
    dismiss: () -> Unit, select: (CollectionDestination) -> Unit,
) {
    ScrollDialog(stringResource(R.string.add_to_collection_recovery), dismiss, allowDismiss = { !busy }) {
        if (choices.isEmpty()) {
            Text(stringResource(R.string.no_collections), style = MaterialTheme.typography.bodyMedium)
        } else {
            Column(
                Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true },
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
            ) {
                choices.forEachIndexed { index, choice ->
                    key(choice.collection.id) {
                        val alreadyAdded = choice.missing.isEmpty()
                        val enabled = !busy && !alreadyAdded
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            onClick = { select(choice) },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth().testTag("collection-destination")
                                .semantics { role = Role.Button },
                            shape = Editorial.rowShape(index, choices.lastIndex),
                            color = colors.surfaceContainer,
                            contentColor = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
                                    .padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small),
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SettingsGlyph(R.drawable.ic_nav_collections, enabled = enabled)
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                                ) {
                                    Text(choice.collection.name, style = MaterialTheme.typography.titleSmall)
                                    if (alreadyAdded) Text(
                                        stringResource(R.string.collection_picker_already_added),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Icon(
                                    painterResource(if (alreadyAdded) R.drawable.ic_collection_member
                                        else R.drawable.ic_editorial_forward),
                                    contentDescription = null,
                                    modifier = Modifier.size(ReferenceChrome.chevron),
                                    tint = if (alreadyAdded) colors.primary else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        EnfoldTextButton(onClick = dismiss, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.cancel))
        }
    }
}
