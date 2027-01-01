package com.enfold.studio

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

internal object EnfoldAppLanguages {
    private const val PREFS = "app-interface-language"
    private const val KEY = "language"
    private const val MIGRATED = "native-language-migrated"

    fun selected(context: Context): EnfoldLanguage {
        if (Build.VERSION.SDK_INT >= 33) {
            val active = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            return EnfoldLanguage.fromTag(active?.takeUnless { it.isEmpty }?.get(0)?.toLanguageTag())
        }
        return EnfoldLanguage.fromTag(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
    }

    fun effective(context: Context): Locale {
        val configured = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java)?.systemLocales ?: context.resources.configuration.locales
        } else context.resources.configuration.locales
        return EnfoldLanguage.effective(selected(context), List(configured.size()) { index -> configured[index] })
    }

    fun wrap(base: Context): Context {
        val desired = effective(base)
        val current = base.resources.configuration.locales[0]
        if (current == desired) return base
        // Leave all fields except locales unset so normal rotation, contrast and font-scale changes still apply.
        val overrides = Configuration().apply { setLocales(LocaleList(desired)) }
        return base.createConfigurationContext(overrides)
    }

    fun change(activity: Activity, language: EnfoldLanguage): Boolean {
        if (selected(activity) == language) return true
        return try {
            if (Build.VERSION.SDK_INT >= 33) {
                val manager = activity.getSystemService(LocaleManager::class.java) ?: return false
                manager.applicationLocales = LocaleList.forLanguageTags(language.tag.orEmpty())
                true
            } else {
                val saved = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY, language.tag).commit()
                if (saved) activity.recreate()
                saved
            }
        } catch (_: RuntimeException) {
            false
        }
    }

    /** Keep an explicit selection made on API 26–32 when the device upgrades to native app languages. */
    fun migrateNativePreference(activity: Activity) {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATED, false)) return
        val older = EnfoldLanguage.fromTag(prefs.getString(KEY, null))
        if (selected(activity) != EnfoldLanguage.System || older == EnfoldLanguage.System) {
            prefs.edit().putBoolean(MIGRATED, true).apply()
            return
        }
        if (change(activity, older)) prefs.edit().putBoolean(MIGRATED, true).apply()
    }
}
