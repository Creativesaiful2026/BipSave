package com.bipsave.app.download

import com.bipsave.app.domain.model.DownloadTaskStatus

/**
 * Explicit lifecycle state machine for `download_tasks` preventing illegal transitions or loops.
 */
object DownloadStateMachine {

  private val allowedTransitions: Map<DownloadTaskStatus, Set<DownloadTaskStatus>> =
    mapOf(
      DownloadTaskStatus.PENDING to
        setOf(
          DownloadTaskStatus.RUNNING,
          DownloadTaskStatus.PAUSED,
          DownloadTaskStatus.FAILED,
          DownloadTaskStatus.CANCELLED,
        ),
      DownloadTaskStatus.RUNNING to
        setOf(
          DownloadTaskStatus.PENDING,
          DownloadTaskStatus.PAUSED,
          DownloadTaskStatus.COMPLETED,
          DownloadTaskStatus.FAILED,
          DownloadTaskStatus.CANCELLED,
        ),
      DownloadTaskStatus.PAUSED to
        setOf(
          DownloadTaskStatus.PENDING,
          DownloadTaskStatus.RUNNING,
          DownloadTaskStatus.CANCELLED,
        ),
      DownloadTaskStatus.FAILED to
        setOf(
          DownloadTaskStatus.PENDING,
          DownloadTaskStatus.CANCELLED,
        ),
      DownloadTaskStatus.COMPLETED to
        setOf(
          DownloadTaskStatus.COMPLETED,
        ),
      DownloadTaskStatus.CANCELLED to
        setOf(
          DownloadTaskStatus.PENDING,
        ),
    )

  fun canTransition(from: DownloadTaskStatus, to: DownloadTaskStatus): Boolean =
    to in (allowedTransitions[from] ?: emptySet())

  fun canPause(status: DownloadTaskStatus): Boolean =
    status == DownloadTaskStatus.PENDING || status == DownloadTaskStatus.RUNNING

  fun canResume(status: DownloadTaskStatus): Boolean =
    status == DownloadTaskStatus.PAUSED

  fun canRetry(status: DownloadTaskStatus): Boolean =
    status == DownloadTaskStatus.FAILED || status == DownloadTaskStatus.CANCELLED

  fun canCancel(status: DownloadTaskStatus): Boolean =
    status == DownloadTaskStatus.PENDING ||
      status == DownloadTaskStatus.RUNNING ||
      status == DownloadTaskStatus.PAUSED
}
