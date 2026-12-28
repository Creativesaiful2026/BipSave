package com.bipsave.app.domain.util

import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.TrackAvailability
import com.bipsave.app.domain.model.TrackOption
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin playback formatting, seek clamping, speed validation, PiP ratio clamping,
 * and track-availability filtering helpers (no Android framework dependencies).
 */
object PlaybackMath {
  val SUPPORTED_SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
  const val DEFAULT_SEEK_DELTA_MS: Long = 10_000L
  const val AUTO_HIDE_CONTROLS_MS: Long = 3_000L
  const val MIN_PIP_ASPECT_RATIO: Float = 0.42f
  const val MAX_PIP_ASPECT_RATIO: Float = 2.38f

  fun formatTime(millis: Long): String {
    if (millis <= 0L) return "0:00"
    val totalSeconds = millis / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun clampSeekPosition(positionMs: Long, durationMs: Long): Long {
    if (positionMs <= 0L) return 0L
    return if (durationMs > 0L) positionMs.coerceAtMost(durationMs) else positionMs
  }

  fun seekByDelta(currentMs: Long, deltaMs: Long, durationMs: Long): Long =
    clampSeekPosition(currentMs + deltaMs, durationMs)

  fun normalizeSpeed(speed: Float): Float {
    val safe = speed.coerceIn(SUPPORTED_SPEEDS.first(), SUPPORTED_SPEEDS.last())
    return SUPPORTED_SPEEDS.minByOrNull { abs(it - safe) } ?: 1.0f
  }

  fun formatSpeedLabel(speed: Float): String {
    val normalized = normalizeSpeed(speed)
    return if (normalized == 1.0f || normalized == 2.0f) {
      String.format(Locale.US, "%.1fx", normalized)
    } else {
      "${normalized}x"
    }
  }

  fun nextFitMode(current: PlaybackFitMode): PlaybackFitMode =
    when (current) {
      PlaybackFitMode.FIT -> PlaybackFitMode.FILL
      PlaybackFitMode.FILL -> PlaybackFitMode.ZOOM
      PlaybackFitMode.ZOOM -> PlaybackFitMode.FIT
    }

  /**
   * Clamps arbitrary video aspect ratio to Android PictureInPictureParams safe bounds
   * so setAspectRatio never throws IllegalArgumentException on extreme video dimensions.
   */
  fun clampPipAspectRatio(rawRatio: Float): Pair<Int, Int> {
    val valid = if (rawRatio.isFinite() && rawRatio > 0f) rawRatio else 16f / 9f
    val clamped = valid.coerceIn(MIN_PIP_ASPECT_RATIO, MAX_PIP_ASPECT_RATIO)
    val denominator = 1000
    val numerator = (clamped * denominator).toInt().coerceIn(420, 2380)
    return numerator to denominator
  }

  /**
   * Exposes quality/caption/audio choices ONLY when the underlying stream actually provides them.
   */
  fun buildTrackAvailability(
    qualities: List<TrackOption>,
    captions: List<TrackOption>,
    audioTracks: List<TrackOption>,
  ): TrackAvailability =
    TrackAvailability(
      qualityOptions = qualities.distinctBy { it.label }.sortedByDescending { parseHeight(it.label) },
      captionOptions = captions,
      audioTrackOptions = audioTracks,
    )

  private fun parseHeight(label: String): Int {
    val digits = label.takeWhile { it.isDigit() }
    return digits.toIntOrNull() ?: 0
  }
}
