package com.bipsave.app.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bipsave.app.MainActivity
import com.bipsave.app.R
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.formatSpeedHuman

/**
 * Manages BipSave's own download notification channels and throttled summary notifications.
 * Uses BipSave-specific channel IDs/groups and safely no-ops when POST_NOTIFICATIONS is denied.
 */
class DownloadNotificationHelper(private val context: Context) {

  private val notificationManager: NotificationManager =
    context.getSystemService(NotificationManager::class.java)

  private var lastProgressPostMillis: Long = 0L
  private var lastActiveCount: Int = -1
  private var lastWaitingState: Boolean = false

  fun ensureChannels() {
    val progressChannel =
      NotificationChannel(
        CHANNEL_PROGRESS_ID,
        context.getString(R.string.notification_channel_download_progress_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = context.getString(R.string.notification_channel_download_progress_desc)
        setShowBadge(false)
      }

    val completedChannel =
      NotificationChannel(
        CHANNEL_COMPLETED_ID,
        context.getString(R.string.notification_channel_download_completed_name),
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = context.getString(R.string.notification_channel_download_completed_desc)
      }

    notificationManager.createNotificationChannel(progressChannel)
    notificationManager.createNotificationChannel(completedChannel)
  }

  fun hasNotificationPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  }

  /**
   * Builds the foreground summary notification for [DownloadForegroundService].
   * Always safe to pass into `startForeground()` even if notification permission is denied.
   */
  fun buildProgressNotification(
    activeCount: Int,
    aggregateDownloaded: Long,
    aggregateTotal: Long?,
    aggregateSpeed: Long,
    isWaitingForNetwork: Boolean,
  ): Notification {
    ensureChannels()
    val contentIntent = createOpenFilesPendingIntent(requestCode = 5001)
    val title =
      when {
        isWaitingForNetwork -> context.getString(R.string.notification_download_waiting_title)
        activeCount <= 1 -> context.getString(R.string.notification_download_active_single)
        else -> context.getString(R.string.notification_download_active_plural, activeCount)
      }
    val speedLabel = formatSpeedHuman(aggregateSpeed)
    val hasDeterminate =
      !isWaitingForNetwork && aggregateTotal != null && aggregateTotal > 0L
    val percent =
      if (hasDeterminate) {
        ((aggregateDownloaded * 100L) / aggregateTotal).toInt().coerceIn(0, 100)
      } else {
        0
      }
    val text =
      when {
        isWaitingForNetwork -> context.getString(R.string.notification_download_waiting_body)
        hasDeterminate && speedLabel.isNotEmpty() ->
          context.getString(R.string.notification_download_progress_pct_speed, percent, speedLabel)
        hasDeterminate -> context.getString(R.string.notification_download_progress_pct, percent)
        speedLabel.isNotEmpty() ->
          context.getString(R.string.notification_download_progress_speed, speedLabel)
        else -> context.getString(R.string.notification_download_progress_indeterminate)
      }

    return NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
      .setSmallIcon(R.drawable.ic_stat_bipsave)
      .setContentTitle(title)
      .setContentText(text)
      .setContentIntent(contentIntent)
      .setGroup(GROUP_DOWNLOADING)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_PROGRESS)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setProgress(100, percent, !hasDeterminate && !isWaitingForNetwork)
      .build()
  }

  /**
   * Posts a throttled progress update (~2 updates/sec max) while tasks are active.
   */
  fun updateProgressNotificationThrottled(
    enabledInPrefs: Boolean,
    activeCount: Int,
    aggregateDownloaded: Long,
    aggregateTotal: Long?,
    aggregateSpeed: Long,
    isWaitingForNetwork: Boolean,
    force: Boolean = false,
  ) {
    if (!enabledInPrefs || !hasNotificationPermission()) return
    val now = System.currentTimeMillis()
    val stateChanged = activeCount != lastActiveCount || isWaitingForNetwork != lastWaitingState
    if (!force && !stateChanged && now - lastProgressPostMillis < MIN_UPDATE_INTERVAL_MS) {
      return
    }
    lastProgressPostMillis = now
    lastActiveCount = activeCount
    lastWaitingState = isWaitingForNetwork

    val notification =
      buildProgressNotification(
        activeCount = activeCount,
        aggregateDownloaded = aggregateDownloaded,
        aggregateTotal = aggregateTotal,
        aggregateSpeed = aggregateSpeed,
        isWaitingForNetwork = isWaitingForNetwork,
      )
    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_PROGRESS, notification)
    }
  }

  fun cancelProgressNotification() {
    lastActiveCount = -1
    lastWaitingState = false
    runCatching {
      NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_PROGRESS)
    }
  }

  fun postCompletedNotification(
    task: DownloadTask,
    enabledInPrefs: Boolean,
  ) {
    if (!enabledInPrefs || !hasNotificationPermission()) return
    ensureChannels()
    val openIntent = createOpenFilesPendingIntent(requestCode = task.id.hashCode(), completedId = task.id)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_COMPLETED_ID)
        .setSmallIcon(R.drawable.ic_stat_bipsave)
        .setContentTitle(context.getString(R.string.notification_download_completed_title))
        .setContentText(context.getString(R.string.notification_download_completed_body, task.title))
        .setContentIntent(openIntent)
        .setAutoCancel(true)
        .setGroup(GROUP_COMPLETED)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()

    runCatching {
      NotificationManagerCompat.from(context).notify(
        NOTIFICATION_ID_COMPLETED_BASE + (task.id.hashCode() and 0x7FFF),
        notification,
      )
    }
  }

  fun postCompletedSummaryNotification(
    completedCount: Int,
    enabledInPrefs: Boolean,
  ) {
    if (!enabledInPrefs || !hasNotificationPermission() || completedCount < 2) return
    ensureChannels()
    val openIntent = createOpenFilesPendingIntent(requestCode = 5002)
    val summary =
      NotificationCompat.Builder(context, CHANNEL_COMPLETED_ID)
        .setSmallIcon(R.drawable.ic_stat_bipsave)
        .setContentTitle(context.getString(R.string.notification_download_completed_summary_title))
        .setContentText(
          context.getString(R.string.notification_download_completed_summary_body, completedCount),
        )
        .setContentIntent(openIntent)
        .setAutoCancel(true)
        .setGroup(GROUP_COMPLETED)
        .setGroupSummary(true)
        .build()

    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_COMPLETED_SUMMARY, summary)
    }
  }

  private fun createOpenFilesPendingIntent(
    requestCode: Int,
    completedId: String? = null,
  ): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_FILES, true)
        if (completedId != null) {
          putExtra(EXTRA_COMPLETED_TASK_ID, completedId)
        }
      }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
  }

  companion object {
    const val CHANNEL_PROGRESS_ID = "bipsave_download_progress"
    const val CHANNEL_COMPLETED_ID = "bipsave_download_completed"
    const val GROUP_DOWNLOADING = "bipsave_group_downloading"
    const val GROUP_COMPLETED = "bipsave_group_completed"
    const val NOTIFICATION_ID_PROGRESS = 4101
    const val NOTIFICATION_ID_COMPLETED_SUMMARY = 4102
    const val NOTIFICATION_ID_COMPLETED_BASE = 4200
    const val MIN_UPDATE_INTERVAL_MS = 500L // ~2 updates/sec max; prevents per-percent spam.
    const val EXTRA_OPEN_FILES = "com.bipsave.app.extra.OPEN_FILES"
    const val EXTRA_COMPLETED_TASK_ID = "com.bipsave.app.extra.COMPLETED_TASK_ID"
  }
}
