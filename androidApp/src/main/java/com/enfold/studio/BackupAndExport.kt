package com.enfold.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldFilledTonalButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.SettingsContentCard

@Composable
internal fun BackupAndExportContent(
    model: CaptureModel,
    busy: Boolean,
    exportEncrypted: () -> Unit,
    exportPlain: () -> Unit,
    importBackup: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
        SettingsContentCard(R.string.backup_export_group, R.drawable.ic_export_items) {
            EnfoldButton(onClick = exportEncrypted, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.export_encrypted))
            }
            Text(stringResource(R.string.backup_plain_warning), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            EnfoldOutlinedButton(onClick = exportPlain, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.backup_plain_zip))
            }
        }
        SettingsContentCard(R.string.backup_restore_group, R.drawable.ic_restore) {
            Text(stringResource(R.string.backup_import_hint), style = MaterialTheme.typography.bodyMedium)
            EnfoldFilledTonalButton(onClick = importBackup, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.import_zip))
            }
        }
        SettingsContentCard(R.string.backup_other_formats, R.drawable.ic_editorial_document) {
            Text(stringResource(R.string.read_hint), style = MaterialTheme.typography.bodyMedium)
            listOf(Readable.Markdown, Readable.Csv, Readable.Evidence, Readable.Originals).forEach { format ->
                key(format) {
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) {
                        if (it != null) model.readable(it, format)
                    }
                    EnfoldOutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        model.flushDetailEdits()
                        picker.launch("Enfold-${format.name}.${format.suffix}")
                    }) { Text(stringResource(format.label)) }
                }
            }
        }
    }
}
