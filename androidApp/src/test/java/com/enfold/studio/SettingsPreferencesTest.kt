package com.enfold.studio

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class SettingsPreferencesTest {
    @Test fun defaultsPreserveSystemAppearanceAndAllowScreenshots() {
        val preferences = EnfoldPreferences.decode(mapOf("intro_seen" to true))
        assertEquals(EnfoldThemeMode.System, preferences.theme)
        assertTrue(preferences.dynamic)
        assertTrue(preferences.glass)
        assertFalse(preferences.secure)
        assertFalse(preferences.theme.isDark(false))
        assertTrue(preferences.theme.isDark(true))
        assertFalse(preferences.deviceColorsEnabled(30))
        assertTrue(preferences.deviceColorsEnabled(31))
        assertFalse(preferences.glassAllowed(30))
    }

    @Test fun previousExplicitValuesArePreservedAndInvalidThemeFallsBack() {
        val preferences = EnfoldPreferences.decode(mapOf(
            "theme_mode" to "invalid", "dynamic_color" to false,
            "adaptive_glass" to false, "secure_screen" to true,
        ))
        assertEquals(EnfoldThemeMode.System, preferences.theme)
        assertFalse(preferences.deviceColorsEnabled(37))
        assertFalse(preferences.glassAllowed(37))
        assertTrue(preferences.secure)
        assertFalse(EnfoldThemeMode.Light.isDark(true))
        assertTrue(EnfoldThemeMode.Dark.isDark(false))
        assertEquals(EnfoldThemeMode.Dark, EnfoldPreferences.decode(mapOf("theme_mode" to "dark")).theme)
    }

    @Test fun preferenceUpdatesDoNotRewriteOtherKeysOrIntroFlag() {
        val values = mutableMapOf<String, Any>("intro_seen" to true, "adaptive_glass" to false)
        val prefs = fake(values)
        val initial = EnfoldPreferences.decode(values)
        persistEnfoldPreferences(prefs, initial, initial.copy(secure = true, theme = EnfoldThemeMode.Dark))
        assertEquals(mapOf("intro_seen" to true, "adaptive_glass" to false,
            "theme_mode" to "dark", "secure_screen" to true), values)
        val after = EnfoldPreferences.decode(values)
        persistEnfoldPreferences(prefs, after, after.copy(secure = false))
        assertFalse(EnfoldPreferences.decode(values).secure)
        assertTrue(values["intro_seen"] == true)
    }

    @Test fun webReadingDefaultsOnOnlyForTheNetworkEnabledApk() {
        val key = EnfoldPreferences.WEB_READING
        assertTrue(EnfoldPreferences.decode(emptyMap<String, Any>(), networkBuild = true, defaultOn = true).webReading)
        assertFalse(EnfoldPreferences.decode(emptyMap<String, Any>(), networkBuild = false).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to true), networkBuild = false).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to false), networkBuild = true, defaultOn = true).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to "invalid"), networkBuild = true, defaultOn = true).webReading)
    }

    @Test fun webReadingPreferencePreservesExplicitChoicesWithEitherDefault() {
        val key = EnfoldPreferences.WEB_READING
        assertFalse(EnfoldPreferences.decode(emptyMap<String, Any>(), networkBuild = true, defaultOn = false).webReading)
        assertTrue(EnfoldPreferences.decode(mapOf(key to true), networkBuild = true, defaultOn = false).webReading)
        assertTrue(EnfoldPreferences.decode(emptyMap<String, Any>(), networkBuild = true, defaultOn = true).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to false), networkBuild = true, defaultOn = true).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to false), networkBuild = true, defaultOn = false).webReading)
        assertFalse(EnfoldPreferences.decode(mapOf(key to "true"), networkBuild = true, defaultOn = false).webReading)
    }

    @Test fun webReadingOptOutPersistsWithoutChangingOtherSettings() {
        val values = mutableMapOf<String, Any>("intro_seen" to true)
        val initial = EnfoldPreferences.decode(values, networkBuild = true, defaultOn = true)
        persistEnfoldPreferences(fake(values), initial, initial.copy(webReading = false))
        assertEquals(mapOf("intro_seen" to true, EnfoldPreferences.WEB_READING to false), values)
        assertFalse(EnfoldPreferences.webReadingEnabled(values, networkBuild = true, defaultOn = true))
        val offline = EnfoldPreferences.decode(values, networkBuild = false)
        persistEnfoldPreferences(fake(values), offline, offline.copy(dynamic = false))
        assertFalse(EnfoldPreferences.webReadingEnabled(values, networkBuild = true, defaultOn = true))
    }

    private fun fake(values: MutableMap<String, Any>): SharedPreferences {
        val editorType = SharedPreferences.Editor::class.java
        val editor = Proxy.newProxyInstance(editorType.classLoader, arrayOf(editorType)) { proxy, method, args ->
            when (method.name) {
                "putString", "putBoolean" -> proxy.also { values[args!![0] as String] = args[1] as Any }
                "apply" -> null
                else -> error(method.name)
            }
        }
        val sharedType = SharedPreferences::class.java
        return Proxy.newProxyInstance(sharedType.classLoader, arrayOf(sharedType)) { _, method, _ ->
            when (method.name) {
                "edit" -> editor
                else -> error(method.name)
            }
        } as SharedPreferences
    }
}
