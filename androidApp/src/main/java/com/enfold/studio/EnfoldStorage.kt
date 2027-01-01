package com.enfold.studio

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
    Surface(shape = EnfoldDesign.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.storage_heading), style = MaterialTheme.typography.titleMedium)
            val stats = result?.getOrNull()
            when {
                stats != null -> {
                    StorageLine(R.string.storage_originals, Formatter.formatFileSize(context, stats.originals))
                    StorageLine(R.string.storage_database, Formatter.formatFileSize(context, stats.database))
                    StorageLine(R.string.storage_temporary, Formatter.formatFileSize(context, stats.temporary))
                    StorageLine(R.string.storage_models, Formatter.formatFileSize(context, stats.modelCache))
                    StorageLine(R.string.storage_free, Formatter.formatFileSize(context, stats.available))
                    Text(stringResource(R.string.storage_note), style = MaterialTheme.typography.bodySmall)
                }
                result == null -> Text(stringResource(R.string.storage_calculating))
                else -> Text(stringResource(R.string.storage_unavailable))
            }
        }
    }
}

@Composable
internal fun RestorePreviewDialog(preview: RestorePreview, busy: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    val context = LocalContext.current
    ScrollDialog(stringResource(R.string.restore_preview), dismiss, allowDismiss = { !busy }) {
        Text(stringResource(R.string.restore_preview_note))
        StorageLine(R.string.restore_items, stringResource(R.string.restore_count, preview.itemCount))
        StorageLine(R.string.restore_collections, stringResource(R.string.restore_count, preview.collectionCount))
        StorageLine(R.string.restore_duplicate_items, stringResource(R.string.restore_count, preview.duplicateItemCount))
        if (preview.duplicateItemCount > 0) {
            StorageLine(R.string.restore_items_identical, stringResource(R.string.restore_count, preview.itemCollisions.identical))
            StorageLine(R.string.restore_original_conflicts, stringResource(R.string.restore_count, preview.itemCollisions.originalChanged))
            StorageLine(R.string.restore_metadata_conflicts, stringResource(R.string.restore_count, preview.itemCollisions.metadataChanged))
            StorageLine(R.string.restore_items_restricted, stringResource(R.string.restore_count, preview.itemCollisions.restricted))
            Text(stringResource(R.string.restore_collision_note), style = MaterialTheme.typography.bodySmall)
        }
        StorageLine(R.string.restore_duplicate_collections, stringResource(R.string.restore_count, preview.duplicateCollectionCount))
        StorageLine(R.string.restore_content_size, Formatter.formatFileSize(context, preview.contentBytes))
        StorageLine(R.string.storage_originals, Formatter.formatFileSize(context, preview.assetBytes))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnfoldButton(enabled = !busy, onClick = confirm) { Text(stringResource(R.string.restore)) }
            EnfoldTextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun StorageLine(label: Int, value: String) {
    // Let large text wrap instead of forcing labels and values into a single line.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
