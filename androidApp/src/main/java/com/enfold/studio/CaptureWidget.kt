package com.enfold.studio

import android.app.LocaleManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews

class CaptureWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isNotEmpty()) manager.updateAppWidget(appWidgetIds, captureViews(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            val manager = AppWidgetManager.getInstance(context)
            onUpdate(context, manager, manager.getAppWidgetIds(captureWidgetComponent(context)))
        }
    }
}

internal fun captureWidgetPinSupported(context: Context): Boolean =
    context.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true

internal fun requestCaptureWidgetPin(context: Context): Boolean {
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return try {
        manager.requestPinAppWidget(captureWidgetComponent(context), null, null)
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private fun captureWidgetComponent(context: Context) = ComponentName(context, CaptureWidget::class.java)

private fun captureViews(context: Context) = RemoteViews(context.packageName, R.layout.capture_widget).apply {
    val labels = context.widgetStrings()
    setTextViewText(R.id.widget_new_text, labels.getText(R.string.shortcut_new_text))
    setTextViewText(R.id.widget_new_photo, labels.getText(R.string.take_photo))
    setOnClickPendingIntent(R.id.widget_new_text, captureAction(context, ACTION_TEXT_CAPTURE, 1))
    setOnClickPendingIntent(R.id.widget_new_photo, captureAction(context, ACTION_PHOTO_CAPTURE, 2))
}

private fun captureAction(context: Context, captureAction: String, requestCode: Int): PendingIntent =
    PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .setAction(captureAction)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

private fun Context.widgetStrings(): Context {
    if (Build.VERSION.SDK_INT < 33) return this
    val locales = getSystemService(LocaleManager::class.java)?.applicationLocales ?: return this
    if (locales.isEmpty) return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(locales) })
}
