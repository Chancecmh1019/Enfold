package com.enfold.studio.design

import android.animation.ValueAnimator
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enfold.studio.R
import kotlin.math.min

internal fun isEnfoldLauncherEntry(intent: Intent): Boolean =
    intent.action == Intent.ACTION_MAIN &&
        intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
        intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

internal fun launchMotionEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

internal enum class EnfoldLaunchScene { FirstRun, Return }

/** The existing destination is already mounted while this in-place paint layer leaves. */
@Composable
internal fun EnfoldLaunchHandoff(
    scene: EnfoldLaunchScene?,
    firstRunSettled: Boolean,
    onComplete: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(
            if (scene == null) Modifier else Modifier.clearAndSetSemantics { hideFromAccessibility() },
        )) {
            content()
        }
        BackHandler(enabled = scene != null, onBack = onComplete)
        when (scene) {
            EnfoldLaunchScene.FirstRun -> FirstLaunchArtwork(firstRunSettled, onComplete)
            EnfoldLaunchScene.Return -> ReturnLaunchArtwork(onComplete)
            null -> Unit
        }
    }
}

@Composable
private fun ReturnLaunchArtwork(onComplete: () -> Unit) {
    val dark = isSystemInDarkTheme()
    val progress = remember { Animatable(0f) }
    val launchSurface = colorResource(R.color.enfold_launch_surface)
    LaunchedEffect(progress) {
        if (launchMotionEnabled()) {
            progress.animateTo(1f, tween(durationMillis = 440, easing = LinearEasing))
        }
        onComplete()
    }
    Canvas(
        Modifier.fillMaxSize()
            .semantics { hideFromAccessibility() }
            .pointerInput(Unit) { detectTapGestures(onTap = { onComplete() }) },
    ) {
        val t = progress.value
        val opacity = 1f - ((t - 0.58f) / 0.42f).coerceIn(0f, 1f)
        val unfold = FastOutSlowInEasing.transform((t / 0.72f).coerceAtMost(1f))
        drawRect(launchSurface, alpha = opacity)
        drawLaunchFold(dark, unfold, opacity)
        drawLaunchMark(
            center = center.copy(y = center.y - size.minDimension * 0.024f * unfold),
            dark = dark,
            radius = min(size.minDimension * 0.025f, 13.dp.toPx()),
            opacity = opacity,
        )
    }
}

private fun DrawScope.drawLaunchFold(dark: Boolean, unfold: Float, opacity: Float) {
    val highlight = if (dark) Color(0xFF7FDBC2) else Color(0xFF0B6B58)
    val span = (size.width * 0.88f).coerceAtMost(size.height * 1.2f)
    val rise = span * (0.10f + 0.14f * unfold)
    val origin = Offset((size.width - span) / 2, size.height - rise)
    val oval = Size(span, rise * 2)
    val intensity = unfold * opacity
    drawOval(
        brush = Brush.radialGradient(
            colorStops = arrayOf(0f to highlight.copy(alpha = 0.19f * intensity),
                0.72f to highlight.copy(alpha = 0.06f * intensity), 1f to Color.Transparent),
            center = Offset(center.x, size.height - rise * 0.72f),
            radius = span * 0.53f,
        ),
        topLeft = origin,
        size = oval,
    )
    drawArc(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, highlight.copy(alpha = 0.57f * intensity), Color.Transparent),
            startX = origin.x,
            endX = origin.x + span,
        ),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = origin,
        size = oval,
        style = Stroke(1.45.dp.toPx()),
    )
}

private fun DrawScope.drawLaunchMark(center: Offset, dark: Boolean, radius: Float, opacity: Float) {
    val ink = if (dark) Color(0xFFE8E8E8) else Color(0xFF1C1C1C)
    val accent = Color(0xFFD71921)
    repeat(3) { row ->
        repeat(3) { column ->
            drawCircle(
                if (row == 2 && column == 2) accent else ink,
                radius = radius,
                center = center + Offset((column - 1) * radius * 3, (row - 1) * radius * 3),
                alpha = opacity,
            )
        }
    }
}

/**
 * The first-use illustration is the only long launch motion. It stops at its
 * final state and exposes working controls before the drawing has settled.
 */
@Composable
private fun FirstLaunchArtwork(settled: Boolean, onContinue: () -> Unit) {
    val animate = !settled && launchMotionEnabled()
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(progress) {
        if (animate) progress.animateTo(1f, tween(durationMillis = 2240, easing = LinearEasing))
    }
    EnfoldTheme(dynamic = false) {
        val colors = MaterialTheme.colorScheme
        val largeType = LocalDensity.current.fontScale > 1.45f
        BoxWithConstraints(
            Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val short = maxHeight < (if (largeType) 520.dp else 410.dp)
            val t = if (short) 1f else progress.value
            val reveal = ((t - 0.52f) / 0.24f).coerceIn(0f, 1f)
            Canvas(
                Modifier.fillMaxSize().semantics { hideFromAccessibility() }
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) },
            ) {
                val swell = FastOutSlowInEasing.transform((t / 0.50f).coerceAtMost(1f))
                if (!short) {
                    drawWelcomeHorizon(colors.primary, colors.primaryContainer, swell, reveal)
                    drawWelcomeFragments(colors.primary, colors.primaryContainer, colors.tertiary, reveal)
                }
            }
            if (reveal < 0.99f && !short) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = colors.onBackground,
                    style = MaterialTheme.typography.displayLarge,
                    modifier = Modifier.align(Alignment.Center).alpha(1f - reveal)
                        .semantics { hideFromAccessibility() },
                )
            }
            if (reveal > 0.30f) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 380.dp)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.launch_intro_title),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground,
                    )
                    Text(
                        stringResource(R.string.launch_intro_message),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground,
                    )
                    Button(onClick = onContinue) { Text(stringResource(R.string.launch_intro_continue)) }
                }
            }
            if (reveal <= 0.30f) {
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                ) { Text(stringResource(R.string.launch_intro_skip)) }
            }
        }
    }
}

private fun DrawScope.drawWelcomeHorizon(ink: Color, soft: Color, swell: Float, settle: Float) {
    val width = min(size.width * 1.34f, size.height * 1.5f)
    val height = width * (0.64f + 0.12f * swell)
    val offset = Offset((size.width - width) / 2 + width * 0.041f * swell,
        size.height - height * (0.43f + 0.12f * swell - 0.37f * settle))
    val ellipse = Size(width, height)
    drawOval(
        brush = Brush.radialGradient(
            0f to soft.copy(alpha = 0.97f),
            0.33f to ink.copy(alpha = 0.60f),
            0.78f to ink.copy(alpha = 0.95f),
            1f to soft.copy(alpha = 0.94f),
            center = Offset(size.width * (0.32f + 0.12f * swell), offset.y + height * 0.19f),
            radius = width * 0.66f,
        ),
        topLeft = offset,
        size = ellipse,
        alpha = 1f - 0.36f * settle,
    )
    drawArc(
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, soft.copy(alpha = 0.96f), ink.copy(alpha = 0.53f), Color.Transparent),
            startX = offset.x,
            endX = offset.x + width,
        ),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = offset,
        size = ellipse,
        style = Stroke(1.7.dp.toPx()),
        alpha = 1f - 0.16f * settle,
    )
}

private data class Fragment(val x: Float, val y: Float, val turn: Float, val scale: Float)

private val paperFragments = listOf(
    Fragment(-0.26f, -0.10f, -34f, 0.79f),
    Fragment(-0.13f, -0.20f, -18f, 0.88f),
    Fragment(0.02f, -0.27f, 19f, 1.11f),
    Fragment(0.21f, -0.19f, 35f, 0.74f),
    Fragment(0.27f, -0.06f, -17f, 1.02f),
    Fragment(0.04f, -0.08f, 27f, 0.91f),
    Fragment(-0.18f, 0.02f, -26f, 0.69f),
    Fragment(0.16f, 0.04f, 41f, 0.66f),
)

private fun DrawScope.drawWelcomeFragments(ink: Color, soft: Color, secondary: Color, phase: Float) {
    if (phase <= 0f) return
    val available = min(size.width, size.height * 0.82f)
    val target = Offset(center.x, size.height * 0.46f)
    val origin = Offset(center.x, size.height * 0.79f)
    paperFragments.forEachIndexed { index, fragment ->
        val individual = FastOutSlowInEasing.transform(((phase - index * 0.034f) / 0.76f).coerceIn(0f, 1f))
        if (individual == 0f) return@forEachIndexed
        val destination = target + Offset(available * fragment.x, available * fragment.y)
        val point = origin + (destination - origin) * individual
        val unit = min(available * 0.062f, 28.dp.toPx()) * fragment.scale
        rotate(fragment.turn * individual, point) {
            when (index % 4) {
                0, 2 -> {
                    val size = Size(unit * 1.35f, unit * 1.70f)
                    val top = point - Offset(size.width / 2, size.height / 2)
                    drawRoundRect(soft, topLeft = top, size = size,
                        cornerRadius = CornerRadius(unit * 0.19f), alpha = individual)
                    drawRoundRect(ink, topLeft = top, size = size,
                        cornerRadius = CornerRadius(unit * 0.19f), style = Stroke(1.dp.toPx()),
                        alpha = individual * 0.66f)
                    repeat(if (index == 0) 3 else 2) { line ->
                        val y = top.y + unit * (0.47f + 0.30f * line)
                        drawLine(ink, Offset(top.x + 0.27f * unit, y),
                            Offset(top.x + unit * (1.05f - 0.13f * line), y),
                            strokeWidth = 1.dp.toPx(), alpha = individual * 0.64f)
                    }
                }
                1 -> {
                    drawCircle(secondary, unit * 0.63f, point, alpha = individual * 0.76f)
                    drawCircle(soft, unit * 0.43f, point, alpha = individual, style = Stroke(1.dp.toPx()))
                }
                else -> {
                    val shape = Path().apply {
                        moveTo(point.x, point.y - unit)
                        quadraticTo(point.x + unit * 0.13f, point.y - unit * 0.14f, point.x + unit, point.y)
                        quadraticTo(point.x + unit * 0.13f, point.y + unit * 0.14f, point.x, point.y + unit)
                        quadraticTo(point.x - unit * 0.13f, point.y + unit * 0.14f, point.x - unit, point.y)
                        quadraticTo(point.x - unit * 0.13f, point.y - unit * 0.14f, point.x, point.y - unit)
                        close()
                    }
                    drawPath(shape, ink, alpha = individual * 0.72f)
                }
            }
        }
    }
}
