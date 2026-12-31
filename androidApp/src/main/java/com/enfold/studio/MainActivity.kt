package com.enfold.studio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private val model: CaptureModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val lightBars = !isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
            val folds = remember {
                WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { layout ->
                    layout.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }
                }
            }
            val fold by folds.collectAsState(initial = null)
            EnfoldScreen(model, fold)
        }
        if (savedInstanceState == null) model.capture(intent)
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    override fun onStop() {
        model.flushDraft()
        model.flushDetailEdits()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.capture(intent)
    }
}
