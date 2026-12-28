package com.bipsave.app.domain.model

/**
 * Supported owned/authorised sample media formats for Phase 3 playback.
 */
enum class SampleMediaType {
  VIDEO_MP4,
  AUDIO,
  VIDEO_HLS,
}

/**
 * Video surface resize mode exposed in Player options (S-04).
 */
enum class PlaybackFitMode {
  FIT,
  FILL,
  ZOOM,
}

/**
 * Metadata for a single owned/authorised sample media item played in Media3 ExoPlayer.
 */
data class OwnMediaItem(
  val id: String,
  val title: String,
  val creator: String,
  val shortDescription: String,
  val url: String,
  val mimeType: String,
  val mediaType: SampleMediaType,
  val durationHintMs: Long,
  val artworkTone: PlaceholderTone,
)

/**
 * Track selection option built exclusively from tracks actually exposed by the current stream.
 */
data class TrackOption(
  val id: String,
  val label: String,
  val groupIndex: Int,
  val trackIndex: Int,
  val isSelected: Boolean,
)

data class TrackAvailability(
  val qualityOptions: List<TrackOption> = emptyList(),
  val captionOptions: List<TrackOption> = emptyList(),
  val audioTrackOptions: List<TrackOption> = emptyList(),
) {
  val hasQualities: Boolean get() = qualityOptions.isNotEmpty()
  val hasCaptions: Boolean get() = captionOptions.isNotEmpty()
  val hasAudioTracks: Boolean get() = audioTrackOptions.isNotEmpty()
}

/**
 * App-wide single source of truth playback state emitted by [PlayerSessionManager].
 */
data class PlaybackSnapshot(
  val currentMedia: OwnMediaItem? = null,
  val isConnected: Boolean = false,
  val isLoading: Boolean = false,
  val isBuffering: Boolean = false,
  val isPlaying: Boolean = false,
  val isEnded: Boolean = false,
  val positionMs: Long = 0L,
  val bufferedPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val fitMode: PlaybackFitMode = PlaybackFitMode.FIT,
  val isLooping: Boolean = false,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  val errorMessage: String? = null,
  val trackAvailability: TrackAvailability = TrackAvailability(),
  val isInPipMode: Boolean = false,
  val notificationPermissionDenied: Boolean = false,
  val showNotificationRationale: Boolean = false,
) {
  val aspectRatio: Float
    get() =
      if (videoWidth > 0 && videoHeight > 0) {
        videoWidth.toFloat() / videoHeight.toFloat()
      } else {
        16f / 9f
      }
}
