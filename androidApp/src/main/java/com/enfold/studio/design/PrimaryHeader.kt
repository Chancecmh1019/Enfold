package com.enfold.studio.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal class PrimaryTitleMetrics(val expanded: Dp, val compact: Dp) {
    val travel = expanded - compact
}

@Composable
internal fun primaryTitleMetrics(short: Boolean): PrimaryTitleMetrics {
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val compact = Editorial.primaryTitleCompact + 24.dp * (scale - 1f)
    val expanded = if (short) compact else Editorial.primaryTitleExpanded + 34.dp * (scale - 1f)
    return PrimaryTitleMetrics(expanded, compact)
}

/** The list owns the scroll position; the title follows only distance actually consumed. */
@Composable
internal fun PrimaryHeaderLayout(
    title: Int,
    metrics: PrimaryTitleMetrics,
    scrollDistancePx: Int,
    showTitle: Boolean = true,
    body: @Composable () -> Unit,
    controls: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val travel = with(LocalDensity.current) { scrollDistancePx.toDp() }.coerceIn(0.dp, metrics.travel)
    val fraction = if (metrics.travel > 0.dp) (travel / metrics.travel).coerceIn(0f, 1f) else 1f
    val scrolled = scrollDistancePx > 0
    val tier = glassTier(true)
    val shape = RoundedCornerShape(
        bottomStart = Editorial.primaryTitleCorner * fraction,
        bottomEnd = Editorial.primaryTitleCorner * fraction,
    )
    val header: @Composable () -> Unit = {
        val material = if (!scrolled || tier == GlassTier.Flat) {
            Modifier.background(if (scrolled) colors.surfaceContainer else colors.background)
        } else {
            Modifier.frostedHeader(colors.surfaceContainer)
        }
        Column(
            Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.testTag("primary-header-overlay")
                .clip(shape).then(material).pointerInput(Unit) {
                    // Controls handle their own taps. The material must not activate content behind it.
                    detectTapGestures(onTap = {})
                },
        ) {
            if (showTitle) Box(
                Modifier.fillMaxWidth().height(metrics.expanded - travel)
                    .padding(horizontal = Editorial.primaryTitleEdge)
                    .padding(bottom = Editorial.primaryTitleBreathingRoom),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(
                    stringResource(title),
                    modifier = Modifier.semantics { heading() },
                    style = lerp(MaterialTheme.typography.headlineLarge, MaterialTheme.typography.titleLarge, fraction),
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                )
            }
            controls?.invoke()
        }
    }
    if (tier == GlassTier.Flat) {
        Box(Modifier.fillMaxSize()) { body(); header() }
    } else {
        GlassScene(GlassTier.Frosted, backdrop = body) { header() }
    }
}
