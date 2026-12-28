package com.bipsave.app

import com.bipsave.app.domain.status.StatusAccessSource
import com.bipsave.app.domain.status.StatusDuplicateDecision
import com.bipsave.app.domain.status.StatusDuplicatePolicy
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 10 Status Saver domain policy:
 * - Filename sanitization (spaces, Unicode/emoji, path traversal, blank fallback)
 * - Unique suffix collision resolution
 * - Strict MIME/extension allowlist (blocks SVG/text/executables)
 * - Duplicate policy (SKIP_DUPLICATE vs UNIQUE_SUFFIX)
 * - Zero-byte/low-storage validation and deduplication
 */
class StatusSaverUnitTest {

  @Test
  fun `sanitizeBaseName strips traversal, spaces, Unicode, and emoji safely`() {
    assertEquals(
      "IMG_2026_hello",
      StatusPolicy.sanitizeBaseName("../../IMG 2026 hello 😊.jpg", StatusMediaType.IMAGE),
    )
    assertEquals(
      "clip_test",
      StatusPolicy.sanitizeBaseName("C:\\temp\\..\\clip বাংলা test.mp4", StatusMediaType.VIDEO),
    )
    assertEquals(
      "status_image",
      StatusPolicy.sanitizeBaseName("🎉🔥.jpg", StatusMediaType.IMAGE),
    )
    assertEquals(
      "status_video",
      StatusPolicy.sanitizeBaseName("   ", StatusMediaType.VIDEO),
    )
    val longName = "a".repeat(120) + ".png"
    assertTrue(StatusPolicy.sanitizeBaseName(longName, StatusMediaType.IMAGE).length <= StatusPolicy.MAX_BASE_NAME_LENGTH)
  }

  @Test
  fun `buildUniqueFileName avoids collisions and enforces safe extension`() {
    val existing = setOf("bipsave_sample_1000.jpg", "bipsave_sample_1000_1.jpg")
    val unique =
      StatusPolicy.buildUniqueFileName(
        rawName = "../sample.exe",
        mimeType = "image/jpeg",
        mediaType = StatusMediaType.IMAGE,
        existingNamesLower = existing,
        timestampSec = 1000L,
      )
    assertEquals("BipSave_sample_1000_2.jpg", unique)
    assertFalse(unique.contains(".."))
    assertFalse(unique.contains("/"))
    assertFalse(unique.contains("\\"))
  }

  @Test
  fun `MIME and extension allowlists reject SVG, text, and unknown files`() {
    assertEquals(StatusMediaType.IMAGE, StatusPolicy.classifyMediaType("image/jpeg", "a.jpg"))
    assertEquals(StatusMediaType.VIDEO, StatusPolicy.classifyMediaType("video/mp4", "b.mp4"))
    assertNull(StatusPolicy.classifyMediaType("image/svg+xml", "evil.svg"))
    assertNull(StatusPolicy.classifyMediaType("text/html", "page.html"))
    assertNull(StatusPolicy.classifyMediaType("application/octet-stream", "file.apk"))
    assertFalse(StatusPolicy.isAllowedMimeType("image/svg+xml"))
    assertTrue(StatusPolicy.isAllowedMimeType("image/webp"))
    assertTrue(StatusPolicy.isAllowedMimeType("video/mp4"))
  }

  @Test
  fun `duplicate policy respects SKIP_DUPLICATE and UNIQUE_SUFFIX`() {
    val saved = setOf("content://media/1")
    assertEquals(
      StatusDuplicateDecision.SKIP,
      StatusPolicy.decideDuplicateAction("content://media/1", saved, StatusDuplicatePolicy.SKIP_DUPLICATE),
    )
    assertEquals(
      StatusDuplicateDecision.PROCEED,
      StatusPolicy.decideDuplicateAction("content://media/2", saved, StatusDuplicatePolicy.SKIP_DUPLICATE),
    )
    assertEquals(
      StatusDuplicateDecision.PROCEED,
      StatusPolicy.decideDuplicateAction("content://media/1", saved, StatusDuplicatePolicy.UNIQUE_SUFFIX),
    )
  }

  @Test
  fun `size validation, low-storage guard, and deduplication behave deterministically`() {
    assertFalse(StatusPolicy.isValidSourceSize(0L))
    assertTrue(StatusPolicy.isValidSourceSize(128L))
    assertTrue(StatusPolicy.validateDestinationWrite(bytesWritten = 512L, expectedSizeBytes = 512L))
    assertTrue(StatusPolicy.validateDestinationWrite(bytesWritten = 512L, expectedSizeBytes = -1L))
    assertFalse(StatusPolicy.validateDestinationWrite(bytesWritten = 0L, expectedSizeBytes = -1L))
    assertFalse(StatusPolicy.validateDestinationWrite(bytesWritten = 100L, expectedSizeBytes = 512L))
    assertFalse(StatusPolicy.hasEnoughSpace(availableBytes = 500_000L, requiredBytes = 100_000L))
    assertTrue(StatusPolicy.hasEnoughSpace(availableBytes = 2_000_000L, requiredBytes = 100_000L))

    val i1 = StatusMediaItem("1", "content://x/1", "a.jpg", "image/jpeg", 10L, 100L, StatusMediaType.IMAGE, StatusAccessSource.SAF_TREE)
    val dup = StatusMediaItem("2", "content://x/1", "a.jpg", "image/jpeg", 10L, 90L, StatusMediaType.IMAGE, StatusAccessSource.MEDIA_STORE_IMAGES)
    val i2 = StatusMediaItem("3", "content://x/2", "b.mp4", "video/mp4", 20L, 200L, StatusMediaType.VIDEO, StatusAccessSource.SAF_TREE)
    val deduped = StatusPolicy.deduplicateItems(listOf(i1, dup, i2))
    assertEquals(listOf("content://x/2", "content://x/1"), deduped.map { it.uriString })
  }

  @Test
  fun `isStatusLikeRelativePath matches WhatsApp and Statuses folders without matching camera roll`() {
    assertTrue(StatusPolicy.isStatusLikeRelativePath("Android/media/com.whatsapp/WhatsApp/Media/.Statuses/"))
    assertTrue(StatusPolicy.isStatusLikeRelativePath("WhatsApp/Media/.Statuses/"))
    assertFalse(StatusPolicy.isStatusLikeRelativePath("DCIM/Camera/"))
    assertFalse(StatusPolicy.isStatusLikeRelativePath("Pictures/Screenshots/"))
  }
}
