package com.enfold.studio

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
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.ReferenceChrome
import com.enfold.studio.design.SettingsGlyph

/** Contiguous Settings-style geometry without imposing button semantics on evidence text. */
@Composable
internal fun <T> GroupedEvidenceList(
    items: List<T>,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, shape: Shape) -> Unit,
) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
        items.forEachIndexed { index, item ->
            row(item, Editorial.rowShape(index, items.lastIndex))
        }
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
    val background = if (selected) colors.primaryContainer else colors.surfaceContainer
    val foreground = if (selected) colors.onPrimaryContainer else colors.onSurface
    val render: @Composable () -> Unit = {
        Row(
            modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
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
    if (onOpen == null) {
        Surface(shape = shape, color = background, contentColor = foreground, content = render)
    } else {
        Surface(onClick = onOpen, shape = shape, color = background, contentColor = foreground, content = render)
    }
}
