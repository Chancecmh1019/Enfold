package com.enfold.studio

import com.enfold.studio.design.SettingsGlyph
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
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
                StorageUsageRow(R.string.storage_originals, R.drawable.ic_photo, Formatter.formatFileSize(context, stats.originals))
                StorageUsageRow(R.string.storage_database, R.drawable.ic_editorial_document, Formatter.formatFileSize(context, stats.database))
                Text(stringResource(R.string.settings_storage_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsSection(R.string.storage_other_space, R.drawable.ic_settings_layers) {
                StorageUsageRow(R.string.storage_temporary, R.drawable.ic_reminder_clock, Formatter.formatFileSize(context, stats.temporary))
                if (stats.modelCache > 0) StorageUsageRow(R.string.storage_models, R.drawable.ic_settings_chip, Formatter.formatFileSize(context, stats.modelCache))
                StorageUsageRow(R.string.storage_free, R.drawable.ic_settings_disk, Formatter.formatFileSize(context, stats.available))
            }
        }
        result == null -> Text(stringResource(R.string.storage_calculating))
        else -> Text(stringResource(R.string.storage_unavailable))
    }
}

@Composable
private fun StorageUsageRow(label: Int, icon: Int, value: String) {
    val title = stringResource(label)
    val valueStyle = MaterialTheme.typography.labelLarge
    if (LocalDensity.current.fontScale >= 1.6f) {
        SettingsDetailRow(title, icon, detail = value)
    } else Row(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.medium),
        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium), verticalAlignment = Alignment.CenterVertically) {
        SettingsGlyph(icon)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = valueStyle, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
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
