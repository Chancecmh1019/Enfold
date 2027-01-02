package com.enfold.studio.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.enfold.studio.R
import com.enfold.studio.CaptureTitlePlaceholder

/** One navigation destination or action, never an expandable cluster. */
@Composable
internal fun SettingsDestination(
    title: Int, summary: Int? = null, icon: Int? = null, enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = EnfoldDesign.card, color = colors.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
            .padding(horizontal = ReferenceChrome.rowHorizontal, vertical = ReferenceChrome.rowVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReferenceChrome.rowIconGap)) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                if (summary != null) Text(stringResource(summary), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), null,
                Modifier.size(ReferenceChrome.chevron), tint = colors.onSurfaceVariant)
        }
    }
}

/** A non-clickable settings group whose contents are directly operable. */
@Composable
internal fun SettingsContentCard(
    title: Int, icon: Int, featured: Boolean = false, showHeading: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().enfoldReveal(title)) {
        Column(Modifier.padding(if (featured) EnfoldDesign.section else EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            if (showHeading) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                Surface(shape = CaptureWheelShape, color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer) {
                    Box(Modifier.size(if (featured) 52.dp else 42.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), null, Modifier.size(if (featured) 26.dp else 22.dp))
                    }
                }
                Text(stringResource(title), style = if (featured) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.titleLarge)
            }
            content()
        }
    }
}

/** Connected groups use the same corners and gap, whether their rows are actions or values. */
@Composable
internal fun SettingsListGroup(count: Int, content: @Composable (index: Int, shape: Shape) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
        repeat(count) { index -> content(index, Editorial.rowShape(index, count - 1)) }
    }
}

/** Shared renderer for the Settings overview and other grouped lists. Interaction belongs to the row modifier. */
/** Shared inset material for standard destinations and rows with rich, separately interactive content. */
@Composable
internal fun SettingsOverviewRowSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    foreground: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape).then(modifier),
        shape = shape,
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = foreground,
        content = content,
    )
}

@Composable
internal fun SettingsOverviewRow(
    title: String,
    icon: Int,
    summary: String? = null,
    shape: Shape = EnfoldDesign.card,
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    titleFont: FontFamily? = null,
    destructive: Boolean = false,
    titleLoading: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val emphasized = featured || selected
    val foreground = when {
        !enabled -> colors.onSurfaceVariant
        destructive -> colors.error
        emphasized -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    SettingsOverviewRowSurface(shape, modifier, emphasized, foreground) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (featured) 88.dp else ReferenceChrome.target)
                .padding(horizontal = EnfoldDesign.large,
                    vertical = if (featured) EnfoldDesign.large else EnfoldDesign.medium),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) leading() else Surface(
                color = when {
                    destructive && enabled -> colors.errorContainer
                    emphasized && enabled -> colors.primary
                    else -> colors.secondaryContainer
                },
                contentColor = when {
                    destructive && enabled -> colors.onErrorContainer
                    emphasized && enabled -> colors.onPrimary
                    else -> colors.onSecondaryContainer
                },
                shape = ReferenceChrome.control,
            ) {
                Box(Modifier.size(if (featured) 46.dp else 30.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null,
                        modifier = Modifier.size(if (featured) 24.dp else 18.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                if (titleLoading) CaptureTitlePlaceholder(height = if (featured) 24.dp else 20.dp)
                else Text(title, fontFamily = titleFont, style = if (featured) MaterialTheme.typography.titleMedium
                    else MaterialTheme.typography.titleSmall)
                if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall,
                    color = if (emphasized && enabled) foreground else colors.onSurfaceVariant)
                supporting?.invoke()
            }
            trailing?.invoke()
        }
    }
}

@Composable
internal fun SettingsRowChevron() {
    Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null,
        modifier = Modifier.size(ReferenceChrome.chevron))
}

/** Compact destinations share an inset badge; only the primary tile gets a larger scale. */
@Composable
internal fun SettingsCategoryRow(
    title: Int, summary: Int, icon: Int, featured: Boolean = false,
    shape: Shape = EnfoldDesign.card, open: () -> Unit,
) {
    SettingsOverviewRow(
        title = stringResource(title), icon = icon, summary = stringResource(summary),
        featured = featured, shape = shape, modifier = Modifier.clickable(role = Role.Button, onClick = open),
        trailing = { SettingsRowChevron() },
    )
}

/** A single visual language for settings headings, values and actions. */
@Composable
internal fun SettingsGlyph(icon: Int, emphasized: Boolean = false, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = ReferenceChrome.control,
        color = if (emphasized) colors.primary else colors.surfaceContainerHighest,
        contentColor = when {
            !enabled -> colors.onSurfaceVariant.copy(alpha = 0.50f)
            emphasized -> colors.onPrimary
            else -> colors.onSurfaceVariant
        },
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun SettingsDetailHeading(title: Int, icon: Int) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsGlyph(icon)
        Text(stringResource(title), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SettingsDetailRow(
    title: String,
    icon: Int,
    detail: String? = null,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    shape: Shape = EnfoldDesign.card,
    onClick: (() -> Unit)? = null,
) {
    SettingsOverviewRow(title, icon, summary = detail, shape = shape, selected = emphasized && enabled,
        enabled = enabled,
        modifier = if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            else Modifier,
        trailing = if (onClick != null && enabled) ({ SettingsRowChevron() }) else null)
}

internal data class SettingsMenuAction(
    val label: String, val icon: Int, val enabled: Boolean = true,
    val selected: Boolean = false, val destructive: Boolean = false, val action: () -> Unit,
)

/** A transient action or history chooser keeps its popup behavior and the same inset list rows. */
@Composable
internal fun SettingsOverviewMenu(expanded: Boolean, dismiss: () -> Unit, actions: List<SettingsMenuAction>) {
    DropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
        Column(Modifier.widthIn(min = 216.dp, max = 320.dp).padding(horizontal = EnfoldDesign.small)) {
            SettingsListGroup(actions.size) { index, shape ->
                val item = actions[index]
                SettingsOverviewRow(item.label, item.icon, shape = shape, enabled = item.enabled,
                    selected = item.selected, destructive = item.destructive,
                    modifier = Modifier.clickable(enabled = item.enabled, role = Role.Button, onClick = item.action))
            }
        }
    }
}

/** The entire row is the accessible switch; the trailing switch only draws state. */
@Composable
internal fun SettingsToggleRow(
    title: Int,
    icon: Int,
    checked: Boolean,
    enabled: Boolean = true,
    detail: Int? = null,
    shape: Shape = EnfoldDesign.card,
    onChange: (Boolean) -> Unit,
) {
    SettingsOverviewRow(
        title = stringResource(title), icon = icon, summary = detail?.let { stringResource(it) },
        shape = shape, enabled = enabled,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        trailing = { Switch(checked, onCheckedChange = null, enabled = enabled) },
    )
}
