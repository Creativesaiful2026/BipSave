package com.bipsave.app.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import com.bipsave.app.R
import com.bipsave.app.domain.util.PlaybackMath

/**
 * Helper managing Android Picture-in-Picture (PiP) eligibility, aspect ratio clamping,
 * and immutable RemoteAction controls (Play/Pause and Close).
 * Never uses SYSTEM_ALERT_WINDOW or floating overlay windows.
 */
object PipController {
  const val ACTION_PIP_TOGGLE_PLAY = "com.bipsave.app.action.PIP_TOGGLE_PLAY"
  const val ACTION_PIP_CLOSE = "com.bipsave.app.action.PIP_CLOSE"

  private const val REQUEST_TOGGLE_PLAY = 3101
  private const val REQUEST_CLOSE = 3102

  fun isPipSupported(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

  fun buildParams(
    context: Context,
    aspectRatio: Float,
    isPlaying: Boolean,
  ): PictureInPictureParams {
    val (num, den) = PlaybackMath.clampPipAspectRatio(aspectRatio)
    val playPauseIntent =
      PendingIntent.getBroadcast(
        context,
        REQUEST_TOGGLE_PLAY,
        Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val closeIntent =
      PendingIntent.getBroadcast(
        context,
        REQUEST_CLOSE,
        Intent(ACTION_PIP_CLOSE).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val playPauseIcon =
      Icon.createWithResource(
        context,
        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
      )
    val playPauseLabel =
      context.getString(if (isPlaying) R.string.player_pip_action_pause else R.string.player_pip_action_play)

    val closeIcon = Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel)
    val closeLabel = context.getString(R.string.player_pip_action_close)

    val actions =
      listOf(
        RemoteAction(playPauseIcon, playPauseLabel, playPauseLabel, playPauseIntent),
        RemoteAction(closeIcon, closeLabel, closeLabel, closeIntent),
      )

    val builder =
      PictureInPictureParams.Builder()
        .setAspectRatio(Rational(num, den))
        .setActions(actions)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      builder.setAutoEnterEnabled(false) // Managed explicitly via onUserLeaveHint when eligible.
    }
    return builder.build()
  }

  fun enterPipIfEligible(
    activity: Activity,
    aspectRatio: Float,
    isPlaying: Boolean,
  ): Boolean {
    if (!isPipSupported(activity)) return false
    if (activity.isInPictureInPictureMode) return true
    return runCatching {
      activity.enterPictureInPictureMode(buildParams(activity, aspectRatio, isPlaying))
    }.getOrDefault(false)
  }

  fun updatePipParams(
    activity: Activity,
    aspectRatio: Float,
    isPlaying: Boolean,
  ) {
    if (!isPipSupported(activity)) return
    if (activity.isInPictureInPictureMode) {
      runCatching {
        activity.setPictureInPictureParams(buildParams(activity, aspectRatio, isPlaying))
      }
    }
  }
}
