package com.bipsave.app.vault

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.bipsave.app.data.local.VaultConfigEntity
import com.bipsave.app.data.local.VaultDao
import com.bipsave.app.data.local.VaultItemEntity
import com.bipsave.app.domain.vault.VaultAutoLockOptions
import com.bipsave.app.domain.vault.VaultItem
import com.bipsave.app.domain.vault.VaultMediaCategory
import com.bipsave.app.domain.vault.VaultPasswordPolicy
import com.bipsave.app.domain.vault.VaultRateLimiter
import com.bipsave.app.domain.vault.VaultTrashPolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Arrays
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface VaultAuthState {
  data object Loading : VaultAuthState

  data object NotSetUp : VaultAuthState

  data class Locked(
    val failedAttempts: Int,
    val lockoutUntilMillis: Long,
    val autoLockTimeoutSeconds: Int,
  ) : VaultAuthState

  data class Unlocked(
    val autoLockTimeoutSeconds: Int,
  ) : VaultAuthState
}

sealed interface VaultUnlockResult {
  data object Success : VaultUnlockResult

  data class WrongPassword(
    val failedAttempts: Int,
    val lockoutUntilMillis: Long,
  ) : VaultUnlockResult

  data class LockedOut(
    val lockoutUntilMillis: Long,
  ) : VaultUnlockResult

  data class Error(val message: String) : VaultUnlockResult
}

sealed interface VaultOperationResult<out T> {
  data class Success<out T>(val value: T) : VaultOperationResult<T>

  data class Failure(val reason: String) : VaultOperationResult<Nothing>
}

data class VaultImportItemOutcome(
  val sourceUri: Uri,
  val displayName: String,
  val item: VaultItem?,
  val errorMessage: String? = null,
)

/**
 * Coordinates encrypted Vault storage, double-wrapped key hierarchy, persistent unlock rate
 * limiting, streaming SAF/PhotoPicker import & restore, trash lifecycle, and immediate RAM zeroization.
 *
 * Security invariants:
 * - Zero plaintext files, temp files, or cache files are ever created during import, preview, or playback.
 * - Room stores only opaque IDs, category enum, opaque `.enc` filenames, and AES-GCM encrypted metadata.
 * - All Vault files are confined inside `vaultDir` via canonical path checks.
 * - `lockNow()` immediately zeroizes the in-memory DEK session and clears decrypted item lists.
 */
class VaultRepository(
  private val vaultDao: VaultDao,
  private val cryptoEngine: VaultCryptoEngine,
  private val vaultDir: File,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
  private val sessionMutex = Mutex()
  @Volatile private var activeSession: VaultDekSession? = null

  private val _authState = MutableStateFlow<VaultAuthState>(VaultAuthState.Loading)
  val authState: StateFlow<VaultAuthState> = _authState.asStateFlow()

  private val _activeItems = MutableStateFlow<List<VaultItem>>(emptyList())
  val activeItems: StateFlow<List<VaultItem>> = _activeItems.asStateFlow()

  private val _trashedItems = MutableStateFlow<List<VaultItem>>(emptyList())
  val trashedItems: StateFlow<List<VaultItem>> = _trashedItems.asStateFlow()

  private val _lastPurgedCount = MutableStateFlow(0)
  val lastPurgedCount: StateFlow<Int> = _lastPurgedCount.asStateFlow()

  fun currentSession(): VaultDekSession? = activeSession

  fun currentTimeMillis(): Long = clockMillis()

  suspend fun refreshState() {
    sessionMutex.withLock {
      val config = withContext(ioDispatcher) { vaultDao.getConfig() }
      when {
        config == null -> {
          clearSessionLocked()
          _authState.value = VaultAuthState.NotSetUp
        }
        activeSession != null -> {
          _authState.value = VaultAuthState.Unlocked(config.autoLockTimeoutSeconds)
          reloadItemsLocked()
        }
        else -> {
          _authState.value =
            VaultAuthState.Locked(
              failedAttempts = config.failedAttempts,
              lockoutUntilMillis = config.lockoutUntilMillis,
              autoLockTimeoutSeconds = config.autoLockTimeoutSeconds,
            )
        }
      }
    }
  }

  suspend fun setupVault(password: CharArray, confirm: CharArray): VaultOperationResult<Unit> {
    val pwdStr = String(password)
    val confirmStr = String(confirm)
    if (!VaultPasswordPolicy.isAcceptableForSetup(pwdStr, confirmStr)) {
      Arrays.fill(password, '\u0000')
      Arrays.fill(confirm, '\u0000')
      return VaultOperationResult.Failure("Password must be at least ${VaultPasswordPolicy.MIN_LENGTH} characters and match.")
    }

    return sessionMutex.withLock {
      try {
        val existing = withContext(ioDispatcher) { vaultDao.getConfig() }
        if (existing != null) {
          return@withLock VaultOperationResult.Failure("Vault is already configured.")
        }
        val (envelope, session) = withContext(ioDispatcher) { cryptoEngine.createNewVault(password) }
        val now = clockMillis()
        val config =
          VaultConfigEntity(
            id = 1,
            kdfSaltBase64 = envelope.kdfSaltBase64,
            kdfIterations = envelope.kdfIterations,
            deviceWrappedDekBase64 = envelope.deviceWrappedDekBase64,
            deviceWrapIvBase64 = envelope.deviceWrapIvBase64,
            failedAttempts = 0,
            lockoutUntilMillis = 0L,
            autoLockTimeoutSeconds = VaultAutoLockOptions.DEFAULT_SECONDS,
            createdAt = now,
            updatedAt = now,
          )
        withContext(ioDispatcher) {
          ensureVaultDir()
          vaultDao.upsertConfig(config)
        }
        clearSessionLocked()
        activeSession = session
        _authState.value = VaultAuthState.Unlocked(config.autoLockTimeoutSeconds)
        reloadItemsLocked()
        VaultOperationResult.Success(Unit)
      } catch (e: Throwable) {
        VaultOperationResult.Failure("Could not initialize vault encryption.")
      } finally {
        Arrays.fill(password, '\u0000')
        Arrays.fill(confirm, '\u0000')
      }
    }
  }

  suspend fun unlockVault(password: CharArray): VaultUnlockResult =
    sessionMutex.withLock {
      try {
        val config = withContext(ioDispatcher) { vaultDao.getConfig() }
          ?: return@withLock VaultUnlockResult.Error("Vault is not set up.")
        val now = clockMillis()
        if (VaultRateLimiter.remainingLockoutMillis(config.lockoutUntilMillis, now) > 0L) {
          _authState.value =
            VaultAuthState.Locked(
              failedAttempts = config.failedAttempts,
              lockoutUntilMillis = config.lockoutUntilMillis,
              autoLockTimeoutSeconds = config.autoLockTimeoutSeconds,
            )
          return@withLock VaultUnlockResult.LockedOut(config.lockoutUntilMillis)
        }

        val envelope =
          VaultKeyEnvelope(
            kdfSaltBase64 = config.kdfSaltBase64,
            kdfIterations = config.kdfIterations,
            deviceWrappedDekBase64 = config.deviceWrappedDekBase64,
            deviceWrapIvBase64 = config.deviceWrapIvBase64,
          )

        val session =
          try {
            withContext(ioDispatcher) { cryptoEngine.unlockVault(password, envelope) }
          } catch (e: GeneralSecurityException) {
            val attempts = config.failedAttempts + 1
            val lockoutMs = VaultRateLimiter.lockoutDurationMillisForAttempts(attempts)
            val lockoutUntil = if (lockoutMs > 0L) now + lockoutMs else 0L
            withContext(ioDispatcher) {
              vaultDao.updateFailedAttempts(attempts, lockoutUntil, now)
            }
            _authState.value =
              VaultAuthState.Locked(
                failedAttempts = attempts,
                lockoutUntilMillis = lockoutUntil,
                autoLockTimeoutSeconds = config.autoLockTimeoutSeconds,
              )
            return@withLock VaultUnlockResult.WrongPassword(attempts, lockoutUntil)
          }

        withContext(ioDispatcher) {
          if (config.failedAttempts != 0 || config.lockoutUntilMillis != 0L) {
            vaultDao.updateFailedAttempts(0, 0L, now)
          }
        }
        clearSessionLocked()
        activeSession = session
        _authState.value = VaultAuthState.Unlocked(config.autoLockTimeoutSeconds)
        reloadItemsLocked()
        VaultUnlockResult.Success
      } catch (e: Throwable) {
        VaultUnlockResult.Error("Unable to unlock vault.")
      } finally {
        Arrays.fill(password, '\u0000')
      }
    }

  suspend fun changePassword(
    currentPassword: CharArray,
    newPassword: CharArray,
    confirmNewPassword: CharArray,
  ): VaultOperationResult<Unit> {
    val newStr = String(newPassword)
    val confirmStr = String(confirmNewPassword)
    if (!VaultPasswordPolicy.isAcceptableForSetup(newStr, confirmStr)) {
      Arrays.fill(currentPassword, '\u0000')
      Arrays.fill(newPassword, '\u0000')
      Arrays.fill(confirmNewPassword, '\u0000')
      return VaultOperationResult.Failure("New password must be at least ${VaultPasswordPolicy.MIN_LENGTH} characters and match.")
    }

    return sessionMutex.withLock {
      try {
        val config = withContext(ioDispatcher) { vaultDao.getConfig() }
          ?: return@withLock VaultOperationResult.Failure("Vault is not set up.")
        val envelope =
          VaultKeyEnvelope(
            kdfSaltBase64 = config.kdfSaltBase64,
            kdfIterations = config.kdfIterations,
            deviceWrappedDekBase64 = config.deviceWrappedDekBase64,
            deviceWrapIvBase64 = config.deviceWrapIvBase64,
          )
        val verifiedSession =
          try {
            withContext(ioDispatcher) { cryptoEngine.unlockVault(currentPassword, envelope) }
          } catch (e: GeneralSecurityException) {
            return@withLock VaultOperationResult.Failure("Current password is incorrect.")
          }
        val newEnvelope =
          try {
            withContext(ioDispatcher) { cryptoEngine.changePassword(verifiedSession, newPassword) }
          } finally {
            verifiedSession.zeroize()
          }
        val now = clockMillis()
        val updated =
          config.copy(
            kdfSaltBase64 = newEnvelope.kdfSaltBase64,
            kdfIterations = newEnvelope.kdfIterations,
            deviceWrappedDekBase64 = newEnvelope.deviceWrappedDekBase64,
            deviceWrapIvBase64 = newEnvelope.deviceWrapIvBase64,
            failedAttempts = 0,
            lockoutUntilMillis = 0L,
            updatedAt = now,
          )
        withContext(ioDispatcher) { vaultDao.upsertConfig(updated) }
        VaultOperationResult.Success(Unit)
      } catch (e: Throwable) {
        VaultOperationResult.Failure("Could not update vault password.")
      } finally {
        Arrays.fill(currentPassword, '\u0000')
        Arrays.fill(newPassword, '\u0000')
        Arrays.fill(confirmNewPassword, '\u0000')
      }
    }
  }

  suspend fun updateAutoLockTimeout(timeoutSeconds: Int) {
    val safeSeconds =
      if (timeoutSeconds in VaultAutoLockOptions.supportedSeconds) {
        timeoutSeconds
      } else {
        VaultAutoLockOptions.DEFAULT_SECONDS
      }
    sessionMutex.withLock {
      val now = clockMillis()
      withContext(ioDispatcher) {
        vaultDao.updateAutoLockTimeout(safeSeconds, now)
      }
      val current = _authState.value
      if (current is VaultAuthState.Unlocked) {
        _authState.value = current.copy(autoLockTimeoutSeconds = safeSeconds)
      } else if (current is VaultAuthState.Locked) {
        _authState.value = current.copy(autoLockTimeoutSeconds = safeSeconds)
      }
    }
  }

  /**
   * Immediately zeroizes the in-memory DEK session and clears decrypted metadata from memory.
   * Safe to invoke synchronously from `MainActivity.onStop()` or inactivity timers.
   */
  fun lockNow() {
    val sessionToZero = activeSession
    activeSession = null
    sessionToZero?.zeroize()
    _activeItems.value = emptyList()
    _trashedItems.value = emptyList()
    val current = _authState.value
    if (current is VaultAuthState.Unlocked) {
      _authState.value =
        VaultAuthState.Locked(
          failedAttempts = 0,
          lockoutUntilMillis = 0L,
          autoLockTimeoutSeconds = current.autoLockTimeoutSeconds,
        )
    }
  }

  suspend fun importFromUri(
    contentResolver: ContentResolver,
    sourceUri: Uri,
  ): VaultImportItemOutcome {
    val displayName = withContext(ioDispatcher) { queryDisplayName(contentResolver, sourceUri) }
    val mimeType = withContext(ioDispatcher) {
      contentResolver.getType(sourceUri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
    }
    return sessionMutex.withLock {
      val session = activeSession
        ?: return@withLock VaultImportItemOutcome(sourceUri, displayName, null, "Vault is locked.")
      var targetFile: File? = null
      try {
        val itemId = UUID.randomUUID().toString()
        val encryptedFileName = "${UUID.randomUUID()}.enc"
        val destFile = resolveConfinedFile(encryptedFileName)
        targetFile = destFile
        val category = VaultMediaCategory.fromMimeType(mimeType, displayName)
        val title = displayName.substringBeforeLast('.').ifBlank { displayName }

        val plainSize =
          withContext(ioDispatcher) {
            ensureVaultDir()
            val input =
              contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Unable to open selected file")
            val written =
              input.use { src ->
                FileOutputStream(destFile).use { out ->
                  session.encryptStream(itemId, src, out)
                }
              }
            if (!destFile.exists() || destFile.length() <= 0L) {
              throw IOException("Encrypted output verification failed")
            }
            written
          }

        val encryptedMeta = session.encryptMetadata(itemId, title, displayName, mimeType)
        val now = clockMillis()
        val entity =
          VaultItemEntity(
            id = itemId,
            mediaCategory = category.storageKey,
            encryptedFileName = encryptedFileName,
            encryptedMetaBlob = encryptedMeta,
            sizeBytes = plainSize,
            createdAt = now,
            deletedAt = null,
          )
        withContext(ioDispatcher) {
          vaultDao.insertItem(entity)
        }
        val item =
          VaultItem(
            id = itemId,
            category = category,
            encryptedFileName = encryptedFileName,
            title = title,
            originalFileName = displayName,
            mimeType = mimeType,
            sizeBytes = plainSize,
            createdAt = now,
            deletedAt = null,
          )
        reloadItemsLocked()
        VaultImportItemOutcome(sourceUri, displayName, item)
      } catch (e: Throwable) {
        targetFile?.let { runCatching { it.delete() } }
        VaultImportItemOutcome(sourceUri, displayName, null, "Encryption failed.")
      }
    }
  }

  /**
   * Attempts to remove the original source document only after explicit user confirmation.
   * Never invoked automatically after import.
   */
  suspend fun tryDeleteOriginalSource(
    contentResolver: ContentResolver,
    sourceUri: Uri,
  ): Boolean =
    withContext(ioDispatcher) {
      runCatching {
        DocumentsContract.deleteDocument(contentResolver, sourceUri)
      }.getOrElse {
        runCatching { contentResolver.delete(sourceUri, null, null) > 0 }.getOrDefault(false)
      }
    }

  /**
   * Streams decrypted bytes directly to a user-selected SAF destination URI with zero temp files.
   */
  suspend fun restoreItemToUri(
    contentResolver: ContentResolver,
    item: VaultItem,
    destinationUri: Uri,
  ): VaultOperationResult<Long> =
    sessionMutex.withLock {
      val session = activeSession
        ?: return@withLock VaultOperationResult.Failure("Vault is locked.")
      try {
        val encFile = resolveConfinedFile(item.encryptedFileName)
        if (!encFile.exists()) {
          return@withLock VaultOperationResult.Failure("Encrypted vault file is missing.")
        }
        val restoredBytes =
          withContext(ioDispatcher) {
            val out =
              contentResolver.openOutputStream(destinationUri, "wt")
                ?: throw IOException("Unable to open restore destination")
            FileInputStream(encFile).use { encIn ->
              out.use { dst ->
                session.decryptStream(item.id, encIn, dst)
              }
            }
          }
        VaultOperationResult.Success(restoredBytes)
      } catch (e: Throwable) {
        VaultOperationResult.Failure("Restore failed.")
      }
    }

  suspend fun moveToTrash(itemId: String): VaultOperationResult<Unit> =
    sessionMutex.withLock {
      val now = clockMillis()
      withContext(ioDispatcher) {
        vaultDao.markDeleted(itemId, now)
      }
      reloadItemsLocked()
      VaultOperationResult.Success(Unit)
    }

  suspend fun restoreFromTrash(itemId: String): VaultOperationResult<Unit> =
    sessionMutex.withLock {
      withContext(ioDispatcher) {
        vaultDao.markDeleted(itemId, null)
      }
      reloadItemsLocked()
      VaultOperationResult.Success(Unit)
    }

  suspend fun deletePermanently(itemId: String): VaultOperationResult<Unit> =
    sessionMutex.withLock {
      withContext(ioDispatcher) {
        val entity = vaultDao.findItemById(itemId)
        if (entity != null) {
          runCatching { resolveConfinedFile(entity.encryptedFileName).delete() }
          vaultDao.deleteItemById(itemId)
        }
      }
      reloadItemsLocked()
      VaultOperationResult.Success(Unit)
    }

  /**
   * Purges expired Trash items older than 30 days. Safe to run even while the Vault is locked
   * because it inspects only `deletedAt` and opaque `.enc` filenames (no DEK required).
   */
  suspend fun purgeExpiredTrash(nowMillis: Long = clockMillis()): Int =
    sessionMutex.withLock {
      val cutoff = VaultTrashPolicy.cutoffMillis(nowMillis)
      val expired = withContext(ioDispatcher) { vaultDao.findExpiredTrash(cutoff) }
      var purged = 0
      withContext(ioDispatcher) {
        expired.forEach { entity ->
          runCatching { resolveConfinedFile(entity.encryptedFileName).delete() }
          vaultDao.deleteItemById(entity.id)
          purged++
        }
      }
      if (purged > 0) {
        _lastPurgedCount.value = purged
        if (activeSession != null) {
          reloadItemsLocked()
        }
      }
      purged
    }

  /**
   * Decrypts an encrypted image directly into memory so no temp/cache plaintext file is created.
   * Caller MUST zeroize the returned byte array immediately after Bitmap decoding.
   */
  suspend fun readDecryptedBytesInMemory(
    item: VaultItem,
    maxBytes: Int = MAX_IN_MEMORY_IMAGE_BYTES,
  ): VaultOperationResult<ByteArray> =
    sessionMutex.withLock {
      val session = activeSession
        ?: return@withLock VaultOperationResult.Failure("Vault is locked.")
      if (item.sizeBytes > maxBytes.toLong()) {
        return@withLock VaultOperationResult.Failure("Image is too large for safe in-memory preview.")
      }
      try {
        val encFile = resolveConfinedFile(item.encryptedFileName)
        if (!encFile.exists()) {
          return@withLock VaultOperationResult.Failure("Encrypted file is missing.")
        }
        val bytes =
          withContext(ioDispatcher) {
            val baos = ByteArrayOutputStream(item.sizeBytes.toInt().coerceAtLeast(1024))
            FileInputStream(encFile).use { encIn ->
              session.decryptStream(item.id, encIn, baos)
            }
            baos.toByteArray()
          }
        VaultOperationResult.Success(bytes)
      } catch (e: Throwable) {
        VaultOperationResult.Failure("Could not decrypt preview.")
      }
    }

  @Throws(IOException::class)
  fun encryptedFileFor(item: VaultItem): File = resolveConfinedFile(item.encryptedFileName)

  @Throws(IOException::class)
  private fun resolveConfinedFile(fileName: String): File {
    if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
      throw IOException("Invalid encrypted vault filename")
    }
    ensureVaultDir()
    val candidate = File(vaultDir, fileName)
    val baseCanonical = vaultDir.canonicalPath
    val targetCanonical = candidate.canonicalPath
    if (!targetCanonical.startsWith(baseCanonical + File.separator)) {
      throw IOException("Vault path escape rejected")
    }
    return candidate
  }

  private fun ensureVaultDir() {
    if (!vaultDir.exists()) {
      vaultDir.mkdirs()
    }
  }

  private fun clearSessionLocked() {
    val old = activeSession
    activeSession = null
    old?.zeroize()
    _activeItems.value = emptyList()
    _trashedItems.value = emptyList()
  }

  private suspend fun reloadItemsLocked() {
    val session = activeSession ?: run {
      _activeItems.value = emptyList()
      _trashedItems.value = emptyList()
      return
    }
    val (activeEntities, trashedEntities) =
      withContext(ioDispatcher) {
        val active = vaultDao.getActiveItemsSnapshot()
        val trashed = vaultDao.getTrashedItemsSnapshot()
        active to trashed
      }
    _activeItems.value = activeEntities.mapNotNull { decryptEntity(session, it) }
    _trashedItems.value = trashedEntities.mapNotNull { decryptEntity(session, it) }
  }

  private fun decryptEntity(session: VaultDekSession, entity: VaultItemEntity): VaultItem? =
    runCatching {
      val (title, originalFileName, mimeType) =
        session.decryptMetadata(entity.id, entity.encryptedMetaBlob)
      VaultItem(
        id = entity.id,
        category = VaultMediaCategory.fromStorageKey(entity.mediaCategory),
        encryptedFileName = entity.encryptedFileName,
        title = title,
        originalFileName = originalFileName,
        mimeType = mimeType,
        sizeBytes = entity.sizeBytes,
        createdAt = entity.createdAt,
        deletedAt = entity.deletedAt,
      )
    }.getOrNull()

  private fun queryDisplayName(contentResolver: ContentResolver, uri: Uri): String {
    runCatching {
      contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) {
            val value = cursor.getString(index)
            if (!value.isNullOrBlank()) return value
          }
        }
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "vault_item"
  }

  companion object {
    const val MAX_IN_MEMORY_IMAGE_BYTES = 24 * 1024 * 1024 // 24 MiB safety ceiling for in-memory Bitmap decode
  }
}
