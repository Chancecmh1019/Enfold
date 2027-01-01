package com.enfold.studio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import java.util.concurrent.atomic.AtomicReference

internal const val ACTION_CHOOSE_CAPTURE_PHOTO = "com.enfold.studio.action.CHOOSE_CAPTURE_PHOTO"
internal const val ACTION_CHOOSE_CAPTURE_FILE = "com.enfold.studio.action.CHOOSE_CAPTURE_FILE"

internal enum class CaptureWidgetSize(val layout: Int) {
    Small(R.layout.capture_widget), Medium(R.layout.capture_widget_medium), Large(R.layout.capture_widget_large),
}

open class CaptureWidget : AppWidgetProvider() {
    internal open val size = CaptureWidgetSize.Small

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isNotEmpty()) manager.updateAppWidget(appWidgetIds, captureViews(context, size))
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
    updateCapturePreview(context, manager, provider, size)
    return try {
        manager.requestPinAppWidget(provider, null, null)
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private fun updateCapturePreview(
    context: Context, manager: AppWidgetManager, provider: ComponentName, size: CaptureWidgetSize,
) {
    if (Build.VERSION.SDK_INT >= 35) {
        // Launcher may rate limit updates. The identical XML preview remains available.
        try {
            manager.setWidgetPreview(provider, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                captureViews(context, size, interactive = false))
        } catch (_: IllegalArgumentException) {
        } catch (_: SecurityException) {
        } catch (_: IllegalStateException) {
        }
    }
}

private fun captureViews(context: Context, size: CaptureWidgetSize, interactive: Boolean = true) =
    RemoteViews(context.packageName, size.layout).apply {
        val labels = EnfoldAppLanguages.wrap(context)
        fun action(view: Int, label: Int, description: Int, route: String, request: Int) {
            setTextViewText(view, labels.getText(label))
            setContentDescription(view, labels.getText(description))
            if (interactive) setOnClickPendingIntent(view, captureAction(context, route, request))
        }
        action(R.id.widget_new_text, R.string.widget_text_short, R.string.shortcut_new_text, ACTION_TEXT_CAPTURE, 1)
        action(R.id.widget_new_photo, R.string.widget_camera_short, R.string.take_photo, ACTION_PHOTO_CAPTURE, 2)
        if (size != CaptureWidgetSize.Small) {
            action(R.id.widget_choose_photos, R.string.widget_photos_short, R.string.capture_photo, ACTION_CHOOSE_CAPTURE_PHOTO, 3)
            action(R.id.widget_choose_files, R.string.widget_files_short, R.string.capture_file, ACTION_CHOOSE_CAPTURE_FILE, 4)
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

private val previewLanguage = AtomicReference<String?>(null)
private val renderedLanguage = AtomicReference<String?>(null)

private fun updateCapturePreviewsForLocale(context: Context, manager: AppWidgetManager) {
    if (Build.VERSION.SDK_INT < 35) return
    val language = EnfoldAppLanguages.effective(context).toLanguageTag()
    if (previewLanguage.getAndSet(language) == language) return
    for (size in CaptureWidgetSize.entries) {
        updateCapturePreview(context, manager, captureWidgetComponent(context, size), size)
    }
}

internal fun refreshCaptureWidgetLanguage(context: Context) {
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
    renderedLanguage.set(EnfoldAppLanguages.effective(context).toLanguageTag())
    for (size in CaptureWidgetSize.entries) {
        val ids = manager.getAppWidgetIds(captureWidgetComponent(context, size))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, captureViews(context, size))
    }
    updateCapturePreviewsForLocale(context, manager)
}

internal fun refreshCaptureWidgetsIfNeeded(context: Context) {
    val currentLanguage = EnfoldAppLanguages.effective(context).toLanguageTag()
    if (renderedLanguage.get() != currentLanguage) refreshCaptureWidgetLanguage(context)
}
