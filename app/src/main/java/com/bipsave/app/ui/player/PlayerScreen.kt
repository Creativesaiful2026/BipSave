package com.bipsave.app.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.bipsave.app.R
import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.PlaybackSnapshot
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.util.PlaybackMath
import com.bipsave.app.player.PipController
import com.bipsave.app.ui.components.SampleMediaArtwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Adaptive Media3 Video/Audio Player Screen (S-04).
 * Supports portrait 16:9 + metadata, full-bleed landscape with cutout/insets handling,
 * PiP mode (hides all chrome), auto-hiding controls (3s), double-tap -10s/+10s seek with
 * clamping and visual feedback, lock control, overflow options, and contextual POST_NOTIFICATIONS.
 */
@Composable
fun PlayerScreen(
  viewModel: PlayerViewModel,
  onNavigateBack: () -> Unit,
  onRequestEnterPip: (aspectRatio: Float, isPlaying: Boolean) -> Boolean,
  onOpenDownload: ((mediaId: String) -> Unit)? = null,
) {
  val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
  val activePlayer by viewModel.activePlayer.collectAsStateWithLifecycle()
  val isInvalidItem by viewModel.isInvalidItem.collectAsStateWithLifecycle()
  val isControlsLocked by viewModel.isControlsLocked.collectAsStateWithLifecycle()
  val showOptionsSheet by viewModel.showOptionsSheet.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val configuration = LocalConfiguration.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
  val isPipSupported = remember(context) { PipController.isPipSupported(context) }

  var controlsVisible by remember { mutableStateOf(true) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubFraction by remember { mutableFloatStateOf(0f) }
  var seekFeedback by remember { mutableStateOf<String?>(null) }
  var showNotifRationale by remember { mutableStateOf(false) }
  var notifPermissionDeniedLocal by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED,
    )
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      notifPermissionDeniedLocal = !granted
      viewModel.onNotificationPermissionResult(granted)
    }

  // Ask once contextually when playback begins on API 33+ without notification permission.
  LaunchedEffect(snapshot.isPlaying) {
    if (
      snapshot.isPlaying &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED &&
      viewModel.shouldShowNotificationRationaleOnce()
    ) {
      showNotifRationale = true
    }
  }

  // Auto-hide controls after 3 seconds while playing (never while paused, buffering, locked, or scrubbing).
  LaunchedEffect(
    controlsVisible,
    snapshot.isPlaying,
    snapshot.isBuffering,
    isControlsLocked,
    isScrubbing,
    snapshot.errorMessage,
    snapshot.isInPipMode,
  ) {
    if (
      controlsVisible &&
      snapshot.isPlaying &&
      !snapshot.isBuffering &&
      !isControlsLocked &&
      !isScrubbing &&
      snapshot.errorMessage == null &&
      !snapshot.isInPipMode
    ) {
      delay(PlaybackMath.AUTO_HIDE_CONTROLS_MS)
      controlsVisible = false
    }
  }

  // Clear double-tap visual feedback badge shortly after firing.
  LaunchedEffect(seekFeedback) {
    if (seekFeedback != null) {
      delay(750L)
      seekFeedback = null
    }
  }

  DisposableEffect(lifecycleOwner) {
    viewModel.onScreenVisible(true)
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
          viewModel.onSavePositionForLifecycle()
        } else if (event == Lifecycle.Event.ON_RESUME) {
          notifPermissionDeniedLocal =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.onScreenVisible(false)
    }
  }

  val closeAndExit: () -> Unit = {
    viewModel.onClosePlayer()
    onNavigateBack()
  }

  BackHandler {
    when {
      showOptionsSheet -> viewModel.onSetOptionsSheetVisible(false)
      showNotifRationale -> {
        showNotifRationale = false
        viewModel.onNotificationRationaleDismissed()
      }
      isControlsLocked -> {
        // Keep lock safety: reveal unlock button rather than accidentally killing playback.
        controlsVisible = true
      }
      else -> closeAndExit()
    }
  }

  // Pure video surface in Picture-in-Picture (hide ALL chrome, insets, and metadata).
  if (snapshot.isInPipMode) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("player_pip_surface")) {
      MediaSurface(
        player = activePlayer,
        snapshot = snapshot,
        modifier = Modifier.fillMaxSize(),
      )
    }
    return
  }

  val colorScheme = MaterialTheme.colorScheme
  val invalidTitle = stringResource(R.string.player_error_title)
  val invalidBody = stringResource(R.string.player_invalid_item)

  if (isInvalidItem) {
    Scaffold(
      containerColor = colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp).testTag("player_invalid_state"),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          shape = MaterialTheme.shapes.extraLarge,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colorScheme.error, modifier = Modifier.size(36.dp))
            Text(text = invalidTitle, style = MaterialTheme.typography.titleLarge)
            Text(text = invalidBody, style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant)
            Button(onClick = closeAndExit, modifier = Modifier.heightIn(min = 48.dp)) {
              Text(text = stringResource(R.string.paste_sheet_close_button))
            }
          }
        }
      }
    }
    return
  }

  Scaffold(
    containerColor = if (isLandscape) Color.Black else colorScheme.background,
    contentWindowInsets = if (isLandscape) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    if (isLandscape) {
      PlayerViewport(
        snapshot = snapshot,
        player = activePlayer,
        isControlsLocked = isControlsLocked,
        controlsVisible = controlsVisible,
        isScrubbing = isScrubbing,
        scrubFraction = scrubFraction,
        seekFeedback = seekFeedback,
        isPipSupported = isPipSupported,
        onToggleControls = { controlsVisible = !controlsVisible },
        onDoubleTapSeek = { isForward ->
          val delta = if (isForward) PlaybackMath.DEFAULT_SEEK_DELTA_MS else -PlaybackMath.DEFAULT_SEEK_DELTA_MS
          if (isForward) viewModel.onSeekForward() else viewModel.onSeekBack()
          seekFeedback = if (delta < 0) "back" else "forward"
        },
        onTogglePlayPause = viewModel::onTogglePlayPause,
        onScrubStart = { fraction ->
          isScrubbing = true
          scrubFraction = fraction
          controlsVisible = true
        },
        onScrubFinished = {
          val duration = snapshot.durationMs
          if (duration > 0L) {
            viewModel.onSeekTo((scrubFraction * duration).toLong())
          }
          isScrubbing = false
        },
        onToggleLock = {
          viewModel.onToggleLock()
          controlsVisible = true
        },
        onOpenOptions = { viewModel.onSetOptionsSheetVisible(true) },
        onRequestPip = {
          val ok = onRequestEnterPip(snapshot.aspectRatio, snapshot.isPlaying)
          if (!ok) {
            scope.launch {
              snackbarHostState.showSnackbar(context.getString(R.string.player_pip_unavailable))
            }
          }
        },
        onClose = closeAndExit,
        onRetry = viewModel::onRetry,
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("screen_player"),
      )
    } else {
      Column(
        modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_player"),
      ) {
        PlayerViewport(
          snapshot = snapshot,
          player = activePlayer,
          isControlsLocked = isControlsLocked,
          controlsVisible = controlsVisible,
          isScrubbing = isScrubbing,
          scrubFraction = scrubFraction,
          seekFeedback = seekFeedback,
          isPipSupported = isPipSupported,
          onToggleControls = { controlsVisible = !controlsVisible },
          onDoubleTapSeek = { isForward ->
            if (isForward) viewModel.onSeekForward() else viewModel.onSeekBack()
            seekFeedback = if (isForward) "forward" else "back"
          },
          onTogglePlayPause = viewModel::onTogglePlayPause,
          onScrubStart = { fraction ->
            isScrubbing = true
            scrubFraction = fraction
            controlsVisible = true
          },
          onScrubFinished = {
            val duration = snapshot.durationMs
            if (duration > 0L) {
              viewModel.onSeekTo((scrubFraction * duration).toLong())
            }
            isScrubbing = false
          },
          onToggleLock = {
            viewModel.onToggleLock()
            controlsVisible = true
          },
          onOpenOptions = { viewModel.onSetOptionsSheetVisible(true) },
          onRequestPip = {
            val ok = onRequestEnterPip(snapshot.aspectRatio, snapshot.isPlaying)
            if (!ok) {
              scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.player_pip_unavailable))
              }
            }
          },
          onClose = closeAndExit,
          onRetry = viewModel::onRetry,
          modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        )

        // Single-item metadata & playback info panel (no fake related videos/comments/playlists).
        Column(
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          val media = snapshot.currentMedia
          if (media != null) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val typeLabel =
                when (media.mediaType) {
                  SampleMediaType.VIDEO_MP4 -> R.string.player_type_mp4
                  SampleMediaType.AUDIO -> R.string.player_type_audio
                  SampleMediaType.VIDEO_HLS -> R.string.player_type_hls
                }
              Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                Text(
                  text = stringResource(typeLabel),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                Text(
                  text = PlaybackMath.formatSpeedLabel(snapshot.playbackSpeed),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              if (snapshot.isLooping) {
                Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                  Text(
                    text = stringResource(R.string.player_loop_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
              }
            }

            Text(
              text = media.title,
              style = MaterialTheme.typography.headlineSmall,
              color = colorScheme.onBackground,
              modifier = Modifier.semantics { heading() }.testTag("player_media_title"),
            )
            Text(
              text = media.creator,
              style = MaterialTheme.typography.titleSmall,
              color = colorScheme.primary,
            )
            Text(
              text = media.shortDescription,
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
            )

            // Quick action row (Options / PiP / Close)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { viewModel.onSetOptionsSheetVisible(true) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("player_metadata_options_button"),
              ) {
                Text(text = stringResource(R.string.player_options_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              if (isPipSupported && media.mediaType != SampleMediaType.AUDIO) {
                OutlinedButton(
                  onClick = {
                    val ok = onRequestEnterPip(snapshot.aspectRatio, snapshot.isPlaying)
                    if (!ok) {
                      scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.player_pip_unavailable))
                      }
                    }
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("player_metadata_pip_button"),
                ) {
                  Text(text = "PiP", maxLines = 1)
                }
              }
              if (onOpenDownload != null) {
                OutlinedButton(
                  onClick = { onOpenDownload(media.id) },
                  modifier =
                    Modifier.heightIn(min = 48.dp).testTag("player_metadata_download_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = stringResource(R.string.player_download_description),
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }

            // Notification permission denied banner (API 33+, never loops prompts)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && notifPermissionDeniedLocal) {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth().testTag("player_notif_denied_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = colorScheme.onTertiaryContainer,
                  )
                  Text(
                    text = stringResource(R.string.player_notif_denied_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text(text = stringResource(R.string.player_notif_enable_action))
                  }
                }
              }
            }

            // Background audio & single-item policy card
            Surface(
              shape = MaterialTheme.shapes.large,
              color = colorScheme.surface,
              border = BorderStroke(1.dp, colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Headphones,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.player_background_audio_badge),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                  )
                }
                Text(
                  text = stringResource(R.string.player_background_audio_note),
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurfaceVariant,
                )
                Text(
                  text = stringResource(R.string.player_single_item_note),
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurfaceVariant,
                )
                Text(
                  text = stringResource(R.string.player_double_tap_hint),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showOptionsSheet) {
    PlayerOptionsSheet(
      snapshot = snapshot,
      onDismiss = { viewModel.onSetOptionsSheetVisible(false) },
      onSelectSpeed = viewModel::onSetSpeed,
      onSelectFitMode = viewModel::onSetFitMode,
      onToggleLoop = viewModel::onToggleLoop,
      onSelectQuality = viewModel::onSelectQuality,
      onSelectCaption = viewModel::onSelectCaption,
      onSelectAudioTrack = viewModel::onSelectAudioTrack,
    )
  }

  if (showNotifRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    AlertDialog(
      onDismissRequest = {
        showNotifRationale = false
        viewModel.onNotificationRationaleDismissed()
      },
      modifier = Modifier.testTag("player_notif_rationale_dialog"),
      title = { Text(text = stringResource(R.string.player_notif_rationale_title)) },
      text = { Text(text = stringResource(R.string.player_notif_rationale_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            showNotifRationale = false
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("player_notif_allow_button"),
        ) {
          Text(text = stringResource(R.string.player_notif_allow))
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showNotifRationale = false
            viewModel.onNotificationRationaleDismissed()
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("player_notif_not_now_button"),
        ) {
          Text(text = stringResource(R.string.player_notif_not_now))
        }
      },
    )
  }
}

@Composable
private fun PlayerViewport(
  snapshot: PlaybackSnapshot,
  player: androidx.media3.common.Player?,
  isControlsLocked: Boolean,
  controlsVisible: Boolean,
  isScrubbing: Boolean,
  scrubFraction: Float,
  seekFeedback: String?,
  isPipSupported: Boolean,
  onToggleControls: () -> Unit,
  onDoubleTapSeek: (isForward: Boolean) -> Unit,
  onTogglePlayPause: () -> Unit,
  onScrubStart: (Float) -> Unit,
  onScrubFinished: () -> Unit,
  onToggleLock: () -> Unit,
  onOpenOptions: () -> Unit,
  onRequestPip: () -> Unit,
  onClose: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.background(Color.Black).testTag("player_surface_box"),
  ) {
    MediaSurface(
      player = player,
      snapshot = snapshot,
      modifier = Modifier.fillMaxSize(),
    )

    // Gesture overlay below interactive controls so buttons/slider never trigger double-tap seek.
    Box(
      modifier =
        Modifier.fillMaxSize().pointerInput(isControlsLocked) {
          detectTapGestures(
            onTap = { onToggleControls() },
            onDoubleTap = { offset ->
              if (isControlsLocked) return@detectTapGestures
              if (offset.x < size.width * 0.45f) {
                onDoubleTapSeek(false)
              } else if (offset.x > size.width * 0.55f) {
                onDoubleTapSeek(true)
              } else {
                onTogglePlayPause()
              }
            },
          )
        },
    )

    // Double-tap visual seek feedback pill
    AnimatedVisibility(
      visible = seekFeedback != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier =
        Modifier.align(
          if (seekFeedback == "back") Alignment.CenterStart else Alignment.CenterEnd,
        ).padding(horizontal = 32.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.72f),
        modifier = Modifier.testTag("player_seek_feedback"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector =
              if (seekFeedback == "back") Icons.Outlined.FastRewind else Icons.Outlined.FastForward,
            contentDescription = null,
            tint = Color.White,
          )
          Text(
            text =
              stringResource(
                if (seekFeedback == "back") R.string.player_seek_feedback_back
                else R.string.player_seek_feedback_forward,
              ),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    // Loading / buffering indicator
    if ((snapshot.isLoading || snapshot.isBuffering) && snapshot.errorMessage == null) {
      Column(
        modifier = Modifier.align(Alignment.Center).testTag("player_buffering_indicator"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
        Text(
          text =
            stringResource(
              if (snapshot.isLoading) R.string.player_loading else R.string.player_buffering,
            ),
          color = Color.White,
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }

    // Error / retry overlay
    snapshot.errorMessage?.let { errorMsg ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(20.dp)
            .testTag("player_error_overlay"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.player_error_title),
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = stringResource(R.string.player_error_body, errorMsg),
          color = Color.White.copy(alpha = 0.85f),
          style = MaterialTheme.typography.bodySmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = onRetry,
          modifier = Modifier.heightIn(min = 48.dp).testTag("player_retry_button"),
        ) {
          Text(text = stringResource(R.string.action_retry))
        }
      }
    }

    // Controls overlay
    AnimatedVisibility(
      visible = controlsVisible && snapshot.errorMessage == null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.36f)).testTag("player_controls_overlay"),
      ) {
        // Top bar (Close, Lock, PiP, Options)
        Row(
          modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 4.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (!isControlsLocked) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("player_close_button")) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.player_close_description),
                tint = Color.White,
              )
            }
          } else {
            Spacer(modifier = Modifier.width(48.dp))
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleLock, modifier = Modifier.testTag("player_lock_button")) {
              Icon(
                imageVector = if (isControlsLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription =
                  stringResource(
                    if (isControlsLocked) R.string.player_unlock_description
                    else R.string.player_lock_description,
                  ),
                tint = Color.White,
              )
            }
            if (!isControlsLocked) {
              if (isPipSupported && snapshot.currentMedia?.mediaType != SampleMediaType.AUDIO) {
                IconButton(onClick = onRequestPip, modifier = Modifier.testTag("player_pip_button")) {
                  Icon(
                    imageVector = Icons.Outlined.PictureInPictureAlt,
                    contentDescription = stringResource(R.string.player_pip_description),
                    tint = Color.White,
                  )
                }
              }
              IconButton(onClick = onOpenOptions, modifier = Modifier.testTag("player_options_button")) {
                Icon(
                  imageVector = Icons.Outlined.MoreVert,
                  contentDescription = stringResource(R.string.player_options_description),
                  tint = Color.White,
                )
              }
            }
          }
        }

        if (isControlsLocked) {
          Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.72f),
            modifier = Modifier.align(Alignment.Center).testTag("player_locked_badge"),
          ) {
            Text(
              text = stringResource(R.string.player_locked_label),
              color = Color.White,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        } else {
          // Center Play/Pause + -10/+10 quick buttons
          Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { onDoubleTapSeek(false) },
              modifier = Modifier.testTag("player_seek_back_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.FastRewind,
                contentDescription = stringResource(R.string.player_seek_back_description),
                tint = Color.White,
                modifier = Modifier.size(30.dp),
              )
            }
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.60f)) {
              IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.size(56.dp).testTag("player_play_pause_button"),
              ) {
                Icon(
                  imageVector = if (snapshot.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                  contentDescription =
                    stringResource(
                      if (snapshot.isPlaying) R.string.player_pause_description
                      else R.string.player_play_description,
                    ),
                  tint = Color.White,
                  modifier = Modifier.size(34.dp),
                )
              }
            }
            IconButton(
              onClick = { onDoubleTapSeek(true) },
              modifier = Modifier.testTag("player_seek_forward_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.FastForward,
                contentDescription = stringResource(R.string.player_seek_forward_description),
                tint = Color.White,
                modifier = Modifier.size(30.dp),
              )
            }
          }

          // Bottom seek bar with live scrub preview timestamp
          Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 4.dp),
          ) {
            val safeDuration = snapshot.durationMs.coerceAtLeast(0L)
            val sliderValue =
              if (isScrubbing) {
                scrubFraction.coerceIn(0f, 1f)
              } else if (safeDuration > 0L) {
                (snapshot.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
              } else {
                0f
              }
            val displayPositionMs =
              if (isScrubbing) (scrubFraction * safeDuration).toLong() else snapshot.positionMs

            if (isScrubbing) {
              Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.80f),
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("player_scrub_preview"),
              ) {
                Text(
                  text = PlaybackMath.formatTime(displayPositionMs),
                  color = Color.White,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = PlaybackMath.formatTime(displayPositionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.testTag("player_position_text"),
              )
              Slider(
                value = sliderValue,
                onValueChange = onScrubStart,
                onValueChangeFinished = onScrubFinished,
                enabled = safeDuration > 0L,
                modifier = Modifier.weight(1f).testTag("player_seek_slider"),
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                  ),
              )
              Text(
                text = PlaybackMath.formatTime(safeDuration),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.testTag("player_duration_text"),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun MediaSurface(
  player: androidx.media3.common.Player?,
  snapshot: PlaybackSnapshot,
  modifier: Modifier = Modifier,
) {
  val media = snapshot.currentMedia
  if (media?.mediaType == SampleMediaType.AUDIO) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
      SampleMediaArtwork(
        tone = media.artworkTone,
        modifier = Modifier.fillMaxSize(),
      )
      Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
        Icon(
          imageVector = Icons.Outlined.GraphicEq,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.padding(18.dp).size(40.dp),
        )
      }
    }
    return
  }

  val resizeMode =
    when (snapshot.fitMode) {
      PlaybackFitMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
      PlaybackFitMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
      PlaybackFitMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

  AndroidView(
    modifier = modifier.testTag("player_exoplayer_view"),
    factory = { viewContext ->
      PlayerView(viewContext).apply {
        useController = false
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        this.resizeMode = resizeMode
        this.player = player
      }
    },
    update = { playerView ->
      if (playerView.player !== player) {
        playerView.player = player
      }
      if (playerView.resizeMode != resizeMode) {
        playerView.resizeMode = resizeMode
      }
    },
    onRelease = { playerView ->
      playerView.player = null
    },
  )
}
