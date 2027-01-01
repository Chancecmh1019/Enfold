package com.enfold.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldFilledTonalButton
import com.enfold.studio.design.EnfoldOutlinedButton

@Composable
internal fun AboutEnfoldSheet(
    dismiss: () -> Unit, openPrivacy: () -> Unit, openLicenses: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember(context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName.orEmpty() + " (" + androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) + ")"
    }
    val replayIntro = LocalEnfoldPreferenceActions.current?.replayIntro
    ScrollDialog(stringResource(R.string.about_action), dismiss, centerTitle = true) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            // The launcher foreground is dark artwork designed to sit on a light tile.
            Surface(shape = EnfoldDesign.card, color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.size(76.dp).clip(EnfoldDesign.card), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                        modifier = Modifier.requiredSize(118.dp))
                }
            }
            Text(stringResource(R.string.enfold_version, version),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                EnfoldFilledTonalButton(onClick = openPrivacy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.privacy_policy), textAlign = TextAlign.Center)
                }
                EnfoldOutlinedButton(onClick = openLicenses, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.third_party_licenses), textAlign = TextAlign.Center)
                }
                if (replayIntro != null) EnfoldOutlinedButton(onClick = { dismiss(); replayIntro() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.settings_replay_intro), textAlign = TextAlign.Center)
                }
            }
        }
    }
}
