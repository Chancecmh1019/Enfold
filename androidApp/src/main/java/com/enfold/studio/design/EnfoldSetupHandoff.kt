package com.enfold.studio.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility

/** Uses the same directional slide as opening or closing an Enfold collection. */
@Composable
internal fun EnfoldSetupHandoff(
    guideVisible: Boolean,
    onWorkspaceReady: () -> Unit,
    content: @Composable (guide: Boolean) -> Unit,
) {
    val transition = updateTransition(guideVisible, label = "Setup to Inbox")
    val moving = transition.currentState != transition.targetState
    val workspaceReady = rememberUpdatedState(onWorkspaceReady)
    LaunchedEffect(transition.currentState, transition.targetState) {
        if (!transition.currentState && !transition.targetState) workspaceReady.value()
    }
    Box(Modifier.fillMaxSize().clipToBounds()) {
        transition.AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (launchMotionEnabled()) collectionPageSlide(opening = !targetState)
                else EnterTransition.None togetherWith ExitTransition.None
            },
        ) { guide ->
            Box(Modifier.fillMaxSize().then(
                if (moving) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier,
            )) {
                content(guide)
            }
        }
        if (moving) {
            BackHandler(onBack = {})
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}
