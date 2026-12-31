package com.enfold.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                    EnfoldButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control) {
                        Text(stringResource(R.string.intro_enter_inbox))
                    }
                    EnfoldOutlinedButton(onClick = onFirstNote, modifier = Modifier.fillMaxWidth(), shape = ReferenceChrome.control) {
                        Text(stringResource(R.string.intro_first_note))
                    }
                    EnfoldTextButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.import_zip)) }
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
    Surface(modifier, shape = Editorial.featureShape, color = androidx.compose.ui.res.colorResource(R.color.launcher_background)) {
        Box(contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
        }
    }
}
