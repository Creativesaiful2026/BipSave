package com.bipsave.app.ui.vault

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.domain.vault.VaultItem
import com.bipsave.app.domain.vault.VaultMediaCategory
import com.bipsave.app.domain.vault.VaultRateLimiter
import com.bipsave.app.vault.VaultAuthState
import com.bipsave.app.vault.VaultOperationResult
import com.bipsave.app.vault.VaultRepository
import com.bipsave.app.vault.VaultUnlockResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultTab {
  ALL,
  TRASH,
}

data class PendingSourceDeletionPrompt(
  val items: List<Pair<Uri, String>>,
)

data class PendingRestoreDeletePrompt(
  val item: VaultItem,
  val restoredBytes: Long,
)

data class VaultUiFeedback(
  val message: String,
  val isError: Boolean = false,
)

data class VaultScreenState(
  val authState: VaultAuthState = VaultAuthState.Loading,
  val activeTab: VaultTab = VaultTab.ALL,
  val selectedCategory: VaultMediaCategory? = null,
  val searchQuery: String = "",
  val visibleItems: List<VaultItem> = emptyList(),
  val trashCount: Int = 0,
  val isBusy: Boolean = false,
  val lockoutSecondsRemaining: Int = 0,
  val authErrorMessage: String? = null,
  val pendingSourceDeletion: PendingSourceDeletionPrompt? = null,
  val pendingRestoreDeletePrompt: PendingRestoreDeletePrompt? = null,
  val previewItem: VaultItem? = null,
)

/**
 * ViewModel for the encrypted BipSave Vault screen.
 * Keeps decrypted item filtering strictly in memory, enforces inactivity auto-lock and
 * rate-limit countdowns, and clears UI secrets immediately whenever locked.
 */
class VaultViewModel(
  private val repository: VaultRepository,
) : ViewModel() {

  private val activeTab = MutableStateFlow(VaultTab.ALL)
  private val selectedCategory = MutableStateFlow<VaultMediaCategory?>(null)
  private val searchQuery = MutableStateFlow("")
  private val isBusy = MutableStateFlow(false)
  private val lockoutSecondsRemaining = MutableStateFlow(0)
  private val authErrorMessage = MutableStateFlow<String?>(null)
  private val pendingSourceDeletion = MutableStateFlow<PendingSourceDeletionPrompt?>(null)
  private val pendingRestoreDeletePrompt = MutableStateFlow<PendingRestoreDeletePrompt?>(null)
  private val previewItem = MutableStateFlow<VaultItem?>(null)

  private val _feedback = MutableSharedFlow<VaultUiFeedback>(extraBufferCapacity = 4)
  val feedback: SharedFlow<VaultUiFeedback> = _feedback.asSharedFlow()

  private var lockoutTickerJob: Job? = null
  private var inactivityJob: Job? = null

  private val filterTriple =
    combine(activeTab, selectedCategory, searchQuery) { tab, category, query ->
      Triple(tab, category, query)
    }

  private val controlState =
    combine(
      isBusy,
      lockoutSecondsRemaining,
      authErrorMessage,
      pendingSourceDeletion,
      pendingRestoreDeletePrompt,
    ) { busy, lockoutSecs, err, delSrc, restorePrompt ->
      ControlSnapshot(busy, lockoutSecs, err, delSrc, restorePrompt)
    }

  val uiState: StateFlow<VaultScreenState> =
    combine(
      repository.authState,
      repository.activeItems,
      repository.trashedItems,
      filterTriple,
      controlState,
      previewItem,
    ) { args ->
      @Suppress("UNCHECKED_CAST")
      val auth = args[0] as VaultAuthState
      @Suppress("UNCHECKED_CAST")
      val active = args[1] as List<VaultItem>
      @Suppress("UNCHECKED_CAST")
      val trashed = args[2] as List<VaultItem>
      @Suppress("UNCHECKED_CAST")
      val (tab, category, query) = args[3] as Triple<VaultTab, VaultMediaCategory?, String>
      val controls = args[4] as ControlSnapshot
      val preview = args[5] as VaultItem?

      val pool = if (tab == VaultTab.ALL) active else trashed
      val trimmedQuery = query.trim().lowercase()
      val filtered =
        pool.filter { item ->
          val categoryMatch = tab == VaultTab.TRASH || category == null || item.category == category
          val queryMatch =
            trimmedQuery.isEmpty() ||
              item.title.lowercase().contains(trimmedQuery) ||
              item.originalFileName.lowercase().contains(trimmedQuery)
          categoryMatch && queryMatch
        }

      VaultScreenState(
        authState = auth,
        activeTab = tab,
        selectedCategory = category,
        searchQuery = query,
        visibleItems = filtered,
        trashCount = trashed.size,
        isBusy = controls.isBusy,
        lockoutSecondsRemaining = controls.lockoutSecondsRemaining,
        authErrorMessage = controls.authErrorMessage,
        pendingSourceDeletion = if (auth is VaultAuthState.Unlocked) controls.pendingSourceDeletion else null,
        pendingRestoreDeletePrompt =
          if (auth is VaultAuthState.Unlocked) controls.pendingRestoreDeletePrompt else null,
        previewItem = if (auth is VaultAuthState.Unlocked) preview else null,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = VaultScreenState(),
    )

  init {
    viewModelScope.launch {
      repository.purgeExpiredTrash()
      repository.refreshState()
      val state = repository.authState.value
      if (state is VaultAuthState.Locked) {
        syncLockoutTicker(state.lockoutUntilMillis)
      }
    }
    viewModelScope.launch {
      repository.authState.collect { auth ->
        if (auth is VaultAuthState.Locked) {
          cancelInactivityTimer()
          previewItem.value = null
          pendingSourceDeletion.value = null
          pendingRestoreDeletePrompt.value = null
          searchQuery.value = ""
          syncLockoutTicker(auth.lockoutUntilMillis)
        } else if (auth is VaultAuthState.Unlocked) {
          lockoutTickerJob?.cancel()
          lockoutSecondsRemaining.value = 0
          restartInactivityTimer(auth.autoLockTimeoutSeconds)
        } else {
          cancelInactivityTimer()
          lockoutTickerJob?.cancel()
          lockoutSecondsRemaining.value = 0
        }
      }
    }
  }

  fun onUserInteraction() {
    val auth = repository.authState.value
    if (auth is VaultAuthState.Unlocked) {
      restartInactivityTimer(auth.autoLockTimeoutSeconds)
    }
  }

  fun setTab(tab: VaultTab) {
    activeTab.value = tab
    onUserInteraction()
  }

  fun setCategory(category: VaultMediaCategory?) {
    selectedCategory.value = category
    onUserInteraction()
  }

  fun onSearchQueryChanged(query: String) {
    searchQuery.value = query
    onUserInteraction()
  }

  fun clearAuthError() {
    authErrorMessage.value = null
  }

  fun setupVault(password: String, confirm: String) {
    if (isBusy.value) return
    viewModelScope.launch {
      isBusy.value = true
      authErrorMessage.value = null
      val result = repository.setupVault(password.toCharArray(), confirm.toCharArray())
      isBusy.value = false
      when (result) {
        is VaultOperationResult.Success -> {
          activeTab.value = VaultTab.ALL
        }
        is VaultOperationResult.Failure -> {
          authErrorMessage.value = result.reason
        }
      }
    }
  }

  fun unlockVault(password: String) {
    if (isBusy.value) return
    viewModelScope.launch {
      isBusy.value = true
      authErrorMessage.value = null
      val result = repository.unlockVault(password.toCharArray())
      isBusy.value = false
      when (result) {
        VaultUnlockResult.Success -> {
          activeTab.value = VaultTab.ALL
        }
        is VaultUnlockResult.WrongPassword -> {
          if (result.lockoutUntilMillis > repository.currentTimeMillis()) {
            syncLockoutTicker(result.lockoutUntilMillis)
          }
          authErrorMessage.value = "WRONG_PASSWORD"
        }
        is VaultUnlockResult.LockedOut -> {
          syncLockoutTicker(result.lockoutUntilMillis)
          authErrorMessage.value = "LOCKED_OUT"
        }
        is VaultUnlockResult.Error -> {
          authErrorMessage.value = result.message
        }
      }
    }
  }

  fun lockNow() {
    cancelInactivityTimer()
    previewItem.value = null
    pendingSourceDeletion.value = null
    pendingRestoreDeletePrompt.value = null
    searchQuery.value = ""
    authErrorMessage.value = null
    repository.lockNow()
  }

  fun changePassword(
    currentPassword: String,
    newPassword: String,
    confirmPassword: String,
    onDone: (Boolean, String?) -> Unit,
  ) {
    if (isBusy.value) return
    onUserInteraction()
    viewModelScope.launch {
      isBusy.value = true
      val result =
        repository.changePassword(
          currentPassword = currentPassword.toCharArray(),
          newPassword = newPassword.toCharArray(),
          confirmNewPassword = confirmPassword.toCharArray(),
        )
      isBusy.value = false
      when (result) {
        is VaultOperationResult.Success -> onDone(true, null)
        is VaultOperationResult.Failure -> onDone(false, result.reason)
      }
    }
  }

  fun updateAutoLockTimeout(seconds: Int) {
    onUserInteraction()
    viewModelScope.launch {
      repository.updateAutoLockTimeout(seconds)
      restartInactivityTimer(seconds)
    }
  }

  fun importUris(contentResolver: ContentResolver, uris: List<Uri>) {
    if (uris.isEmpty() || isBusy.value) return
    onUserInteraction()
    viewModelScope.launch {
      isBusy.value = true
      var successCount = 0
      var failCount = 0
      val succeededSources = mutableListOf<Pair<Uri, String>>()
      for (uri in uris) {
        val outcome = repository.importFromUri(contentResolver, uri)
        if (outcome.item != null) {
          successCount++
          succeededSources.add(uri to outcome.displayName)
        } else {
          failCount++
        }
      }
      isBusy.value = false
      val summary =
        if (failCount == 0) {
          "Encrypted $successCount item(s)."
        } else {
          "Encrypted $successCount item(s), $failCount failed."
        }
      _feedback.tryEmit(VaultUiFeedback(summary, isError = successCount == 0 && failCount > 0))
      if (succeededSources.isNotEmpty()) {
        pendingSourceDeletion.value = PendingSourceDeletionPrompt(succeededSources)
      }
    }
  }

  fun dismissSourceDeletionPrompt() {
    pendingSourceDeletion.value = null
    onUserInteraction()
  }

  fun confirmDeleteOriginalSources(contentResolver: ContentResolver) {
    val prompt = pendingSourceDeletion.value ?: return
    pendingSourceDeletion.value = null
    onUserInteraction()
    viewModelScope.launch {
      isBusy.value = true
      var deletedCount = 0
      var keptCount = 0
      for ((uri, _) in prompt.items) {
        val deleted = repository.tryDeleteOriginalSource(contentResolver, uri)
        if (deleted) deletedCount++ else keptCount++
      }
      isBusy.value = false
      val msg =
        if (keptCount == 0) {
          "Deleted $deletedCount original file(s)."
        } else {
          "Deleted $deletedCount original(s); $keptCount could not be removed by Android (delete manually in Gallery/Files)."
        }
      _feedback.tryEmit(VaultUiFeedback(msg, isError = false))
    }
  }

  fun openPreview(item: VaultItem) {
    onUserInteraction()
    previewItem.value = item
  }

  fun closePreview() {
    previewItem.value = null
    onUserInteraction()
  }

  fun moveToTrash(item: VaultItem) {
    onUserInteraction()
    if (previewItem.value?.id == item.id) {
      previewItem.value = null
    }
    viewModelScope.launch {
      repository.moveToTrash(item.id)
      _feedback.tryEmit(VaultUiFeedback("Moved to Trash (auto-deleted after 30 days)."))
    }
  }

  fun restoreFromTrash(item: VaultItem) {
    onUserInteraction()
    viewModelScope.launch {
      repository.restoreFromTrash(item.id)
      _feedback.tryEmit(VaultUiFeedback("Restored to Vault."))
    }
  }

  fun deletePermanently(item: VaultItem) {
    onUserInteraction()
    if (previewItem.value?.id == item.id) {
      previewItem.value = null
    }
    viewModelScope.launch {
      repository.deletePermanently(item.id)
      _feedback.tryEmit(VaultUiFeedback("Permanently deleted."))
    }
  }

  fun restoreToSafDestination(
    contentResolver: ContentResolver,
    item: VaultItem,
    destinationUri: Uri,
  ) {
    onUserInteraction()
    viewModelScope.launch {
      isBusy.value = true
      val result = repository.restoreItemToUri(contentResolver, item, destinationUri)
      isBusy.value = false
      when (result) {
        is VaultOperationResult.Success -> {
          pendingRestoreDeletePrompt.value = PendingRestoreDeletePrompt(item, result.value)
        }
        is VaultOperationResult.Failure -> {
          _feedback.tryEmit(VaultUiFeedback(result.reason, isError = true))
        }
      }
    }
  }

  fun dismissRestoreDeletePrompt() {
    pendingRestoreDeletePrompt.value = null
    onUserInteraction()
  }

  fun confirmDeleteAfterRestore() {
    val prompt = pendingRestoreDeletePrompt.value ?: return
    pendingRestoreDeletePrompt.value = null
    deletePermanently(prompt.item)
  }

  fun repository(): VaultRepository = repository

  private fun syncLockoutTicker(lockoutUntilMillis: Long) {
    lockoutTickerJob?.cancel()
    val initialRem = VaultRateLimiter.remainingLockoutMillis(lockoutUntilMillis, repository.currentTimeMillis())
    if (initialRem <= 0L) {
      lockoutSecondsRemaining.value = 0
      return
    }
    lockoutTickerJob =
      viewModelScope.launch {
        while (true) {
          val remMs = VaultRateLimiter.remainingLockoutMillis(lockoutUntilMillis, repository.currentTimeMillis())
          if (remMs <= 0L) {
            lockoutSecondsRemaining.value = 0
            break
          }
          lockoutSecondsRemaining.value = ((remMs + 999L) / 1_000L).toInt()
          delay(250L)
        }
      }
  }

  private fun restartInactivityTimer(timeoutSeconds: Int) {
    inactivityJob?.cancel()
    inactivityJob =
      viewModelScope.launch {
        delay(timeoutSeconds.coerceAtLeast(15) * 1_000L)
        repository.lockNow()
      }
  }

  private fun cancelInactivityTimer() {
    inactivityJob?.cancel()
    inactivityJob = null
  }

  override fun onCleared() {
    cancelInactivityTimer()
    lockoutTickerJob?.cancel()
    repository.lockNow()
    super.onCleared()
  }

  private data class ControlSnapshot(
    val isBusy: Boolean,
    val lockoutSecondsRemaining: Int,
    val authErrorMessage: String?,
    val pendingSourceDeletion: PendingSourceDeletionPrompt?,
    val pendingRestoreDeletePrompt: PendingRestoreDeletePrompt?,
  )

  companion object {
    fun factory(repository: VaultRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = VaultViewModel(repository) as T
      }
  }
}
