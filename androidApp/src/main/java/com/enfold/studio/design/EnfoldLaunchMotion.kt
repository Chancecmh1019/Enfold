package com.enfold.studio.design

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enfold.studio.R
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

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
            EnfoldLaunchScene.Return -> EnfoldTheme(dynamic = true) {
                ReturnLaunchArtwork(MaterialTheme.colorScheme.primary, onComplete)
            }
            null -> Unit
        }
    }
}

@Composable
private fun ReturnLaunchArtwork(highlight: Color, onComplete: () -> Unit) {
    val icon = rememberCurrentEnfoldIcon()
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
        drawLaunchFold(highlight, unfold, opacity)
        drawCurrentEnfoldIcon(
            icon,
            center = center,
            diameter = min(size.minDimension * 0.32f, 132.dp.toPx()),
            opacity = opacity,
        )
    }
}

private fun DrawScope.drawLaunchFold(highlight: Color, unfold: Float, opacity: Float) {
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

@Composable
private fun rememberCurrentEnfoldIcon(): Drawable? {
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    return remember(resources, configuration) {
        resources.getDrawable(R.mipmap.ic_launcher, null)?.mutate()
    }
}

// Draw the same framework AdaptiveIconDrawable as the actual launcher; keep its
// authored background and color mark, rather than redrawing or tinting the dots.
private fun DrawScope.drawCurrentEnfoldIcon(icon: Drawable?, center: Offset, diameter: Float, opacity: Float) {
    if (icon == null || opacity <= 0f) return
    val side = diameter.roundToInt().coerceAtLeast(1)
    val half = side / 2f
    icon.setBounds(0, 0, side, side)
    icon.alpha = (255 * opacity).roundToInt().coerceIn(0, 255)
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.translate(center.x - half, center.y - half)
        icon.draw(canvas.nativeCanvas)
        canvas.restore()
    }
}

/**
 * The first-use illustration is the only long launch motion. It stops at its
 * final state and exposes working controls before the drawing has settled.
 */
@Composable
private fun FirstLaunchArtwork(settled: Boolean, onContinue: () -> Unit) {
    val animate = !settled && launchMotionEnabled()
    val icon = rememberCurrentEnfoldIcon()
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val gestures = rememberCoroutineScope()
    LaunchedEffect(progress) {
        if (animate) progress.animateTo(1f, tween(durationMillis = 3480, easing = LinearEasing))
    }
    EnfoldTheme(dynamic = true) {
        val colors = MaterialTheme.colorScheme
        val darkCanvas = colors.background.luminance() < 0.20f
        val palette = WelcomePalette(
            fill = colors.primary,
            shadow = lerp(colors.primary, if (darkCanvas) colors.surface else colors.onBackground,
                if (darkCanvas) 0.79f else 0.68f),
            diffuse = lerp(colors.primary, if (darkCanvas) colors.onSurface else colors.primaryContainer,
                if (darkCanvas) 0.22f else 0.60f),
            rim = lerp(colors.primary, colors.onSurface, if (darkCanvas) 0.54f else 0.24f),
            paper = colors.primaryContainer,
            secondary = colors.tertiary,
        )
        val grain = remember { createGlassGrain() }
        val contour = remember { Path() }
        val largeType = LocalDensity.current.fontScale > 1.45f
        BoxWithConstraints(
            Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val short = maxHeight < (if (largeType) 520.dp else 410.dp)
            val wordmarkVisible by remember(progress, short) {
                derivedStateOf { !short && openedFor(progress.value) < 0.99f }
            }
            val copyVisible by remember(progress, short) {
                derivedStateOf { short || copyOpacity(progress.value) > 0.64f }
            }
            Canvas(
                Modifier.fillMaxSize().semantics { hideFromAccessibility() }
                    .pointerInput(progress) {
                        val swipeThreshold = 38.dp.toPx()
                        var distance = 0f
                        detectVerticalDragGestures(
                            onDragStart = { distance = 0f },
                            onDragEnd = {
                                if (distance < -swipeThreshold && progress.value < 0.60f) {
                                    gestures.launch {
                                        progress.snapTo(0.60f)
                                        progress.animateTo(1f, tween(1250, easing = LinearEasing))
                                    }
                                }
                            },
                        ) { change, amount ->
                            change.consume()
                            distance += amount
                        }
                    },
            ) {
                if (!short) {
                    // Keep per-frame reads in the draw phase. Only stage changes
                    // recompose layout or update the accessibility tree.
                    val t = progress.value
                    val opened = openedFor(t)
                    drawWelcomeHorizon(palette, t, opened, grain, contour)
                    drawWelcomeLens(palette, t)
                    drawWelcomeIcon(icon, opened)
                    drawWelcomeFragments(palette.fill, palette.paper, palette.secondary, opened)
                    drawWelcomeHalo(palette.fill, opened)
                }
            }
            if (wordmarkVisible) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = colors.onBackground,
                    style = MaterialTheme.typography.displayLarge,
                    modifier = Modifier.align(Alignment.Center)
                        .graphicsLayer {
                            val phase = progress.value
                            alpha = (1f - openedFor(phase)) * (1f - 0.22f * lensVisibility(phase))
                        }
                        .semantics { hideFromAccessibility() },
                )
            }
            if (copyVisible) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 380.dp)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .verticalScroll(rememberScrollState())
                        .graphicsLayer { alpha = if (short) 1f else copyOpacity(progress.value) },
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
                    Button(onClick = onContinue) {
                        Text(stringResource(R.string.launch_intro_continue))
                    }
                }
            }
            if (!copyVisible) {
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                ) { Text(stringResource(R.string.launch_intro_skip)) }
            }
        }
    }
}

private fun segment(t: Float, start: Float, end: Float) =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun openedFor(t: Float) = segment(t, 0.55f, 0.89f)
private fun copyOpacity(t: Float) = FastOutSlowInEasing.transform(segment(t, 0.64f, 0.86f))
// The lens peaks near 0.88 s, moves right and settles by 2.13 s of
// the 3.48 s scene, independently of layout or input readiness.
private fun lensVisibility(t: Float): Float =
    eased(t, 0.08f, 0.23f) * (1f - eased(t, 0.43f, 0.615f))

private fun eased(t: Float, start: Float, end: Float) =
    FastOutSlowInEasing.transform(segment(t, start, end))

private data class WelcomePalette(
    val fill: Color,
    val shadow: Color,
    val diffuse: Color,
    val rim: Color,
    val paper: Color,
    val secondary: Color,
)

private data class GlassGrain(val light: Path, val dark: Path)

private fun createGlassGrain(): GlassGrain {
    val random = Random(714)
    val light = Path()
    val dark = Path()
    // Cache two sparse, normalized paths. The grain stays in the material
    // rather than flickering along with the directional light.
    repeat(2200) { index ->
        val x = random.nextFloat()
        val y = random.nextFloat() * 0.52f
        val radius = 0.00032f + random.nextFloat() * 0.00046f
        val point = Rect(x - radius, y - radius, x + radius, y + radius)
        (if (index % 3 == 0) light else dark).addOval(point)
    }
    return GlassGrain(light, dark)
}

private fun DrawScope.drawWelcomeHorizon(
    palette: WelcomePalette,
    t: Float,
    opened: Float,
    grain: GlassGrain,
    contour: Path,
) {
    val width = min(size.width * 1.20f, size.height * 1.42f)
    val height = width * 0.88f
    val reset = FastOutSlowInEasing.transform(opened)
    val rise = min(height * 0.48f, size.height * 0.27f)
    val restingRise = min(height * 0.19f, size.height * 0.086f)
    val crest = size.height - (rise + (restingRise - rise) * reset)
    val offset = Offset((size.width - width) / 2f, crest)
    val ellipse = Size(width, height)
    val sweep = eased(t, 0.02f, 0.56f)
    val projection = Offset(width * (0.22f + 0.52f * sweep), height * (0.23f - 0.07f * sweep))
    val gloss = offset + projection
    val opacity = 1f - 0.18f * reset
    val reflection = Brush.radialGradient(
        0f to palette.diffuse,
        0.25f to lerp(palette.diffuse, palette.fill, 0.38f),
        0.58f to lerp(palette.fill, palette.shadow, 0.64f),
        1f to palette.shadow,
        center = gloss,
        radius = width * 0.60f,
    )
    drawOval(reflection, topLeft = offset, size = ellipse, alpha = opacity)
    contour.reset()
    contour.addOval(Rect(offset, ellipse))
    clipPath(contour) {
        translate(left = offset.x, top = offset.y) {
            scale(width, height, pivot = Offset.Zero) {
                drawPath(grain.dark, palette.shadow, alpha = 0.22f * opacity)
                drawPath(grain.light, palette.diffuse, alpha = 0.20f * opacity)
            }
        }
    }
    drawArc(
        Brush.horizontalGradient(
            0f to Color.Transparent,
            (0.20f + 0.52f * sweep) to palette.rim.copy(alpha = 0.72f),
            1f to Color.Transparent,
            startX = offset.x,
            endX = offset.x + width,
        ),
        startAngle = 183f,
        sweepAngle = 174f,
        useCenter = false,
        topLeft = offset,
        size = ellipse,
        style = Stroke(0.78.dp.toPx()),
        alpha = opacity,
    )
}

private fun DrawScope.drawWelcomeLens(palette: WelcomePalette, t: Float) {
    val visibility = lensVisibility(t)
    if (visibility <= 0.005f) return
    val diameter = min(size.width * 0.98f, size.height * 0.65f)
    val radius = diameter / 2f
    val rise = eased(t, 0.09f, 0.255f)
    val recede = eased(t, 0.30f, 0.61f)
    val glide = eased(t, 0.11f, 0.53f)
    val top = size.height * (0.84f - 0.205f * rise + 0.155f * recede)
    val position = Offset(size.width * (0.26f + 0.45f * glide), top + radius)
    val upperLeft = position - Offset(radius, radius)
    val lens = Size(diameter, diameter)
    drawOval(
        Brush.verticalGradient(
            0f to palette.diffuse.copy(alpha = 0.18f),
            0.18f to palette.paper.copy(alpha = 0.10f),
            0.62f to palette.diffuse.copy(alpha = 0.045f),
            1f to palette.fill.copy(alpha = 0.025f),
            startY = top, endY = top + diameter,
        ),
        topLeft = upperLeft, size = lens, alpha = visibility,
    )
    drawOval(
        Brush.radialGradient(
            0f to Color.Transparent,
            0.82f to Color.Transparent,
            0.969f to palette.diffuse.copy(alpha = 0.16f),
            1f to palette.rim.copy(alpha = 0.32f),
            center = position, radius = radius,
        ),
        topLeft = upperLeft, size = lens, alpha = visibility,
    )
    drawOval(
        Brush.verticalGradient(
            0f to palette.rim.copy(alpha = 0.82f),
            0.46f to palette.diffuse.copy(alpha = 0.44f),
            0.83f to Color.Transparent,
            startY = top, endY = top + diameter,
        ),
        topLeft = upperLeft, size = lens,
        alpha = visibility,
        style = Stroke(0.88.dp.toPx()),
    )
}

private fun DrawScope.drawWelcomeIcon(icon: Drawable?, opened: Float) {
    if (opened <= 0.08f) return
    val position = Offset(center.x, size.height * 0.47f)
    val radius = min(size.width * 0.074f, 38.dp.toPx())
    val arrival = segment(opened, 0.10f, 0.58f)
    drawCurrentEnfoldIcon(icon, position, diameter = radius * 1.74f, opacity = arrival)
}

private fun DrawScope.drawWelcomeHalo(tint: Color, opened: Float) {
    if (opened <= 0f) return
    val edge = tint.copy(alpha = opened * 0.13f)
    drawRect(
        Brush.horizontalGradient(
            0f to edge, 0.062f to Color.Transparent, 0.938f to Color.Transparent, 1f to edge,
        ),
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
    val target = Offset(center.x, size.height * 0.39f)
    val origin = Offset(center.x, size.height * 0.57f)
    paperFragments.forEachIndexed { index, fragment ->
        val individual = FastOutSlowInEasing.transform(((phase - index * 0.034f) / 0.76f).coerceIn(0f, 1f))
        if (individual == 0f) return@forEachIndexed
        val destination = target + Offset(available * fragment.x, available * fragment.y)
        val rebound = sin(PI * individual).toFloat()
        val curve = Offset((index % 3 - 1) * available * 0.06f, -available * 0.075f) * rebound
        val point = origin + (destination - origin) * individual + curve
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
