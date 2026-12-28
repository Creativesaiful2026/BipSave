package com.bipsave.app.status

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import androidx.core.content.ContextCompat
import com.bipsave.app.domain.status.StatusAccessSource
import com.bipsave.app.domain.status.StatusDuplicateDecision
import com.bipsave.app.domain.status.StatusDuplicatePolicy
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusPolicy
import com.bipsave.app.domain.status.StatusSaveFailureReason
import com.bipsave.app.domain.status.StatusSaveOutcome
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StatusScanResult(
  val items: List<StatusMediaItem>,
  val activeSources: Set<StatusAccessSource>,
  val safError: Boolean = false,
)

/**
 * Permission-honest, scoped-storage-compliant Status Saver repository.
 * - Zero new permissions: uses existing READ_MEDIA_IMAGES (API 33+) or READ_EXTERNAL_STORAGE (<=32).
 * - Never assumes direct WhatsApp path access; offers SAF folder picker and ACTION_SEND import.
 * - API 29+ saves via MediaStore RELATIVE_PATH + IS_PENDING (Pictures/BipSave or Movies/BipSave).
 * - API 26–28 saves to app-specific external pictures/movies dir without WRITE_EXTERNAL_STORAGE.
 * - Never modifies or deletes originals; never logs file names or paths.
 */
class StatusSaverRepository(
  private val context: Context,
) {
  private val inFlightIds = ConcurrentHashMap.newKeySet<String>()

  fun hasMediaReadPermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
    val perm =
      if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
      } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
      }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
  }

  fun requiredMediaReadPermission(sdkInt: Int = Build.VERSION.SDK_INT): String =
    if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.READ_MEDIA_IMAGES
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }

  fun isLegacyStorageSaveMode(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt < Build.VERSION_CODES.Q

  fun takePersistableReadPermission(treeUri: Uri): Boolean =
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
      true
    }.getOrDefault(false)

  fun releasePersistableReadPermission(treeUri: Uri) {
    runCatching {
      context.contentResolver.releasePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
  }

  suspend fun scanAvailableStatuses(
    safTreeUriString: String?,
    sharedItems: List<StatusMediaItem>,
  ): StatusScanResult = withContext(Dispatchers.IO) {
    val collected = mutableListOf<StatusMediaItem>()
    val sources = linkedSetOf<StatusAccessSource>()
    var safError = false

    // 1. Permitted MediaStore queries (images on API 33+; images + videos on API 26–32).
    if (hasMediaReadPermission()) {
      val includeVideo = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
      val mediaItems = queryMediaStoreStatusLike(includeVideo = includeVideo)
      if (mediaItems.isNotEmpty()) {
        collected.addAll(mediaItems)
        sources.add(
          if (includeVideo) StatusAccessSource.MEDIA_STORE_ALL else StatusAccessSource.MEDIA_STORE_IMAGES,
        )
      }
    }

    // 2. User-selected SAF folder (reads both images AND videos on every Android version).
    if (!safTreeUriString.isNullOrBlank()) {
      val treeUri = runCatching { Uri.parse(safTreeUriString) }.getOrNull()
      if (treeUri != null) {
        val safResult = scanSafTree(treeUri)
        if (safResult.isSuccess) {
          collected.addAll(safResult.getOrDefault(emptyList()))
          sources.add(StatusAccessSource.SAF_TREE)
        } else {
          safError = true
        }
      } else {
        safError = true
      }
    }

    // 3. Explicitly shared/imported items (ACTION_SEND).
    if (sharedItems.isNotEmpty()) {
      collected.addAll(sharedItems)
      sources.add(StatusAccessSource.SHARED_IMPORT)
    }

    StatusScanResult(
      items = StatusPolicy.deduplicateItems(collected),
      activeSources = sources,
      safError = safError,
    )
  }

  private fun queryMediaStoreStatusLike(includeVideo: Boolean): List<StatusMediaItem> {
    val result = mutableListOf<StatusMediaItem>()
    val sourceTag =
      if (includeVideo) StatusAccessSource.MEDIA_STORE_ALL else StatusAccessSource.MEDIA_STORE_IMAGES
    result.addAll(querySingleMediaCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, StatusMediaType.IMAGE, sourceTag))
    if (includeVideo) {
      result.addAll(querySingleMediaCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, StatusMediaType.VIDEO, sourceTag))
    }
    return result
  }

  private fun querySingleMediaCollection(
    collectionUri: Uri,
    mediaType: StatusMediaType,
    source: StatusAccessSource,
  ): List<StatusMediaItem> {
    val pathColumn =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.MediaColumns.RELATIVE_PATH
      } else {
        @Suppress("DEPRECATION")
        MediaStore.MediaColumns.DATA
      }
    val projection =
      arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        pathColumn,
      )
    val items = mutableListOf<StatusMediaItem>()
    runCatching {
      context.contentResolver.query(
        collectionUri,
        projection,
        null,
        null,
        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
      )?.use { cursor ->
        val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
        val pathIdx = cursor.getColumnIndex(pathColumn)

        while (cursor.moveToNext() && items.size < MAX_SCAN_ITEMS) {
          val relPath = if (pathIdx >= 0) cursor.getString(pathIdx) else null
          if (!StatusPolicy.isStatusLikeRelativePath(relPath)) continue
          val name = cursor.getString(nameIdx) ?: continue
          if (name.startsWith(".nomedia", ignoreCase = true)) continue
          val mime =
            StatusPolicy.normalizeConcreteMimeType(
              mimeType = cursor.getString(mimeIdx),
              fileName = name,
              mediaType = mediaType,
            )
          val id = cursor.getLong(idIdx)
          val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
          val dateMod = cursor.getLong(dateIdx).coerceAtLeast(0L)
          val uri = ContentUris.withAppendedId(collectionUri, id)
          items.add(
            StatusMediaItem(
              id = "ms_${mediaType.name.lowercase(Locale.US)}_$id",
              uriString = uri.toString(),
              displayName = name,
              mimeType = mime,
              sizeBytes = size,
              dateModifiedSec = dateMod,
              mediaType = mediaType,
              source = source,
            ),
          )
        }
      }
    }
    return items
  }

  fun scanSafTree(treeUri: Uri): Result<List<StatusMediaItem>> =
    runCatching {
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
      val projection =
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_SIZE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
      val items = mutableListOf<StatusMediaItem>()
      val cursor =
        context.contentResolver.query(childrenUri, projection, null, null, null)
          ?: throw IOException("SAF folder unreadable")

      cursor.use { c ->
        val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        val modIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

        while (c.moveToNext() && items.size < MAX_SCAN_ITEMS) {
          val docId = c.getString(idIdx) ?: continue
          val name = c.getString(nameIdx) ?: continue
          val rawMime = c.getString(mimeIdx)
          if (rawMime == DocumentsContract.Document.MIME_TYPE_DIR) continue
          if (name.equals(".nomedia", ignoreCase = true)) continue

          val mediaType = StatusPolicy.classifyMediaType(rawMime, name) ?: continue
          val mime = StatusPolicy.normalizeConcreteMimeType(rawMime, name, mediaType)
          val size = c.getLong(sizeIdx).coerceAtLeast(0L)
          val modSec = (c.getLong(modIdx).coerceAtLeast(0L)) / 1000L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          items.add(
            StatusMediaItem(
              id = "saf_${docUri.toString().hashCode()}",
              uriString = docUri.toString(),
              displayName = name,
              mimeType = mime,
              sizeBytes = size,
              dateModifiedSec = modSec,
              mediaType = mediaType,
              source = StatusAccessSource.SAF_TREE,
            ),
          )
        }
      }
      items
    }

  suspend fun inspectSharedMedia(validated: ValidatedSharedMedia): StatusMediaItem? =
    withContext(Dispatchers.IO) {
      var displayName =
        if (validated.mediaType == StatusMediaType.IMAGE) "shared_status.jpg" else "shared_status.mp4"
      var sizeBytes = 0L
      runCatching {
        context.contentResolver.query(
          validated.uri,
          arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
          }
        }
      }
      if (sizeBytes == 0L) {
        sizeBytes =
          runCatching {
            context.contentResolver.openAssetFileDescriptor(validated.uri, "r")?.use { afd ->
              afd.length.takeIf { it > 0L } ?: 0L
            } ?: 0L
          }.getOrDefault(0L)
      }

      StatusMediaItem(
        id = "shared_${validated.uri.toString().hashCode()}",
        uriString = validated.uri.toString(),
        displayName = displayName,
        mimeType = validated.mimeType,
        sizeBytes = sizeBytes,
        dateModifiedSec = System.currentTimeMillis() / 1000L,
        mediaType = validated.mediaType,
        source = StatusAccessSource.SHARED_IMPORT,
      )
    }

  suspend fun saveItem(
    item: StatusMediaItem,
    alreadySavedKeys: Set<String>,
    duplicatePolicy: StatusDuplicatePolicy = StatusDuplicatePolicy.SKIP_DUPLICATE,
  ): StatusSaveOutcome = withContext(Dispatchers.IO) {
    if (!inFlightIds.add(item.id)) {
      return@withContext StatusSaveOutcome.Failed(StatusSaveFailureReason.ALREADY_IN_PROGRESS)
    }
    try {
      if (StatusPolicy.decideDuplicateAction(item.uriString, alreadySavedKeys, duplicatePolicy) ==
        StatusDuplicateDecision.SKIP
      ) {
        return@withContext StatusSaveOutcome.SkippedDuplicate(item.displayName)
      }

      if (!StatusPolicy.isAllowedMimeType(item.mimeType)) {
        return@withContext StatusSaveOutcome.Failed(StatusSaveFailureReason.UNSUPPORTED_MIME)
      }

      val sourceUri =
        runCatching { Uri.parse(item.uriString) }.getOrNull()
          ?: return@withContext StatusSaveOutcome.Failed(StatusSaveFailureReason.INVALID_SOURCE)

      val expectedSize = resolveReadableSize(sourceUri, item.sizeBytes)
      if (expectedSize == 0L) {
        return@withContext StatusSaveOutcome.Failed(StatusSaveFailureReason.ZERO_BYTE_OR_CORRUPT)
      }

      val nowSec = System.currentTimeMillis() / 1000L
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        saveViaMediaStoreApi29Plus(item, sourceUri, expectedSize, nowSec)
      } else {
        saveToAppSpecificLegacyDir(item, sourceUri, expectedSize, nowSec)
      }
    } catch (_: SecurityException) {
      StatusSaveOutcome.Failed(StatusSaveFailureReason.PERMISSION_REVOKED)
    } catch (_: IOException) {
      StatusSaveOutcome.Failed(StatusSaveFailureReason.READ_ONLY_OR_IO)
    } finally {
      inFlightIds.remove(item.id)
    }
  }

  private fun saveViaMediaStoreApi29Plus(
    item: StatusMediaItem,
    sourceUri: Uri,
    expectedSize: Long,
    nowSec: Long,
  ): StatusSaveOutcome {
    val availableBytes = availableBytesFor(Environment.getExternalStorageDirectory())
    if (availableBytes >= 0L && !StatusPolicy.hasEnoughSpace(availableBytes, expectedSize)) {
      return StatusSaveOutcome.Failed(StatusSaveFailureReason.LOW_STORAGE)
    }

    val isImage = item.mediaType == StatusMediaType.IMAGE
    val collectionUri =
      if (isImage) {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
      } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
      }
    val relativePath =
      if (isImage) {
        StatusPolicy.MEDIASTORE_IMAGES_RELATIVE_PATH
      } else {
        StatusPolicy.MEDIASTORE_VIDEOS_RELATIVE_PATH
      }
    val existingNames = queryExistingMediaStoreNames(collectionUri, relativePath)
    val fileName =
      StatusPolicy.buildUniqueFileName(
        rawName = item.displayName,
        mimeType = item.mimeType,
        mediaType = item.mediaType,
        existingNamesLower = existingNames,
        timestampSec = nowSec,
      )

    val values =
      ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }

    val resolver = context.contentResolver
    val targetUri =
      resolver.insert(collectionUri, values)
        ?: return StatusSaveOutcome.Failed(StatusSaveFailureReason.READ_ONLY_OR_IO)

    var bytesWritten = 0L
    val copySucceeded =
      try {
        resolver.openInputStream(sourceUri)?.use { input ->
          resolver.openOutputStream(targetUri)?.use { output ->
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
              bytesWritten += read
            }
            output.flush()
          } ?: return failAndDeletePending(targetUri, StatusSaveFailureReason.READ_ONLY_OR_IO)
        } ?: return failAndDeletePending(targetUri, StatusSaveFailureReason.PERMISSION_REVOKED)

        StatusPolicy.validateDestinationWrite(bytesWritten, expectedSize)
      } catch (_: SecurityException) {
        return failAndDeletePending(targetUri, StatusSaveFailureReason.PERMISSION_REVOKED)
      } catch (_: IOException) {
        return failAndDeletePending(targetUri, StatusSaveFailureReason.READ_ONLY_OR_IO)
      }

    if (!copySucceeded) {
      return failAndDeletePending(targetUri, StatusSaveFailureReason.ZERO_BYTE_OR_CORRUPT)
    }

    val publishValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
    val updated = runCatching { resolver.update(targetUri, publishValues, null, null) }.getOrDefault(0)
    if (updated <= 0) {
      return failAndDeletePending(targetUri, StatusSaveFailureReason.READ_ONLY_OR_IO)
    }

    return StatusSaveOutcome.Saved(
      destinationLabel = relativePath.trimEnd('/'),
      savedFileName = fileName,
      bytesWritten = bytesWritten,
      savedUriString = targetUri.toString(),
    )
  }

  private fun failAndDeletePending(
    pendingUri: Uri,
    reason: StatusSaveFailureReason,
  ): StatusSaveOutcome.Failed {
    runCatching { context.contentResolver.delete(pendingUri, null, null) }
    return StatusSaveOutcome.Failed(reason)
  }

  private fun saveToAppSpecificLegacyDir(
    item: StatusMediaItem,
    sourceUri: Uri,
    expectedSize: Long,
    nowSec: Long,
  ): StatusSaveOutcome {
    val baseDir =
      if (item.mediaType == StatusMediaType.IMAGE) {
        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
      } else {
        context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
      } ?: File(context.filesDir, "status_saved")

    val destDir = File(baseDir, "BipSave").apply { mkdirs() }
    val availableBytes = availableBytesFor(destDir)
    if (availableBytes >= 0L && !StatusPolicy.hasEnoughSpace(availableBytes, expectedSize)) {
      return StatusSaveOutcome.Failed(StatusSaveFailureReason.LOW_STORAGE)
    }

    val existingNames =
      destDir.listFiles()?.map { it.name.lowercase(Locale.US) }?.toSet().orEmpty()
    val fileName =
      StatusPolicy.buildUniqueFileName(
        rawName = item.displayName,
        mimeType = item.mimeType,
        mediaType = item.mediaType,
        existingNamesLower = existingNames,
        timestampSec = nowSec,
      )

    val tempFile = File(destDir, ".$fileName.tmp")
    val finalFile = File(destDir, fileName)
    var bytesWritten = 0L

    try {
      context.contentResolver.openInputStream(sourceUri)?.use { input ->
        FileOutputStream(tempFile).use { output ->
          val buffer = ByteArray(COPY_BUFFER_BYTES)
          while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            bytesWritten += read
          }
          output.fd.sync()
        }
      } ?: return StatusSaveOutcome.Failed(StatusSaveFailureReason.PERMISSION_REVOKED)

      if (!StatusPolicy.validateDestinationWrite(bytesWritten, expectedSize)) {
        tempFile.delete()
        return StatusSaveOutcome.Failed(StatusSaveFailureReason.ZERO_BYTE_OR_CORRUPT)
      }
      if (!tempFile.renameTo(finalFile)) {
        tempFile.copyTo(finalFile, overwrite = false)
        tempFile.delete()
      }
    } catch (_: SecurityException) {
      tempFile.delete()
      return StatusSaveOutcome.Failed(StatusSaveFailureReason.PERMISSION_REVOKED)
    } catch (_: IOException) {
      tempFile.delete()
      return StatusSaveOutcome.Failed(StatusSaveFailureReason.READ_ONLY_OR_IO)
    }

    runCatching {
      MediaScannerConnection.scanFile(
        context,
        arrayOf(finalFile.absolutePath),
        arrayOf(item.mimeType),
        null,
      )
    }

    val destLabel =
      if (item.mediaType == StatusMediaType.IMAGE) "App Pictures/BipSave" else "App Movies/BipSave"
    return StatusSaveOutcome.Saved(
      destinationLabel = destLabel,
      savedFileName = fileName,
      bytesWritten = finalFile.length(),
      savedUriString = Uri.fromFile(finalFile).toString(),
    )
  }

  private fun queryExistingMediaStoreNames(
    collectionUri: Uri,
    relativePath: String,
  ): Set<String> {
    val names = HashSet<String>()
    runCatching {
      context.contentResolver.query(
        collectionUri,
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
        "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
        arrayOf(relativePath),
        null,
      )?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        while (cursor.moveToNext() && nameIdx >= 0) {
          cursor.getString(nameIdx)?.let { names.add(it.lowercase(Locale.US)) }
        }
      }
    }
    return names
  }

  private fun resolveReadableSize(uri: Uri, hintSize: Long): Long {
    val queried =
      runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
          afd.length.takeIf { it > 0L } ?: 0L
        } ?: 0L
      }.getOrDefault(0L)
    if (queried > 0L) return queried
    if (hintSize > 0L) return hintSize
    // Stream-probe first byte so unreadable/zero-byte streams fail honestly (return -1L if readable with unknown length).
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { input ->
        if (input.read() >= 0) -1L else 0L
      } ?: 0L
    }.getOrDefault(0L)
  }

  private fun availableBytesFor(dir: File): Long =
    runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(-1L)

  fun findLaunchableWhatsAppIntent(): Intent? {
    val pm = context.packageManager
    for (pkg in WHATSAPP_PACKAGES) {
      val intent = pm.getLaunchIntentForPackage(pkg)
      if (intent != null) return intent
    }
    return null
  }

  suspend fun loadThumbnail(
    uriString: String,
    mediaType: StatusMediaType,
    maxSizePx: Int = 360,
  ): Bitmap? = withContext(Dispatchers.IO) {
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.contentResolver.loadThumbnail(uri, Size(maxSizePx, maxSizePx), null)
      } else if (mediaType == StatusMediaType.IMAGE) {
        decodeSampledImage(uri, maxSizePx)
      } else {
        decodeVideoFrame(uri)
      }
    }.getOrNull()
  }

  suspend fun loadFullImage(uriString: String, maxSizePx: Int = 1600): Bitmap? =
    withContext(Dispatchers.IO) {
      val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
      runCatching { decodeSampledImage(uri, maxSizePx) }.getOrNull()
    }

  private fun decodeSampledImage(uri: Uri, maxSizePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, bounds)
    } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSizePx || bounds.outHeight / sample > maxSizePx) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, opts)
    }
  }

  private fun decodeVideoFrame(uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } finally {
      runCatching { retriever.release() }
    }
  }

  companion object {
    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val MAX_SCAN_ITEMS = 500
    val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
  }
}
