package com.bipsave.app.domain.cleaner

import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

enum class PhotoCleanTab {
  EXACT_DUPLICATES,
  SCREENSHOTS,
  LARGE_PHOTOS,
}

data class PhotoItem(
  val id: Long,
  val uriString: String,
  val displayName: String,
  val sizeBytes: Long,
  val dateTakenMillis: Long,
  val width: Int,
  val height: Int,
  val relativePath: String,
  val bucketName: String,
  val sha256: String? = null,
  val isScreenshot: Boolean = false,
  val isLarge: Boolean = false,
  val supportsDirectMediaStoreDelete: Boolean = true,
)

data class DuplicateGroup(
  val sha256: String,
  val items: List<PhotoItem>,
) {
  /** Maximum bytes reclaimable while always retaining at least one copy. */
  val reclaimableBytes: Long
    get() =
      if (items.size <= 1) {
        0L
      } else {
        items.drop(1).sumOf { it.sizeBytes.coerceAtLeast(0L) }
      }
}

data class PhotoDeleteResult(
  val deletedCount: Int,
  val failedCount: Int,
  val freedBytes: Long,
  val deletedIds: Set<Long>,
)

/**
 * Pure-Kotlin Photo Clean rules:
 * - Streaming SHA-256 hashing with bounded 64 KiB buffer (never loads full images into RAM).
 * - Size pre-grouping before hashing so unique file sizes are skipped instantly.
 * - Duplicate selection guard guarantees at least ONE copy per duplicate group is always retained.
 * - Deterministic pagination helper.
 */
object PhotoCleanPolicy {
  const val LARGE_PHOTO_THRESHOLD_BYTES: Long = 5L * 1024L * 1024L // 5 MiB
  const val PAGE_SIZE: Int = 20
  private const val HASH_BUFFER_BYTES = 64 * 1024

  fun computeSha256Streaming(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(HASH_BUFFER_BYTES)
    input.use { stream ->
      while (true) {
        val read = stream.read(buffer)
        if (read <= 0) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  fun isScreenshot(displayName: String, relativePath: String, bucketName: String): Boolean {
    val combined =
      "$displayName $relativePath $bucketName".lowercase(Locale.US)
    return combined.contains("screenshot") || combined.contains("screen_shot")
  }

  fun isLargePhoto(sizeBytes: Long): Boolean = sizeBytes >= LARGE_PHOTO_THRESHOLD_BYTES

  /**
   * Groups items that already have computed [PhotoItem.sha256] hashes into exact duplicate groups
   * (size >= 2), keeping the oldest/first entry as the default "Keep" copy.
   */
  fun groupExactDuplicates(items: List<PhotoItem>): List<DuplicateGroup> =
    items
      .filter { !it.sha256.isNullOrBlank() }
      .groupBy { it.sha256!! }
      .filterValues { it.size >= 2 }
      .entries
      .map { (hash, groupItems) ->
        val ordered = groupItems.sortedWith(compareBy<PhotoItem> { it.dateTakenMillis }.thenBy { it.id })
        DuplicateGroup(sha256 = hash, items = ordered)
      }
      .sortedByDescending { it.reclaimableBytes }

  /**
   * Candidate duplicate selection keeping the first (oldest) photo unchecked and marking extras
   * selected so the user gets a safe starting state without risking accidental total deletion.
   */
  fun defaultDuplicateSelection(groups: List<DuplicateGroup>): Set<Long> =
    buildSet {
      groups.forEach { group ->
        group.items.drop(1).forEach { add(it.id) }
      }
    }

  /**
   * Returns false if applying [candidateSelectedIds] would delete EVERY copy in any duplicate group.
   */
  fun retainsAtLeastOnePerGroup(
    groups: List<DuplicateGroup>,
    candidateSelectedIds: Set<Long>,
  ): Boolean {
    groups.forEach { group ->
      val remainingCount = group.items.count { it.id !in candidateSelectedIds }
      if (remainingCount < 1) return false
    }
    return true
  }

  /**
   * Toggle helper that refuses to select the last remaining unselected copy of a duplicate group.
   * Returns Pair(updatedSelection, wasBlockedByGuard).
   */
  fun toggleSelectionWithDuplicateGuard(
    currentSelection: Set<Long>,
    itemId: Long,
    groups: List<DuplicateGroup>,
  ): Pair<Set<Long>, Boolean> {
    if (itemId in currentSelection) {
      return (currentSelection - itemId) to false
    }
    val containingGroup = groups.firstOrNull { g -> g.items.any { it.id == itemId } }
    if (containingGroup != null) {
      val next = currentSelection + itemId
      if (!retainsAtLeastOnePerGroup(listOf(containingGroup), next)) {
        return currentSelection to true
      }
    }
    return (currentSelection + itemId) to false
  }

  fun <T> paginate(items: List<T>, pageCount: Int, pageSize: Int = PAGE_SIZE): List<T> {
    val safeLimit = (pageCount.coerceAtLeast(1)) * pageSize.coerceAtLeast(1)
    return if (items.size <= safeLimit) items else items.subList(0, safeLimit)
  }
}
