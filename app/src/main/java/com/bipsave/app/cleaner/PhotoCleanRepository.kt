package com.bipsave.app.cleaner

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.bipsave.app.domain.cleaner.DuplicateGroup
import com.bipsave.app.domain.cleaner.PhotoCleanPolicy
import com.bipsave.app.domain.cleaner.PhotoDeleteResult
import com.bipsave.app.domain.cleaner.PhotoItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans user-accessible images via MediaStore (after explicit runtime permission) OR via
 * zero-permission Android Photo Picker URIs, grouping exact duplicates with bounded-memory
 * streaming SHA-256 hashing.
 *
 * Deletion NEVER runs silently:
 * - On API 30+, returns a `MediaStore.createDeleteRequest` [IntentSender] for system confirmation.
 * - On API 26–29, deletes via `ContentResolver.delete` per item with explicit in-app confirmation.
 */
class PhotoCleanRepository(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  data class PhotoScanResult(
    val totalScanned: Int,
    val duplicateGroups: List<DuplicateGroup>,
    val screenshots: List<PhotoItem>,
    val largePhotos: List<PhotoItem>,
    val unreadableCount: Int,
    val usedPhotoPickerMode: Boolean,
  )

  suspend fun scanMediaStore(onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }): PhotoScanResult =
    withContext(ioDispatcher) {
      val items = mutableListOf<PhotoItem>()
      val projection =
        arrayOf(
          MediaStore.Images.Media._ID,
          MediaStore.Images.Media.DISPLAY_NAME,
          MediaStore.Images.Media.SIZE,
          MediaStore.Images.Media.DATE_TAKEN,
          MediaStore.Images.Media.WIDTH,
          MediaStore.Images.Media.HEIGHT,
          MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.RELATIVE_PATH
          } else {
            MediaStore.Images.Media.DATA
          },
        )
      val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC"
      context.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        projection,
        null,
        null,
        sortOrder,
      )?.use { cursor ->
        val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
        val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
        val dateIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
        val widthIdx = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
        val heightIdx = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
        val bucketIdx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val pathIdx =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
          } else {
            cursor.getColumnIndex(MediaStore.Images.Media.DATA)
          }

        while (cursor.moveToNext()) {
          val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
          val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
          if (size <= 0L) continue
          val name =
            if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: "image_$id" else "image_$id"
          val dateTaken = if (dateIdx >= 0 && !cursor.isNull(dateIdx)) cursor.getLong(dateIdx) else 0L
          val width = if (widthIdx >= 0 && !cursor.isNull(widthIdx)) cursor.getInt(widthIdx) else 0
          val height = if (heightIdx >= 0 && !cursor.isNull(heightIdx)) cursor.getInt(heightIdx) else 0
          val bucket = if (bucketIdx >= 0) cursor.getString(bucketIdx).orEmpty() else ""
          val relPath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
          val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

          items.add(
            PhotoItem(
              id = id,
              uriString = uri.toString(),
              displayName = name,
              sizeBytes = size,
              dateTakenMillis = dateTaken,
              width = width,
              height = height,
              relativePath = relPath,
              bucketName = bucket,
              isScreenshot = PhotoCleanPolicy.isScreenshot(name, relPath, bucket),
              isLarge = PhotoCleanPolicy.isLargePhoto(size),
              supportsDirectMediaStoreDelete = true,
            ),
          )
        }
      }
      analyzeItems(items = items, usedPhotoPickerMode = false, onProgress = onProgress)
    }

  /**
   * Zero-permission mode backed by Android Photo Picker (`PickMultipleVisualMedia`).
   * Analyzes only the explicitly selected photos (never scans the gallery).
   */
  suspend fun inspectPickedUris(
    uris: List<Uri>,
    onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
  ): PhotoScanResult =
    withContext(ioDispatcher) {
      val items =
        uris.mapIndexedNotNull { idx, uri ->
          val meta = queryOpenableMeta(uri) ?: return@mapIndexedNotNull null
          val (name, size) = meta
          if (size <= 0L) return@mapIndexedNotNull null
          PhotoItem(
            id = (idx + 1).toLong(),
            uriString = uri.toString(),
            displayName = name,
            sizeBytes = size,
            dateTakenMillis = idx.toLong(),
            width = 0,
            height = 0,
            relativePath = "",
            bucketName = "",
            isScreenshot = PhotoCleanPolicy.isScreenshot(name, "", ""),
            isLarge = PhotoCleanPolicy.isLargePhoto(size),
            supportsDirectMediaStoreDelete = false,
          )
        }
      analyzeItems(items = items, usedPhotoPickerMode = true, onProgress = onProgress)
    }

  /**
   * Builds a system confirmation [IntentSender] for API 30+ (`MediaStore.createDeleteRequest`).
   * Returns null on API < 30 or when items are Photo Picker URIs without MediaStore ownership.
   */
  fun buildSystemDeleteRequest(items: List<PhotoItem>): IntentSender? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val mediaStoreUris = items.filter { it.supportsDirectMediaStoreDelete }.map { Uri.parse(it.uriString) }
    if (mediaStoreUris.isEmpty()) return null
    return runCatching {
      MediaStore.createDeleteRequest(context.contentResolver, mediaStoreUris).intentSender
    }.getOrNull()
  }

  /**
   * Legacy deletion path for API 26–29 (with runtime `READ_EXTERNAL_STORAGE` / scoped access).
   */
  suspend fun deleteLegacyItems(items: List<PhotoItem>): PhotoDeleteResult =
    withContext(ioDispatcher) {
      var deleted = 0
      var failed = 0
      var freedBytes = 0L
      val deletedIds = mutableSetOf<Long>()
      items.forEach { item ->
        val ok =
          runCatching {
            context.contentResolver.delete(Uri.parse(item.uriString), null, null) > 0
          }.getOrDefault(false)
        if (ok) {
          deleted++
          freedBytes += item.sizeBytes.coerceAtLeast(0L)
          deletedIds.add(item.id)
        } else {
          failed++
        }
      }
      PhotoDeleteResult(
        deletedCount = deleted,
        failedCount = failed,
        freedBytes = freedBytes,
        deletedIds = deletedIds,
      )
    }

  private fun analyzeItems(
    items: List<PhotoItem>,
    usedPhotoPickerMode: Boolean,
    onProgress: (scanned: Int, total: Int) -> Unit,
  ): PhotoScanResult {
    val sizeBuckets = items.groupBy { it.sizeBytes }
    val candidatesToHash = sizeBuckets.values.filter { it.size >= 2 }.flatten()
    var unreadable = 0
    val hashedById = mutableMapOf<Long, String>()

    candidatesToHash.forEachIndexed { idx, item ->
      val hash =
        runCatching {
          context.contentResolver.openInputStream(Uri.parse(item.uriString))?.use { stream ->
            PhotoCleanPolicy.computeSha256Streaming(stream)
          }
        }.getOrNull()
      if (hash != null) {
        hashedById[item.id] = hash
      } else {
        unreadable++
      }
      onProgress(idx + 1, candidatesToHash.size)
    }

    val enriched =
      items.map { item ->
        val hash = hashedById[item.id]
        if (hash != null) item.copy(sha256 = hash) else item
      }
    val duplicateGroups = PhotoCleanPolicy.groupExactDuplicates(enriched)
    val screenshots = enriched.filter { it.isScreenshot }.sortedByDescending { it.sizeBytes }
    val largePhotos = enriched.filter { it.isLarge }.sortedByDescending { it.sizeBytes }
    return PhotoScanResult(
      totalScanned = items.size,
      duplicateGroups = duplicateGroups,
      screenshots = screenshots,
      largePhotos = largePhotos,
      unreadableCount = unreadable,
      usedPhotoPickerMode = usedPhotoPickerMode,
    )
  }

  private fun queryOpenableMeta(uri: Uri): Pair<String, Long>? {
    return runCatching {
      context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
      )?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        val name =
          if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: "photo" else "photo"
        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
        name to size
      }
    }.getOrNull()
  }
}
