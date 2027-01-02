package com.enfold.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.SettingsListGroup

@Composable
internal fun BackupAndExportContent(
    model: CaptureModel,
    busy: Boolean,
    exportEncrypted: () -> Unit,
    exportPlain: () -> Unit,
    importBackup: () -> Unit,
) {
    SettingsSection(R.string.backup_settings_library_copy, R.drawable.ic_settings_disk) {
        SettingsListGroup(2) { index, shape ->
            if (index == 0) SettingsDetailRow(stringResource(R.string.export_encrypted), R.drawable.ic_settings_lock,
                emphasized = true, enabled = !busy, shape = shape, onClick = exportEncrypted)
            else SettingsDetailRow(stringResource(R.string.backup_plain_zip), R.drawable.ic_export_items,
                detail = stringResource(R.string.settings_plain_note), enabled = !busy, shape = shape, onClick = exportPlain)
        }
    }
    SettingsSection(R.string.restore, R.drawable.ic_restore) {
        SettingsDetailRow(stringResource(R.string.import_zip), R.drawable.ic_restore,
            detail = stringResource(R.string.settings_restore_note), enabled = !busy, onClick = importBackup)
    }
    SettingsSection(R.string.backup_settings_files, R.drawable.ic_editorial_document) {
        val formats = listOf(
            Triple(Readable.Markdown, R.string.backup_settings_markdown, R.drawable.ic_editorial_document),
            Triple(Readable.Originals, R.string.backup_settings_originals, R.drawable.ic_settings_layers),
        )
        SettingsListGroup(formats.size) { index, shape ->
            val (format, label, icon) = formats[index]
            key(format) {
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) {
                    if (it != null) model.readable(it, format)
                }
                SettingsDetailRow(stringResource(label), icon, enabled = !busy, shape = shape, onClick = {
                        model.flushDetailEdits()
                        picker.launch("Enfold-${format.name}.${format.suffix}")
                    })
            }
        }
    }
}
