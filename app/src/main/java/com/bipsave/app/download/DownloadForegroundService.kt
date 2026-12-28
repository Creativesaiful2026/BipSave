package com.bipsave.app.download

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.bipsave.app.BipSaveApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Non-exported `dataSync` foreground service started strictly by explicit foreground user actions
 * (confirm download, resume, continue-all, retry). Never started from background receivers.
 *
 * Automatically calls `stopForeground` and `stopSelf()` when no active/pending downloads remain.
 */
class DownloadForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observerJob: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val container = (application as BipSaveApplication).container
    val notificationHelper = container.downloadNotificationHelper
    val engine = container.downloadEngine

    val initialNotification =
      notificationHelper.buildProgressNotification(
        activeCount = 1,
        aggregateDownloaded = 0L,
        aggregateTotal = null,
        aggregateSpeed = 0L,
        isWaitingForNetwork = engine.waitingForNetwork.value,
      )

    val startedForeground =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          startForeground(
            DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS,
            initialNotification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
          )
        } else {
          startForeground(
            DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS,
            initialNotification,
          )
        }
        true
      }.getOrElse { err ->
        if (
          err is SecurityException ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
              err is ForegroundServiceStartNotAllowedException)
        ) {
          engine.reportFgsUnavailable()
          stopSelf(startId)
          false
        } else {
          throw err
        }
      }

    if (!startedForeground) {
      return START_NOT_STICKY
    }

    container.networkPolicyMonitor.startObserving()
    engine.scheduleEligibleTasks()
    observeEngineAndStopWhenIdle()
    return START_NOT_STICKY
  }

  private fun observeEngineAndStopWhenIdle() {
    if (observerJob != null) return
    val container = (application as BipSaveApplication).container
    val engine = container.downloadEngine
    val repo = container.downloadTaskRepository
    val notifier = container.downloadNotificationHelper

    observerJob =
      serviceScope.launch {
        combine(
          repo.tasks,
          engine.progressFlow,
          engine.hasActiveWork,
          engine.waitingForNetwork,
          container.preferencesRepository.preferences,
        ) { tasks, progressMap, hasActive, isWaiting, prefs ->
          val activeTasks = tasks.filter { it.isActive }
          val aggDownloaded =
            activeTasks.sumOf { task -> progressMap[task.id]?.bytesDownloaded ?: task.bytesDownloaded }
          val allKnownTotals =
            activeTasks.all { task -> (progressMap[task.id]?.totalBytes ?: task.totalBytes) != null }
          val aggTotal =
            if (activeTasks.isNotEmpty() && allKnownTotals) {
              activeTasks.sumOf { task -> (progressMap[task.id]?.totalBytes ?: task.totalBytes) ?: 0L }
            } else {
              null
            }
          val aggSpeed =
            activeTasks.sumOf { task -> progressMap[task.id]?.speedBytesPerSec ?: task.speedBytesPerSec }

          ServiceUiSnapshot(
            activeCount = activeTasks.size,
            hasActiveWork = hasActive || activeTasks.isNotEmpty(),
            downloaded = aggDownloaded,
            total = aggTotal,
            speed = aggSpeed,
            isWaiting = isWaiting || activeTasks.any { it.isWaitingForNetwork },
            progressNotifEnabled = prefs.downloadProgressNotificationsEnabled,
          )
        }.collect { snap ->
          if (!snap.hasActiveWork && snap.activeCount == 0) {
            notifier.cancelProgressNotification()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
          } else {
            notifier.updateProgressNotificationThrottled(
              enabledInPrefs = snap.progressNotifEnabled,
              activeCount = snap.activeCount.coerceAtLeast(1),
              aggregateDownloaded = snap.downloaded,
              aggregateTotal = snap.total,
              aggregateSpeed = snap.speed,
              isWaitingForNetwork = snap.isWaiting,
            )
          }
        }
      }
  }

  override fun onDestroy() {
    observerJob?.cancel()
    observerJob = null
    serviceScope.cancel()
    val container = (application as BipSaveApplication).container
    container.downloadNotificationHelper.cancelProgressNotification()
    super.onDestroy()
  }

  private data class ServiceUiSnapshot(
    val activeCount: Int,
    val hasActiveWork: Boolean,
    val downloaded: Long,
    val total: Long?,
    val speed: Long,
    val isWaiting: Boolean,
    val progressNotifEnabled: Boolean,
  )

  companion object {
    /**
     * Requests the foreground download service strictly from an explicit foreground user action.
     * Falls back to foreground-only engine execution if Android rejects the FGS start.
     */
    fun startFromUserAction(context: Context): Boolean {
      val appContainer = (context.applicationContext as BipSaveApplication).container
      val intent = Intent(context, DownloadForegroundService::class.java)
      return runCatching {
        ContextCompat.startForegroundService(context, intent)
        true
      }.getOrElse { err ->
        if (
          err is SecurityException ||
            err is IllegalStateException ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
              err is ForegroundServiceStartNotAllowedException)
        ) {
          appContainer.downloadEngine.reportFgsUnavailable()
          appContainer.downloadEngine.scheduleEligibleTasks()
          false
        } else {
          throw err
        }
      }
    }
  }
}
