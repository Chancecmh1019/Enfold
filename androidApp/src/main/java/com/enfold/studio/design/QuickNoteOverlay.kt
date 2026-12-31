package com.enfold.studio.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.enfold.studio.R

/** A scrim and floating composer; editing and persistence belong to the capture model. */
@Composable
internal fun QuickNoteOverlay(
    value: String,
    onChange: (String) -> Unit,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onVoice: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.quick_note_hint)
    val title = stringResource(R.string.add_text)
    val voiceLabel = stringResource(R.string.voice)
    val saveLabel = stringResource(R.string.save)
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
        val dim = if (colors.background.luminance() < 0.2f) 0.20f else 0.62f
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            focus.requestFocus()
            withFrameNanos { }
            keyboard?.show()
        }
        Box(
            Modifier.fillMaxSize().background(colors.scrim.copy(alpha = dim))
                .safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .enfoldReveal(Unit, lift = EnfoldDesign.small)
                    .padding(horizontal = EnfoldDesign.section)
                    .padding(bottom = EnfoldDesign.large)
                    .verticalScroll(rememberScrollState()).semantics { paneTitle = title },
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = EnfoldDesign.card,
                    color = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                ) {
                    Row(
                        Modifier.heightIn(min = 58.dp).padding(horizontal = EnfoldDesign.small, vertical = EnfoldDesign.tiny),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EnfoldTooltip(voiceLabel) {
                            EnfoldIconButton(enabled = !busy, onClick = { keyboard?.hide(); onVoice() }) {
                                Icon(painterResource(R.drawable.ic_mic), voiceLabel)
                            }
                        }
                        BasicTextField(
                            value = value,
                            onValueChange = onChange,
                            enabled = !busy,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            modifier = Modifier.weight(1f).focusRequester(focus)
                                .padding(vertical = EnfoldDesign.medium, horizontal = EnfoldDesign.tiny)
                                .semantics { contentDescription = hint }.testTag("quick_note_input"),
                            decorationBox = { field ->
                                Box {
                                    if (value.isEmpty()) Text(hint, color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge)
                                    field()
                                }
                            },
                        )
                        EnfoldTooltip(saveLabel) {
                            EnfoldFilledIconButton(
                                enabled = value.isNotBlank() && !busy,
                                onClick = onSave,
                                modifier = Modifier.size(48.dp).testTag("quick_note_save"),
                            ) {
                                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Icon(painterResource(R.drawable.ic_quick_note_submit), saveLabel)
                            }
                        }
                    }
                }
                if (error != null) {
                    Surface(shape = EnfoldDesign.input, color = colors.errorContainer,
                        contentColor = colors.onErrorContainer) {
                        Text(error, Modifier.padding(EnfoldDesign.medium), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                EnfoldTextButton(enabled = !busy, onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = EnfoldDesign.dark.onSurface)) {
                    Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
