package com.enfold.studio.design

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.enfold.studio.R
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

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
 * The launcher cover and the mounted setup destination are siblings. The only
 * action is available immediately and freezes the scene before the rim rises.
 */
@Composable
private fun FirstLaunchArtwork(settled: Boolean, onContinue: () -> Unit) {
    val animate = !settled && launchMotionEnabled()
    val icon = rememberCurrentEnfoldIcon()
    var entering by remember { mutableStateOf(false) }
    val sequence = remember { Animatable(if (animate) 0f else 1f) }
    val handoff = remember { Animatable(0f) }
    LaunchedEffect(animate, entering) {
        if (animate && !entering) {
            sequence.animateTo(1f, tween(3480, easing = LinearEasing))
        }
    }
    LaunchedEffect(entering) {
        if (entering) {
            handoff.animateTo(1f, tween(510, easing = LinearEasing))
            onContinue()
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
            val grain = remember(short, palette.diffuse, palette.shadow) {
                if (short) null else createGlassGrain(palette.diffuse, palette.shadow)
            }
            val contour = remember { Path() }
            val glassMask = remember { Path() }
            val phrasesVisible by remember(sequence, animate, short) {
                derivedStateOf { animate && !short && sequence.value > 0.76f }
            }
            val canvasHeight = maxHeight
            val tier = glassTier(launchMotionEnabled())
            val artwork: @Composable () -> Unit = {
                Canvas(
                    Modifier.fillMaxSize().semantics { hideFromAccessibility() }
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) },
                ) {
                    drawRect(colors.background)
                    if (grain != null) {
                        val phase = sequence.value
                        val focal = Offset(center.x, size.height * 0.46f)
                        val surface = drawWelcomeHorizon(palette, if (animate) phase else 0.31f, grain, contour)
                        if (animate) {
                            drawWelcomeLens(palette, surface, grain, contour, glassMask, focal, phase)
                            drawWelcomeFragments(palette.fill, palette.paper, palette.secondary,
                                focal, segment(phase, 0.66f, 1f))
                        }
                        drawCurrentEnfoldIcon(icon, if (animate) focal else Offset(center.x, size.height * 0.35f),
                            min(size.width * 0.16f, 70.dp.toPx()),
                            if (animate) eased(phase, 0.59f, 0.73f) else 1f)
                        if (entering) drawSetupHandoff(palette, handoff.value)
                    }
                }
            }
            val foreground: @Composable BoxScope.() -> Unit = {
                if (!short) {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = colors.onBackground,
                        style = MaterialTheme.typography.displayLarge,
                        modifier = Modifier.align(Alignment.Center)
                            .graphicsLayer { alpha = if (animate) 1f - eased(sequence.value, 0.38f, 0.62f) else 1f }
                            .semantics { hideFromAccessibility() },
                    )
                }
                if (phrasesVisible) {
                    Column(
                        modifier = Modifier.align(Alignment.Center)
                            .padding(top = canvasHeight * 0.25f)
                            .widthIn(max = 380.dp).padding(horizontal = 24.dp)
                            .graphicsLayer { alpha = eased(sequence.value, 0.73f, 0.88f) },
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
                    LaunchStartButton(tier = tier, largeType = largeType) {
                        if (!entering) {
                            if (!launchMotionEnabled() || short) onContinue()
                            else entering = true
                        }
                    }
                }
            }
            if (tier == GlassTier.Flat) {
                artwork()
                foreground()
            } else {
                GlassScene(tier, backdrop = artwork, overlay = foreground)
            }
        }
    }
}

@Composable
private fun LaunchStartButton(tier: GlassTier, largeType: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme
    val shape = EnfoldDesign.pill
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current.inputMode
    LaunchedEffect(inputMode) {
        if (inputMode == InputMode.Keyboard) requester.requestFocus()
    }
    val glass = tier != GlassTier.Flat
    val fill = if (glass) Color.Transparent else color.surfaceContainerHigh
    val border = when {
        focused -> BorderStroke(2.dp, color.primary)
        glass -> null
        else -> BorderStroke(1.dp, color.outlineVariant)
    }
    // Match the dock: sample the local art, not the main screen beneath this
    // cover, with sharp foreground text drawn after the glass render pass.
    val material = if (glass) Modifier.enfoldGlass(color.surface, color.outline, { 0f }, shape = shape)
        else Modifier
    Surface(
        onClick = onClick,
        modifier = Modifier
            .widthIn(max = if (largeType) 264.dp else 208.dp).fillMaxWidth()
            .testTag(if (glass) "enfold-launch-start-glass" else "enfold-launch-start-flat")
            .semantics { role = Role.Button; testTagsAsResourceId = true }
            .focusRequester(requester),
        interactionSource = interaction,
        shape = shape,
        color = fill,
        contentColor = color.onSurface,
        border = border,
        shadowElevation = if (glass) 0.dp else 2.dp,
    ) {
        Box(
            Modifier.fillMaxWidth().then(material).heightIn(min = 64.dp)
                .padding(horizontal = EnfoldDesign.section, vertical = EnfoldDesign.small),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.launch_intro_continue),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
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

private fun createGlassGrain(diffuse: Color, shadow: Color): ImageBitmap {
    // One 512 KiB texture per appearance, generated at runtime. Keep the
    // pixel seed fixed between frames and avoid path tessellation for grain.
    val width = 512
    val height = 256
    val light = diffuse.toArgb() and 0x00FFFFFF
    val dark = shadow.toArgb() and 0x00FFFFFF
    val random = Random(714)
    val pixels = IntArray(width * height) {
        val grain = random.nextInt(100)
        when {
            grain < 30 -> ((grain * 2 + 13) shl 24) or dark
            grain > 61 -> (((grain - 61) * 2 + 8) shl 24) or light
            else -> 0
        }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private data class WelcomeSurface(val origin: Offset, val extent: Size, val highlight: Offset)

private fun DrawScope.drawWelcomeHorizon(
    palette: WelcomePalette,
    t: Float,
    grain: ImageBitmap,
    contour: Path,
): WelcomeSurface {
    val width = min(size.width * 1.20f, size.height * 1.42f)
    val height = width * 0.88f
    val rise = min(height * 0.48f, size.height * 0.26f)
    val offset = Offset((size.width - width) / 2f, size.height - rise)
    val ellipse = Size(width, height)
    val travel = eased(t, 0.08f, 0.31f) - 0.24f * eased(t, 0.32f, 0.46f)
    val gloss = offset + Offset(width * (0.20f + 0.56f * travel), height * 0.17f)
    val surface = WelcomeSurface(offset, ellipse, gloss)
    contour.reset()
    contour.addOval(Rect(offset, ellipse))
    clipPath(contour) { drawHorizonMaterial(palette, surface, grain, gloss) }
    drawArc(
        Brush.horizontalGradient(
            0f to Color.Transparent,
            (0.20f + 0.56f * travel) to palette.rim.copy(alpha = 0.72f),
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
    return surface
}

private fun DrawScope.drawHorizonMaterial(
    palette: WelcomePalette,
    surface: WelcomeSurface,
    grain: ImageBitmap,
    gloss: Offset,
    magnifyAbout: Offset? = null,
) {
    val width = surface.extent.width
    val highlight = if (magnifyAbout != null) lerp(palette.diffuse, palette.paper, 0.36f) else palette.diffuse
    val reflection = Brush.radialGradient(
        0f to highlight,
        0.25f to lerp(highlight, palette.fill, 0.38f),
        0.58f to lerp(palette.fill, palette.shadow, 0.64f),
        1f to palette.shadow,
        center = gloss,
        radius = width * (if (magnifyAbout != null) 0.47f else 0.60f),
    )
    drawRect(reflection, topLeft = surface.origin, size = surface.extent)
    val imageOffset = IntOffset(surface.origin.x.roundToInt(), surface.origin.y.roundToInt())
    val imageSize = IntSize(width.roundToInt(), (surface.extent.height * 0.52f).roundToInt())
    if (magnifyAbout == null) {
        drawImage(grain, dstOffset = imageOffset, dstSize = imageSize,
            alpha = 0.47f, filterQuality = FilterQuality.Low)
    } else {
        scale(1.28f, 1.18f, pivot = magnifyAbout) {
            drawImage(grain, dstOffset = imageOffset, dstSize = imageSize,
                alpha = 0.65f, filterQuality = FilterQuality.Low)
        }
    }
}

private fun DrawScope.drawWelcomeLens(
    palette: WelcomePalette,
    surface: WelcomeSurface,
    grain: ImageBitmap,
    bodyContour: Path,
    glassMask: Path,
    focal: Offset,
    t: Float,
) {
    if (t >= 0.79f) return
    val sweep = eased(t, 0.10f, 0.32f)
    val rebound = eased(t, 0.32f, 0.46f)
    val ascent = eased(t, 0.44f, 0.66f)
    val contract = eased(t, 0.44f, 0.62f)
    val wideRadius = min(size.width * 0.39f, size.height * 0.205f)
    val sealRadius = min(size.width * 0.082f, 36.dp.toPx())
    val radius = wideRadius + (sealRadius - wideRadius) * contract
    val lowCenter = Offset(
        size.width * (0.25f + 0.49f * sweep - 0.13f * rebound),
        surface.origin.y + wideRadius * (0.86f - 0.40f * sweep + 0.17f * rebound),
    )
    val position = lowCenter + (focal - lowCenter) * ascent
    val upperLeft = position - Offset(radius, radius)
    val lens = Size(radius * 2f, radius * 2f)
    val visibility = (0.32f + 0.68f * eased(t, 0.07f, 0.21f)) * (1f - eased(t, 0.64f, 0.79f))
    glassMask.reset()
    glassMask.addOval(Rect(upperLeft, lens))
    // The clear part of the lens stays almost unpainted. Only where it crosses
    // the body do we resample the same cached grain and displace the highlight.
    clipPath(glassMask) {
        clipPath(bodyContour) {
            val shiftedGloss = surface.highlight * 0.55f +
                (position - Offset(radius * 0.26f, radius * 0.49f)) * 0.45f
            drawHorizonMaterial(palette, surface, grain, shiftedGloss, position)
        }
    }
    drawOval(
        Brush.verticalGradient(
            0f to palette.paper.copy(alpha = 0.14f),
            0.30f to Color.Transparent,
            1f to palette.diffuse.copy(alpha = 0.025f),
            startY = upperLeft.y, endY = upperLeft.y + lens.height,
        ),
        topLeft = upperLeft, size = lens, alpha = visibility,
    )
    drawOval(
        Brush.linearGradient(
            0f to palette.rim.copy(alpha = 0.91f),
            0.47f to palette.diffuse.copy(alpha = 0.48f),
            0.86f to Color.Transparent,
            start = upperLeft,
            end = upperLeft + Offset(lens.width * 0.72f, lens.height),
        ),
        topLeft = upperLeft, size = lens,
        alpha = visibility,
        style = Stroke(0.95.dp.toPx()),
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

private fun DrawScope.drawWelcomeFragments(
    ink: Color, soft: Color, secondary: Color, origin: Offset, phase: Float,
) {
    if (phase <= 0f) return
    val available = min(size.width, size.height * 0.82f)
    val target = Offset(center.x, size.height * 0.34f)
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
