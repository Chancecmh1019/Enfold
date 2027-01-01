package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.enfold.studio.design.Editorial
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.SettingsDetailRow

@Composable
internal fun BackupAndExportContent(
    model: CaptureModel,
    busy: Boolean,
    exportEncrypted: () -> Unit,
    exportPlain: () -> Unit,
    importBackup: () -> Unit,
) {
    SettingsSection(R.string.backup_settings_library_copy, R.drawable.ic_settings_disk) {
        Column(verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
            SettingsDetailRow(stringResource(R.string.export_encrypted), R.drawable.ic_settings_lock,
                emphasized = true, enabled = !busy, shape = Editorial.rowShape(0, 1), onClick = exportEncrypted)
            SettingsDetailRow(stringResource(R.string.backup_plain_zip), R.drawable.ic_export_items,
                detail = stringResource(R.string.settings_plain_note), enabled = !busy,
                shape = Editorial.rowShape(1, 1), onClick = exportPlain)
        }
    }
    SettingsSection(R.string.restore, R.drawable.ic_restore) {
        SettingsDetailRow(stringResource(R.string.import_zip), R.drawable.ic_restore,
            detail = stringResource(R.string.settings_restore_note), enabled = !busy, onClick = importBackup)
    }
    SettingsSection(R.string.backup_settings_files, R.drawable.ic_editorial_document) {
        listOf(
            Triple(Readable.Markdown, R.string.backup_settings_markdown, R.drawable.ic_editorial_document),
            Triple(Readable.Originals, R.string.backup_settings_originals, R.drawable.ic_settings_layers),
        ).forEach { (format, label, icon) ->
            key(format) {
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) {
                    if (it != null) model.readable(it, format)
                }
                SettingsDetailRow(stringResource(label), icon, enabled = !busy, onClick = {
                        model.flushDetailEdits()
                        picker.launch("Enfold-${format.name}.${format.suffix}")
                    })
            }
        }
    }
}
