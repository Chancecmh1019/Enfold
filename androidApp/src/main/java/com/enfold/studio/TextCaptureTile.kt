package com.enfold.studio

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

internal const val ACTION_TEXT_CAPTURE = "com.enfold.studio.action.TEXT_CAPTURE"

class TextCaptureTile : TileService() {
    override fun onClick() {
        super.onClick()
        val open = Runnable {
            val intent = Intent(this, MainActivity::class.java)
                .setAction(ACTION_TEXT_CAPTURE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                launchBeforeAndroid14(intent)
            }
        }
        if (isLocked) unlockAndRun(open) else open.run()
    }

    // The PendingIntent overload does not exist on API 26–33.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchBeforeAndroid14(intent: Intent) {
        check(Build.VERSION.SDK_INT < 34)
        startActivityAndCollapse(intent)
    }
}
