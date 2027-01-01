package com.enfold.studio.design

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal object Editorial {
    val section = 24.dp
    val gap = 12.dp
    val edge = 20.dp
    val join = 3.dp
    val homeMaxWidth = 1000.dp
    val primaryTitleExpanded = 188.dp
    val primaryTitleCompact = 68.dp
    val primaryTitleEdge = 24.dp
    val primaryTitleBreathingRoom = 16.dp
    val primaryTitleCorner = 18.dp
    val filterBarTouch = 48.dp
    val filterFace = 36.dp
    val rowMinHeight = 64.dp
    val collapseOffset = 56.dp
    const val recentCount = 3
    const val featureMediaRatio = 1.6f
    val outer = 28.dp
    val inner = 6.dp
    val addShape = RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp, bottomEnd = 10.dp, bottomStart = 23.dp)
    val pressedRadius = 14.dp
    val featureShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    val RowTop = RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    val RowMiddle = RoundedCornerShape(inner)
    val RowBottom = RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    fun rowShape(index: Int, last: Int) = when {
        last == 0 -> RoundedCornerShape(outer)
        index == 0 -> RowTop
        index == last -> RowBottom
        else -> RowMiddle
    }
    fun <T> settle() = ReferenceMotion.standard<T>()
}

internal fun <T> pressSpring() = Editorial.settle<T>()

@Composable
internal fun Modifier.enfoldPress(
    radius: Dp,
    enabled: Boolean = true,
    keepsShape: Boolean = false,
    restShape: RoundedCornerShape = RoundedCornerShape(radius),
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val fraction by animateFloatAsState(if (!keepsShape && pressed) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = 600f), label = "Enfold press")
    val focused by interactions.collectIsFocusedAsState()
    val outline = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary,
        restShape) else Modifier
    return then(outline).graphicsLayer {
        val progress = fraction.coerceIn(0f, 1f)
        scaleX = 1f - 0.07f * progress
        scaleY = scaleX
        shape = if (keepsShape) restShape else restShape.pressed(progress)
        clip = true
    }.combinedClickable(
        interactionSource = interactions, indication = ripple(), enabled = enabled, role = Role.Button,
        onClick = onClick, onLongClick = onLongClick,
    )
}

internal fun RoundedCornerShape.pressed(progress: Float): RoundedCornerShape =
    RoundedCornerShape(
        topStart = PressedCorner(topStart, progress),
        topEnd = PressedCorner(topEnd, progress),
        bottomStart = PressedCorner(bottomStart, progress),
        bottomEnd = PressedCorner(bottomEnd, progress),
    )

private data class PressedCorner(
    val base: androidx.compose.foundation.shape.CornerSize,
    val progress: Float,
) : androidx.compose.foundation.shape.CornerSize {
    override fun toPx(shapeSize: androidx.compose.ui.geometry.Size, density: androidx.compose.ui.unit.Density): Float {
        val normal = base.toPx(shapeSize, density)
        val active = with(density) { Editorial.pressedRadius.toPx() }
        return normal + (active - normal) * progress.coerceIn(0f, 1f)
    }
}
