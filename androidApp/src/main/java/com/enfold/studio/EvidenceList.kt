package com.enfold.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.ReferenceChrome
import com.enfold.studio.design.SettingsGlyph
import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsOverviewRowSurface

/** Contiguous Settings-style geometry without imposing button semantics on evidence text. */
@Composable
internal fun <T> GroupedEvidenceList(
    items: List<T>,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, shape: Shape) -> Unit,
) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SettingsListGroup(items.size) { index, shape -> row(items[index], shape) }
    }
}

/** One surface, with semantics owned by the source, selection control, or selectable text. */
@Composable
internal fun EvidenceListRow(
    shape: Shape,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    selected: Boolean = false,
    onOpen: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (selected) colors.onPrimaryContainer else colors.onSurface
    val action = if (onOpen == null) modifier else modifier.clickable(role = Role.Button, onClick = onOpen)
    SettingsOverviewRowSurface(shape, modifier = action, emphasized = selected, foreground = foreground) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
                .padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.medium),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) SettingsGlyph(icon, emphasized = selected)
            content()
            if (onOpen != null) {
                Icon(painterResource(R.drawable.ic_editorial_forward), null, Modifier.size(ReferenceChrome.chevron))
            }
        }
    }
}
