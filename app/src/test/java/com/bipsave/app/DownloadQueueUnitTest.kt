package com.bipsave.app

import com.bipsave.app.data.download.DownloadDestinationProvider
import com.bipsave.app.data.download.DownloadPreconditionsValidator
import com.bipsave.app.data.local.DownloadTaskDao
import com.bipsave.app.data.local.DownloadTaskEntity
import com.bipsave.app.data.repository.AuthorisedSampleFormatResolver
import com.bipsave.app.data.repository.LocalSampleManifestRepository
import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.data.repository.RoomDownloadTaskRepository
import com.bipsave.app.domain.model.DownloadPreconditionError
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.model.EnqueueRequest
import com.bipsave.app.domain.model.EnqueueResult
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.domain.model.FormatResolveResult
import com.bipsave.app.domain.model.MediaRef
import com.bipsave.app.domain.model.ResolveError
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 4 resolver validation, preconditions, duplicate identity handling,
 * and concurrent exactly-once enqueue semantics.
 */
class DownloadQueueUnitTest {

  private val ownRepo =
    OwnMediaRepository(
      sampleMp4Url = "https://example.org/sample.mp4",
      sampleMp3Url = "https://example.org/sample.mp3",
      sampleHlsUrl = "https://example.org/master.m3u8",
    )
  private val manifestRepo = LocalSampleManifestRepository()

  private class InMemoryDownloadTaskDao : DownloadTaskDao {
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

    fun count(): Int = rows.value.size
  }

  private class FakeDestinationProvider(
    private val dir: File? = File("/tmp/bipsave-test-downloads"),
    private val writable: Boolean = true,
    private val freeBytes: Long = 100L * 1024L * 1024L,
  ) : DownloadDestinationProvider {
    override fun resolveDestinationDirectory(): File? = dir

    override fun isWritableDirectory(dir: File): Boolean = writable

    override fun availableBytes(dir: File): Long = freeBytes
  }

  @Test
  fun `resolver returns honest single format for owned MP4, MP3, and HLS samples`() = runTest {
    val resolver = AuthorisedSampleFormatResolver(ownRepo, manifestRepo)

    val mp4 =
      resolver.resolve(
        MediaRef("sample_mp4_demo", "Demo MP4", "0:15", 15_000L, "Catalog", "https://example.org/sample.mp4"),
      ) as FormatResolveResult.Success
    assertEquals(1, mp4.groups.size)
    assertEquals(1, mp4.groups.first().options.size)
    assertEquals("MP4", mp4.groups.first().options.first().container)

    val mp3 =
      resolver.resolve(
        MediaRef("sample_audio_mp3", "Demo MP3", "1:30", 90_000L, "Audio Lab", "https://example.org/sample.mp3"),
      ) as FormatResolveResult.Success
    assertEquals("MP3", mp3.groups.first().options.first().container)

    val hls =
      resolver.resolve(
        MediaRef("sample_hls_demo", "Demo HLS", "30:00", 1_800_000L, "Stream Lab", "https://example.org/master.m3u8"),
      )
    assertTrue(hls is FormatResolveResult.Failure && hls.error is ResolveError.UnsupportedLink)
  }

  @Test
  fun `resolver rejects third-party links, live streams, torrents, and offline state cleanly`() = runTest {
    val resolver = AuthorisedSampleFormatResolver(ownRepo, manifestRepo)

    val thirdParty =
      resolver.resolve(
        MediaRef("ext_1", "External", "3:00", 180_000L, "Web", "https://thirdparty.example/video/123"),
      )
    assertTrue(thirdParty is FormatResolveResult.Failure && thirdParty.error is ResolveError.UnsupportedLink)

    val live =
      resolver.resolve(
        MediaRef("sample_mp4_demo", "Live", "LIVE", 0L, "Catalog", "https://example.org/sample.mp4", isLive = true),
      )
    assertTrue(live is FormatResolveResult.Failure && live.error is ResolveError.LiveNotSupported)

    val torrent =
      resolver.resolve(
        MediaRef("mag_1", "Magnet", "--:--", 0L, "Web", "magnet:?xt=urn:btih:1234", isTorrent = true),
      )
    assertTrue(torrent is FormatResolveResult.Failure && torrent.error is ResolveError.TorrentNotSupported)

    val offlineResolver =
      AuthorisedSampleFormatResolver(ownRepo, manifestRepo, isNetworkAvailable = { false })
    val offline =
      offlineResolver.resolve(
        MediaRef("sample_mp4_demo", "Demo MP4", "0:15", 15_000L, "Catalog", "https://example.org/sample.mp4"),
      )
    assertTrue(offline is FormatResolveResult.Failure && offline.error is ResolveError.NetworkUnavailable)
  }

  @Test
  fun `preconditions validator catches insecure URL, unwritable destination, and low storage`() {
    val validFormat =
      FormatOption(
        id = "mp4_src",
        label = "MP4 (Source)",
        container = "MP4",
        mimeType = "video/mp4",
        qualityLabel = "Source",
        estimatedBytes = 10L * 1024L * 1024L,
        sourceUrlRef = "https://example.org/sample.mp4",
      )

    // Release rejects plain HTTP even for loopback.
    val releaseValidator = DownloadPreconditionsValidator(FakeDestinationProvider(), isDebugBuild = false)
    val insecure = releaseValidator.validate(validFormat.copy(sourceUrlRef = "http://localhost:8080/a.mp4"))
    assertTrue(
      insecure is DownloadPreconditionsValidator.PreconditionCheckResult.Failed &&
        insecure.error is DownloadPreconditionError.InsecureOrUnsupportedUrl,
    )

    // Debug permits loopback HTTP only.
    val debugValidator = DownloadPreconditionsValidator(FakeDestinationProvider(), isDebugBuild = true)
    assertTrue(
      debugValidator.validate(validFormat.copy(sourceUrlRef = "http://127.0.0.1:8080/a.mp4")) is
        DownloadPreconditionsValidator.PreconditionCheckResult.Passed,
    )
    assertTrue(
      debugValidator.validate(validFormat.copy(sourceUrlRef = "http://example.org/a.mp4")) is
        DownloadPreconditionsValidator.PreconditionCheckResult.Failed,
    )

    // Unwritable destination fails.
    val noDestValidator = DownloadPreconditionsValidator(FakeDestinationProvider(writable = false))
    val destFail = noDestValidator.validate(validFormat)
    assertTrue(
      destFail is DownloadPreconditionsValidator.PreconditionCheckResult.Failed &&
        destFail.error is DownloadPreconditionError.DestinationUnavailable,
    )

    // Insufficient disk space fails.
    val lowSpaceValidator =
      DownloadPreconditionsValidator(FakeDestinationProvider(freeBytes = 4L * 1024L * 1024L))
    val spaceFail = lowSpaceValidator.validate(validFormat)
    assertTrue(
      spaceFail is DownloadPreconditionsValidator.PreconditionCheckResult.Failed &&
        spaceFail.error is DownloadPreconditionError.InsufficientSpace,
    )
  }

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  @Test
  fun `enqueue handles duplicate identity cleanly and guarantees exactly-once under concurrent double tap`() =
    runTest {
      val dao = InMemoryDownloadTaskDao()
      val validator = DownloadPreconditionsValidator(FakeDestinationProvider(), isDebugBuild = true)
      var idSeq = 0
      var clock = 1000L
      val repo =
        RoomDownloadTaskRepository(
          dao = dao,
          preconditionsValidator = validator,
          clockMillis = { ++clock },
          idGenerator = { "task-${++idSeq}" },
          scope = TestScope(UnconfinedTestDispatcher(testScheduler)),
        )

      val format =
        FormatOption(
          id = "sample_mp4_demo_mp4_source",
          label = "MP4 (Source)",
          container = "MP4",
          mimeType = "video/mp4",
          qualityLabel = "Source stream",
          sourceUrlRef = "https://example.org/sample.mp4",
        )
      val identity = repo.makeIdentityKey(format.sourceUrlRef, format.id)
      val request =
        EnqueueRequest(
          identityKey = identity,
          title = "Sample MP4 Demo",
          sourceUrl = format.sourceUrlRef,
          format = format,
          destinationPath = "/tmp/bipsave-test-downloads",
          allowDuplicate = false,
        )

      // Fire 2 concurrent enqueue attempts simulating a rapid double-tap.
      val results = coroutineScope {
        listOf(
          async { repo.enqueueTask(request) },
          async { repo.enqueueTask(request) },
        ).awaitAll()
      }

      val enqueuedCount = results.count { it is EnqueueResult.Enqueued }
      val dupCount = results.count { it is EnqueueResult.DuplicateFound }
      assertEquals(1, enqueuedCount)
      assertEquals(1, dupCount)
      assertEquals(1, dao.count())

      val saved = dao.findById("task-1")!!
      assertEquals(DownloadTaskStatus.PENDING.name, saved.status)
      assertNull(saved.filePath)
      assertEquals(0L, saved.bytesDownloaded)
      assertFalse(saved.formatLabel.isBlank())

      // Explicit allowDuplicate=true inserts a second intentional entry.
      val second = repo.enqueueTask(request.copy(allowDuplicate = true))
      assertTrue(second is EnqueueResult.Enqueued)
      assertEquals(2, dao.count())

      repo.removeTask("task-1")
      assertEquals(1, dao.count())
    }
}
