package com.enfold.studio.design

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

@Composable
internal fun EnfoldButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    androidx.compose.material3.Button(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding,
        interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding,
        interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    androidx.compose.material3.OutlinedButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding,
        interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    androidx.compose.material3.TextButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding,
        interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.IconButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldFilledIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.FilledIconButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, interactionSource = interactions, content = content,
    )
}

@Composable
internal fun EnfoldFilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.FilledTonalIconButton(
        onClick = onClick, modifier = modifier.controlFinish(shape, interactions, enabled),
        enabled = enabled, shape = shape, interactionSource = interactions, content = content,
    )
}
