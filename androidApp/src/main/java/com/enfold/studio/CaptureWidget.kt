package com.enfold.studio

import android.app.LocaleManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.util.SizeF
import android.widget.RemoteViews
import java.util.concurrent.atomic.AtomicReference

internal const val ACTION_CHOOSE_CAPTURE_PHOTO = "com.enfold.studio.action.CHOOSE_CAPTURE_PHOTO"
internal const val ACTION_CHOOSE_CAPTURE_FILE = "com.enfold.studio.action.CHOOSE_CAPTURE_FILE"

internal enum class CaptureWidgetSize(val layout: Int, val widthDp: Int, val heightDp: Int) {
    Small(R.layout.capture_widget, 118, 60),
    Medium(R.layout.capture_widget_medium, 236, 60),
    Large(R.layout.capture_widget_large, 236, 120);

    // A launcher row can be taller than the nominal 2-row picker minimum.
    // A compact or wide preset needs more space before switching to a grid.
    fun minHeightFrom(preset: CaptureWidgetSize): Int =
        if (this == Large && preset != Large) 160 else heightDp

    companion object {
        fun bestFit(width: Int, height: Int, fallback: CaptureWidgetSize): CaptureWidgetSize =
            if (width <= 0 || height <= 0) fallback
            else entries.lastOrNull { width >= it.widthDp && height >= it.minHeightFrom(fallback) } ?: Small
    }
}

open class CaptureWidget : AppWidgetProvider() {
    internal open val size = CaptureWidgetSize.Small

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateInstances(context, manager, appWidgetIds, size)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        // Android 12+ already picks a fitting RemoteViews from the installed mapping.
        if (Build.VERSION.SDK_INT < 31) {
            manager.updateAppWidget(appWidgetId, legacySizedViews(context, newOptions, size))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, javaClass)
            onUpdate(context, manager, manager.getAppWidgetIds(provider))
            updateCapturePreviewsForLocale(context, manager)
        }
    }
}

class CaptureWidgetMedium : CaptureWidget() {
    internal override val size = CaptureWidgetSize.Medium
}

class CaptureWidgetLarge : CaptureWidget() {
    internal override val size = CaptureWidgetSize.Large
}

internal fun captureWidgetPinSupported(context: Context): Boolean =
    context.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true

internal fun requestCaptureWidgetPin(context: Context, size: CaptureWidgetSize = CaptureWidgetSize.Small): Boolean {
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    val provider = captureWidgetComponent(context, size)
    updateCapturePreviewsForLocale(context, manager)
    val preview = Bundle().apply {
        putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, captureViews(context, size, interactive = false))
    }
    return try {
        manager.requestPinAppWidget(provider, preview, null)
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private fun updateInstances(
    context: Context,
    manager: AppWidgetManager,
    ids: IntArray,
    fallback: CaptureWidgetSize,
) {
    if (ids.isEmpty()) return
    if (Build.VERSION.SDK_INT >= 31) {
        val layouts = CaptureWidgetSize.entries.associate { size ->
            SizeF(size.widthDp.toFloat(), size.minHeightFrom(fallback).toFloat()) to captureViews(context, size)
        }
        manager.updateAppWidget(ids, RemoteViews(layouts))
    } else {
        for (id in ids) {
            manager.updateAppWidget(id, legacySizedViews(context, manager.getAppWidgetOptions(id), fallback))
        }
    }
}

private fun legacySizedViews(context: Context, options: Bundle, fallback: CaptureWidgetSize): RemoteViews {
    val landscape = CaptureWidgetSize.bestFit(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
        fallback,
    )
    val portrait = CaptureWidgetSize.bestFit(
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
        fallback,
    )
    return if (landscape == portrait) captureViews(context, portrait)
    else RemoteViews(captureViews(context, landscape), captureViews(context, portrait))
}

private fun widgetLanguage(context: Context): java.util.Locale {
    val system = if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java)?.systemLocales
    } else null
    val locales = system ?: Resources.getSystem().configuration.locales
    return EnfoldLanguage.effective(EnfoldLanguage.System, List(locales.size()) { locales[it] })
}

private fun captureViews(context: Context, size: CaptureWidgetSize, interactive: Boolean = true) =
    RemoteViews(context.packageName, size.layout).apply {
        // The launcher is a system surface, not part of the app's locale override.
        val config = Configuration().apply { setLocales(LocaleList(widgetLanguage(context))) }
        val labels = context.createConfigurationContext(config)
        fun action(view: Int, title: Int, label: Int, description: Int, route: String, request: Int) {
            setTextViewText(title, labels.getText(label))
            setContentDescription(view, labels.getText(description))
            if (interactive) setOnClickPendingIntent(view, captureAction(context, route, request))
        }
        action(R.id.widget_new_text, R.id.widget_new_text_label,
            R.string.widget_text_short, R.string.shortcut_new_text, ACTION_TEXT_CAPTURE, 1)
        action(R.id.widget_new_photo, R.id.widget_new_photo_label,
            R.string.widget_camera_short, R.string.take_photo, ACTION_PHOTO_CAPTURE, 2)
        if (size != CaptureWidgetSize.Small) {
            action(R.id.widget_choose_photos, R.id.widget_choose_photos_label,
                R.string.widget_photos_short, R.string.capture_photo, ACTION_CHOOSE_CAPTURE_PHOTO, 3)
            action(R.id.widget_choose_files, R.id.widget_choose_files_label,
                R.string.widget_files_short, R.string.capture_file, ACTION_CHOOSE_CAPTURE_FILE, 4)
        }
    }

private fun captureAction(context: Context, route: String, requestCode: Int): PendingIntent =
    PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .setAction(route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )


private fun captureWidgetComponent(context: Context, size: CaptureWidgetSize): ComponentName =
    ComponentName(context, when (size) {
        CaptureWidgetSize.Small -> CaptureWidget::class.java
        CaptureWidgetSize.Medium -> CaptureWidgetMedium::class.java
        CaptureWidgetSize.Large -> CaptureWidgetLarge::class.java
    })

private val renderedLanguage = AtomicReference<String?>(null)

@Synchronized
private fun updateCapturePreviewsForLocale(context: Context, manager: AppWidgetManager) {
    if (Build.VERSION.SDK_INT < 35) return
    val language = "connected-v3:" + widgetLanguage(context).toLanguageTag()
    val prefs = context.getSharedPreferences("capture-widget-preview", Context.MODE_PRIVATE)
    val category = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
    for (size in CaptureWidgetSize.entries) {
        val cacheKey = "published-${size.name}"
        if (prefs.getString(cacheKey, null) == language) continue
        val provider = captureWidgetComponent(context, size)
        // Remove any old snapshot, so an unavailable or rate-limited host can use the XML preview.
        try {
            manager.removeWidgetPreview(provider, category)
            if (manager.setWidgetPreview(provider, category, captureViews(context, size, interactive = false))) {
                prefs.edit().putString(cacheKey, language).apply()
            }
        } catch (_: IllegalArgumentException) {
        } catch (_: SecurityException) {
        } catch (_: IllegalStateException) {
        }
    }
}

internal fun refreshCaptureWidgetLanguage(context: Context) {
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
    renderedLanguage.set(widgetLanguage(context).toLanguageTag())
    for (size in CaptureWidgetSize.entries) {
        val ids = manager.getAppWidgetIds(captureWidgetComponent(context, size))
        updateInstances(context, manager, ids, size)
    }
    updateCapturePreviewsForLocale(context, manager)
}

internal fun refreshCaptureWidgetsIfNeeded(context: Context) {
    val currentLanguage = widgetLanguage(context).toLanguageTag()
    if (renderedLanguage.get() != currentLanguage) refreshCaptureWidgetLanguage(context)
}
