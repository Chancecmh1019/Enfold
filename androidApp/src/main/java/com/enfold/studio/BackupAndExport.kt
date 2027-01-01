package com.enfold.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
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
import com.enfold.studio.design.EnfoldTextButton

@Composable
internal fun BackupAndExportContent(
    model: CaptureModel,
    busy: Boolean,
    exportEncrypted: () -> Unit,
    exportPlain: () -> Unit,
    importBackup: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
        SettingsSection(R.string.backup_settings_library_copy) {
            Text(stringResource(R.string.backup_settings_library_help),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            EnfoldButton(onClick = exportEncrypted, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.export_encrypted))
            }
            EnfoldFilledTonalButton(onClick = importBackup, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.import_zip))
            }
            EnfoldTextButton(onClick = exportPlain, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.backup_plain_zip))
            }
            Text(stringResource(R.string.backup_plain_warning), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
        SettingsSection(R.string.backup_settings_files) {
            Text(stringResource(R.string.backup_settings_files_help),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            listOf(
                Readable.Markdown to R.string.backup_settings_markdown,
                Readable.Originals to R.string.backup_settings_originals,
            ).forEach { (format, label) ->
                key(format) {
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) {
                        if (it != null) model.readable(it, format)
                    }
                    EnfoldOutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        model.flushDetailEdits()
                        picker.launch("Enfold-${format.name}.${format.suffix}")
                    }) { Text(stringResource(label)) }
                }
            }
        }
    }
}
