package com.bipsave.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bipsave.app.download.DownloadNotificationHelper
import com.bipsave.app.player.BipSaveMediaService
import com.bipsave.app.player.PipController
import com.bipsave.app.status.StatusImportValidator
import com.bipsave.app.status.ValidatedSharedMedia
import com.bipsave.app.ui.onboarding.OnboardingScreen
import com.bipsave.app.ui.shell.BipSaveAppShell
import com.bipsave.app.ui.shell.ShellViewModel
import com.bipsave.app.ui.theme.BipSaveTheme
import com.bipsave.app.ui.theme.ProvideAppLocale

/**
 * Single-activity entry point for BipSave.
 * Delegates onboarding gate, runtime locale, theme, navigation shell, and Media3 PiP callbacks.
 */
class MainActivity : ComponentActivity() {
  private var openPlayerSignal by mutableIntStateOf(0)
  private var openFilesSignal by mutableIntStateOf(0)
  private var pendingSharedStatusMedia by mutableStateOf<ValidatedSharedMedia?>(null)
  private var openStatusImportSignal by mutableIntStateOf(0)

  private val pipActionReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        val manager = (application as BipSaveApplication).container.playerSessionManager
        when (intent?.action) {
          PipController.ACTION_PIP_TOGGLE_PLAY -> manager.togglePlayPause()
          PipController.ACTION_PIP_CLOSE -> {
            manager.stopAndClose()
            if (isInPictureInPictureMode) {
              moveTaskToBack(true)
            }
          }
        }
      }
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    registerPipReceiver()
    if (intent?.getBooleanExtra(BipSaveMediaService.EXTRA_OPEN_PLAYER, false) == true) {
      openPlayerSignal++
    }
    if (intent?.getBooleanExtra(DownloadNotificationHelper.EXTRA_OPEN_FILES, false) == true) {
      openFilesSignal++
    }
    consumeIncomingShareIntent(intent)

    val appContainer = (application as BipSaveApplication).container

    setContent {
      val shellViewModel: ShellViewModel =
        viewModel(factory = ShellViewModel.factory(appContainer.preferencesRepository))
      val preferencesState by shellViewModel.preferencesState.collectAsStateWithLifecycle()
      val previewLanguage by shellViewModel.previewLanguage.collectAsStateWithLifecycle()
      val selectedGraphRoute by shellViewModel.selectedGraphRoute.collectAsStateWithLifecycle()
      val playbackSnapshot by appContainer.playerSessionManager.snapshot.collectAsStateWithLifecycle()

      // Keep PiP RemoteAction icon/label and aspect ratio synced with live playback state.
      LaunchedEffect(
        playbackSnapshot.isPlaying,
        playbackSnapshot.videoWidth,
        playbackSnapshot.videoHeight,
        playbackSnapshot.isInPipMode,
      ) {
        if (playbackSnapshot.isInPipMode) {
          PipController.updatePipParams(
            activity = this@MainActivity,
            aspectRatio = playbackSnapshot.aspectRatio,
            isPlaying = playbackSnapshot.isPlaying,
          )
        }
      }

      val activeLanguage = previewLanguage ?: preferencesState.preferences.language

      ProvideAppLocale(language = activeLanguage) {
        BipSaveTheme(themeMode = preferencesState.preferences.themeMode) {
          when {
            !preferencesState.isLoaded -> {
              // Avoid flashing onboarding before DataStore finishes initial read.
              Surface(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize())
              }
            }
            !preferencesState.preferences.hasCompletedOnboarding -> {
              OnboardingScreen(
                initialLanguage = activeLanguage,
                onLanguagePreview = shellViewModel::onPreviewOnboardingLanguage,
                onConfirm = shellViewModel::onCompleteOnboarding,
                onDismissWithDefault = shellViewModel::onDismissOnboardingWithDefault,
              )
            }
            else -> {
              BipSaveAppShell(
                appContainer = appContainer,
                selectedGraphRoute = selectedGraphRoute,
                activeLanguage = activeLanguage,
                isLocalProfileActive = preferencesState.preferences.isLocalProfileSignedIn,
                openPlayerSignal = openPlayerSignal,
                openFilesSignal = openFilesSignal,
                openStatusImportSignal = openStatusImportSignal,
                pendingSharedStatusMedia = pendingSharedStatusMedia,
                onSharedStatusMediaConsumed = { pendingSharedStatusMedia = null },
                onTabSelected = shellViewModel::onTabSelected,
                onRequestEnterPip = { aspectRatio, isPlaying ->
                  PipController.enterPipIfEligible(this@MainActivity, aspectRatio, isPlaying)
                },
              )
            }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(BipSaveMediaService.EXTRA_OPEN_PLAYER, false)) {
      openPlayerSignal++
    }
    if (intent.getBooleanExtra(DownloadNotificationHelper.EXTRA_OPEN_FILES, false)) {
      openFilesSignal++
    }
    consumeIncomingShareIntent(intent)
  }

  private fun consumeIncomingShareIntent(incomingIntent: Intent?) {
    val validated = StatusImportValidator.extractValidatedSendMedia(this, incomingIntent) ?: return
    pendingSharedStatusMedia = validated
    openStatusImportSignal++
  }

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    val manager = (application as BipSaveApplication).container.playerSessionManager
    if (manager.canAutoEnterPip()) {
      val state = manager.snapshot.value
      PipController.enterPipIfEligible(this, state.aspectRatio, state.isPlaying)
    }
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    val manager = (application as BipSaveApplication).container.playerSessionManager
    manager.onPipModeChanged(isInPictureInPictureMode)
  }

  override fun onStop() {
    super.onStop()
    val container = (application as BipSaveApplication).container
    container.playerSessionManager.onAppBackgrounded(isInPictureInPictureMode)
    container.vaultRepository.lockNow()
  }

  override fun onDestroy() {
    runCatching { unregisterReceiver(pipActionReceiver) }
    super.onDestroy()
  }

  private fun registerPipReceiver() {
    val filter =
      IntentFilter().apply {
        addAction(PipController.ACTION_PIP_TOGGLE_PLAY)
        addAction(PipController.ACTION_PIP_CLOSE)
      }
    ContextCompat.registerReceiver(
      this,
      pipActionReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
  }
}
