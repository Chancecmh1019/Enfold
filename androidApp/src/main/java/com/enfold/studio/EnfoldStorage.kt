package com.enfold.studio

import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

import com.enfold.studio.design.EnfoldDesign
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

@Composable
internal fun StoragePanel(model: CaptureModel, rows: List<Capture>, busy: Boolean) {
    val context = LocalContext.current
    val result by produceState<Result<StorageBreakdown>?>(null, model, rows, busy) {
        if (!busy) {
            value = try {
                Result.success(model.storageBreakdown())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
    val stats = result?.getOrNull()
    when {
        stats != null -> {
            SettingsSection(R.string.storage_local_library, R.drawable.ic_settings_disk) {
                Text(Formatter.formatFileSize(context, stats.originals + stats.database),
                    style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                StorageUsageGroup(listOf(
                    StorageUsage(R.string.storage_originals, R.drawable.ic_photo, Formatter.formatFileSize(context, stats.originals)),
                    StorageUsage(R.string.storage_database, R.drawable.ic_editorial_document, Formatter.formatFileSize(context, stats.database)),
                ))
                Text(stringResource(R.string.settings_storage_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsSection(R.string.storage_other_space, R.drawable.ic_settings_layers) {
                StorageUsageGroup(buildList {
                    add(StorageUsage(R.string.storage_temporary, R.drawable.ic_reminder_clock,
                        Formatter.formatFileSize(context, stats.temporary)))
                    if (stats.modelCache > 0) add(StorageUsage(R.string.storage_models, R.drawable.ic_settings_chip,
                        Formatter.formatFileSize(context, stats.modelCache)))
                    add(StorageUsage(R.string.storage_free, R.drawable.ic_settings_disk,
                        Formatter.formatFileSize(context, stats.available)))
                })
            }
        }
        result == null -> Text(stringResource(R.string.storage_calculating))
        else -> Text(stringResource(R.string.storage_unavailable))
    }
}

private data class StorageUsage(val label: Int, val icon: Int, val value: String)

@Composable
private fun StorageUsageGroup(values: List<StorageUsage>) {
    SettingsListGroup(values.size) { index, shape ->
        val stat = values[index]
        SettingsDetailRow(stringResource(stat.label), stat.icon, detail = stat.value, shape = shape)
    }
}

@Composable
internal fun RestorePreviewDialog(preview: RestorePreview, busy: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    val context = LocalContext.current
    ScrollDialog(stringResource(R.string.restore_preview), dismiss, allowDismiss = { !busy }) {
        Text(stringResource(R.string.restore_preview_note))
        StorageUsageGroup(buildList {
            add(StorageUsage(R.string.restore_items, R.drawable.ic_editorial_document,
                stringResource(R.string.restore_count, preview.itemCount)))
            add(StorageUsage(R.string.restore_collections, R.drawable.ic_nav_collections,
                stringResource(R.string.restore_count, preview.collectionCount)))
            add(StorageUsage(R.string.restore_duplicate_items, R.drawable.ic_settings_layers,
                stringResource(R.string.restore_count, preview.duplicateItemCount)))
            if (preview.duplicateItemCount > 0) {
                add(StorageUsage(R.string.restore_items_identical, R.drawable.ic_ocr_confirm,
                    stringResource(R.string.restore_count, preview.itemCollisions.identical)))
                add(StorageUsage(R.string.restore_original_conflicts, R.drawable.ic_photo,
                    stringResource(R.string.restore_count, preview.itemCollisions.originalChanged)))
                add(StorageUsage(R.string.restore_metadata_conflicts, R.drawable.ic_editorial_document,
                    stringResource(R.string.restore_count, preview.itemCollisions.metadataChanged)))
                add(StorageUsage(R.string.restore_items_restricted, R.drawable.ic_settings_lock,
                    stringResource(R.string.restore_count, preview.itemCollisions.restricted)))
            }
        })
        if (preview.duplicateItemCount > 0) {
            Text(stringResource(R.string.restore_collision_note), style = MaterialTheme.typography.bodySmall)
        }
        StorageUsageGroup(listOf(
            StorageUsage(R.string.restore_duplicate_collections, R.drawable.ic_nav_collections,
                stringResource(R.string.restore_count, preview.duplicateCollectionCount)),
            StorageUsage(R.string.restore_content_size, R.drawable.ic_settings_disk,
                Formatter.formatFileSize(context, preview.contentBytes)),
            StorageUsage(R.string.storage_originals, R.drawable.ic_photo,
                Formatter.formatFileSize(context, preview.assetBytes)),
        ))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnfoldButton(enabled = !busy, onClick = confirm) { Text(stringResource(R.string.restore)) }
            EnfoldTextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}
