package com.enfold.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import com.enfold.studio.design.EnfoldTheme
import com.enfold.studio.design.ReferenceMotion
import com.enfold.studio.design.launchMotionEnabled
import kotlinx.coroutines.delay

/** Cover the old localized composition, then reveal the same route after Android recreates it. */
@Composable
internal fun LanguageChangeHandoff(
    pending: EnfoldLanguage?,
    revealInitially: Boolean,
    apply: (EnfoldLanguage) -> Boolean,
    finish: () -> Unit,
    content: @Composable () -> Unit,
) {
    val cover = remember { Animatable(if (revealInitially) 1f else 0f) }
    val applyCurrent = rememberUpdatedState(apply)
    val finishCurrent = rememberUpdatedState(finish)
    LaunchedEffect(pending) {
        if (pending != null) {
            if (launchMotionEnabled()) cover.animateTo(1f, tween(durationMillis = 120))
            if (applyCurrent.value(pending) && launchMotionEnabled()) {
                // System-default and an explicit setting can resolve to the same configuration.
                // The previous Activity must reveal itself if Android doesn't recreate it.
                delay(180)
            }
        }
        if (launchMotionEnabled() && cover.value > 0f) cover.animateTo(0f, ReferenceMotion.reveal())
        else cover.snapTo(0f)
        if (pending != null) finishCurrent.value()
    }

    val covering = pending != null || cover.value > 0f
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(
            if (covering) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier,
        )) {
            content()
        }
        if (covering) EnfoldTheme(dynamic = true) {
            Box(Modifier.fillMaxSize()
                .graphicsLayer { alpha = cover.value }
                .background(MaterialTheme.colorScheme.background)
                .semantics { hideFromAccessibility() }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                })
        }
    }
}
