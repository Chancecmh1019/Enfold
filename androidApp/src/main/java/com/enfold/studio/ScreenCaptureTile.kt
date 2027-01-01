package com.enfold.studio

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.enfold.studio.design.EnfoldOutlinedButton

class ScreenCaptureTile : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        val launch = Runnable {
            val intent = Intent(this, ScreenCaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 741, intent, PendingIntent.FLAG_IMMUTABLE))
            } else startActivityAndCollapse(intent)
        }
        if (isLocked) unlockAndRun(launch) else launch.run()
    }
}

/** Always offer the tile. Only advertise an OEM binding as a choice the phone exposes. */
@Composable
internal fun ScreenLaunchControls() {
    val context = LocalContext.current
    val launcher = remember(context) { ComponentName(context.packageName, "${context.packageName}.ScreenCaptureShortcut") }
    val manager = context.packageManager
    var listed by remember(launcher) { mutableStateOf(manager.getComponentEnabledSetting(launcher) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED) }
    var tileState by remember { mutableStateOf<Int?>(null) }
    val label = stringResource(R.string.screen_capture_label)
    Text(label, style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.screen_capture_setup), style = MaterialTheme.typography.bodySmall)
    if (Build.VERSION.SDK_INT >= 33) {
        EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            val status = context.getSystemService(StatusBarManager::class.java)
            try {
                status?.requestAddTileService(ComponentName(context, ScreenCaptureTile::class.java),
                    label, Icon.createWithResource(context, R.drawable.ic_capture_tile),
                    ContextCompat.getMainExecutor(context)) { code ->
                    tileState = if (code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                        code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                        R.string.screen_capture_tile_added else R.string.screen_capture_tile_manual
                } ?: run { tileState = R.string.screen_capture_tile_manual }
            } catch (_: Exception) {
                tileState = R.string.screen_capture_tile_manual
            }
        }) { Text(stringResource(R.string.screen_capture_add_tile)) }
    }
    (tileState ?: R.string.screen_capture_tile_manual.takeIf { Build.VERSION.SDK_INT < 33 })?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.screen_capture_shortcut_setting),
            Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Switch(listed, onCheckedChange = { enabled ->
            try {
                manager.setComponentEnabledSetting(launcher, if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                listed = enabled
            } catch (_: Exception) {
                tileState = R.string.screen_capture_tile_manual
            }
        })
    }
    val maker = Build.MANUFACTURER.lowercase()
    val instructions = when {
        maker == "google" -> R.string.screen_capture_pixel
        maker == "samsung" -> R.string.screen_capture_samsung
        "nothing" in maker || maker == "cmf" -> R.string.screen_capture_nothing
        else -> R.string.screen_capture_brand_fallback
    }
    Text(stringResource(instructions), style = MaterialTheme.typography.bodySmall)
}
