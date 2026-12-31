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
import androidx.compose.ui.graphics.Color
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
internal fun EnfoldEditorialTheme(dynamic: Boolean, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.4f
    val palette = if (dynamic) base else if (dark) base.copy(
        background = Color(0xFF14100F), onBackground = Color(0xFFF9EDE7),
        surface = Color(0xFF231D1B), onSurface = Color(0xFFF9EDE7),
        onSurfaceVariant = Color(0xFFD9C2B9), surfaceVariant = Color(0xFF332923),
        secondaryContainer = Color(0xFF332923), onSecondaryContainer = Color(0xFFF9EDE7),
        primary = Color(0xFFFFB4A3), onPrimary = Color(0xFF521C12),
        primaryContainer = Color(0xFF4A2118), onPrimaryContainer = Color(0xFFFFDACF),
        outlineVariant = Color(0xFF4A3933),
    ) else base.copy(
        background = Color(0xFFFBF7F2), onBackground = Color(0xFF211A17),
        surface = Color(0xFFF1EAE2), onSurface = Color(0xFF211A17),
        onSurfaceVariant = Color(0xFF65534C), surfaceVariant = Color(0xFFF1EAE2),
        secondaryContainer = Color(0xFFEDE1D8), onSecondaryContainer = Color(0xFF211A17),
        primary = Color(0xFF9C3422), onPrimary = Color.White,
        primaryContainer = Color(0xFFF6D9CF), onPrimaryContainer = Color(0xFF402018),
        outlineVariant = Color(0xFFDBCAC0),
    )
    MaterialTheme(colorScheme = palette, content = content)
}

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
    return graphicsLayer {
        val progress = fraction.coerceIn(0f, 1f)
        scaleX = 1f - 0.024f * progress
        scaleY = scaleX
        shape = RoundedCornerShape(radius * (1f - progress) + 12.dp * progress)
        clip = true
    }.combinedClickable(
        interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button,
        onClick = onClick, onLongClick = onLongClick,
    )
}
