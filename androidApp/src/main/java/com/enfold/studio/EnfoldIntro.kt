package com.enfold.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*

@Composable
internal fun EnfoldIntro(onDismiss: () -> Unit, onFirstNote: () -> Unit, onRestore: () -> Unit) {
    EnfoldTheme(dynamic = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                val wide = maxWidth >= 760.dp && LocalDensity.current.fontScale < 1.6f
                val short = maxHeight < 550.dp
                val actions: @Composable () -> Unit = {
                    Text(stringResource(R.string.app_name), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.intro_headline), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.intro_body), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control) {
                        Text(stringResource(R.string.intro_enter_inbox))
                    }
                    OutlinedButton(onClick = onFirstNote, modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control) {
                        Text(stringResource(R.string.intro_first_note))
                    }
                    TextButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.import_zip)) }
                }
                if (wide) {
                    Row(Modifier.widthIn(max = 920.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(Editorial.section), horizontalArrangement = Arrangement.spacedBy(Editorial.section)) {
                        SetupIllustration(Modifier.weight(1f).aspectRatio(1.1f))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) { actions() }
                    }
                } else {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(Editorial.edge), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        SetupIllustration(Modifier.fillMaxWidth().height(if (short) 100.dp else 164.dp))
                        actions()
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupIllustration(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = Editorial.featureShape, color = colors.surfaceContainer) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(Editorial.edge)) {
                val w = size.width
                val h = size.height
                val r = h * 0.10f
                drawRoundRect(colors.primaryContainer, Offset(w * 0.12f, h * 0.11f),
                    Size(w * 0.62f, h * 0.68f), CornerRadius(r))
                drawRoundRect(colors.tertiaryContainer, Offset(w * 0.24f, h * 0.20f),
                    Size(w * 0.65f, h * 0.72f), CornerRadius(r))
                val seam = Path().apply {
                    moveTo(w * 0.24f, h * 0.55f)
                    lineTo(w * 0.58f, h * 0.72f)
                    lineTo(w * 0.89f, h * 0.55f)
                    lineTo(w * 0.89f, h * 0.76f)
                    lineTo(w * 0.58f, h * 0.91f)
                    lineTo(w * 0.24f, h * 0.76f)
                    close()
                }
                drawPath(seam, colors.primary.copy(alpha = 0.14f))
            }
            Icon(painterResource(R.drawable.ic_nav_inbox), contentDescription = null,
                modifier = Modifier.size(42.dp), tint = colors.onTertiaryContainer)
        }
    }
}
