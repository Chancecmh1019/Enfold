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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay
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

private enum class OpeningStage { Waiting, Reveal, Enter, Handoff }

private const val LIFT_THRESHOLD = 0.64f

/**
 * The launcher cover and the mounted setup destination are siblings. Lifting
 * the lens draws the same scene; tapping Enter removes the cover, not a route.
 */
@Composable
private fun FirstLaunchArtwork(settled: Boolean, onContinue: () -> Unit) {
    val animate = launchMotionEnabled()
    val icon = rememberCurrentEnfoldIcon()
    var stage by remember { mutableStateOf(if (settled || !animate) OpeningStage.Enter else OpeningStage.Waiting) }
    var pull by remember { mutableFloatStateOf(0f) }
    var returning by remember { mutableStateOf(false) }
    val lift = remember { Animatable(0f) }
    val handoff = remember { Animatable(0f) }
    val gestures = rememberCoroutineScope()
    LaunchedEffect(stage) {
        when (stage) {
            OpeningStage.Reveal -> {
                lift.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
                delay(1370)
                lift.animateTo(0f, tween(600, easing = FastOutSlowInEasing))
                pull = 0f
                stage = OpeningStage.Enter
            }
            OpeningStage.Handoff -> {
                handoff.animateTo(1f, tween(510, easing = LinearEasing))
                onContinue()
            }
            else -> Unit
        }
    }
    fun beginReveal() {
        gestures.launch {
            lift.snapTo(pull)
            stage = OpeningStage.Reveal
        }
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
            Modifier.fillMaxSize()
                .graphicsLayer {
                    // Keep the setup under the same cover until the glass edge
                    // has passed, then let it fade through without a second route.
                    alpha = 1f - eased(handoff.value, 0.12f, 1f)
                }
                .background(colors.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val short = maxHeight < (if (largeType) 520.dp else 410.dp)
            val waiting = stage == OpeningStage.Waiting && !short
            val reveal = stage == OpeningStage.Reveal && !short
            val canvasHeight = maxHeight
            Canvas(
                Modifier.fillMaxSize().semantics { hideFromAccessibility() }
                    .pointerInput(waiting) {
                        if (!waiting) {
                            detectTapGestures(onTap = {})
                            return@pointerInput
                        }
                        val travel = size.height * 0.36f
                        var tracking = false
                        fun returnLens() {
                            if (!tracking) return
                            tracking = false
                            gestures.launch {
                                lift.snapTo(pull)
                                returning = true
                                lift.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                pull = 0f
                                returning = false
                            }
                        }
                        detectVerticalDragGestures(
                            onDragStart = { start ->
                                tracking = !returning && start.y >= size.height * 0.66f &&
                                    start.x in (size.width * 0.08f)..(size.width * 0.92f)
                            },
                            onDragCancel = { returnLens() },
                            onDragEnd = {
                                if (tracking && pull >= LIFT_THRESHOLD) beginReveal()
                                else returnLens()
                            },
                        ) { change, amount ->
                            if (tracking) {
                                change.consume()
                                pull = (pull - amount / travel).coerceIn(0f, 1f)
                            }
                        }
                    },
            ) {
                if (!short) {
                    val raised = when {
                        reveal || returning -> lift.value
                        waiting -> pull
                        else -> 0f
                    }
                    val fragments = eased(raised, 0.26f, 0.97f)
                    drawWelcomeHorizon(palette, raised * 0.56f, grain, contour)
                    drawWelcomeLens(palette, raised)
                    drawWelcomeFragments(palette.fill, palette.paper, palette.secondary, fragments)
                    drawWelcomeHalo(palette.fill, fragments)
                    drawCurrentEnfoldIcon(icon, Offset(center.x, size.height * 0.35f),
                        min(size.width * 0.18f, 78.dp.toPx()), 1f - 0.18f * fragments)
                    if (stage == OpeningStage.Handoff) drawSetupHandoff(palette, handoff.value)
                }
            }
            if (!short) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = colors.onBackground,
                    style = MaterialTheme.typography.displayLarge,
                    modifier = Modifier.align(Alignment.Center)
                        .graphicsLayer {
                            val raised = if (reveal || returning) lift.value else pull
                            alpha = 1f - eased(raised, 0.06f, 0.52f)
                        }
                        .semantics { hideFromAccessibility() },
                )
            }
            if (reveal) {
                Column(
                    modifier = Modifier.align(Alignment.Center)
                        .padding(top = canvasHeight * 0.18f)
                        .widthIn(max = 380.dp).padding(horizontal = 24.dp)
                        .graphicsLayer { alpha = eased(lift.value, 0.79f, 0.98f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    listOf(R.string.launch_intro_label_capture, R.string.launch_intro_label_find,
                        R.string.launch_intro_label_local).forEach { phrase ->
                        Text(stringResource(phrase), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                    }
                }
            }
            if (waiting) {
                Button(
                    onClick = { if (!returning) beginReveal() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .graphicsLayer { alpha = 1f - eased(pull, 0.06f, 0.48f) },
                ) { Text(stringResource(R.string.launch_intro_lift)) }
            }
            if (short || stage == OpeningStage.Enter || stage == OpeningStage.Handoff) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 380.dp)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (short) {
                        Text(stringResource(R.string.launch_intro_title),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
                    }
                    Button(onClick = {
                        if (!animate || short) onContinue()
                        else stage = OpeningStage.Handoff
                    }) { Text(stringResource(R.string.launch_intro_continue)) }
                }
            }
            TextButton(
                onClick = onContinue,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            ) { Text(stringResource(R.string.launch_intro_skip)) }
        }
    }
}

private fun DrawScope.drawSetupHandoff(palette: WelcomePalette, phase: Float) {
    val width = size.width * 2.48f
    val height = min(size.height * 0.70f, width)
    val top = size.height * (0.83f - eased(phase, 0f, 0.84f))
    val x = (size.width - width) / 2f
    val arc = Size(width, height)
    val origin = Offset(x, top)
    drawOval(
        Brush.verticalGradient(
            0f to palette.diffuse.copy(alpha = 0.43f),
            0.22f to palette.paper.copy(alpha = 0.24f),
            0.64f to Color.Transparent,
            startY = top, endY = top + height,
        ),
        topLeft = origin, size = arc,
    )
    drawArc(
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, palette.rim, Color.Transparent),
            startX = x, endX = x + width,
        ),
        startAngle = 185f, sweepAngle = 170f, useCenter = false, topLeft = origin,
        size = arc, style = Stroke(1.5.dp.toPx()),
    )
}

private fun segment(t: Float, start: Float, end: Float) =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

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
    repeat(4600) { index ->
        val x = random.nextFloat()
        val y = random.nextFloat() * 0.52f
        val radius = 0.00043f + random.nextFloat() * 0.00062f
        val point = Rect(x - radius, y - radius, x + radius, y + radius)
        (if (index % 3 == 0) light else dark).addOval(point)
    }
    return GlassGrain(light, dark)
}

private fun DrawScope.drawWelcomeHorizon(
    palette: WelcomePalette,
    t: Float,
    grain: GlassGrain,
    contour: Path,
) {
    val width = min(size.width * 1.20f, size.height * 1.42f)
    val height = width * 0.88f
    val rise = min(height * 0.48f, size.height * 0.26f)
    val crest = size.height - rise
    val offset = Offset((size.width - width) / 2f, crest)
    val ellipse = Size(width, height)
    val sweep = eased(t, 0.02f, 0.56f)
    val projection = Offset(width * (0.22f + 0.52f * sweep), height * (0.23f - 0.07f * sweep))
    val gloss = offset + projection
    val reflection = Brush.radialGradient(
        0f to palette.diffuse,
        0.25f to lerp(palette.diffuse, palette.fill, 0.38f),
        0.58f to lerp(palette.fill, palette.shadow, 0.64f),
        1f to palette.shadow,
        center = gloss,
        radius = width * 0.60f,
    )
    drawOval(reflection, topLeft = offset, size = ellipse)
    contour.reset()
    contour.addOval(Rect(offset, ellipse))
    clipPath(contour) {
        translate(left = offset.x, top = offset.y) {
            scale(width, height, pivot = Offset.Zero) {
                drawPath(grain.dark, palette.shadow, alpha = 0.34f)
                drawPath(grain.light, palette.diffuse, alpha = 0.30f)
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
    )
}

private fun DrawScope.drawWelcomeLens(palette: WelcomePalette, t: Float) {
    val visibility = 0.68f + 0.32f * eased(t, 0f, 0.42f)
    val diameter = min(size.width * 0.98f, size.height * 0.62f)
    val radius = diameter / 2f
    // Linear vertical travel keeps the circular edge under the moving finger.
    val top = size.height * (0.76f - 0.36f * t)
    val glide = eased(t, 0.32f, 1f)
    val position = Offset(size.width * (0.44f + 0.11f * glide), top + radius)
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
