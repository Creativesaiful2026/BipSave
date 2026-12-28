package com.bipsave.app.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bipsave.app.domain.model.OwnMediaItem
import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.PlaybackSnapshot
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.model.TrackOption
import com.bipsave.app.domain.util.BrowserUrlPolicy
import com.bipsave.app.domain.util.PlaybackMath
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * App-wide single source of truth bridging Jetpack Compose UI and [BipSaveMediaService]
 * through a single [MediaController] instance. Guarantees only one audio stream runs at a time.
 */
class PlayerSessionManager(
  private val context: Context,
  private val pipEnabledProvider: () -> Boolean = { false },
  private val lockScreenAudioProvider: () -> Boolean = { true },
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _snapshot = MutableStateFlow(PlaybackSnapshot())
  val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

  private val _activeController = MutableStateFlow<Player?>(null)
  val activePlayer: StateFlow<Player?> = _activeController.asStateFlow()

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var mediaController: MediaController? = null
  private var progressJob: Job? = null
  private var pendingMediaToPlay: OwnMediaItem? = null
  private var pendingStartPositionMs: Long = 0L
  private var isPlayerScreenActive: Boolean = false
  private var notificationPromptShownOnce: Boolean = false
  private val sessionSavedPositions = mutableMapOf<String, Long>()

  private val playerListener =
    object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        val player = mediaController ?: return
        val ended = playbackState == Player.STATE_ENDED
        _snapshot.update {
          it.copy(
            isLoading = playbackState == Player.STATE_BUFFERING && !it.isPlaying,
            isBuffering = playbackState == Player.STATE_BUFFERING,
            isEnded = ended,
            durationMs = player.duration.takeIf { d -> d > 0L && d != C.TIME_UNSET } ?: it.durationMs,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
          )
        }
      }

      override fun onIsPlayingChanged(isPlaying: Boolean) {
        val player = mediaController ?: return
        _snapshot.update {
          it.copy(
            isPlaying = isPlaying,
            isLoading = false,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
          )
        }
        saveCurrentPosition()
        syncProgressPolling(isPlaying)
      }

      override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        _snapshot.update { it.copy(playbackSpeed = PlaybackMath.normalizeSpeed(playbackParameters.speed)) }
      }

      override fun onRepeatModeChanged(repeatMode: Int) {
        _snapshot.update { it.copy(isLooping = repeatMode == Player.REPEAT_MODE_ONE) }
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          _snapshot.update {
            it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
          }
        }
      }

      override fun onTracksChanged(tracks: Tracks) {
        _snapshot.update { it.copy(trackAvailability = extractTrackAvailability(tracks)) }
      }

      override fun onPlayerError(error: PlaybackException) {
        saveCurrentPosition()
        _snapshot.update {
          it.copy(
            isPlaying = false,
            isLoading = false,
            isBuffering = false,
            errorMessage = error.errorCodeName.ifBlank { error.localizedMessage ?: "Playback error" },
          )
        }
        syncProgressPolling(false)
      }
    }

  fun setPlayerScreenActive(active: Boolean) {
    isPlayerScreenActive = active
    syncProgressPolling(_snapshot.value.isPlaying)
  }

  fun canAutoEnterPip(): Boolean {
    if (!pipEnabledProvider()) return false
    val state = _snapshot.value
    val media = state.currentMedia ?: return false
    return isPlayerScreenActive &&
      state.isPlaying &&
      media.mediaType != SampleMediaType.AUDIO &&
      PipController.isPipSupported(context)
  }

  /**
   * Pauses playback when the user backgrounds the app while lock-screen/background audio is off.
   */
  fun onAppBackgrounded(isInPipMode: Boolean) {
    if (!isInPipMode && !lockScreenAudioProvider() && _snapshot.value.isPlaying) {
      pause()
    }
  }

  fun onPipModeChanged(isInPip: Boolean) {
    _snapshot.update { it.copy(isInPipMode = isInPip) }
  }

  fun loadAndPlay(item: OwnMediaItem) {
    val isAllowedLocal =
      item.url.startsWith("file://", ignoreCase = true) ||
        item.url.startsWith("content://", ignoreCase = true)
    val isAllowedRemote =
      BrowserUrlPolicy.isHttpOrHttps(item.url) && item.url.startsWith("https://", ignoreCase = true)
    if (!isAllowedLocal && !isAllowedRemote) {
      _snapshot.update {
        it.copy(
          currentMedia = item,
          isLoading = false,
          isPlaying = false,
          errorMessage = "Unsupported or non-HTTPS URL",
        )
      }
      return
    }

    val current = _snapshot.value.currentMedia
    val resumePos =
      if (current?.id == item.id && _snapshot.value.positionMs > 0L) {
        _snapshot.value.positionMs
      } else {
        sessionSavedPositions[item.id] ?: 0L
      }

    // If same item is already loaded in active controller, keep playing without resetting stream.
    val controller = mediaController
    if (controller != null && current?.id == item.id && controller.mediaItemCount > 0 && _snapshot.value.errorMessage == null) {
      return
    }

    _snapshot.update {
      it.copy(
        currentMedia = item,
        isLoading = true,
        isBuffering = true,
        isEnded = false,
        errorMessage = null,
        durationMs = item.durationHintMs,
        positionMs = resumePos,
      )
    }

    if (controller != null) {
      applyMediaItem(controller, item, resumePos)
    } else {
      pendingMediaToPlay = item
      pendingStartPositionMs = resumePos
      ensureControllerConnected()
    }
  }

  fun retry() {
    val item = _snapshot.value.currentMedia ?: return
    val pos = _snapshot.value.positionMs.coerceAtLeast(0L)
    _snapshot.update {
      it.copy(isLoading = true, isBuffering = true, errorMessage = null, isEnded = false)
    }
    val controller = mediaController
    if (controller != null) {
      applyMediaItem(controller, item, pos)
    } else {
      pendingMediaToPlay = item
      pendingStartPositionMs = pos
      ensureControllerConnected()
    }
  }

  fun togglePlayPause() {
    val controller = mediaController ?: return
    if (controller.isPlaying) {
      controller.pause()
    } else {
      if (controller.playbackState == Player.STATE_ENDED) {
        controller.seekTo(0L)
      }
      controller.play()
    }
  }

  fun pause() {
    mediaController?.pause()
    saveCurrentPosition()
  }

  fun seekTo(positionMs: Long) {
    val controller = mediaController ?: return
    val clamped = PlaybackMath.clampSeekPosition(positionMs, _snapshot.value.durationMs)
    controller.seekTo(clamped)
    _snapshot.update { it.copy(positionMs = clamped, isEnded = false) }
    saveCurrentPosition()
  }

  fun seekBy(deltaMs: Long): Long {
    val state = _snapshot.value
    val target = PlaybackMath.seekByDelta(state.positionMs, deltaMs, state.durationMs)
    seekTo(target)
    return target
  }

  fun setSpeed(speed: Float) {
    val normalized = PlaybackMath.normalizeSpeed(speed)
    mediaController?.setPlaybackSpeed(normalized)
    _snapshot.update { it.copy(playbackSpeed = normalized) }
  }

  fun setFitMode(fitMode: PlaybackFitMode) {
    _snapshot.update { it.copy(fitMode = fitMode) }
  }

  fun toggleLoop() {
    val next = !_snapshot.value.isLooping
    mediaController?.repeatMode = if (next) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    _snapshot.update { it.copy(isLooping = next) }
  }

  fun selectQuality(option: TrackOption?) {
    val controller = mediaController ?: return
    val builder = controller.trackSelectionParameters.buildUpon()
    if (option == null) {
      builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    } else {
      val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
      builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
    }
    controller.trackSelectionParameters = builder.build()
  }

  fun selectCaption(option: TrackOption?) {
    val controller = mediaController ?: return
    val builder = controller.trackSelectionParameters.buildUpon()
    if (option == null) {
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
    } else {
      val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
      builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
    }
    controller.trackSelectionParameters = builder.build()
  }

  fun selectAudioTrack(option: TrackOption?) {
    val controller = mediaController ?: return
    val builder = controller.trackSelectionParameters.buildUpon()
    if (option == null) {
      builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
    } else {
      val group = controller.currentTracks.groups.getOrNull(option.groupIndex) ?: return
      builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
    }
    controller.trackSelectionParameters = builder.build()
  }

  fun stopAndClose() {
    saveCurrentPosition()
    progressJob?.cancel()
    progressJob = null
    mediaController?.run {
      stop()
      clearMediaItems()
    }
    pendingMediaToPlay = null
    _snapshot.update {
      it.copy(
        currentMedia = null,
        isPlaying = false,
        isLoading = false,
        isBuffering = false,
        isEnded = false,
        errorMessage = null,
        isInPipMode = false,
      )
    }
  }

  fun shouldShowNotificationRationaleOnce(): Boolean {
    if (notificationPromptShownOnce) return false
    return !_snapshot.value.notificationPermissionDenied
  }

  fun markNotificationRationaleShown() {
    notificationPromptShownOnce = true
    _snapshot.update { it.copy(showNotificationRationale = false) }
  }

  fun onNotificationPermissionResult(granted: Boolean) {
    notificationPromptShownOnce = true
    _snapshot.update {
      it.copy(
        notificationPermissionDenied = !granted,
        showNotificationRationale = false,
      )
    }
  }

  fun saveCurrentPosition() {
    val item = _snapshot.value.currentMedia ?: return
    val pos = mediaController?.currentPosition ?: _snapshot.value.positionMs
    if (pos >= 0L) {
      sessionSavedPositions[item.id] = pos
    }
  }

  private fun ensureControllerConnected() {
    if (mediaController != null || controllerFuture != null) return
    val token = SessionToken(context, ComponentName(context, BipSaveMediaService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    controllerFuture = future
    future.addListener(
      {
        runCatching {
          val controller = future.get()
          mediaController = controller
          _activeController.value = controller
          controller.addListener(playerListener)
          _snapshot.update { it.copy(isConnected = true) }

          val queued = pendingMediaToPlay
          val startPos = pendingStartPositionMs
          pendingMediaToPlay = null
          if (queued != null) {
            applyMediaItem(controller, queued, startPos)
          }
        }.onFailure { error ->
          controllerFuture = null
          _snapshot.update {
            it.copy(
              isLoading = false,
              isBuffering = false,
              errorMessage = error.localizedMessage ?: "Media service unavailable",
            )
          }
        }
      },
      ContextCompat.getMainExecutor(context),
    )
  }

  private fun applyMediaItem(controller: MediaController, item: OwnMediaItem, startPositionMs: Long) {
    val metadata =
      MediaMetadata.Builder()
        .setTitle(item.title)
        .setArtist(item.creator)
        .setDescription(item.shortDescription)
        .build()

    val mediaItem =
      MediaItem.Builder()
        .setMediaId(item.id)
        .setUri(item.url)
        .setMimeType(item.mimeType)
        .setMediaMetadata(metadata)
        .build()

    controller.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
    controller.setPlaybackSpeed(_snapshot.value.playbackSpeed)
    controller.repeatMode = if (_snapshot.value.isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    controller.prepare()
    controller.play()
  }

  private fun syncProgressPolling(isPlaying: Boolean) {
    progressJob?.cancel()
    if (!isPlaying || !isPlayerScreenActive) return
    progressJob =
      scope.launch {
        while (isActive) {
          val controller = mediaController
          if (controller != null) {
            _snapshot.update {
              it.copy(
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = controller.bufferedPosition.coerceAtLeast(0L),
                durationMs =
                  controller.duration.takeIf { d -> d > 0L && d != C.TIME_UNSET } ?: it.durationMs,
              )
            }
          }
          delay(500L) // Respects MASTER_SPEC §18.2: no aggressive <=200ms polling.
        }
      }
  }

  private fun extractTrackAvailability(tracks: Tracks) =
    PlaybackMath.buildTrackAvailability(
      qualities =
        buildList {
          tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_VIDEO && group.isSupported) {
              for (trackIdx in 0 until group.length) {
                if (group.isTrackSupported(trackIdx)) {
                  val format = group.getTrackFormat(trackIdx)
                  if (format.height > 0) {
                    add(
                      TrackOption(
                        id = "v_${groupIdx}_${trackIdx}",
                        label = "${format.height}p",
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        isSelected = group.isTrackSelected(trackIdx),
                      ),
                    )
                  }
                }
              }
            }
          }
        },
      captions =
        buildList {
          tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_TEXT && group.isSupported) {
              for (trackIdx in 0 until group.length) {
                if (group.isTrackSupported(trackIdx)) {
                  val format = group.getTrackFormat(trackIdx)
                  val label = format.label ?: format.language ?: "CC ${trackIdx + 1}"
                  add(
                    TrackOption(
                      id = "t_${groupIdx}_${trackIdx}",
                      label = label,
                      groupIndex = groupIdx,
                      trackIndex = trackIdx,
                      isSelected = group.isTrackSelected(trackIdx),
                    ),
                  )
                }
              }
            }
          }
        },
      audioTracks =
        buildList {
          tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSupported) {
              for (trackIdx in 0 until group.length) {
                if (group.isTrackSupported(trackIdx)) {
                  val format = group.getTrackFormat(trackIdx)
                  val label = format.label ?: format.language ?: "Audio ${trackIdx + 1}"
                  add(
                    TrackOption(
                      id = "a_${groupIdx}_${trackIdx}",
                      label = label,
                      groupIndex = groupIdx,
                      trackIndex = trackIdx,
                      isSelected = group.isTrackSelected(trackIdx),
                    ),
                  )
                }
              }
            }
          }
        },
    )
}
