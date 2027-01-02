package com.enfold.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import kotlinx.coroutines.flow.flowOf

internal data class CaptureTitleProgress(val title: String?, val working: Boolean)

internal fun userCaptureTitle(title: String, name: String?, text: String?): String? {
    val firstLine = text?.lineSequence()?.firstOrNull()?.take(120)
    // Existing capture records seed their title from the attachment name or first line.
    // A different stored title takes precedence, and is never overwritten by this projection.
    return title.takeIf { it.isNotBlank() && it != name && it != firstLine }
}

@Composable
internal fun captureTitleProgress(row: Capture, model: CaptureModel): CaptureTitleProgress? {
    val canGenerate = LocalReleaseCapabilities.current.mayGenerate(row)
    val observe = row.allowsOrganization() && userCaptureTitle(row.title, row.name, row.text) == null
    val stream = remember(row.id, model, observe) {
        if (observe) model.automaticOrganizer.observeTitle(row.id) else flowOf(null)
    }
    return key(row.id, model, observe) {
        stream.collectAsState(initial = null).value.takeIf { observe }?.let {
            if (canGenerate) it else it.copy(working = false)
        }
    }
}

@Composable
internal fun shownCaptureTitle(row: Capture, progress: CaptureTitleProgress?): String? {
    effectiveCaptureTitle(row.title, row.name, row.text, progress)?.let { return it }
    if (progress?.working == true) return null
    if (row.kind == "image") {
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        val created = remember(row.created, locale) {
            java.time.format.DateTimeFormatter.ofPattern("M/d HH:mm", locale)
                .format(java.time.Instant.ofEpochMilli(row.created).atZone(java.time.ZoneId.systemDefault()))
        }
        return stringResource(R.string.capture_image_title, created)
    }
    return null
}

internal fun effectiveCaptureTitle(title: String, name: String?, text: String?, progress: CaptureTitleProgress?): String? =
    userCaptureTitle(title, name, text) ?: progress?.title

internal fun showCaptureTitlePlaceholder(title: String?, progress: CaptureTitleProgress?): Boolean =
    title == null && progress?.working == true

/** Static placeholder matching the title slot; never blur or replace the original source. */
@Composable
internal fun CaptureTitlePlaceholder(modifier: Modifier = Modifier, height: Dp = 24.dp) {
    val label = stringResource(R.string.capture_title_generating)
    val scale = LocalDensity.current.fontScale
    val tint = LocalContentColor.current.copy(alpha = 0.18f)
    Box(
        modifier.fillMaxWidth().height(height * scale).semantics { contentDescription = label },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth(0.66f).height(height * 0.5f * scale)
            .blur(2.dp).background(tint, EnfoldDesign.pill))
    }
}
