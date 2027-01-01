package com.enfold.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/**
 * Optional editorial artwork, never a control or an alternative to a step's title.
 * Vector resources are compiled into the APK; choosing a light or dark app palette
 * also chooses the corresponding artwork without changing the system theme.
 */
@Composable
internal fun OnboardingPeep(stage: IntroStage, compact: Boolean) {
    val art = when (stage) {
        IntroStage.Language -> return
        IntroStage.Welcome -> R.drawable.onboarding_peep_welcome_light to R.drawable.onboarding_peep_welcome_dark
        IntroStage.Capture -> R.drawable.onboarding_peep_capture_light to R.drawable.onboarding_peep_capture_dark
        IntroStage.Permissions -> R.drawable.onboarding_peep_permissions_light to R.drawable.onboarding_peep_permissions_dark
        IntroStage.Appearance -> R.drawable.onboarding_peep_appearance_light to R.drawable.onboarding_peep_appearance_dark
        IntroStage.Models -> R.drawable.onboarding_peep_models_light to R.drawable.onboarding_peep_models_dark
        IntroStage.Restore -> R.drawable.onboarding_peep_restore_light to R.drawable.onboarding_peep_restore_dark
        IntroStage.Ready -> R.drawable.onboarding_peep_ready_light to R.drawable.onboarding_peep_ready_dark
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(if (dark) art.second else art.first),
            contentDescription = null,
            modifier = Modifier.widthIn(max = 344.dp).fillMaxWidth().height(if (compact) 72.dp else 124.dp),
            contentScale = ContentScale.Fit,
        )
    }
}
