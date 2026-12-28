package com.bipsave.app

import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.util.FileRenameValidator
import com.bipsave.app.domain.util.LibraryFilter
import com.bipsave.app.domain.util.LibraryItem
import com.bipsave.app.domain.util.LibrarySortOrder
import com.bipsave.app.domain.util.LocalLibraryHelper
import com.bipsave.app.domain.util.MediaFileType
import com.bipsave.app.domain.util.RenameValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 6 local library helpers, rename validation, SAF revoked check,
 * and Settings default values.
 */
class LocalLibraryAndSettingsUnitTest {

  private fun sampleTask(
    id: String,
    title: String,
    container: String,
    mimeType: String,
    fileName: String,
    bytes: Long,
    finishedAt: Long,
  ) = DownloadTask(
    id = id,
    identityKey = "key-$id",
    title = title,
    sourceUrl = "https://example.org/$fileName",
    formatLabel = "${container.uppercase()} (Source)",
    container = container,
    mimeType = mimeType,
    filePath = "/tmp/downloads/$fileName",
    status = DownloadTaskStatus.COMPLETED,
    bytesDownloaded = bytes,
    totalBytes = bytes,
    errorCode = null,
    retryCount = 0,
    createdAt = finishedAt - 100L,
    updatedAt = finishedAt,
    targetFileName = fileName,
    finishedAt = finishedAt,
  )

  private fun sampleItem(
    id: String,
    title: String,
    container: String,
    mimeType: String,
    bytes: Long,
    finishedAt: Long,
    isMissing: Boolean = false,
  ): LibraryItem {
    val fileName = "$title.${container.lowercase()}"
    return LibraryItem(
      task = sampleTask(id, title, container, mimeType, fileName, bytes, finishedAt),
      fileType = LocalLibraryHelper.classifyType(mimeType, container),
      displayFileName = fileName,
      sizeBytes = bytes,
      isFileMissing = isMissing,
      completedAtMillis = finishedAt,
    )
  }

  @Test
  fun `rename validator rejects empty, too-long, and colliding names and sanitizes illegal chars`() {
    val existing = setOf("existing.mp4", "other.mp4")

    assertEquals(
      RenameValidationResult.Empty,
      FileRenameValidator.validate("   / : * ?   ", "mp4", "old.mp4", existing),
    )

    assertEquals(
      RenameValidationResult.Empty,
      FileRenameValidator.validate("..", "mp4", "old.mp4", existing),
    )

    assertEquals(
      RenameValidationResult.TooLong,
      FileRenameValidator.validate("a".repeat(FileRenameValidator.MAX_BASE_NAME_LENGTH + 1), "mp4", "old.mp4", existing),
    )

    assertEquals(
      RenameValidationResult.Collision,
      FileRenameValidator.validate("EXISTING", "mp4", "old.mp4", existing),
    )

    // Keeping own name (case-insensitively) is allowed.
    val sameSelf = FileRenameValidator.validate("Existing.mp4", "mp4", "existing.mp4", existing)
    assertTrue(sameSelf is RenameValidationResult.Valid)

    val sanitized = FileRenameValidator.validate("My: Cool/Clip*1.mp4", "mp4", "old.mp4", existing)
    assertEquals(
      RenameValidationResult.Valid(sanitizedFileName = "My Cool Clip 1.mp4", displayTitle = "My Cool Clip 1"),
      sanitized,
    )
  }

  @Test
  fun `allocateUniqueName appends numeric suffixes to avoid collisions`() {
    val existing = setOf("clip.mp4", "clip (1).mp4")
    assertEquals("fresh.mp4", FileRenameValidator.allocateUniqueName("fresh.mp4", existing))
    assertEquals("clip (2).mp4", FileRenameValidator.allocateUniqueName("clip.mp4", existing))
  }

  @Test
  fun `library helper classifies types, builds dynamic filters, and applies search and sort`() {
    assertEquals(MediaFileType.VIDEO, LocalLibraryHelper.classifyType("video/mp4", "MP4"))
    assertEquals(MediaFileType.AUDIO, LocalLibraryHelper.classifyType("audio/mpeg", "MP3"))
    assertEquals(MediaFileType.IMAGE, LocalLibraryHelper.classifyType("image/png", "PNG"))
    assertEquals(MediaFileType.OTHER, LocalLibraryHelper.classifyType("application/pdf", "PDF"))

    val v1 = sampleItem("1", "Zebra Video", "MP4", "video/mp4", bytes = 5_000L, finishedAt = 300L)
    val a1 = sampleItem("2", "Alpha Song", "MP3", "audio/mpeg", bytes = 9_000L, finishedAt = 100L)
    val i1 = sampleItem("3", "Mountain Photo", "PNG", "image/png", bytes = 2_000L, finishedAt = 200L)
    val all = listOf(v1, a1, i1)

    assertEquals(listOf(LibraryFilter.ALL), LocalLibraryHelper.availableFilters(emptyList()))
    assertEquals(
      listOf(LibraryFilter.ALL, LibraryFilter.VIDEO, LibraryFilter.AUDIO, LibraryFilter.IMAGE),
      LocalLibraryHelper.availableFilters(all),
    )

    // Filter + query
    assertEquals(
      listOf(a1),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.AUDIO, "alpha", LibrarySortOrder.DATE_NEWEST),
    )

    // Sort orders
    assertEquals(
      listOf("1", "3", "2"),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.ALL, "", LibrarySortOrder.DATE_NEWEST).map { it.task.id },
    )
    assertEquals(
      listOf("2", "3", "1"),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.ALL, "", LibrarySortOrder.DATE_OLDEST).map { it.task.id },
    )
    assertEquals(
      listOf("2", "1", "3"),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.ALL, "", LibrarySortOrder.SIZE_DESC).map { it.task.id },
    )
    assertEquals(
      listOf("3", "1", "2"),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.ALL, "", LibrarySortOrder.SIZE_ASC).map { it.task.id },
    )
    assertEquals(
      listOf("2", "3", "1"),
      LocalLibraryHelper.applyFilterSearchSort(all, LibraryFilter.ALL, "", LibrarySortOrder.NAME_ASC).map { it.task.id },
    )
  }

  @Test
  fun `revoked SAF detection and Phase 6 AppPreferences defaults match spec`() {
    assertFalse(LocalLibraryHelper.shouldBlockForRevokedSaf(null, isCustomTreeWritable = false))
    assertFalse(LocalLibraryHelper.shouldBlockForRevokedSaf("", isCustomTreeWritable = false))
    assertFalse(LocalLibraryHelper.shouldBlockForRevokedSaf("content://tree/1", isCustomTreeWritable = true))
    assertTrue(LocalLibraryHelper.shouldBlockForRevokedSaf("content://tree/1", isCustomTreeWritable = false))

    val defaults = AppPreferences()
    assertFalse(defaults.pipEnabled)
    assertTrue(defaults.lockScreenAudioEnabled)
    assertEquals(2, defaults.maxConcurrentDownloads)
    assertTrue(defaults.allowMobileDataDownloads)
    assertTrue(defaults.downloadProgressNotificationsEnabled)
    assertTrue(defaults.downloadCompletedNotificationsEnabled)
    assertEquals(null, defaults.customDownloadTreeUri)
  }
}
