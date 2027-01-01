package com.enfold.studio

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldOutlinedButton

@Composable
internal fun CaptureShortcutsSettings(model: CaptureModel) {
    val context = LocalContext.current
    val tileLabel = stringResource(R.string.tile_capture_text)
    var tileResult by rememberSaveable { mutableStateOf<Int?>(null) }
    SettingsSection(R.string.capture_shortcuts_widgets) {
        Text(stringResource(R.string.capture_shortcuts_widgets_privacy), style = MaterialTheme.typography.bodyMedium)
        if (captureWidgetPinSupported(context)) {
            val choices = listOf(
                CaptureWidgetSize.Small to R.string.capture_shortcuts_small,
                CaptureWidgetSize.Medium to R.string.capture_shortcuts_medium,
                CaptureWidgetSize.Large to R.string.capture_shortcuts_large,
            )
            for ((size, label) in choices) {
                EnfoldOutlinedButton(onClick = {
                    if (!requestCaptureWidgetPin(context, size)) model.platformFailure(R.string.widget_pin_unavailable)
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
            }
        }
        Text(stringResource(R.string.capture_shortcuts_widget_picker), style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
    SettingsSection(R.string.capture_shortcuts_tile) {
        Text(stringResource(R.string.release_tile_help), style = MaterialTheme.typography.bodyMedium)
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = context.getSystemService(StatusBarManager::class.java)
            if (manager != null) EnfoldOutlinedButton(onClick = {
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
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.capture_shortcuts_add_tile)) }
        }
        tileResult?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    }
    HorizontalDivider()
    SettingsSection(R.string.capture_shortcuts_launcher) {
        Text(stringResource(R.string.capture_shortcuts_launcher_help), style = MaterialTheme.typography.bodyMedium)
    }
}
