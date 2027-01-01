package com.enfold.studio

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalReleaseCapabilities = compositionLocalOf { ReleaseCapabilities.Unavailable }

/** Probe actual local assets/runtime once at the screen root rather than using flavor names as evidence. */
@Composable
internal fun rememberReleaseCapabilities(): ReleaseCapabilities {
    val context = LocalContext.current.applicationContext
    val capabilities by produceState(ReleaseCapabilities.Unavailable, context) {
        SmartModelRuntime.get(context).verified.collect {
            value = probeReleaseCapabilities(context)
        }
    }
    return capabilities
}

internal suspend fun probeReleaseCapabilities(context: Context): ReleaseCapabilities = withContext(Dispatchers.IO) {
    val organizer = LocalSummary.unavailable(context) == null
    // Only the existing preview variant may provide a packaged speech asset.
    // Release checks only for a compatible model already prepared on this device.
    val preparedSpeech = ModelFiles(File(context.filesDir, "models")).packages()
        .any { it.name == BundledVoicePreview.sha && File(it, "package").length() == 43_898_754L }
    val speech = preparedSpeech || ((BuildConfig.BUILD_TYPE == "preview" || BuildConfig.PLAY_AI_DELIVERY) && BundledVoicePreview.available(context))
    ReleaseCapabilities.from(BuildConfig.BUILD_TYPE, organizer, speech)
}
