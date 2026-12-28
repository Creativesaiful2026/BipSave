package com.bipsave.app

import com.bipsave.app.domain.cleaner.CleanerCategorySummary
import com.bipsave.app.domain.cleaner.CleanerCategoryType
import com.bipsave.app.domain.cleaner.CleanerFileEntry
import com.bipsave.app.domain.cleaner.CleanerPolicy
import com.bipsave.app.domain.cleaner.PhotoCleanPolicy
import com.bipsave.app.domain.cleaner.PhotoItem
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 9 Cleaner and Photo Clean domain logic:
 * - Real byte total calculations & honest formatting
 * - Stale `.part` filtering (protects PENDING, PAUSED, RUNNING; flags unreferenced `.part`)
 * - Bounded-memory streaming SHA-256 exact duplicate grouping
 * - Duplicate deletion guard (NEVER allows removing all copies in a group)
 * - Screenshot / large-photo detection and pagination
 */
class CleanerAndPhotoCleanUnitTest {

  private fun sampleTask(
    id: String,
    status: DownloadTaskStatus,
    filePath: String?,
    targetFileName: String?,
  ): DownloadTask =
    DownloadTask(
      id = id,
      identityKey = "k-$id",
      title = "Task $id",
      sourceUrl = "https://example.org/$id.mp4",
      formatLabel = "MP4",
      container = "MP4",
      mimeType = "video/mp4",
      filePath = filePath,
      status = status,
      bytesDownloaded = 100L,
      totalBytes = 1000L,
      errorCode = null,
      retryCount = 0,
      createdAt = 1000L,
      updatedAt = 1000L,
      targetFileName = targetFileName,
    )

  @Test
  fun `stale part filter protects active, queued, and paused downloads while flagging orphans`() {
    val tmpDir = java.nio.file.Files.createTempDirectory("bipsave_part_test").toFile()
    try {
      val runningPart = File(tmpDir, "running.mp4.part").apply { writeBytes(ByteArray(128)) }
      val pausedPart = File(tmpDir, "paused_id.part").apply { writeBytes(ByteArray(256)) }
      val orphanPart = File(tmpDir, "orphan_old.mp4.part").apply { writeBytes(ByteArray(512)) }
      val completedFile = File(tmpDir, "done.mp4").apply { writeBytes(ByteArray(1024)) }

      val tasks =
        listOf(
          sampleTask("t1", DownloadTaskStatus.RUNNING, runningPart.absolutePath, "running.mp4"),
          sampleTask("paused_id", DownloadTaskStatus.PAUSED, null, "paused.mp4"),
          sampleTask("t3", DownloadTaskStatus.COMPLETED, completedFile.absolutePath, "done.mp4"),
          sampleTask("t4", DownloadTaskStatus.CANCELLED, orphanPart.absolutePath, "orphan_old.mp4"),
        )

      val protectedIds = CleanerPolicy.protectedPartIdentifiers(tasks)
      assertFalse(CleanerPolicy.isStalePartFile(runningPart, protectedIds))
      assertFalse(CleanerPolicy.isStalePartFile(pausedPart, protectedIds))
      assertFalse(CleanerPolicy.isStalePartFile(completedFile, protectedIds))
      assertTrue(CleanerPolicy.isStalePartFile(orphanPart, protectedIds))
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun `category summary totals reflect only real selected entry bytes`() {
    val cache =
      CleanerCategorySummary(
        type = CleanerCategoryType.APP_CACHE,
        entries =
          listOf(
            CleanerFileEntry("1", "a.tmp", 1024L, 0L, CleanerCategoryType.APP_CACHE, "/c/a.tmp"),
            CleanerFileEntry("2", "b.tmp", 2048L, 0L, CleanerCategoryType.APP_CACHE, "/c/b.tmp"),
          ),
        isSelected = true,
      )
    val saf =
      CleanerCategorySummary(
        type = CleanerCategoryType.SAF_TREE,
        entries =
          listOf(
            CleanerFileEntry("3", "x.log", 4096L, 0L, CleanerCategoryType.SAF_TREE, "content://x", true),
          ),
        isSelected = false,
      )
    assertEquals(3072L, cache.totalBytes)
    assertEquals(3072L, CleanerPolicy.totalSelectedBytes(listOf(cache, saf)))
    assertEquals(7168L, CleanerPolicy.totalSelectedBytes(listOf(cache, saf.copy(isSelected = true))))
    assertEquals("3.0 KB", CleanerPolicy.formatBytes(3072L))
    assertEquals("2.0 MB", CleanerPolicy.formatBytes(2L * 1024L * 1024L))
  }

  @Test
  fun `streaming SHA-256 matches identical payloads across buffer boundaries`() {
    val payload = ByteArray(150 * 1024) { (it * 13 % 253).toByte() }
    val copy = payload.copyOf()
    val altered = payload.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }

    val h1 = PhotoCleanPolicy.computeSha256Streaming(ByteArrayInputStream(payload))
    val h2 = PhotoCleanPolicy.computeSha256Streaming(ByteArrayInputStream(copy))
    val h3 = PhotoCleanPolicy.computeSha256Streaming(ByteArrayInputStream(altered))

    assertEquals(64, h1.length)
    assertEquals(h1, h2)
    assertTrue(h1 != h3)
  }

  @Test
  fun `duplicate grouping and keep-one guard prevent deleting every copy in a group`() {
    val p1 = PhotoItem(1, "u1", "a.jpg", 1000L, 100L, 100, 100, "DCIM/", "Camera", sha256 = "aaa")
    val p2 = PhotoItem(2, "u2", "b.jpg", 1000L, 200L, 100, 100, "DCIM/", "Camera", sha256 = "aaa")
    val p3 = PhotoItem(3, "u3", "c.jpg", 1000L, 300L, 100, 100, "DCIM/", "Camera", sha256 = "aaa")
    val unique = PhotoItem(4, "u4", "d.jpg", 500L, 400L, 100, 100, "DCIM/", "Camera", sha256 = "bbb")

    val groups = PhotoCleanPolicy.groupExactDuplicates(listOf(p3, p1, unique, p2))
    assertEquals(1, groups.size)
    assertEquals(listOf(1L, 2L, 3L), groups.first().items.map { it.id })
    assertEquals(2000L, groups.first().reclaimableBytes)

    val defaults = PhotoCleanPolicy.defaultDuplicateSelection(groups)
    assertEquals(setOf(2L, 3L), defaults)
    assertTrue(PhotoCleanPolicy.retainsAtLeastOnePerGroup(groups, defaults))

    // Trying to select the final kept copy (id=1) MUST be blocked by the guard.
    val (afterAttempt, blocked) = PhotoCleanPolicy.toggleSelectionWithDuplicateGuard(defaults, 1L, groups)
    assertTrue(blocked)
    assertEquals(setOf(2L, 3L), afterAttempt)

    // Unselecting id=2 first allows selecting id=1 (still retains id=2!).
    val (unselected2, blockedUnselect) = PhotoCleanPolicy.toggleSelectionWithDuplicateGuard(defaults, 2L, groups)
    assertFalse(blockedUnselect)
    val (selected1, blocked1) = PhotoCleanPolicy.toggleSelectionWithDuplicateGuard(unselected2, 1L, groups)
    assertFalse(blocked1)
    assertEquals(setOf(1L, 3L), selected1)
  }

  @Test
  fun `screenshot detection, large photo threshold, and pagination work deterministically`() {
    assertTrue(PhotoCleanPolicy.isScreenshot("Screenshot_20261226.png", "Pictures/Screenshots/", "Screenshots"))
    assertTrue(PhotoCleanPolicy.isScreenshot("img.png", "DCIM/screen_shot/", "Other"))
    assertFalse(PhotoCleanPolicy.isScreenshot("IMG_001.jpg", "DCIM/Camera/", "Camera"))

    assertFalse(PhotoCleanPolicy.isLargePhoto(PhotoCleanPolicy.LARGE_PHOTO_THRESHOLD_BYTES - 1))
    assertTrue(PhotoCleanPolicy.isLargePhoto(PhotoCleanPolicy.LARGE_PHOTO_THRESHOLD_BYTES))

    val items = (1..45).toList()
    assertEquals(20, PhotoCleanPolicy.paginate(items, pageCount = 1, pageSize = 20).size)
    assertEquals(40, PhotoCleanPolicy.paginate(items, pageCount = 2, pageSize = 20).size)
    assertEquals(45, PhotoCleanPolicy.paginate(items, pageCount = 3, pageSize = 20).size)
  }
}
