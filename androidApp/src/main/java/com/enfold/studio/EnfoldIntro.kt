package com.enfold.studio

import com.enfold.studio.design.EnfoldDesign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun EnfoldIntro(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(painterResource(R.drawable.ic_nav_inbox), contentDescription = null, modifier = Modifier.size(48.dp))
        },
        title = { Text(stringResource(R.string.intro_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.intro_body))
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.intro_continue)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.intro_skip)) }
        },
        shape = EnfoldDesign.card,
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
    )
}
