package com.bipsave.app.download

import com.bipsave.app.BuildConfig
import com.bipsave.app.data.download.DownloadDestinationProvider
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.repository.DownloadTaskRepository
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.OkHttpClient

/**
 * Resumable direct HTTP(S) download engine backed by Room + OkHttp.
 *
 * Guarantees:
 * - Zero HLS segment download/merge or audio/video conversion (direct files only).
 * - Writes strictly to `<target>.part`, checks free disk space before start and writes,
 *   flushes/syncs, and atomically renames to a unique final filename without overwriting.
 * - Supports HTTP Range resume (`206` append, `200` truncate/restart, `416` finalize/error,
 *   `ETag`/`Last-Modified` change validation).
 * - Respects `maxConcurrentDownloads` (`1..3`) and `allowMobileDataDownloads` policy.
 * - Bounded exponential backoff retries for transient failures only.
 * - Throttled progress updates (~2 updates/sec per active task via [progressFlow]).
 * - No full URL/token logging in release.
 */
class DownloadEngine(
  private val repository: DownloadTaskRepository,
  private val destinationProvider: DownloadDestinationProvider,
  private val httpClient: OkHttpClient = DownloadHttpClientFactory.createClient(),
  private val isDebugBuild: Boolean = BuildConfig.DEBUG,
  private val retryPolicy: DownloadRetryPolicy = DownloadRetryPolicy(),
  private val maxConcurrentProvider: () -> Int = { 2 },
  private val allowMobileDataProvider: () -> Boolean = { true },
  private val networkStatusProvider: () -> NetworkStatus = { NetworkStatus(true, false) },
  private val errorMessageResolver: (DownloadErrorCode) -> String = { it.code },
  private val onTaskCompleted: (DownloadTask, Int) -> Unit = { _, _ -> },
  /** Optional hook exporting a finalized app-private file to a user-selected SAF tree URI. */
  private val safExportHandler: ((File, DownloadTask) -> Pair<String, String>?)? = null,
  /** Optional hook verifying SAF tree writeability before starting a transfer. */
  private val safPathValidator: (() -> Boolean)? = null,
  /** Optional hook deleting a completed file (app-private path or SAF content:// URI). */
  private val deleteFileHandler: ((String) -> Unit)? = null,
  private val progressThrottleMillis: Long = PROGRESS_EMIT_INTERVAL_MS,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
) {

  private val schedulerMutex = Mutex()
  private val activeJobs = ConcurrentHashMap<String, Job>()
  private val activeCalls = ConcurrentHashMap<String, Call>()
  private val pausedIds = ConcurrentHashMap.newKeySet<String>()
  private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
  private val sessionCompletedCount = AtomicInteger(0)

  private val _progressFlow = MutableStateFlow<Map<String, DownloadProgressSnapshot>>(emptyMap())
  val progressFlow: StateFlow<Map<String, DownloadProgressSnapshot>> = _progressFlow.asStateFlow()

  private val _hasActiveWork = MutableStateFlow(false)
  val hasActiveWork: StateFlow<Boolean> = _hasActiveWork.asStateFlow()

  private val _waitingForNetwork = MutableStateFlow(false)
  val waitingForNetwork: StateFlow<Boolean> = _waitingForNetwork.asStateFlow()

  private val _events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 16)
  val events: SharedFlow<EngineEvent> = _events.asSharedFlow()

  /**
   * Converts stale `RUNNING` tasks left behind after process death/force-stop into `PAUSED`
   * with an honest interrupted notice. Does NOT auto-start a foreground service.
   */
  suspend fun recoverStaleRunningTasks(): Int =
    repository.recoverStaleRunningTasks(errorMessageResolver(DownloadErrorCode.INTERRUPTED))

  /**
   * Schedules eligible `PENDING` tasks up to the current max-concurrency cap.
   * Called strictly after an explicit foreground user action or policy/network callback
   * while the app/service is already running.
   */
  fun scheduleEligibleTasks() {
    scope.launch {
      dispatchLoop()
    }
  }

  /**
   * Re-evaluates running and pending tasks whenever network connectivity or policy toggles change.
   */
  fun onPolicyOrNetworkChanged() {
    scope.launch {
      val allowed = isNetworkTransferAllowed()
      if (!allowed) {
        val runningIds = activeJobs.keys.toList()
        if (runningIds.isNotEmpty()) {
          _waitingForNetwork.value = true
        }
        runningIds.forEach { taskId ->
          val task = repository.getById(taskId)
          if (task != null && task.status == DownloadTaskStatus.RUNNING) {
            // Stop active transfer cleanly without losing .part progress; mark waiting.
            activeCalls.remove(taskId)?.cancel()
            activeJobs.remove(taskId)?.cancel()
            repository.updateState(
              id = taskId,
              status = DownloadTaskStatus.PENDING,
              errorCode = DownloadErrorCode.OFFLINE.code,
              errorMessage = errorMessageResolver(DownloadErrorCode.OFFLINE),
              isWaitingForNetwork = true,
              speedBytesPerSec = 0L,
            )
            clearProgressSnapshot(taskId)
          }
        }
        updateActiveFlags()
      } else {
        _waitingForNetwork.value = false
        dispatchLoop()
      }
    }
  }

  suspend fun pauseTask(taskId: String) {
    pausedIds.add(taskId)
    activeCalls.remove(taskId)?.cancel()
    activeJobs.remove(taskId)?.cancel()
    val task = repository.getById(taskId)
    if (task != null && DownloadStateMachine.canPause(task.status)) {
      repository.updateState(
        id = taskId,
        status = DownloadTaskStatus.PAUSED,
        errorCode = null,
        errorMessage = null,
        isWaitingForNetwork = false,
        speedBytesPerSec = 0L,
      )
    }
    clearProgressSnapshot(taskId)
    updateActiveFlags()
    dispatchLoop()
  }

  suspend fun pauseAll() {
    val active = repository.findActiveOrPending()
    active.forEach { task ->
      pausedIds.add(task.id)
      activeCalls.remove(task.id)?.cancel()
      activeJobs.remove(task.id)?.cancel()
      repository.updateState(
        id = task.id,
        status = DownloadTaskStatus.PAUSED,
        errorCode = null,
        errorMessage = null,
        isWaitingForNetwork = false,
        speedBytesPerSec = 0L,
      )
      clearProgressSnapshot(task.id)
    }
    updateActiveFlags()
  }

  suspend fun resumeTask(taskId: String) {
    pausedIds.remove(taskId)
    cancelledIds.remove(taskId)
    val task = repository.getById(taskId) ?: return
    if (DownloadStateMachine.canResume(task.status) || DownloadStateMachine.canRetry(task.status)) {
      repository.updateRetryState(
        id = taskId,
        retryCount = if (DownloadStateMachine.canRetry(task.status)) 0 else task.retryCount,
        status = DownloadTaskStatus.PENDING,
        errorCode = null,
        errorMessage = null,
        isWaitingForNetwork = false,
      )
      dispatchLoop()
    }
  }

  suspend fun continueAll() {
    val paused = repository.findByStatus(DownloadTaskStatus.PAUSED)
    paused.forEach { task ->
      pausedIds.remove(task.id)
      cancelledIds.remove(task.id)
      repository.updateState(
        id = task.id,
        status = DownloadTaskStatus.PENDING,
        errorCode = null,
        errorMessage = null,
        isWaitingForNetwork = false,
        speedBytesPerSec = 0L,
      )
    }
    dispatchLoop()
  }

  suspend fun retryTask(taskId: String) {
    resumeTask(taskId)
  }

  suspend fun cancelTask(taskId: String) {
    cancelledIds.add(taskId)
    pausedIds.remove(taskId)
    activeCalls.remove(taskId)?.cancel()
    activeJobs.remove(taskId)?.cancel()
    val task = repository.getById(taskId)
    if (task != null) {
      deletePartialFileForTask(task)
      if (DownloadStateMachine.canCancel(task.status)) {
        repository.updateState(
          id = taskId,
          status = DownloadTaskStatus.CANCELLED,
          errorCode = null,
          errorMessage = null,
          isWaitingForNetwork = false,
          speedBytesPerSec = 0L,
        )
      }
    }
    clearProgressSnapshot(taskId)
    updateActiveFlags()
    dispatchLoop()
  }

  suspend fun deleteTask(taskId: String, deleteFinalFile: Boolean) {
    cancelledIds.add(taskId)
    pausedIds.remove(taskId)
    activeCalls.remove(taskId)?.cancel()
    activeJobs.remove(taskId)?.cancel()
    val task = repository.getById(taskId)
    if (task != null) {
      deletePartialFileForTask(task)
      if (deleteFinalFile && !task.filePath.isNullOrBlank()) {
        val customDelete = deleteFileHandler
        if (customDelete != null) {
          customDelete(task.filePath)
        } else {
          DownloadFileUtils.deleteQuietly(File(task.filePath))
        }
      }
    }
    repository.removeTask(taskId)
    clearProgressSnapshot(taskId)
    updateActiveFlags()
    dispatchLoop()
  }

  suspend fun markTaskRead(taskId: String) {
    repository.markRead(taskId)
  }

  suspend fun markAllCompletedRead() {
    repository.markAllCompletedRead()
  }

  fun reportFgsUnavailable() {
    _events.tryEmit(EngineEvent.FgsUnavailable)
  }

  private suspend fun dispatchLoop() {
    schedulerMutex.withLock {
      val maxConcurrent = maxConcurrentProvider().coerceIn(1, 3)
      val pending = repository.findByStatus(DownloadTaskStatus.PENDING)

      if (pending.isEmpty()) {
        _waitingForNetwork.value = false
        updateActiveFlags()
        return
      }

      if (!isNetworkTransferAllowed()) {
        _waitingForNetwork.value = true
        pending.forEach { task ->
          if (!task.isWaitingForNetwork) {
            repository.updateState(
              id = task.id,
              status = DownloadTaskStatus.PENDING,
              errorCode = null,
              errorMessage = null,
              isWaitingForNetwork = true,
              speedBytesPerSec = 0L,
            )
          }
        }
        updateActiveFlags()
        return
      }

      _waitingForNetwork.value = false
      for (task in pending) {
        if (activeJobs.size >= maxConcurrent) break
        if (activeJobs.containsKey(task.id)) continue
        if (pausedIds.contains(task.id) || cancelledIds.contains(task.id)) continue

        val job =
          scope.launch(ioDispatcher) {
            runTaskWithRetries(task.id)
          }
        activeJobs[task.id] = job
        job.invokeOnCompletion {
          activeJobs.remove(task.id)
          activeCalls.remove(task.id)
          clearProgressSnapshot(task.id)
          scope.launch {
            updateActiveFlags()
            dispatchLoop()
          }
        }
      }
      updateActiveFlags()
    }
  }

  private suspend fun runTaskWithRetries(taskId: String) {
    while (scope.isActive) {
      if (pausedIds.contains(taskId) || cancelledIds.contains(taskId)) return
      val task = repository.getById(taskId) ?: return
      if (task.status == DownloadTaskStatus.COMPLETED || task.status == DownloadTaskStatus.CANCELLED) {
        return
      }

      if (!isNetworkTransferAllowed()) {
        repository.updateState(
          id = taskId,
          status = DownloadTaskStatus.PENDING,
          errorCode = null,
          errorMessage = null,
          isWaitingForNetwork = true,
          speedBytesPerSec = 0L,
        )
        _waitingForNetwork.value = true
        return
      }

      when (val outcome = executeSingleAttempt(task)) {
        AttemptOutcome.Completed -> return
        AttemptOutcome.PausedOrCancelled -> return
        AttemptOutcome.WaitingForNetwork -> return
        is AttemptOutcome.Failed -> {
          val latest = repository.getById(taskId) ?: return
          if (pausedIds.contains(taskId) || cancelledIds.contains(taskId)) return
          if (retryPolicy.canAutoRetry(latest.retryCount, outcome.errorCode)) {
            val nextAttempt = latest.retryCount + 1
            val backoffMs = retryPolicy.delayMillisForAttempt(nextAttempt)
            repository.updateRetryState(
              id = taskId,
              retryCount = nextAttempt,
              status = DownloadTaskStatus.PENDING,
              errorCode = outcome.errorCode.code,
              errorMessage = errorMessageResolver(outcome.errorCode),
              isWaitingForNetwork = false,
            )
            clearProgressSnapshot(taskId)
            delay(backoffMs)
            // Loop continues for bounded auto-retry.
          } else {
            repository.updateState(
              id = taskId,
              status = DownloadTaskStatus.FAILED,
              errorCode = outcome.errorCode.code,
              errorMessage = errorMessageResolver(outcome.errorCode),
              isWaitingForNetwork = false,
              speedBytesPerSec = 0L,
            )
            clearProgressSnapshot(taskId)
            return
          }
        }
      }
    }
  }

  private suspend fun executeSingleAttempt(task: DownloadTask): AttemptOutcome {
    // Reject HLS playlists explicitly — HLS stays playback-only in ExoPlayer.
    if (DownloadFileUtils.isHlsOrUnsupportedDirectFormat(task.sourceUrl, task.container, task.mimeType)) {
      return AttemptOutcome.Failed(DownloadErrorCode.UNSUPPORTED_FORMAT)
    }

    // Verify persisted SAF tree permission before starting a transfer if custom folder is active.
    if (safPathValidator != null && !safPathValidator.invoke()) {
      return AttemptOutcome.Failed(DownloadErrorCode.STORAGE_UNAVAILABLE)
    }

    val destinationDir =
      task.destinationPath
        ?.takeIf { it.isNotBlank() && !it.startsWith("content://", ignoreCase = true) }
        ?.let { File(it) }
        ?: destinationProvider.resolveDestinationDirectory()
    if (destinationDir == null || !destinationProvider.isWritableDirectory(destinationDir)) {
      return AttemptOutcome.Failed(DownloadErrorCode.STORAGE_UNAVAILABLE)
    }

    val targetFileName =
      task.targetFileName?.takeIf { it.isNotBlank() }
        ?: DownloadFileUtils.allocateUniqueFileName(
          directory = destinationDir,
          desiredFileName = DownloadFileUtils.sanitizeFileName(task.title, task.container),
        )
    val partFile = DownloadFileUtils.partFileFor(destinationDir, targetFileName)
    val existingBytes = if (partFile.exists()) partFile.length() else 0L

    // Pre-start disk space check.
    val knownTotal = task.totalBytes
    if (knownTotal != null && knownTotal > existingBytes) {
      val needed = knownTotal - existingBytes
      val available = destinationProvider.availableBytes(destinationDir)
      if (available < needed) {
        return AttemptOutcome.Failed(DownloadErrorCode.NO_SPACE)
      }
    }

    repository.updateState(
      id = task.id,
      status = DownloadTaskStatus.RUNNING,
      errorCode = null,
      errorMessage = null,
      isWaitingForNetwork = false,
      speedBytesPerSec = 0L,
    )
    repository.updateProgress(
      id = task.id,
      bytesDownloaded = existingBytes,
      totalBytes = knownTotal,
      speedBytesPerSec = 0L,
      targetFileName = targetFileName,
      destinationPath = destinationDir.absolutePath,
    )

    val rangeHeader = if (existingBytes > 0L) "bytes=$existingBytes-" else null
    val redirectResult =
      try {
        DownloadHttpClientFactory.executeWithSafeRedirects(
          client = httpClient,
          initialUrl = task.sourceUrl,
          rangeHeader = rangeHeader,
          isDebugBuild = isDebugBuild,
          onCallCreated = { call -> activeCalls[task.id] = call },
        )
      } catch (e: Throwable) {
        if (pausedIds.contains(task.id) || cancelledIds.contains(task.id) ||
          DownloadHttpClientFactory.isCancellationException(e)
        ) {
          return if (!isNetworkTransferAllowed()) {
            AttemptOutcome.WaitingForNetwork
          } else {
            AttemptOutcome.PausedOrCancelled
          }
        }
        return AttemptOutcome.Failed(DownloadErrorCode.fromThrowable(e))
      }

    val response =
      when (redirectResult) {
        DownloadHttpClientFactory.RedirectResult.InvalidUrl ->
          return AttemptOutcome.Failed(DownloadErrorCode.INVALID_URL)
        DownloadHttpClientFactory.RedirectResult.TooManyRedirects ->
          return AttemptOutcome.Failed(DownloadErrorCode.TOO_MANY_REDIRECTS)
        is DownloadHttpClientFactory.RedirectResult.Success -> redirectResult.response
      }

    response.use { res ->
      val body = res.body
      val meta =
        DownloadRangeDecision.ResponseMeta(
          statusCode = res.code,
          contentLengthHeader = res.header("Content-Length")?.toLongOrNull(),
          contentRangeHeader = res.header("Content-Range"),
          etagHeader = res.header("ETag"),
          lastModifiedHeader = res.header("Last-Modified"),
        )
      val reqCtx =
        DownloadRangeDecision.RequestContext(
          existingBytes = existingBytes,
          expectedTotalBytes = task.totalBytes,
          expectedEtag = task.etag,
          expectedLastModified = task.lastModified,
        )

      when (val decision = DownloadRangeDecision.decide(reqCtx, meta)) {
        is DownloadRangeDecision.Decision.FinalizeAlreadyComplete -> {
          return finalizeAndComplete(
            taskId = task.id,
            directory = destinationDir,
            targetFileName = targetFileName,
            partFile = partFile,
            finalBytes = existingBytes,
            totalBytes = decision.totalBytes,
          )
        }

        is DownloadRangeDecision.Decision.Fail -> {
          return AttemptOutcome.Failed(decision.errorCode)
        }

        is DownloadRangeDecision.Decision.RestartFromZero,
        is DownloadRangeDecision.Decision.Append, -> {
          val stream = body?.byteStream() ?: return AttemptOutcome.Failed(DownloadErrorCode.HTTP_ERROR)
          val appendMode = decision is DownloadRangeDecision.Decision.Append
          var currentBytes = if (appendMode) existingBytes else 0L
          val resolvedTotal =
            when (decision) {
              is DownloadRangeDecision.Decision.Append -> decision.totalBytes
              is DownloadRangeDecision.Decision.RestartFromZero -> decision.totalBytes
            }
          val resolvedEtag =
            when (decision) {
              is DownloadRangeDecision.Decision.Append -> decision.etag
              is DownloadRangeDecision.Decision.RestartFromZero -> decision.etag
            }
          val resolvedLastMod =
            when (decision) {
              is DownloadRangeDecision.Decision.Append -> decision.lastModified
              is DownloadRangeDecision.Decision.RestartFromZero -> decision.lastModified
            }

          if (!appendMode && existingBytes > 0L) {
            repository.resetForRestart(
              id = task.id,
              etag = resolvedEtag,
              lastModified = resolvedLastMod,
              totalBytes = resolvedTotal,
            )
          } else {
            repository.updateProgress(
              id = task.id,
              bytesDownloaded = currentBytes,
              totalBytes = resolvedTotal,
              speedBytesPerSec = 0L,
              etag = resolvedEtag,
              lastModified = resolvedLastMod,
              targetFileName = targetFileName,
              destinationPath = destinationDir.absolutePath,
            )
          }

          val buffer = ByteArray(DEFAULT_BUFFER_SIZE_BYTES)
          var lastEmitMs = System.currentTimeMillis()
          var bytesSinceLastEmit = 0L
          var lastSpaceCheckBytes = currentBytes

          try {
            FileOutputStream(partFile, appendMode).use { fos ->
              while (true) {
                if (pausedIds.contains(task.id) || cancelledIds.contains(task.id)) {
                  fos.flush()
                  fos.fd.sync()
                  repository.updateProgress(
                    id = task.id,
                    bytesDownloaded = currentBytes,
                    totalBytes = resolvedTotal,
                    speedBytesPerSec = 0L,
                    etag = resolvedEtag,
                    lastModified = resolvedLastMod,
                  )
                  return AttemptOutcome.PausedOrCancelled
                }

                val read = stream.read(buffer)
                if (read == -1) break
                if (read == 0) continue

                if (currentBytes - lastSpaceCheckBytes >= SPACE_CHECK_INTERVAL_BYTES ||
                  currentBytes == 0L
                ) {
                  val available = destinationProvider.availableBytes(destinationDir)
                  if (available < read.toLong()) {
                    fos.flush()
                    fos.fd.sync()
                    repository.updateProgress(
                      id = task.id,
                      bytesDownloaded = currentBytes,
                      totalBytes = resolvedTotal,
                      speedBytesPerSec = 0L,
                    )
                    return AttemptOutcome.Failed(DownloadErrorCode.NO_SPACE)
                  }
                  lastSpaceCheckBytes = currentBytes
                }

                fos.write(buffer, 0, read)
                currentBytes += read
                bytesSinceLastEmit += read

                val now = System.currentTimeMillis()
                val elapsed = now - lastEmitMs
                if (elapsed >= progressThrottleMillis) {
                  val speed = (bytesSinceLastEmit * 1000L) / elapsed.coerceAtLeast(1L)
                  emitProgressSnapshot(task.id, currentBytes, resolvedTotal, speed)
                  repository.updateProgress(
                    id = task.id,
                    bytesDownloaded = currentBytes,
                    totalBytes = resolvedTotal,
                    speedBytesPerSec = speed,
                    etag = resolvedEtag,
                    lastModified = resolvedLastMod,
                  )
                  lastEmitMs = now
                  bytesSinceLastEmit = 0L
                }
              }
              fos.flush()
              fos.fd.sync()
            }
          } catch (e: CancellationException) {
            repository.updateProgress(
              id = task.id,
              bytesDownloaded = currentBytes,
              totalBytes = resolvedTotal,
              speedBytesPerSec = 0L,
            )
            throw e
          } catch (e: Throwable) {
            repository.updateProgress(
              id = task.id,
              bytesDownloaded = currentBytes,
              totalBytes = resolvedTotal,
              speedBytesPerSec = 0L,
            )
            if (pausedIds.contains(task.id) || cancelledIds.contains(task.id) ||
              DownloadHttpClientFactory.isCancellationException(e)
            ) {
              return if (!isNetworkTransferAllowed()) {
                AttemptOutcome.WaitingForNetwork
              } else {
                AttemptOutcome.PausedOrCancelled
              }
            }
            return AttemptOutcome.Failed(DownloadErrorCode.fromThrowable(e))
          }

          return finalizeAndComplete(
            taskId = task.id,
            directory = destinationDir,
            targetFileName = targetFileName,
            partFile = partFile,
            finalBytes = currentBytes,
            totalBytes = resolvedTotal ?: currentBytes,
          )
        }
      }
    }
  }

  private suspend fun finalizeAndComplete(
    taskId: String,
    directory: File,
    targetFileName: String,
    partFile: File,
    finalBytes: Long,
    totalBytes: Long?,
  ): AttemptOutcome {
    if (!partFile.exists()) {
      return AttemptOutcome.Failed(DownloadErrorCode.STORAGE_UNAVAILABLE)
    }
    if (finalBytes == 0L && totalBytes != null && totalBytes > 0L) {
      return AttemptOutcome.Failed(DownloadErrorCode.UNKNOWN)
    }
    val finalFile =
      try {
        DownloadFileUtils.finalizePartFile(
          directory = directory,
          targetFileName = targetFileName,
          partFile = partFile,
        )
      } catch (e: IOException) {
        return AttemptOutcome.Failed(DownloadErrorCode.fromThrowable(e))
      }

    if (!finalFile.exists()) {
      return AttemptOutcome.Failed(DownloadErrorCode.STORAGE_UNAVAILABLE)
    }

    val actualSize = finalFile.length()
    var persistedPath = finalFile.absolutePath
    var persistedName = finalFile.name

    val exporter = safExportHandler
    val taskSnapshot = repository.getById(taskId)
    if (exporter != null && taskSnapshot != null) {
      val exported = exporter(finalFile, taskSnapshot)
      if (exported != null) {
        persistedPath = exported.first
        persistedName = exported.second
        // Remove staging copy once SAF document is safely written.
        DownloadFileUtils.deleteQuietly(finalFile)
      }
    }

    repository.markCompleted(
      id = taskId,
      filePath = persistedPath,
      targetFileName = persistedName,
      bytesDownloaded = actualSize,
      totalBytes = totalBytes ?: actualSize,
    )
    clearProgressSnapshot(taskId)
    val completed = repository.getById(taskId)
    if (completed != null) {
      val count = sessionCompletedCount.incrementAndGet()
      onTaskCompleted(completed, count)
    }
    return AttemptOutcome.Completed
  }

  private fun deletePartialFileForTask(task: DownloadTask) {
    val dirPath = task.destinationPath
    val fileName = task.targetFileName
    if (!dirPath.isNullOrBlank() && !fileName.isNullOrBlank()) {
      DownloadFileUtils.deleteQuietly(DownloadFileUtils.partFileFor(File(dirPath), fileName))
    }
  }

  private fun isNetworkTransferAllowed(): Boolean {
    val status = networkStatusProvider()
    if (!status.isConnected) return false
    if (status.isMetered && !allowMobileDataProvider()) return false
    return true
  }

  private fun emitProgressSnapshot(
    taskId: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
    speedBytesPerSec: Long,
  ) {
    _progressFlow.update { current ->
      current + (taskId to DownloadProgressSnapshot(taskId, bytesDownloaded, totalBytes, speedBytesPerSec))
    }
  }

  private fun clearProgressSnapshot(taskId: String) {
    _progressFlow.update { current ->
      if (current.containsKey(taskId)) current - taskId else current
    }
  }

  private suspend fun updateActiveFlags() {
    val active = repository.findActiveOrPending().isNotEmpty() || activeJobs.isNotEmpty()
    _hasActiveWork.value = active
    if (!active) {
      sessionCompletedCount.set(0)
    }
  }

  private sealed interface AttemptOutcome {
    data object Completed : AttemptOutcome

    data object PausedOrCancelled : AttemptOutcome

    data object WaitingForNetwork : AttemptOutcome

    data class Failed(val errorCode: DownloadErrorCode) : AttemptOutcome
  }

  sealed interface EngineEvent {
    data object FgsUnavailable : EngineEvent
  }

  companion object {
    const val PROGRESS_EMIT_INTERVAL_MS = 500L // ~2 updates/sec per active task.
    private const val DEFAULT_BUFFER_SIZE_BYTES = 16 * 1024
    private const val SPACE_CHECK_INTERVAL_BYTES = 256L * 1024L
  }
}
