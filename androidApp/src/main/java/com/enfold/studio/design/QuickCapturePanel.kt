package com.enfold.studio.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enfold.studio.R

/** Direct capture shortcuts, distinct from the complete add menu. */
@Composable
internal fun QuickCapturePanel(enabled: Boolean, onNote: () -> Unit, onPhoto: () -> Unit, onVoice: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.6f
    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.padding(EnfoldDesign.medium)) {
            val narrow = maxWidth < 300.dp || largeText
            Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(stringResource(R.string.quick_capture_heading), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val primary: @Composable (Modifier) -> Unit = { m ->
                    EnfoldButton(onClick = onNote, enabled = enabled, shape = EnfoldDesign.card,
                        modifier = m.heightIn(min = 52.dp), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        Icon(painterResource(R.drawable.ic_widget_text), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(EnfoldDesign.small))
                        Text(stringResource(R.string.quick_capture_note))
                    }
                }
                val secondary: @Composable RowScope.() -> Unit = {
                    QuickCaptureSecondary(R.string.take_photo, R.drawable.ic_take_photo, enabled, Modifier.weight(1f), onPhoto)
                    QuickCaptureSecondary(R.string.voice, R.drawable.ic_mic, enabled, Modifier.weight(1f), onVoice)
                }
                if (narrow) {
                    primary(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                        content = secondary)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                        primary(Modifier.weight(1.35f))
                        secondary()
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCaptureSecondary(label: Int, icon: Int, enabled: Boolean, modifier: Modifier, run: () -> Unit) {
    EnfoldFilledTonalButton(onClick = run, enabled = enabled, shape = EnfoldDesign.card,
        modifier = modifier.heightIn(min = 52.dp),
        contentPadding = PaddingValues(horizontal = EnfoldDesign.tiny, vertical = EnfoldDesign.small)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
            Icon(painterResource(icon), null, Modifier.size(18.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
