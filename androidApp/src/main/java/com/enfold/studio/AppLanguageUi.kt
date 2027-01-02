package com.enfold.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsOverviewRow
import com.enfold.studio.design.enfoldSerifFamily

internal data class AppLanguageControls(val selection: EnfoldLanguage, val onSelection: (EnfoldLanguage) -> Unit)
internal val LocalAppLanguageControls = staticCompositionLocalOf<AppLanguageControls?> { null }

@Composable
internal fun AppLanguagePreference(showTitle: Boolean = true) {
    val actions = LocalAppLanguageControls.current ?: return
    if (showTitle) Text(stringResource(R.string.app_language_title), style = MaterialTheme.typography.titleMedium)
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        val options = EnfoldLanguage.entries
        SettingsListGroup(options.size) { index, shape ->
            val language = options[index]
            val selected = actions.selection == language
            SettingsOverviewRow(
                language.label, R.drawable.ic_settings_language, shape = shape, selected = selected,
                titleFont = enfoldSerifFamily(language.locale()),
                modifier = Modifier.selectable(selected, role = Role.RadioButton,
                    onClick = { actions.onSelection(language) }),
                trailing = { RadioButton(selected, onClick = null) },
            )
        }
    }
}
