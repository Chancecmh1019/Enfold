package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.SettingsDetailRow
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

@Composable
internal fun CaptureShortcutsSettings(model: CaptureModel) {
    val context = LocalContext.current
    val tileLabel = stringResource(R.string.tile_capture_text)
    var tileResult by rememberSaveable { mutableStateOf<Int?>(null) }
    SettingsSection(R.string.capture_shortcuts_widgets, R.drawable.ic_settings_widget) {
        Text(stringResource(R.string.capture_shortcuts_widgets_privacy), style = MaterialTheme.typography.bodyMedium)
        if (captureWidgetPinSupported(context)) {
            val choices = listOf(
                CaptureWidgetSize.Small to R.string.capture_shortcuts_small,
                CaptureWidgetSize.Medium to R.string.capture_shortcuts_medium,
                CaptureWidgetSize.Large to R.string.capture_shortcuts_large,
            )
            Column(verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
                choices.forEachIndexed { index, (size, label) ->
                    SettingsDetailRow(stringResource(label), R.drawable.ic_settings_widget,
                        shape = Editorial.rowShape(index, choices.lastIndex), onClick = {
                            if (!requestCaptureWidgetPin(context, size)) model.platformFailure(R.string.widget_pin_unavailable)
                        })
                }
            }
        }
        Text(stringResource(R.string.settings_widgets_picker), style = MaterialTheme.typography.bodySmall)
    }
    SettingsSection(R.string.capture_shortcuts_tile, R.drawable.ic_capture_tile) {
        Text(stringResource(R.string.settings_tile_note), style = MaterialTheme.typography.bodyMedium)
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = context.getSystemService(StatusBarManager::class.java)
            if (manager != null) SettingsDetailRow(stringResource(R.string.capture_shortcuts_add_tile),
                R.drawable.ic_capture_tile, onClick = {
                tileResult = null
                try {
                    manager.requestAddTileService(ComponentName(context, TextCaptureTile::class.java),
                        tileLabel, Icon.createWithResource(context, R.drawable.ic_capture_tile), context.mainExecutor) {
                        tileResult = when (it) {
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.capture_shortcuts_tile_added
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.capture_shortcuts_tile_existing
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> R.string.capture_shortcuts_tile_not_added
                            else -> R.string.capture_shortcuts_tile_unavailable
                        }
                    }
                } catch (_: SecurityException) {
                    tileResult = R.string.capture_shortcuts_tile_unavailable
                } catch (_: IllegalArgumentException) {
                    tileResult = R.string.capture_shortcuts_tile_unavailable
                }
            })
        }
        tileResult?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    }
    SettingsSection(R.string.capture_shortcuts_launcher, R.drawable.ic_wall_add) {
        Text(stringResource(R.string.settings_launcher_note), style = MaterialTheme.typography.bodyMedium)
    }
}
