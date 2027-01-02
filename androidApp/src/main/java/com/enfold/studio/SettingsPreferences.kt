package com.enfold.studio

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.SettingsChoice
import com.enfold.studio.design.SettingsChoiceRow
import com.enfold.studio.design.SettingsToggleRow
import com.enfold.studio.design.enfoldSerifFamily
import com.enfold.studio.design.EnfoldTextButton

internal enum class EnfoldThemeMode(val value: String, val label: Int) {
    System("system", R.string.settings_theme_system),
    Light("light", R.string.settings_theme_light),
    Dark("dark", R.string.settings_theme_dark);

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }
}

internal val webReadingAvailable: Boolean
    get() = BuildConfig.SIDELOAD_AI_DELIVERY || BuildConfig.PLAY_WEB_READING

internal data class EnfoldPreferences(
    val theme: EnfoldThemeMode = EnfoldThemeMode.System,
    val dynamic: Boolean = true,
    val glass: Boolean = true,
    val secure: Boolean = false,
    val webReading: Boolean = BuildConfig.SIDELOAD_AI_DELIVERY,
) {
    fun deviceColorsEnabled(sdk: Int): Boolean = dynamic && sdk >= 31
    fun glassAllowed(sdk: Int): Boolean = glass && sdk >= 31

    companion object {
        const val THEME = "theme_mode"
        const val DYNAMIC = "dynamic_color"
        const val GLASS = "adaptive_glass"
        const val SECURE = "secure_screen"
        const val WEB_READING = "web_reading"

        /** An explicit choice takes precedence; Play requires opt-in on a fresh install. */
        fun webReadingEnabled(
            values: Map<String, *>,
            networkBuild: Boolean = webReadingAvailable,
            defaultOn: Boolean = BuildConfig.SIDELOAD_AI_DELIVERY,
        ): Boolean = networkBuild && if (WEB_READING in values) values[WEB_READING] == true else defaultOn

        fun decode(
            values: Map<String, *>,
            networkBuild: Boolean = webReadingAvailable,
            defaultOn: Boolean = BuildConfig.SIDELOAD_AI_DELIVERY,
        ): EnfoldPreferences =
            EnfoldPreferences(
                theme = EnfoldThemeMode.entries.firstOrNull { it.value == values[THEME] } ?: EnfoldThemeMode.System,
                dynamic = values[DYNAMIC] as? Boolean ?: true,
                glass = values[GLASS] as? Boolean ?: true,
                secure = values[SECURE] as? Boolean ?: false,
                webReading = webReadingEnabled(values, networkBuild, defaultOn),
            )
    }
}

/** Write only preferences changed by this event, leaving the shared intro flag untouched. */
internal fun persistEnfoldPreferences(prefs: SharedPreferences, current: EnfoldPreferences, updated: EnfoldPreferences) {
    prefs.edit().apply {
        if (current.theme != updated.theme) putString(EnfoldPreferences.THEME, updated.theme.value)
        if (current.dynamic != updated.dynamic) putBoolean(EnfoldPreferences.DYNAMIC, updated.dynamic)
        if (current.glass != updated.glass) putBoolean(EnfoldPreferences.GLASS, updated.glass)
        if (current.secure != updated.secure) putBoolean(EnfoldPreferences.SECURE, updated.secure)
        if (current.webReading != updated.webReading) putBoolean(EnfoldPreferences.WEB_READING, updated.webReading)
    }.apply()
}

internal val LocalEnfoldPreferences = staticCompositionLocalOf { EnfoldPreferences() }
internal class EnfoldPreferenceActions(
    val update: ((EnfoldPreferences) -> EnfoldPreferences) -> Unit,
    val replayIntro: () -> Unit,
)
internal val LocalEnfoldPreferenceActions = staticCompositionLocalOf<EnfoldPreferenceActions?> { null }

@Composable
internal fun CompactAppearancePreferences() {
    val actions = LocalEnfoldPreferenceActions.current ?: return
    val preferences = LocalEnfoldPreferences.current
    val language = LocalAppLanguageControls.current
    val lastIndex = if (language == null) 2 else 3
    val themes = EnfoldThemeMode.entries.map { SettingsChoice(it, stringResource(it.label)) }
    val active = themes.first { it.value == preferences.theme }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
        SettingsChoiceRow(R.string.settings_theme, R.drawable.ic_settings_appearance, active, themes,
            shape = Editorial.rowShape(0, lastIndex)) { mode -> actions.update { it.copy(theme = mode) } }
        SettingsToggleRow(R.string.dynamic_color, R.drawable.ic_settings_wallpaper,
            preferences.deviceColorsEnabled(Build.VERSION.SDK_INT), enabled = Build.VERSION.SDK_INT >= 31,
            detail = R.string.dynamic_color_unavailable.takeIf { Build.VERSION.SDK_INT < 31 },
            shape = Editorial.rowShape(1, lastIndex),
        ) { enabled -> actions.update { it.copy(dynamic = enabled) } }
        SettingsToggleRow(R.string.settings_glass, R.drawable.ic_settings_layers, preferences.glass,
            shape = Editorial.rowShape(2, lastIndex)) { enabled -> actions.update { it.copy(glass = enabled) } }
        if (language != null) {
            val options = EnfoldLanguage.entries.map { SettingsChoice(it, it.label, enfoldSerifFamily(it.locale())) }
            SettingsChoiceRow(R.string.settings_app_language, R.drawable.ic_settings_language,
                options.first { it.value == language.selection }, options, shape = Editorial.rowShape(3, lastIndex),
                onChoice = language.onSelection)
        }
    }
}

@Composable
internal fun AppearancePreferencesControls() {
    val actions = LocalEnfoldPreferenceActions.current ?: return
    val preferences = LocalEnfoldPreferences.current
    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.labelLarge)
    ThemeChoices(preferences, actions)
    ToggleLine(R.string.dynamic_color, preferences.deviceColorsEnabled(Build.VERSION.SDK_INT),
        enabled = Build.VERSION.SDK_INT >= 31) { enabled -> actions.update { it.copy(dynamic = enabled) } }
    Text(stringResource(if (Build.VERSION.SDK_INT >= 31) R.string.dynamic_color_desc else R.string.dynamic_color_unavailable),
        style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.settings_glass), style = MaterialTheme.typography.labelLarge)
    GlassChoices(preferences, actions)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeChoices(preferences: EnfoldPreferences, actions: EnfoldPreferenceActions) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        EnfoldThemeMode.entries.forEach { mode ->
            FilterChip(selected = preferences.theme == mode, onClick = { actions.update { it.copy(theme = mode) } },
                label = { Text(stringResource(mode.label)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlassChoices(preferences: EnfoldPreferences, actions: EnfoldPreferenceActions) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        FilterChip(selected = preferences.glass, onClick = { actions.update { it.copy(glass = true) } },
            label = { Text(stringResource(R.string.settings_glass_auto)) })
        FilterChip(selected = !preferences.glass, onClick = { actions.update { it.copy(glass = false) } },
            label = { Text(stringResource(R.string.settings_glass_off)) })
    }
    Text(stringResource(R.string.settings_glass_help), style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun PrivacyWindowPreferencesControls(settingsPage: Boolean = false) {
    val actions = LocalEnfoldPreferenceActions.current ?: return
    val preferences = LocalEnfoldPreferences.current
    if (settingsPage) {
        SettingsToggleRow(R.string.settings_protect_screen, R.drawable.ic_settings_lock, preferences.secure,
            detail = R.string.settings_protect_screen_help) { secure -> actions.update { it.copy(secure = secure) } }
        return
    }
    ToggleLine(R.string.settings_protect_screen, preferences.secure) { secure ->
        actions.update { it.copy(secure = secure) }
    }
    Text(stringResource(R.string.settings_protect_screen_help), style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun ReplayIntroPreference() {
    val actions = LocalEnfoldPreferenceActions.current ?: return
    EnfoldTextButton(onClick = actions.replayIntro, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_replay_intro))
    }
}

@Composable
internal fun WebReadingPreference() {
    val actions = LocalEnfoldPreferenceActions.current ?: return
    val preferences = LocalEnfoldPreferences.current
    ToggleLine(R.string.web_reading_enabled, preferences.webReading) { enabled ->
        actions.update { it.copy(webReading = enabled) }
    }
    Text(stringResource(if (BuildConfig.PLAY_WEB_READING) R.string.web_reading_play_explained
        else R.string.web_reading_explained), style = MaterialTheme.typography.bodySmall)
}
