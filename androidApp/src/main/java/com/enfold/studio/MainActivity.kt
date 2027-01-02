package com.enfold.studio

import com.enfold.studio.design.EnfoldLaunchHandoff
import com.enfold.studio.design.EnfoldLaunchScene
import com.enfold.studio.design.EnfoldTheme
import com.enfold.studio.design.isEnfoldLauncherEntry
import com.enfold.studio.design.launchMotionEnabled
import com.enfold.studio.design.appearancePreferences
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val ACTION_CAPTURE_MENU = "com.enfold.studio.action.CAPTURE_MENU"

class MainActivity : ComponentActivity() {
    private val model: CaptureModel by viewModels()
    private val introPreferences by lazy { appearancePreferences(this) }
    private var preferences by mutableStateOf(EnfoldPreferences())
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        reloadPreferences()
    }
    private val preferenceActions = EnfoldPreferenceActions(
        update = { change ->
            val current = EnfoldPreferences.decode(introPreferences.all)
            persistEnfoldPreferences(introPreferences, current, change(current))
            reloadPreferences()
        },
        replayIntro = {
            introVisible = true
            launchScene = EnfoldLaunchScene.FirstRun
        },
    )
    private var launchScene by mutableStateOf<EnfoldLaunchScene?>(null)
    private var introVisible by mutableStateOf(false)
    private var firstNoteAfterIntro = false
    private var pendingLanguage by mutableStateOf<EnfoldLanguage?>(null)
    private var appliedLanguage: EnfoldLanguage? = null
    private var pendingWebLink by mutableStateOf<String?>(null)
    private var captureMenuRequested by mutableStateOf(false)
    private var pendingPhoto: File? = null
    private val widgetPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) openAttachment { contentResolver.fileInput(uri, "photo") }
    }
    private val widgetFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openAttachment { contentResolver.fileInput(uri, "file") }
    }
    private val welcomeRestore = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.inspectBackup(uri)
    }

    private fun finishIntro(openFirstNote: Boolean = false) {
        if (!introVisible) return
        firstNoteAfterIntro = openFirstNote
        introPreferences.edit().putBoolean(INTRO_SEEN, true).apply()
        introVisible = false
    }

    private fun openRequestedFirstNote() {
        if (firstNoteAfterIntro) {
            firstNoteAfterIntro = false
            model.openDraft()
        }
    }

    private fun showFirstLauncherOpening(): Boolean {
        if (introPreferences.getBoolean(INTRO_SEEN, false) ||
            introPreferences.getBoolean(FIRST_LAUNCH_PLAYED, false)
        ) return false
        introVisible = true
        launchScene = EnfoldLaunchScene.FirstRun
        introPreferences.edit().putBoolean(FIRST_LAUNCH_PLAYED, true).apply()
        return true
    }

    private fun applyLanguage(language: EnfoldLanguage): Boolean {
        val changed = EnfoldAppLanguages.change(this, language)
        if (changed) refreshCaptureWidgetLanguage(applicationContext)
        else model.platformFailure(R.string.app_language_change_failed)
        return changed
    }

    private fun requestLanguage(language: EnfoldLanguage) {
        if (pendingLanguage != null || EnfoldAppLanguages.selected(this) == language) return
        if (launchMotionEnabled()) pendingLanguage = language else applyLanguage(language)
    }

    private fun reloadPreferences() {
        val loaded = EnfoldPreferences.decode(introPreferences.all)
        if (loaded.secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!loaded.secure)
        preferences = loaded
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(EnfoldAppLanguages.wrap(newBase))
    }

    private val cameraLauncher = registerForActivityResult(EnfoldTakePhoto()) { saved ->
        val output = pendingPhoto ?: return@registerForActivityResult
        pendingPhoto = null
        revokeCameraOutput(this, output)
        if (saved) openAttachment(cleanup = output) {
            CaptureInput("image", "camera", name = output.name, mime = "image/jpeg", open = output::inputStream)
        } else discardCameraOutput(output)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EnfoldAppLanguages.migrateNativePreference(this)
        reloadPreferences()
        introPreferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        captureMenuRequested = savedInstanceState?.getBoolean("captureMenuRequested") ?: false
        pendingWebLink = savedInstanceState?.getString(PENDING_WEB_LINK)
        firstNoteAfterIntro = savedInstanceState?.getBoolean(FIRST_NOTE_AFTER_INTRO) == true
        pendingPhoto = restoredCameraOutput(this, savedInstanceState?.getString(PENDING_PHOTO))
        val restoredPhotoName = pendingPhoto?.name
        lifecycleScope.launch(Dispatchers.IO) { cleanCameraOutputs(this@MainActivity, restoredPhotoName) }
        introVisible = savedInstanceState?.getBoolean(INTRO_VISIBLE)
            ?: (!introPreferences.getBoolean(INTRO_SEEN, false) &&
                (intent.action == Intent.ACTION_MAIN || intent.action == null))
        val revealLanguageChange = savedInstanceState?.getString(LANGUAGE_HANDOFF) ==
            EnfoldAppLanguages.selected(this).name && launchMotionEnabled()
        val restoreFirstLaunch = savedInstanceState?.getBoolean(FIRST_LAUNCH_VISIBLE) == true
        if (restoreFirstLaunch) {
            launchScene = EnfoldLaunchScene.FirstRun
        } else if (savedInstanceState == null && isEnfoldLauncherEntry(intent)) {
            if (!showFirstLauncherOpening() && launchMotionEnabled()) launchScene = EnfoldLaunchScene.Return
        }
        if (Build.VERSION.SDK_INT >= 31 && launchScene != null) {
            // The native window owns cold-start readiness. The first app frame continues its exit.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        enableEdgeToEdge()
        setContent {
            val lightBars = !preferences.theme.isDark(isSystemInDarkTheme())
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
            val capabilities = rememberReleaseCapabilities()
            CompositionLocalProvider(
                LocalReleaseCapabilities provides capabilities,
                LocalEnfoldPreferences provides preferences,
                LocalEnfoldPreferenceActions provides preferenceActions,
                LocalAppLanguageControls provides AppLanguageControls(EnfoldAppLanguages.selected(this), ::requestLanguage),
            ) {
                LanguageChangeHandoff(
                    pending = pendingLanguage,
                    revealInitially = revealLanguageChange,
                    apply = { language ->
                        appliedLanguage = language
                        applyLanguage(language)
                    },
                    finish = {
                        appliedLanguage = null
                        pendingLanguage = null
                    },
                ) {
                    EnfoldLaunchHandoff(launchScene, restoreFirstLaunch, { launchScene = null }) {
                        EnfoldSetupHandoff(introVisible, onWorkspaceReady = ::openRequestedFirstNote) { guide ->
                            if (guide) {
                                EnfoldIntro(model, onDismiss = { finishIntro() },
                                    onFirstNote = { finishIntro(openFirstNote = true) },
                                    onRestore = { welcomeRestore.launch(arrayOf("application/zip", "application/octet-stream")) })
                            } else {
                                EnfoldScreen(
                                    model, fold, onTakePhoto = ::takePhoto, onShare = ::share,
                                    onPickAttachment = { uri, source -> openAttachment { contentResolver.fileInput(uri, source) } },
                                    captureMenuRequested = captureMenuRequested,
                                    consumeCaptureMenu = { captureMenuRequested = false },
                                )
                            }
                        }
                    }
                }
                pendingWebLink?.let { url ->
                    EnfoldTheme(dynamic = true) {
                        ConfirmWebLink(
                            url = url,
                            onCancel = { pendingWebLink = null },
                            onSave = {
                                pendingWebLink = null
                                model.saveViewedLink(url)
                            },
                        )
                    }
                }
            }
        }
        if (savedInstanceState == null) dispatchCapture(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("captureMenuRequested", captureMenuRequested)
        outState.putString(PENDING_WEB_LINK, pendingWebLink)
        outState.putString(PENDING_PHOTO, pendingPhoto?.name)
        outState.putBoolean(INTRO_VISIBLE, introVisible)
        outState.putBoolean(FIRST_NOTE_AFTER_INTRO, firstNoteAfterIntro)
        outState.putBoolean(FIRST_LAUNCH_VISIBLE, launchScene == EnfoldLaunchScene.FirstRun)
        appliedLanguage?.let { outState.putString(LANGUAGE_HANDOFF, it.name) }
        super.onSaveInstanceState(outState)
    }

    private fun openAttachment(note: String = "", cleanup: File? = null, input: () -> CaptureInput) {
        lifecycleScope.launch {
            try {
                val token = withContext(Dispatchers.IO) {
                    AttachmentReviewHandoff.stage(applicationContext, input(), note)
                }
                startActivity(AttachmentReviewHandoff.intent(this@MainActivity, token))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: UnsupportedCaptureFile) {
                model.platformFailure(R.string.capture_unsupported_document)
            } catch (_: UnreadableCaptureFile) {
                model.platformFailure(R.string.capture_unreadable_document)
            } catch (_: Exception) {
                model.platformFailure(R.string.operation_error)
            } finally {
                cleanup?.delete()
            }
        }
    }

    private fun takePhoto() {
        if (pendingPhoto != null) return
        // The intent receives only this empty output file, never the capture store.
        val output = try {
            createCameraOutput(this)
        } catch (_: java.io.IOException) {
            model.platformFailure(R.string.camera_save_error)
            return
        }
        pendingPhoto = output
        try {
            cameraLauncher.launch(cameraOutputUri(this, output))
        } catch (_: android.content.ActivityNotFoundException) {
            pendingPhoto = null
            discardCameraOutput(output)
            model.platformFailure(R.string.camera_unavailable)
        } catch (_: SecurityException) {
            pendingPhoto = null
            discardCameraOutput(output)
            model.platformFailure(R.string.camera_unavailable)
        }
    }

    private fun discardCameraOutput(output: File) {
        lifecycleScope.launch(Dispatchers.IO) { output.delete() }
    }

    private fun share(capture: Capture) {
        try {
            val intent = outboundShareIntent(this, capture, model::asset)
            startActivity(Intent.createChooser(intent, getString(R.string.share_capture)))
        } catch (_: Exception) {
            model.platformFailure(R.string.share_unavailable)
        }
    }

    private fun dispatchCapture(incoming: Intent) {
        if (incoming.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (incoming.action == ACTION_CHOOSE_CAPTURE_PHOTO || incoming.action == ACTION_CHOOSE_CAPTURE_FILE) {
            introVisible = false
            try {
                if (incoming.action == ACTION_CHOOSE_CAPTURE_PHOTO) {
                    widgetPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else {
                    widgetFile.launch(readableDocumentMimeTypes)
                }
            } catch (_: ActivityNotFoundException) {
                model.platformFailure(R.string.operation_error)
            } catch (_: SecurityException) {
                model.platformFailure(R.string.operation_error)
            }
            return
        }

        if (incoming.action == ACTION_CAPTURE_MENU) {
            introVisible = false
            captureMenuRequested = true
            return
        }
        if (incoming.action == Intent.ACTION_VIEW) {
            introVisible = false
            pendingWebLink = captureWebUrl(incoming.data)
            if (pendingWebLink == null) model.platformFailure(R.string.link_capture_invalid)
            return
        }
        if (incoming.action == ACTION_PHOTO_CAPTURE) {
            introVisible = false
            takePhoto()
        } else {
            if (incoming.action == ACTION_TEXT_CAPTURE || incoming.action == Intent.ACTION_SEND ||
                incoming.action == Intent.ACTION_SEND_MULTIPLE
            ) introVisible = false
            val incomingAttachments = if (incoming.action == Intent.ACTION_SEND || incoming.action == Intent.ACTION_SEND_MULTIPLE)
                incoming.sharedUris() else emptyList()
            when {
                incomingAttachments.size > 1 -> model.platformFailure(R.string.capture_one_attachment)
                incomingAttachments.size == 1 -> {
                    val note = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
                    openAttachment(note = note) {
                        contentResolver.fileInput(incomingAttachments.single(), "share", incoming.type)
                    }
                }
                else -> model.capture(incoming)
            }
        }
    }

    override fun onDestroy() {
        introPreferences.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            refreshCaptureWidgetsIfNeeded(applicationContext)
        }
        model.refresh()
        LocalReminders.get(this).refresh()
        if (BuildConfig.PLAY_AI_DELIVERY || BuildConfig.SIDELOAD_AI_DELIVERY) {
            SmartModelRuntime.get(this).onForeground()
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) model.mic.stop()
        model.flushDraft()
        model.flushDetailEdits()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isEnfoldLauncherEntry(intent)) {
            // The launcher can reuse the activity that first received a share.
            if (showFirstLauncherOpening()) return
        } else {
            launchScene = null
        }
        dispatchCapture(intent)
    }

    private companion object {
        const val PENDING_WEB_LINK = "pending_web_link"
        const val PENDING_PHOTO = "pending_camera_photo"
        const val INTRO_VISIBLE = "intro_visible"
        const val INTRO_SEEN = "intro_seen"
        const val FIRST_LAUNCH_VISIBLE = "first_launch_visible"
        const val LANGUAGE_HANDOFF = "language_handoff"
        const val FIRST_NOTE_AFTER_INTRO = "first_note_after_intro"
        const val FIRST_LAUNCH_PLAYED = "first_launch_played"
    }
}
