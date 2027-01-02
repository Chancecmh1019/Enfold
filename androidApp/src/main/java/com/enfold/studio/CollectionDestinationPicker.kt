package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldButton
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

internal fun stagedCollectionMemberships(
    choices: List<CollectionDestination>, selected: Set<String>,
): Map<String, Set<String>> = choices.asSequence()
    .filter { it.collection.id in selected && it.missing.isNotEmpty() }
    .associate { it.collection.id to it.missing }

/** Stage destinations from the same full-width inset layout used by Settings. */
@Composable
internal fun CollectionDestinationPicker(
    choices: List<CollectionDestination>, busy: Boolean,
    dismiss: () -> Unit, add: (Map<String, Set<String>>) -> Unit,
) {
    var staged by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val selectedMemberships = stagedCollectionMemberships(choices, staged.toSet())
    fun cancel() {
        staged = arrayListOf()
        dismiss()
    }
    ScrollDialog(stringResource(R.string.add_to_collection_recovery), ::cancel, allowDismiss = { !busy }) {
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
                        val selected = !alreadyAdded && choice.collection.id in staged
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = Editorial.rowShape(index, choices.lastIndex),
                            color = if (selected) colors.primaryContainer else colors.surfaceContainer,
                            contentColor = when {
                                selected -> colors.onPrimaryContainer
                                enabled -> colors.onSurface
                                else -> colors.onSurfaceVariant
                            },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
                                    .testTag("collection-destination")
                                    .toggleable(value = selected || alreadyAdded, enabled = enabled,
                                        role = Role.Checkbox, onValueChange = { checked ->
                                            val id = choice.collection.id
                                            staged = ArrayList(if (checked) staged + id else staged - id)
                                        })
                                    .padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small),
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SettingsGlyph(R.drawable.ic_nav_collections, emphasized = selected, enabled = enabled)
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
                                if (alreadyAdded) {
                                    Icon(painterResource(R.drawable.ic_collection_member), contentDescription = null,
                                        modifier = Modifier.size(ReferenceChrome.chevron), tint = colors.onSurfaceVariant)
                                } else {
                                    Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
                                }
                            }
                        }
                    }
                }
            }
        }
        EnfoldButton(
            onClick = { add(selectedMemberships) },
            enabled = !busy && selectedMemberships.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target),
        ) {
            Text(stringResource(R.string.collection_add_short))
        }
        EnfoldTextButton(onClick = ::cancel, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.cancel))
        }
    }
}
