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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
    val rowMinHeight = 64.dp
    val collapseOffset = 56.dp
    const val recentCount = 3
    const val featureMediaRatio = 1.6f
    val outer = 28.dp
    val inner = 6.dp
    val inboxHeaderSideDrop = 12.dp
    val inboxHeaderOffset = 12.dp
    val inboxHeaderShape: Shape = InboxHeaderOutline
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


/** The pinned header has curved shoulders and one straight bottom center. */
private object InboxHeaderOutline : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = size.width
        val bottom = size.height
        val topCorner = with(density) { 20.dp.toPx() }.coerceAtMost(minOf(width, bottom) / 4f)
        val shoulder = with(density) { 58.dp.toPx() }.coerceAtMost(width * 0.23f)
        val drop = with(density) { Editorial.inboxHeaderSideDrop.toPx() }.coerceAtMost(bottom * 0.20f)
        val edge = bottom - drop
        return Outline.Generic(Path().apply {
            moveTo(topCorner, 0f)
            lineTo(width - topCorner, 0f)
            quadraticTo(width, 0f, width, topCorner)
            lineTo(width, bottom - drop * 0.40f)
            quadraticTo(width, bottom, width - shoulder * 0.15f, bottom)
            cubicTo(width - shoulder * 0.38f, bottom, width - shoulder * 0.62f, edge,
                width - shoulder, edge)
            lineTo(shoulder, edge)
            cubicTo(shoulder * 0.62f, edge, shoulder * 0.38f, bottom, shoulder * 0.15f, bottom)
            quadraticTo(0f, bottom, 0f, bottom - drop * 0.40f)
            lineTo(0f, topCorner)
            quadraticTo(0f, 0f, topCorner, 0f)
            close()
        })
    }
}
