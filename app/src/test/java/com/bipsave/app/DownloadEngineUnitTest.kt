package com.bipsave.app

import com.bipsave.app.data.download.DownloadDestinationProvider
import com.bipsave.app.data.local.DownloadTaskDao
import com.bipsave.app.data.local.DownloadTaskEntity
import com.bipsave.app.data.repository.RoomDownloadTaskRepository
import com.bipsave.app.data.download.DownloadPreconditionsValidator
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.model.EnqueueRequest
import com.bipsave.app.domain.model.EnqueueResult
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.download.DownloadEngine
import com.bipsave.app.download.DownloadErrorCode
import com.bipsave.app.download.DownloadFileUtils
import com.bipsave.app.download.DownloadHttpClientFactory
import com.bipsave.app.download.DownloadRangeDecision
import com.bipsave.app.download.DownloadRetryPolicy
import com.bipsave.app.download.DownloadStateMachine
import com.bipsave.app.download.NetworkStatus
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure JVM + MockWebServer tests for the Phase 5 direct HTTP(S) resumable download engine.
 */
class DownloadEngineUnitTest {

  private lateinit var tempDir: File
  private lateinit var server: MockWebServer

  @Before
  fun setUp() {
    tempDir = Files.createTempDirectory("bipsave-engine-test").toFile()
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
    tempDir.deleteRecursively()
  }

  private class InMemoryDao : DownloadTaskDao {
    private val rows = MutableStateFlow<List<DownloadTaskEntity>>(emptyList())

    override fun observeAllTasks(): Flow<List<DownloadTaskEntity>> =
      rows.map { list -> list.sortedByDescending { it.createdAt } }

    override suspend fun findLatestByIdentity(identityKey: String): DownloadTaskEntity? =
      rows.value.filter { it.identityKey == identityKey }.maxByOrNull { it.createdAt }

    override suspend fun findById(id: String): DownloadTaskEntity? =
      rows.value.firstOrNull { it.id == id }

    override suspend fun findByStatus(status: String): List<DownloadTaskEntity> =
      rows.value.filter { it.status == status }.sortedBy { it.createdAt }

    override suspend fun findActiveOrPending(): List<DownloadTaskEntity> =
      rows.value.filter { it.status == "PENDING" || it.status == "RUNNING" }.sortedBy { it.createdAt }

    override suspend fun insert(entity: DownloadTaskEntity) {
      rows.value = rows.value + entity
    }

    override suspend fun updateState(
      id: String,
      status: String,
      errorCode: String?,
      errorMessage: String?,
      isWaitingForNetwork: Boolean,
      speedBytesPerSec: Long,
      updatedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              status = status,
              errorCode = errorCode,
              errorMessage = errorMessage,
              isWaitingForNetwork = isWaitingForNetwork,
              speedBytesPerSec = speedBytesPerSec,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun updateProgress(
      id: String,
      bytesDownloaded: Long,
      totalBytes: Long?,
      speedBytesPerSec: Long,
      etag: String?,
      lastModified: String?,
      targetFileName: String?,
      destinationPath: String?,
      updatedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              bytesDownloaded = bytesDownloaded,
              totalBytes = totalBytes,
              speedBytesPerSec = speedBytesPerSec,
              etag = etag ?: it.etag,
              lastModified = lastModified ?: it.lastModified,
              targetFileName = targetFileName ?: it.targetFileName,
              destinationPath = destinationPath ?: it.destinationPath,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun resetForRestart(
      id: String,
      etag: String?,
      lastModified: String?,
      totalBytes: Long?,
      updatedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              bytesDownloaded = 0L,
              etag = etag,
              lastModified = lastModified,
              totalBytes = totalBytes,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun updateRetryState(
      id: String,
      retryCount: Int,
      status: String,
      errorCode: String?,
      errorMessage: String?,
      isWaitingForNetwork: Boolean,
      updatedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              retryCount = retryCount,
              status = status,
              errorCode = errorCode,
              errorMessage = errorMessage,
              speedBytesPerSec = 0L,
              isWaitingForNetwork = isWaitingForNetwork,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun markCompleted(
      id: String,
      filePath: String,
      targetFileName: String,
      bytesDownloaded: Long,
      totalBytes: Long?,
      finishedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              status = "COMPLETED",
              filePath = filePath,
              targetFileName = targetFileName,
              bytesDownloaded = bytesDownloaded,
              totalBytes = totalBytes,
              speedBytesPerSec = 0L,
              isWaitingForNetwork = false,
              errorCode = null,
              errorMessage = null,
              isUnread = true,
              finishedAt = finishedAt,
              updatedAt = finishedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun markRead(id: String, updatedAt: Long) {
      rows.value =
        rows.value.map { if (it.id == id) it.copy(isUnread = false, updatedAt = updatedAt) else it }
    }

    override suspend fun markAllCompletedRead(updatedAt: Long) {
      rows.value =
        rows.value.map {
          if (it.status == "COMPLETED" && it.isUnread) it.copy(isUnread = false, updatedAt = updatedAt) else it
        }
    }

    override suspend fun convertStaleRunningToPaused(errorMessage: String, updatedAt: Long): Int {
      var changed = 0
      rows.value =
        rows.value.map {
          if (it.status == "RUNNING") {
            changed++
            it.copy(
              status = "PAUSED",
              errorCode = "INTERRUPTED",
              errorMessage = errorMessage,
              speedBytesPerSec = 0L,
              isWaitingForNetwork = false,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
      return changed
    }

    override suspend fun updateRenamedFile(
      id: String,
      title: String,
      targetFileName: String,
      filePath: String,
      updatedAt: Long,
    ) {
      rows.value =
        rows.value.map {
          if (it.id == id) {
            it.copy(
              title = title,
              targetFileName = targetFileName,
              filePath = filePath,
              updatedAt = updatedAt,
            )
          } else {
            it
          }
        }
    }

    override suspend fun deleteById(id: String) {
      rows.value = rows.value.filterNot { it.id == id }
    }
  }

  private inner class TempDestProvider(
    private val freeBytes: Long = 100L * 1024L * 1024L,
  ) : DownloadDestinationProvider {
    override fun resolveDestinationDirectory(): File = tempDir

    override fun isWritableDirectory(dir: File): Boolean = dir.exists() && dir.canWrite()

    override fun availableBytes(dir: File): Long = freeBytes
  }

  @Test
  fun `state machine enforces valid transitions and rejects illegal ones`() {
    assertTrue(DownloadStateMachine.canTransition(DownloadTaskStatus.PENDING, DownloadTaskStatus.RUNNING))
    assertTrue(DownloadStateMachine.canTransition(DownloadTaskStatus.RUNNING, DownloadTaskStatus.PAUSED))
    assertTrue(DownloadStateMachine.canTransition(DownloadTaskStatus.RUNNING, DownloadTaskStatus.COMPLETED))
    assertTrue(DownloadStateMachine.canTransition(DownloadTaskStatus.FAILED, DownloadTaskStatus.PENDING))
    assertTrue(DownloadStateMachine.canTransition(DownloadTaskStatus.CANCELLED, DownloadTaskStatus.PENDING))

    assertFalse(DownloadStateMachine.canTransition(DownloadTaskStatus.COMPLETED, DownloadTaskStatus.FAILED))
    assertFalse(DownloadStateMachine.canTransition(DownloadTaskStatus.COMPLETED, DownloadTaskStatus.RUNNING))
    assertFalse(DownloadStateMachine.canTransition(DownloadTaskStatus.PAUSED, DownloadTaskStatus.COMPLETED))
  }

  @Test
  fun `file utils sanitize illegal chars and allocate unique collision-free names`() {
    val sanitized = DownloadFileUtils.sanitizeFileName("My: Bad/Video*Name? .mp4", "MP4")
    assertEquals("My Bad Video Name.mp4", sanitized)

    File(tempDir, "clip.mp4").writeText("first")
    val second = DownloadFileUtils.allocateUniqueFileName(tempDir, "clip.mp4")
    assertEquals("clip (1).mp4", second)

    File(tempDir, "clip (1).mp4.part").writeText("partial")
    val third = DownloadFileUtils.allocateUniqueFileName(tempDir, "clip.mp4")
    assertEquals("clip (2).mp4", third)
  }

  @Test
  fun `range decision matrix covers 206, 200, validator drift, 416, and error classification`() {
    val req =
      DownloadRangeDecision.RequestContext(
        existingBytes = 100L,
        expectedTotalBytes = 500L,
        expectedEtag = "\"v1\"",
        expectedLastModified = "Mon, 01 Jan 2024 00:00:00 GMT",
      )

    // 206 valid append
    val append =
      DownloadRangeDecision.decide(
        req,
        DownloadRangeDecision.ResponseMeta(206, 400L, "bytes 100-499/500", "\"v1\"", null),
      )
    assertTrue(append is DownloadRangeDecision.Decision.Append)
    assertEquals(100L, (append as DownloadRangeDecision.Decision.Append).startOffset)
    assertEquals(500L, append.totalBytes)

    // 206 with changed ETag -> SERVER_CHANGED fail
    val drift206 =
      DownloadRangeDecision.decide(
        req,
        DownloadRangeDecision.ResponseMeta(206, 400L, "bytes 100-499/500", "\"v2\"", null),
      )
    assertEquals(
      DownloadErrorCode.SERVER_CHANGED,
      (drift206 as DownloadRangeDecision.Decision.Fail).errorCode,
    )

    // 200 ignoring Range -> RestartFromZero
    val restart200 =
      DownloadRangeDecision.decide(
        req,
        DownloadRangeDecision.ResponseMeta(200, 500L, null, "\"v1\"", null),
      )
    assertTrue(restart200 is DownloadRangeDecision.Decision.RestartFromZero)
    assertEquals(
      DownloadRangeDecision.RestartReason.SERVER_IGNORED_RANGE,
      (restart200 as DownloadRangeDecision.Decision.RestartFromZero).reason,
    )

    // 416 when already complete
    val completeReq = req.copy(existingBytes = 500L)
    val alreadyDone =
      DownloadRangeDecision.decide(
        completeReq,
        DownloadRangeDecision.ResponseMeta(416, 0L, "bytes */500", null, null),
      )
    assertTrue(alreadyDone is DownloadRangeDecision.Decision.FinalizeAlreadyComplete)

    // 416 when incomplete -> RANGE_MISMATCH
    val mismatch =
      DownloadRangeDecision.decide(
        req,
        DownloadRangeDecision.ResponseMeta(416, 0L, "bytes */500", null, null),
      )
    assertEquals(
      DownloadErrorCode.RANGE_MISMATCH,
      (mismatch as DownloadRangeDecision.Decision.Fail).errorCode,
    )

    // Error classifications
    assertEquals(DownloadErrorCode.HTTP_403, DownloadErrorCode.fromHttpCode(403))
    assertFalse(DownloadErrorCode.HTTP_403.isTransient)
    assertEquals(DownloadErrorCode.HTTP_404, DownloadErrorCode.fromHttpCode(404))
    assertFalse(DownloadErrorCode.HTTP_404.isTransient)
    assertEquals(DownloadErrorCode.HTTP_410, DownloadErrorCode.fromHttpCode(410))
    assertFalse(DownloadErrorCode.HTTP_410.isTransient)
    assertEquals(DownloadErrorCode.HTTP_429, DownloadErrorCode.fromHttpCode(429))
    assertTrue(DownloadErrorCode.HTTP_429.isTransient)
    assertEquals(DownloadErrorCode.HTTP_5XX, DownloadErrorCode.fromHttpCode(503))
    assertTrue(DownloadErrorCode.HTTP_5XX.isTransient)

    // parseContentRange edge cases
    val parsed = DownloadRangeDecision.parseContentRange("bytes 50-99/*")
    assertNotNull(parsed)
    assertEquals(50L, parsed!!.start)
    assertEquals(99L, parsed.end)
    assertEquals(null, parsed.total)
  }

  @Test
  fun `retry policy applies exponential backoff capped at maxDelayMillis`() {
    val policy = DownloadRetryPolicy(maxAutoRetries = 3, baseDelayMillis = 2_000L, maxDelayMillis = 16_000L)
    assertEquals(2_000L, policy.delayMillisForAttempt(1))
    assertEquals(4_000L, policy.delayMillisForAttempt(2))
    assertEquals(8_000L, policy.delayMillisForAttempt(3))
    assertEquals(16_000L, policy.delayMillisForAttempt(4))
    assertEquals(16_000L, policy.delayMillisForAttempt(10))
    assertTrue(policy.canAutoRetry(0, DownloadErrorCode.HTTP_5XX))
    assertTrue(policy.canAutoRetry(2, DownloadErrorCode.TIMEOUT))
    assertFalse(policy.canAutoRetry(3, DownloadErrorCode.HTTP_5XX))
    assertFalse(policy.canAutoRetry(0, DownloadErrorCode.HTTP_403))
  }

  @Test
  fun `redirect handler rejects loops over 5 hops and non-https release URLs`() {
    val client = DownloadHttpClientFactory.createClient()

    val blockedRelease =
      DownloadHttpClientFactory.executeWithSafeRedirects(
        client = client,
        initialUrl = server.url("/file.mp4").toString(),
        rangeHeader = null,
        isDebugBuild = false,
      )
    assertEquals(DownloadHttpClientFactory.RedirectResult.InvalidUrl, blockedRelease)

    val blockedScheme =
      DownloadHttpClientFactory.executeWithSafeRedirects(
        client = client,
        initialUrl = "file:///etc/passwd",
        rangeHeader = null,
        isDebugBuild = true,
      )
    assertEquals(DownloadHttpClientFactory.RedirectResult.InvalidUrl, blockedScheme)

    repeat(7) { idx ->
      server.enqueue(
        MockResponse().setResponseCode(302).addHeader("Location", "/hop-${idx + 1}"),
      )
    }
    val tooMany =
      DownloadHttpClientFactory.executeWithSafeRedirects(
        client = client,
        initialUrl = server.url("/hop-0").toString(),
        rangeHeader = null,
        isDebugBuild = true,
      )
    assertEquals(DownloadHttpClientFactory.RedirectResult.TooManyRedirects, tooMany)
  }

  @Test
  fun `engine resumes via HTTP 206 preserving bytes and cleaning up part file`() = runBlocking {
    val payload = ByteArray(1024) { (it % 251).toByte() }
    var receivedRangeHeader: String? = null
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          receivedRangeHeader = request.getHeader("Range")
          return if (receivedRangeHeader == "bytes=256-") {
            MockResponse()
              .setResponseCode(206)
              .addHeader("Content-Range", "bytes 256-1023/1024")
              .addHeader("ETag", "\"etag-1\"")
              .setBody(Buffer().write(payload, 256, 768))
          } else {
            MockResponse().setResponseCode(500)
          }
        }
      }

    val (repo, engine, scope) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo, server.url("/resume.mp4").toString(), "Resume Clip")
      val partFile = File(tempDir, "Resume Clip.mp4.part")
      partFile.writeBytes(payload.copyOfRange(0, 256))
      repo.updateProgress(
        id = taskId,
        bytesDownloaded = 256L,
        totalBytes = 1024L,
        speedBytesPerSec = 0L,
        etag = "\"etag-1\"",
        targetFileName = "Resume Clip.mp4",
        destinationPath = tempDir.absolutePath,
      )

      engine.scheduleEligibleTasks()
      val done = awaitTerminalStatus(repo, taskId)
      assertEquals(DownloadTaskStatus.COMPLETED, done.status)
      assertEquals("bytes=256-", receivedRangeHeader)
      assertFalse("Expected .part file to be removed after finalize", partFile.exists())
      assertArrayEquals(payload, File(done.filePath!!).readBytes())
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun `engine restarts cleanly when server ignores Range and returns 200`() = runBlocking {
    val payload = ByteArray(512) { ((it * 3) % 251).toByte() }
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .addHeader("Content-Length", payload.size.toString())
        .addHeader("ETag", "\"etag-ok\"")
        .setBody(Buffer().write(payload)),
    )

    val (repo, engine, scope) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo, server.url("/full.mp4").toString(), "Full Restart")
      val partFile = File(tempDir, "Full Restart.mp4.part")
      partFile.writeBytes(ByteArray(128) { 0x7F })
      repo.updateProgress(
        id = taskId,
        bytesDownloaded = 128L,
        totalBytes = 512L,
        speedBytesPerSec = 0L,
        etag = "\"etag-ok\"",
        targetFileName = "Full Restart.mp4",
        destinationPath = tempDir.absolutePath,
      )

      engine.scheduleEligibleTasks()
      val done = awaitTerminalStatus(repo, taskId)
      assertEquals(DownloadTaskStatus.COMPLETED, done.status)
      assertArrayEquals(payload, File(done.filePath!!).readBytes())
      assertFalse(partFile.exists())
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun `engine completes cleanly when Content-Length header is missing`() = runBlocking {
    val payload = "BipSave chunked download payload without content-length".toByteArray()
    server.enqueue(
      MockResponse()
        .setResponseCode(200)
        .setChunkedBody(Buffer().write(payload), 16),
    )

    val (repo, engine, scope) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo, server.url("/chunked.mp3").toString(), "Chunked Audio", "MP3", "audio/mpeg")
      engine.scheduleEligibleTasks()
      val done = awaitTerminalStatus(repo, taskId)
      assertEquals(DownloadTaskStatus.COMPLETED, done.status)
      assertArrayEquals(payload, File(done.filePath!!).readBytes())
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun `engine fails with SERVER_CHANGED on ETag drift during 206 resume`() = runBlocking {
    server.enqueue(
      MockResponse()
        .setResponseCode(206)
        .addHeader("Content-Range", "bytes 10-99/100")
        .addHeader("ETag", "\"new-version\"")
        .setBody(Buffer().write(ByteArray(90))),
    )

    val (repo, engine, scope) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo, server.url("/drift.mp4").toString(), "Drift Clip")
      File(tempDir, "Drift Clip.mp4.part").writeBytes(ByteArray(10))
      repo.updateProgress(
        id = taskId,
        bytesDownloaded = 10L,
        totalBytes = 100L,
        speedBytesPerSec = 0L,
        etag = "\"old-version\"",
        targetFileName = "Drift Clip.mp4",
        destinationPath = tempDir.absolutePath,
      )

      engine.scheduleEligibleTasks()
      val done = awaitTerminalStatus(repo, taskId)
      assertEquals(DownloadTaskStatus.FAILED, done.status)
      assertEquals(DownloadErrorCode.SERVER_CHANGED.code, done.errorCode)
      assertEquals(0, done.retryCount)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun `engine fails immediately on 403 and performs bounded retries on 500`() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(403))
    val (repo1, engine1, scope1) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo1, server.url("/forbidden.mp4").toString(), "Forbidden Clip")
      engine1.scheduleEligibleTasks()
      val failed403 = awaitTerminalStatus(repo1, taskId)
      assertEquals(DownloadTaskStatus.FAILED, failed403.status)
      assertEquals(DownloadErrorCode.HTTP_403.code, failed403.errorCode)
      assertEquals(0, failed403.retryCount)
    } finally {
      scope1.cancel()
    }

    // 4 responses of 500 -> initial attempt + 3 auto-retries then terminal FAILED
    repeat(4) { server.enqueue(MockResponse().setResponseCode(500)) }
    val (repo2, engine2, scope2) = createHarness(
      retryPolicy = DownloadRetryPolicy(maxAutoRetries = 3, baseDelayMillis = 20L, maxDelayMillis = 40L),
    )
    try {
      val taskId = enqueueDirectTask(repo2, server.url("/err500.mp4").toString(), "Server Error Clip")
      engine2.scheduleEligibleTasks()
      val failed500 = awaitTerminalStatus(repo2, taskId)
      assertEquals(DownloadTaskStatus.FAILED, failed500.status)
      assertEquals(DownloadErrorCode.HTTP_5XX.code, failed500.errorCode)
      assertEquals(3, failed500.retryCount)
    } finally {
      scope2.cancel()
    }
  }

  @Test
  fun `cancel removes partial file and marks task CANCELLED`() = runBlocking {
    val (repo, engine, scope) = createHarness()
    try {
      val taskId = enqueueDirectTask(repo, server.url("/cancel.mp4").toString(), "Cancel Clip")
      val partFile = File(tempDir, "Cancel Clip.mp4.part")
      partFile.writeBytes(ByteArray(200) { 1 })
      repo.updateProgress(
        id = taskId,
        bytesDownloaded = 200L,
        totalBytes = 1000L,
        speedBytesPerSec = 0L,
        targetFileName = "Cancel Clip.mp4",
        destinationPath = tempDir.absolutePath,
      )
      repo.updateState(
        id = taskId,
        status = DownloadTaskStatus.PAUSED,
        errorCode = null,
        errorMessage = null,
        isWaitingForNetwork = false,
        speedBytesPerSec = 0L,
      )

      engine.cancelTask(taskId)
      val cancelled = repo.getById(taskId)!!
      assertEquals(DownloadTaskStatus.CANCELLED, cancelled.status)
      assertFalse("Expected .part file deleted on cancel", partFile.exists())
    } finally {
      scope.cancel()
    }
  }

  private fun createHarness(
    retryPolicy: DownloadRetryPolicy = DownloadRetryPolicy(maxAutoRetries = 2, baseDelayMillis = 20L, maxDelayMillis = 40L),
  ): Triple<RoomDownloadTaskRepository, DownloadEngine, CoroutineScope> {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val dao = InMemoryDao()
    val destProvider = TempDestProvider()
    val validator = DownloadPreconditionsValidator(destProvider, isDebugBuild = true)
    val repo =
      RoomDownloadTaskRepository(
        dao = dao,
        preconditionsValidator = validator,
        scope = scope,
      )
    val engine =
      DownloadEngine(
        repository = repo,
        destinationProvider = destProvider,
        isDebugBuild = true,
        retryPolicy = retryPolicy,
        maxConcurrentProvider = { 2 },
        allowMobileDataProvider = { true },
        networkStatusProvider = { NetworkStatus(isConnected = true, isMetered = false) },
        progressThrottleMillis = 50L,
        scope = scope,
      )
    return Triple(repo, engine, scope)
  }

  private suspend fun enqueueDirectTask(
    repo: RoomDownloadTaskRepository,
    url: String,
    title: String,
    container: String = "MP4",
    mimeType: String = "video/mp4",
  ): String {
    val format =
      FormatOption(
        id = "fmt_$title",
        label = "$container (Source)",
        container = container,
        mimeType = mimeType,
        qualityLabel = "Source",
        sourceUrlRef = url,
      )
    val result =
      repo.enqueueTask(
        EnqueueRequest(
          identityKey = repo.makeIdentityKey(url, format.id),
          title = title,
          sourceUrl = url,
          format = format,
          destinationPath = tempDir.absolutePath,
          allowDuplicate = true,
        ),
      )
    return (result as EnqueueResult.Enqueued).task.id
  }

  private suspend fun awaitTerminalStatus(
    repo: RoomDownloadTaskRepository,
    taskId: String,
  ) = withTimeout(6_000L) {
    repo.tasks.first { list ->
      val task = list.firstOrNull { it.id == taskId }
      task != null &&
        (task.status == DownloadTaskStatus.COMPLETED ||
          task.status == DownloadTaskStatus.FAILED ||
          task.status == DownloadTaskStatus.CANCELLED)
    }.first { it.id == taskId }
  }
}
