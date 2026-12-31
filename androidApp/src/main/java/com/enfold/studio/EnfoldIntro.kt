package com.enfold.studio

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*

@Composable
internal fun EnfoldIntro(onDismiss: () -> Unit, onFirstNote: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { appearancePreferences(context) }
    var appearance by rememberSaveable { mutableStateOf(false) }
    var wallpaper by rememberSaveable { mutableStateOf(preferences.getBoolean(DYNAMIC_COLOR, false)) }
    var glass by rememberSaveable { mutableStateOf(preferences.getBoolean(ADAPTIVE_GLASS, false)) }
    val canCustomize = Build.VERSION.SDK_INT >= 31
    val initialColors = preferences.getBoolean(DYNAMIC_COLOR, false)
    fun applyAppearance() {
        if (canCustomize) {
            preferences.edit().putBoolean(DYNAMIC_COLOR, wallpaper)
                .putBoolean(ADAPTIVE_GLASS, glass).apply()
        }
    }
    BackHandler(enabled = appearance) { appearance = false }
    EnfoldTheme(if (appearance) wallpaper && canCustomize else initialColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                val wide = maxWidth >= 760.dp && LocalDensity.current.fontScale < 1.6f
                val short = maxHeight < 550.dp
                AnimatedContent(
                    targetState = appearance,
                    transitionSpec = { fadeIn(Editorial.settle()) togetherWith fadeOut(Editorial.settle()) },
                    modifier = Modifier.widthIn(max = if (wide) 920.dp else 560.dp).fillMaxWidth(),
                    label = "First launch",
                ) { settings ->
                    val words: @Composable () -> Unit = {
                        if (settings) {
                            Text(stringResource(R.string.intro_setup_title), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.intro_appearance_body),
                                style = MaterialTheme.typography.bodyLarge)
                            if (canCustomize) {
                                Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                    Column(Modifier.fillMaxWidth().padding(EnfoldDesign.medium)) {
                                        SetupToggle(R.string.dynamic_color, wallpaper, { wallpaper = it })
                                        SetupToggle(R.string.adaptive_glass, glass, { glass = it })
                                    }
                                }
                            }
                            Button(onClick = { applyAppearance(); onDismiss() },
                                modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control, contentPadding = ReferenceChrome.buttonPadding) {
                                Text(stringResource(R.string.intro_apply_appearance))
                            }
                            FilledTonalButton(onClick = { applyAppearance(); onFirstNote() },
                                modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control, contentPadding = ReferenceChrome.buttonPadding) {
                                Text(stringResource(R.string.intro_first_note))
                            }
                            TextButton(onClick = { appearance = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.back))
                            }
                        } else {
                            Text(stringResource(R.string.app_name), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.intro_headline),
                                style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(R.string.intro_body),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { appearance = true }, modifier = Modifier.fillMaxWidth(),
                                shape = ReferenceChrome.control, contentPadding = ReferenceChrome.buttonPadding) {
                                Text(stringResource(R.string.intro_begin_setup))
                            }
                            FilledTonalButton(onClick = onRestore, modifier = Modifier.fillMaxWidth(),
                                shape = ReferenceChrome.control, contentPadding = ReferenceChrome.buttonPadding) {
                                Text(stringResource(R.string.import_zip))
                            }
                            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.intro_skip))
                            }
                        }
                    }
                    if (wide) {
                        Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Editorial.section),
                            horizontalArrangement = Arrangement.spacedBy(Editorial.section),
                            verticalAlignment = Alignment.CenterVertically) {
                            SetupIllustration(Modifier.weight(1f).aspectRatio(1.1f))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                words()
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Editorial.edge),
                            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                            SetupIllustration(Modifier.fillMaxWidth().height(if (short) 100.dp else 164.dp))
                            words()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupToggle(label: Int, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp).padding(EnfoldDesign.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(value, onCheckedChange = null)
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
