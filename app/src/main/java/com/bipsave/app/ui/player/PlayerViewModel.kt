package com.bipsave.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.Player
import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.domain.model.OwnMediaItem
import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.PlaybackSnapshot
import com.bipsave.app.domain.model.TrackOption
import com.bipsave.app.domain.util.PlaybackMath
import com.bipsave.app.player.PlayerSessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates the single [PlayerSessionManager] instance with S-04 PlayerScreen UI state.
 * Never instantiates a second ExoPlayer or MediaSessionService.
 */
class PlayerViewModel(
  private val mediaId: String?,
  private val localMediaItem: OwnMediaItem? = null,
  private val ownMediaRepository: OwnMediaRepository,
  private val sessionManager: PlayerSessionManager,
) : ViewModel() {

  val snapshot: StateFlow<PlaybackSnapshot> = sessionManager.snapshot
  val activePlayer: StateFlow<Player?> = sessionManager.activePlayer

  private val _isInvalidItem = MutableStateFlow(false)
  val isInvalidItem: StateFlow<Boolean> = _isInvalidItem.asStateFlow()

  private val _isControlsLocked = MutableStateFlow(false)
  val isControlsLocked: StateFlow<Boolean> = _isControlsLocked.asStateFlow()

  private val _showOptionsSheet = MutableStateFlow(false)
  val showOptionsSheet: StateFlow<Boolean> = _showOptionsSheet.asStateFlow()

  init {
    val item =
      when {
        localMediaItem != null -> localMediaItem
        mediaId == null -> sessionManager.snapshot.value.currentMedia ?: ownMediaRepository.getAllSamples().firstOrNull()
        else -> ownMediaRepository.findById(mediaId)
      }
    if (item == null) {
      _isInvalidItem.value = true
    } else {
      _isInvalidItem.value = false
      sessionManager.loadAndPlay(item)
    }
  }

  fun onScreenVisible(visible: Boolean) {
    sessionManager.setPlayerScreenActive(visible)
  }

  fun onTogglePlayPause() = sessionManager.togglePlayPause()

  fun onSeekTo(positionMs: Long) = sessionManager.seekTo(positionMs)

  fun onSeekBack() = sessionManager.seekBy(-PlaybackMath.DEFAULT_SEEK_DELTA_MS)

  fun onSeekForward() = sessionManager.seekBy(PlaybackMath.DEFAULT_SEEK_DELTA_MS)

  fun onRetry() = sessionManager.retry()

  fun onSetSpeed(speed: Float) = sessionManager.setSpeed(speed)

  fun onSetFitMode(mode: PlaybackFitMode) = sessionManager.setFitMode(mode)

  fun onToggleLoop() = sessionManager.toggleLoop()

  fun onSelectQuality(option: TrackOption?) = sessionManager.selectQuality(option)

  fun onSelectCaption(option: TrackOption?) = sessionManager.selectCaption(option)

  fun onSelectAudioTrack(option: TrackOption?) = sessionManager.selectAudioTrack(option)

  fun onToggleLock() {
    _isControlsLocked.value = !_isControlsLocked.value
  }

  fun onSetOptionsSheetVisible(visible: Boolean) {
    _showOptionsSheet.value = visible
  }

  fun shouldShowNotificationRationaleOnce(): Boolean =
    sessionManager.shouldShowNotificationRationaleOnce()

  fun onNotificationRationaleDismissed() {
    sessionManager.markNotificationRationaleShown()
    sessionManager.onNotificationPermissionResult(granted = false)
  }

  fun onNotificationPermissionResult(granted: Boolean) {
    sessionManager.onNotificationPermissionResult(granted)
  }

  fun onSavePositionForLifecycle() = sessionManager.saveCurrentPosition()

  fun onClosePlayer() = sessionManager.stopAndClose()

  companion object {
    fun factory(
      mediaId: String?,
      ownMediaRepository: OwnMediaRepository,
      sessionManager: PlayerSessionManager,
      localMediaItem: OwnMediaItem? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          PlayerViewModel(
            mediaId = mediaId,
            localMediaItem = localMediaItem,
            ownMediaRepository = ownMediaRepository,
            sessionManager = sessionManager,
          ) as T
      }
  }
}
