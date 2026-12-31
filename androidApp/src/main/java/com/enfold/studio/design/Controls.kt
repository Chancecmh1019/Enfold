package com.enfold.studio.design

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnfoldTooltip(label: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WallIconAction(icon: Int, label: Int, action: () -> Unit) {
    val description = stringResource(label)
    val interaction = remember { MutableInteractionSource() }
    EnfoldTooltip(description) {
        CompositionLocalProvider(LocalRippleConfiguration provides null) {
            EnfoldFilledTonalIconButton(onClick = action, modifier = Modifier.size(ReferenceChrome.target),
                shape = CircleShape, interactionSource = interaction) {
                Icon(painterResource(icon), contentDescription = description)
            }
        }
    }
}
