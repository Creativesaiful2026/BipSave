package com.bipsave.app.data.download

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.bipsave.app.domain.util.FileRenameValidator
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Status of the currently configured download destination (app-private dir or persisted SAF tree).
 */
sealed interface DownloadPathStatus {
  data class AppDefault(val directory: File) : DownloadPathStatus {
    val displayPath: String get() = directory.absolutePath
  }

  data class CustomSafReady(val treeUri: Uri, val label: String) : DownloadPathStatus

  data class CustomSafError(val treeUriString: String, val label: String?) : DownloadPathStatus
}

/**
 * Outcome of file operations performed via [DownloadStorage].
 */
sealed interface StorageOpResult<out T> {
  data class Ok<T>(val value: T) : StorageOpResult<T>

  data class Failure(val reason: StorageFailureReason) : StorageOpResult<Nothing>
}

enum class StorageFailureReason {
  FILE_NOT_FOUND,
  NAME_COLLISION,
  PERMISSION_REVOKED,
  IO_ERROR,
}

/**
 * Unified storage abstraction supporting both BipSave's app-private downloads directory
 * and user-selected SAF `ACTION_OPEN_DOCUMENT_TREE` folders via [DocumentsContract].
 * Requires zero broad storage permissions and never scans the device.
 */
class DownloadStorage(
  private val context: Context,
) {
  private val resolver: ContentResolver = context.contentResolver

  val fileProviderAuthority: String = "${context.packageName}.fileprovider"

  fun defaultDirectory(): File {
    val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
    val chosen = external ?: File(context.filesDir, "downloads")
    if (!chosen.exists()) {
      runCatching { chosen.mkdirs() }
    }
    return chosen
  }

  /**
   * Validates persisted SAF URI access if configured; otherwise returns [DownloadPathStatus.AppDefault].
   * Never silently falls back mid-configuration without surfacing [DownloadPathStatus.CustomSafError].
   */
  fun inspectDownloadPath(customTreeUriString: String?, cachedLabel: String?): DownloadPathStatus {
    if (customTreeUriString.isNullOrBlank()) {
      return DownloadPathStatus.AppDefault(defaultDirectory())
    }
    val treeUri = runCatching { Uri.parse(customTreeUriString) }.getOrNull()
      ?: return DownloadPathStatus.CustomSafError(customTreeUriString, cachedLabel)
    return if (isSafTreeWritable(treeUri)) {
      val label = resolveSafTreeLabel(treeUri) ?: cachedLabel ?: treeUri.lastPathSegment ?: customTreeUriString
      DownloadPathStatus.CustomSafReady(treeUri, label)
    } else {
      DownloadPathStatus.CustomSafError(customTreeUriString, cachedLabel)
    }
  }

  fun takePersistableTreePermission(treeUri: Uri): Boolean =
    runCatching {
      val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
      resolver.takePersistableUriPermission(treeUri, flags)
      true
    }.getOrDefault(false)

  fun releasePersistableTreePermission(treeUriString: String?) {
    if (treeUriString.isNullOrBlank()) return
    runCatching {
      val uri = Uri.parse(treeUriString)
      val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
      resolver.releasePersistableUriPermission(uri, flags)
    }
  }

  fun isSafTreeWritable(treeUri: Uri): Boolean {
    val persisted =
      resolver.persistedUriPermissions.any { perm ->
        perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
      }
    if (!persisted) return false
    return runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      resolver.query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_FLAGS),
        null,
        null,
        null,
      )?.use { cursor ->
        cursor.moveToFirst()
      } ?: false
    }.getOrDefault(false)
  }

  fun resolveSafTreeLabel(treeUri: Uri): String? =
    runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      resolver.query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
      }
    }.getOrNull()

  fun isSafLocation(location: String?): Boolean =
    !location.isNullOrBlank() && location.startsWith("content://", ignoreCase = true)

  /**
   * Verifies that a completed file (app-private absolute path or SAF document URI) exists.
   */
  fun exists(location: String?): Boolean {
    if (location.isNullOrBlank()) return false
    return if (isSafLocation(location)) {
      val uri = runCatching { Uri.parse(location) }.getOrNull() ?: return false
      runCatching {
        resolver.query(
          uri,
          arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
          null,
          null,
          null,
        )?.use { it.moveToFirst() } ?: false
      }.getOrDefault(false)
    } else {
      val file = File(location)
      file.exists() && file.isFile
    }
  }

  /**
   * Returns actual byte length if readable, or null when missing/unknown.
   */
  fun fileSize(location: String?): Long? {
    if (location.isNullOrBlank()) return null
    return if (isSafLocation(location)) {
      val uri = runCatching { Uri.parse(location) }.getOrNull() ?: return null
      runCatching {
        resolver.query(
          uri,
          arrayOf(DocumentsContract.Document.COLUMN_SIZE),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0).takeIf { it >= 0L } else null
        }
      }.getOrNull()
    } else {
      val file = File(location)
      if (file.exists() && file.isFile) file.length() else null
    }
  }

  /**
   * Copies a completed app-private file into a validated SAF tree directory and returns the new
   * document URI string. Returns [StorageOpResult.Failure] if permission is revoked or copy fails.
   */
  fun exportFileToSafTree(
    sourceFile: File,
    treeUri: Uri,
    desiredDisplayName: String,
    mimeType: String,
  ): StorageOpResult<Pair<String, String>> {
    if (!sourceFile.exists() || !sourceFile.isFile) {
      return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
    }
    if (!isSafTreeWritable(treeUri)) {
      return StorageOpResult.Failure(StorageFailureReason.PERMISSION_REVOKED)
    }
    val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
    val existingNames = listChildDisplayNames(treeUri, parentDocId)
    val uniqueName =
      FileRenameValidator.allocateUniqueName(
        desiredFileName = desiredDisplayName,
        existingNamesLower = existingNames.map { it.lowercase() }.toSet(),
      )
    val safeMime = mimeType.ifBlank { "application/octet-stream" }
    val createdUri =
      runCatching {
        DocumentsContract.createDocument(resolver, parentUri, safeMime, uniqueName)
      }.getOrNull() ?: return StorageOpResult.Failure(StorageFailureReason.IO_ERROR)

    val copied =
      runCatching {
        sourceFile.inputStream().use { input ->
          resolver.openOutputStream(createdUri, "w")?.use { output ->
            input.copyTo(output)
          } ?: throw IOException("Unable to open SAF output stream")
        }
        true
      }.getOrDefault(false)

    if (!copied) {
      runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
      return StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
    }
    return StorageOpResult.Ok(createdUri.toString() to uniqueName)
  }

  /**
   * Renames a completed file (either app-private path or SAF document URI) safely.
   * Returns new `(filePathOrUriString, finalFileName)`.
   */
  fun renameFile(location: String, newFileName: String): StorageOpResult<Pair<String, String>> {
    if (!exists(location)) {
      return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
    }
    return if (isSafLocation(location)) {
      val uri = Uri.parse(location)
      try {
        val renamedUri = DocumentsContract.renameDocument(resolver, uri, newFileName)
          ?: return StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
        StorageOpResult.Ok(renamedUri.toString() to newFileName)
      } catch (_: SecurityException) {
        StorageOpResult.Failure(StorageFailureReason.PERMISSION_REVOKED)
      } catch (_: FileNotFoundException) {
        StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
      } catch (_: Throwable) {
        StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      }
    } else {
      val source = File(location)
      val parent = source.parentFile ?: return StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      val target = File(parent, newFileName)
      val confined =
        runCatching {
          target.canonicalPath.startsWith(parent.canonicalPath + File.separator)
        }.getOrDefault(false)
      if (!confined || newFileName.contains('/') || newFileName.contains('\\')) {
        return StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      }
      if (target.exists() && target.absolutePath != source.absolutePath) {
        return StorageOpResult.Failure(StorageFailureReason.NAME_COLLISION)
      }
      if (target.absolutePath == source.absolutePath) {
        return StorageOpResult.Ok(source.absolutePath to source.name)
      }
      if (source.renameTo(target)) {
        StorageOpResult.Ok(target.absolutePath to target.name)
      } else {
        StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      }
    }
  }

  /**
   * Deletes a completed file (either app-private path or SAF document URI).
   * Missing files are reported honestly via [StorageFailureReason.FILE_NOT_FOUND].
   */
  fun deleteFile(location: String?): StorageOpResult<Unit> {
    if (location.isNullOrBlank()) return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
    return if (isSafLocation(location)) {
      val uri = runCatching { Uri.parse(location) }.getOrNull()
        ?: return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
      if (!exists(location)) return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
      try {
        val deleted = DocumentsContract.deleteDocument(resolver, uri)
        if (deleted) StorageOpResult.Ok(Unit) else StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      } catch (_: SecurityException) {
        StorageOpResult.Failure(StorageFailureReason.PERMISSION_REVOKED)
      } catch (_: Throwable) {
        StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
      }
    } else {
      val file = File(location)
      if (!file.exists()) return StorageOpResult.Failure(StorageFailureReason.FILE_NOT_FOUND)
      if (file.delete()) StorageOpResult.Ok(Unit) else StorageOpResult.Failure(StorageFailureReason.IO_ERROR)
    }
  }

  /**
   * Resolves a shareable/playable URI using scoped [FileProvider] for app-private files
   * or the persisted `content://` URI directly for SAF documents. Never exposes `file://` externally.
   */
  fun createShareableUri(location: String?): Uri? {
    if (location.isNullOrBlank() || !exists(location)) return null
    return if (isSafLocation(location)) {
      runCatching { Uri.parse(location) }.getOrNull()
    } else {
      runCatching {
        FileProvider.getUriForFile(context, fileProviderAuthority, File(location))
      }.getOrNull()
    }
  }

  /**
   * Resolves a URI safe for internal ExoPlayer playback (`file://` or `content://`).
   */
  fun createPlayableUri(location: String?): Uri? {
    if (location.isNullOrBlank() || !exists(location)) return null
    return if (isSafLocation(location)) {
      runCatching { Uri.parse(location) }.getOrNull()
    } else {
      Uri.fromFile(File(location))
    }
  }

  private fun listChildDisplayNames(treeUri: Uri, parentDocId: String): List<String> =
    runCatching {
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
      buildList {
        resolver.query(
          childrenUri,
          arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
          null,
          null,
          null,
        )?.use { cursor ->
          while (cursor.moveToNext()) {
            cursor.getString(0)?.let { add(it) }
          }
        }
      }
    }.getOrDefault(emptyList())
}
