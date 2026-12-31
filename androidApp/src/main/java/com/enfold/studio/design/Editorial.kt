package com.enfold.studio.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal object Editorial {
    val section = 24.dp
    val gap = 12.dp
    val edge = 20.dp
    val outer = 28.dp
    val inner = 6.dp
    val addShape = RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp, bottomEnd = 10.dp, bottomStart = 23.dp)
    val pressShape = RoundedCornerShape(14.dp)
    val RowTop = RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    val RowMiddle = RoundedCornerShape(inner)
    val RowBottom = RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    fun <T> settle() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}

internal fun <T> pressSpring() = Editorial.settle<T>()

@Composable
internal fun Modifier.enfoldPress(
    radius: Dp,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val fraction by animateFloatAsState(if (pressed) 1f else 0f, Editorial.settle(), label = "Enfold press")
    val focused by interactions.collectIsFocusedAsState()
    val outline = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary,
        RoundedCornerShape(radius)) else Modifier
    return then(outline).graphicsLayer {
        val progress = fraction.coerceIn(0f, 1f)
        scaleX = 1f - 0.04f * progress
        scaleY = scaleX
        shape = RoundedCornerShape(radius * (1f - progress) + 12.dp * progress)
        clip = true
    }.combinedClickable(
        interactionSource = interactions, indication = ripple(), enabled = enabled, role = Role.Button,
        onClick = onClick, onLongClick = onLongClick,
    )
}
