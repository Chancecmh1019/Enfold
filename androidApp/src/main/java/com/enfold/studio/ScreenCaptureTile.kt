package com.enfold.studio

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.SettingsChoice
import com.enfold.studio.design.SettingsChoiceRow

class ScreenCaptureTile : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        if (shortcutEnabled(this)) return
        val launch = Runnable {
            val intent = Intent(this, ScreenCaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 741, intent, PendingIntent.FLAG_IMMUTABLE))
            } else startActivityAndCollapse(intent)
        }
        if (isLocked) unlockAndRun(launch) else launch.run()
    }
}

private fun shortcutComponent(context: Context) =
    ComponentName(context.packageName, "${context.packageName}.ScreenCaptureShortcut")

private fun shortcutEnabled(context: Context): Boolean = context.packageManager
    .getComponentEnabledSetting(shortcutComponent(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

private fun setScreenEntry(context: Context, shortcut: Boolean) {
    val manager = context.packageManager
    val alias = shortcutComponent(context)
    val tile = ComponentName(context, ScreenCaptureTile::class.java)
    val on = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    val off = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    val flags = PackageManager.DONT_KILL_APP
    if (Build.VERSION.SDK_INT >= 33) {
        manager.setComponentEnabledSettings(listOf(
            PackageManager.ComponentEnabledSetting(alias, if (shortcut) on else off, flags),
            PackageManager.ComponentEnabledSetting(tile, if (shortcut) off else on, flags),
        ))
    } else {
        val outgoing = if (shortcut) tile else alias
        val incoming = if (shortcut) alias else tile
        val previous = manager.getComponentEnabledSetting(outgoing)
        manager.setComponentEnabledSetting(outgoing, off, flags)
        try {
            manager.setComponentEnabledSetting(incoming, on, flags)
        } catch (failure: RuntimeException) {
            manager.setComponentEnabledSetting(outgoing, previous, flags)
            throw failure
        }
    }
}

/** Do not interpret a device brand as proof that a hardware key is already configured. */
@Composable
internal fun ScreenLaunchControls(showTitle: Boolean = true, compactChoices: Boolean = false) {
    val context = LocalContext.current
    val maker = Build.MANUFACTURER.lowercase()
    val instructions = when {
        maker == "google" -> R.string.screen_capture_pixel
        maker == "samsung" -> R.string.screen_capture_samsung
        "asus" in maker -> R.string.screen_capture_asus
        maker == "htc" -> R.string.screen_capture_htc
        "motorola" in maker -> R.string.screen_capture_motorola
        "realme" in maker -> R.string.screen_capture_realme
        (maker.contains("hmd") || maker.contains("nokia")) && Build.MODEL.contains("XR21", ignoreCase = true) ->
            R.string.screen_capture_xr21
        else -> null
    }
    var useHardware by remember(context) { mutableStateOf(shortcutEnabled(context)) }
    var feedback by remember { mutableStateOf<Int?>(null) }
    var needsCheck by remember { mutableStateOf(false) }
    fun choose(hardware: Boolean) {
        if (hardware == useHardware) return
        try {
            setScreenEntry(context, hardware)
            useHardware = hardware
            feedback = null
        } catch (_: RuntimeException) {
            feedback = R.string.screen_capture_entry_error
        }
    }
    val label = stringResource(R.string.screen_capture_label)
    if (showTitle) Text(label, style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.screen_capture_setup), style = MaterialTheme.typography.bodySmall)
    if (instructions != null || useHardware) {
        if (compactChoices) {
            val tile = SettingsChoice(false, stringResource(R.string.screen_capture_tile_choice))
            val hardware = SettingsChoice(true, stringResource(R.string.screen_capture_shortcut_setting))
            SettingsChoiceRow(R.string.settings_capture_entry, R.drawable.ic_capture_tile,
                if (useHardware) hardware else tile, if (instructions != null) listOf(tile, hardware) else listOf(tile)) {
                if (it) needsCheck = true else choose(false)
            }
        } else Column(Modifier.fillMaxWidth().selectableGroup()) {
            ScreenEntryOption(R.string.screen_capture_tile_choice, !useHardware) { choose(false) }
            if (instructions != null) {
                ScreenEntryOption(R.string.screen_capture_shortcut_setting, useHardware) { if (!useHardware) needsCheck = true }
            }
        }
    }
    if (useHardware) {
        Text(stringResource(instructions ?: R.string.screen_capture_brand_fallback),
            style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.screen_capture_shortcut_single), style = MaterialTheme.typography.bodySmall)
    } else {
        if (Build.VERSION.SDK_INT >= 33) {
            EnfoldOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                val status = context.getSystemService(StatusBarManager::class.java)
                try {
                    status?.requestAddTileService(ComponentName(context, ScreenCaptureTile::class.java),
                        label, Icon.createWithResource(context, R.drawable.ic_capture_tile),
                        ContextCompat.getMainExecutor(context)) { code ->
                        feedback = if (code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                            code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                            R.string.screen_capture_tile_added else R.string.screen_capture_tile_manual
                    } ?: run { feedback = R.string.screen_capture_tile_manual }
                } catch (_: RuntimeException) {
                    feedback = R.string.screen_capture_tile_manual
                }
            }) { Text(stringResource(R.string.screen_capture_add_tile)) }
        }
        if (feedback == null && Build.VERSION.SDK_INT < 33) {
            Text(stringResource(R.string.screen_capture_tile_manual), style = MaterialTheme.typography.bodySmall)
        }
        if ("nothing" in maker || maker == "cmf") {
            Text(stringResource(R.string.screen_capture_nothing), style = MaterialTheme.typography.bodySmall)
        }
    }
    feedback?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    Text(stringResource(R.string.screen_capture_system_keys), style = MaterialTheme.typography.bodySmall)
    if (needsCheck) {
        AlertDialog(onDismissRequest = { needsCheck = false },
            title = { Text(stringResource(R.string.screen_capture_verify_key_title)) },
            text = {
                Column {
                    instructions?.let { Text(stringResource(it), Modifier.padding(bottom = 12.dp)) }
                    Text(stringResource(R.string.screen_capture_verify_key_body))
                }
            },
            confirmButton = {
                EnfoldTextButton(onClick = { needsCheck = false; choose(true) }) {
                    Text(stringResource(R.string.screen_capture_verify_key_confirm))
                }
            },
            dismissButton = {
                EnfoldTextButton(onClick = { needsCheck = false }) { Text(stringResource(R.string.cancel)) }
            })
    }
}

@Composable
private fun ScreenEntryOption(label: Int, selected: Boolean, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = choose)
        .heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Text(stringResource(label), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
