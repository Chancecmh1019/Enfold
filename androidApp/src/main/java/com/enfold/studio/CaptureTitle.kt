package com.enfold.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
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
    if (row.kind == "image") {
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        val created = remember(row.created, locale) {
            java.time.format.DateTimeFormatter.ofPattern("M/d HH:mm", locale)
                .format(java.time.Instant.ofEpochMilli(row.created).atZone(java.time.ZoneId.systemDefault()))
        }
        return stringResource(R.string.capture_image_title, created)
    }
    return if (progress?.working == true) stringResource(R.string.capture_title_generating) else null
}

internal fun effectiveCaptureTitle(title: String, name: String?, text: String?, progress: CaptureTitleProgress?): String? =
    userCaptureTitle(title, name, text) ?: progress?.title
