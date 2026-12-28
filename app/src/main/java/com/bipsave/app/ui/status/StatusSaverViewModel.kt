package com.bipsave.app.ui.status

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.domain.repository.PreferencesRepository
import com.bipsave.app.domain.status.StatusAccessSource
import com.bipsave.app.domain.status.StatusDuplicatePolicy
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusSaveBatchSummary
import com.bipsave.app.domain.status.StatusSaveFailureReason
import com.bipsave.app.domain.status.StatusSaveOutcome
import com.bipsave.app.status.StatusSaverRepository
import com.bipsave.app.status.ValidatedSharedMedia
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StatusTab {
  IMAGES,
  VIDEOS,
}

data class StatusSaverUiState(
  val isLoading: Boolean = false,
  val hasPermission: Boolean = false,
  val permissionDeniedOnce: Boolean = false,
  val isLegacySaveMode: Boolean = false,
  val activeSources: Set<StatusAccessSource> = emptySet(),
  val selectedSafLabel: String? = null,
  val safError: Boolean = false,
  val selectedTab: StatusTab = StatusTab.IMAGES,
  val allItems: List<StatusMediaItem> = emptyList(),
  val savedKeys: Set<String> = emptySet(),
  val savingItemIds: Set<String> = emptySet(),
  val isSavingAll: Boolean = false,
  val newItemsBannerCount: Int = 0,
  val lastSaveOutcome: StatusSaveOutcome? = null,
  val lastBatchSummary: StatusSaveBatchSummary? = null,
  val viewerItems: List<StatusMediaItem> = emptyList(),
  val viewerInitialIndex: Int? = null,
  val whatsAppMissingNotice: Boolean = false,
) {
  val images: List<StatusMediaItem>
    get() = allItems.filter { it.mediaType == StatusMediaType.IMAGE }

  val videos: List<StatusMediaItem>
    get() = allItems.filter { it.mediaType == StatusMediaType.VIDEO }

  val currentTabItems: List<StatusMediaItem>
    get() = if (selectedTab == StatusTab.IMAGES) images else videos
}

/**
 * ViewModel for Status Saver (S-15 / S-16).
 * - Manages permitted MediaStore queries, persisted SAF folder selection, and ACTION_SEND imports.
 * - Registers ContentObserver ONLY while the screen is visible/started (unregistered on stop).
 * - Prevents duplicate concurrent saves and supports cancelling Save All cleanly.
 */
class StatusSaverViewModel(
  private val context: Context,
  val repository: StatusSaverRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val _uiState =
    MutableStateFlow(
      StatusSaverUiState(
        hasPermission = repository.hasMediaReadPermission(),
        isLegacySaveMode = repository.isLegacyStorageSaveMode(),
      ),
    )
  val uiState: StateFlow<StatusSaverUiState> = _uiState.asStateFlow()

  private var safTreeUriString: String? = null
  private val sharedImportedItems = mutableListOf<StatusMediaItem>()
  private var knownItemIds = emptySet<String>()
  private var saveAllJob: Job? = null
  private var observerRegistered = false
  private var observedSafUri: Uri? = null

  private val contentObserver =
    object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        refresh(isObserverTrigger = true)
      }
    }

  init {
    viewModelScope.launch {
      val prefs = preferencesRepository.preferences.first()
      safTreeUriString = prefs.statusSafTreeUri
      _uiState.update { it.copy(selectedSafLabel = prefs.statusSafTreeLabel) }
      refresh(isObserverTrigger = false)
    }
  }

  fun startObserving() {
    if (observerRegistered) return
    val resolver = context.contentResolver
    runCatching {
      resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, contentObserver)
      if (repository.isLegacyStorageSaveMode()) {
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, contentObserver)
      }
    }
    registerSafObserverIfNeeded()
    observerRegistered = true
  }

  fun stopObserving() {
    if (!observerRegistered) return
    runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
    observerRegistered = false
    observedSafUri = null
  }

  private fun registerSafObserverIfNeeded() {
    val raw = safTreeUriString ?: return
    val treeUri = runCatching { Uri.parse(raw) }.getOrNull() ?: return
    if (observedSafUri == treeUri) return
    runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
      context.contentResolver.registerContentObserver(childrenUri, true, contentObserver)
      observedSafUri = treeUri
    }
  }

  fun onPermissionResult(granted: Boolean) {
    _uiState.update {
      it.copy(
        hasPermission = granted,
        permissionDeniedOnce = !granted,
      )
    }
    refresh(isObserverTrigger = false)
  }

  fun onSafFolderSelected(treeUri: Uri, label: String?) {
    val persisted = repository.takePersistableReadPermission(treeUri)
    val uriString = treeUri.toString()
    val cleanLabel = label?.takeIf { it.isNotBlank() } ?: "Selected folder"
    safTreeUriString = uriString
    viewModelScope.launch {
      if (persisted) {
        preferencesRepository.setStatusSafTree(uriString, cleanLabel)
      }
      _uiState.update {
        it.copy(
          selectedSafLabel = cleanLabel,
          safError = false,
        )
      }
      if (observerRegistered) {
        registerSafObserverIfNeeded()
      }
      refresh(isObserverTrigger = false)
    }
  }

  fun clearSafFolder() {
    safTreeUriString?.let { raw ->
      runCatching { Uri.parse(raw) }.getOrNull()?.let { repository.releasePersistableReadPermission(it) }
    }
    safTreeUriString = null
    observedSafUri = null
    viewModelScope.launch {
      preferencesRepository.setStatusSafTree(null, null)
      _uiState.update {
        it.copy(
          selectedSafLabel = null,
          safError = false,
        )
      }
      refresh(isObserverTrigger = false)
    }
  }

  fun onSharedMediaReceived(validated: ValidatedSharedMedia) {
    viewModelScope.launch {
      val item = repository.inspectSharedMedia(validated) ?: return@launch
      sharedImportedItems.removeAll { it.uriString == item.uriString }
      sharedImportedItems.add(0, item)
      _uiState.update {
        it.copy(
          selectedTab = if (item.mediaType == StatusMediaType.IMAGE) StatusTab.IMAGES else StatusTab.VIDEOS,
        )
      }
      refresh(isObserverTrigger = false)
    }
  }

  fun selectTab(tab: StatusTab) {
    _uiState.update { it.copy(selectedTab = tab) }
  }

  fun refresh(isObserverTrigger: Boolean = false) {
    viewModelScope.launch {
      val permNow = repository.hasMediaReadPermission()
      if (!isObserverTrigger) {
        _uiState.update { it.copy(isLoading = true, hasPermission = permNow) }
      }
      val result =
        repository.scanAvailableStatuses(
          safTreeUriString = safTreeUriString,
          sharedItems = sharedImportedItems.toList(),
        )
      val newIds = result.items.map { it.uriString }.toSet()
      val addedCount =
        if (isObserverTrigger && knownItemIds.isNotEmpty()) {
          (newIds - knownItemIds).size
        } else {
          0
        }
      knownItemIds = newIds

      _uiState.update { state ->
        val autoTab =
          if (state.allItems.isEmpty() && result.items.isNotEmpty()) {
            val hasImages = result.items.any { it.mediaType == StatusMediaType.IMAGE }
            if (hasImages) StatusTab.IMAGES else StatusTab.VIDEOS
          } else {
            state.selectedTab
          }
        state.copy(
          isLoading = false,
          hasPermission = permNow,
          allItems = result.items,
          activeSources = result.activeSources,
          safError = result.safError,
          selectedTab = autoTab,
          newItemsBannerCount = if (addedCount > 0) addedCount else state.newItemsBannerCount,
        )
      }
    }
  }

  fun dismissNewItemsBanner() {
    _uiState.update { it.copy(newItemsBannerCount = 0) }
  }

  fun dismissFeedback() {
    _uiState.update {
      it.copy(
        lastSaveOutcome = null,
        lastBatchSummary = null,
        whatsAppMissingNotice = false,
      )
    }
  }

  fun openViewer(item: StatusMediaItem) {
    val tabItems =
      if (item.mediaType == StatusMediaType.IMAGE) _uiState.value.images else _uiState.value.videos
    val index = tabItems.indexOfFirst { it.uriString == item.uriString }.coerceAtLeast(0)
    _uiState.update {
      it.copy(
        viewerItems = tabItems,
        viewerInitialIndex = index,
      )
    }
  }

  fun closeViewer() {
    _uiState.update {
      it.copy(
        viewerItems = emptyList(),
        viewerInitialIndex = null,
      )
    }
  }

  fun saveItem(item: StatusMediaItem) {
    if (item.id in _uiState.value.savingItemIds) return
    _uiState.update {
      it.copy(
        savingItemIds = it.savingItemIds + item.id,
        lastSaveOutcome = null,
        lastBatchSummary = null,
      )
    }
    viewModelScope.launch {
      val outcome =
        repository.saveItem(
          item = item,
          alreadySavedKeys = _uiState.value.savedKeys,
          duplicatePolicy = StatusDuplicatePolicy.SKIP_DUPLICATE,
        )
      _uiState.update { state ->
        val updatedSaved =
          if (outcome is StatusSaveOutcome.Saved) {
            state.savedKeys + item.uriString
          } else {
            state.savedKeys
          }
        state.copy(
          savingItemIds = state.savingItemIds - item.id,
          savedKeys = updatedSaved,
          lastSaveOutcome = outcome,
        )
      }
    }
  }

  fun saveAllVisible() {
    if (_uiState.value.isSavingAll) return
    val targets = _uiState.value.currentTabItems
    if (targets.isEmpty()) return

    _uiState.update {
      it.copy(
        isSavingAll = true,
        lastSaveOutcome = null,
        lastBatchSummary = null,
      )
    }
    saveAllJob =
      viewModelScope.launch {
        var saved = 0
        var skipped = 0
        var failed = 0
        var firstError: StatusSaveFailureReason? = null
        var cancelled = false
        val savedKeysLocal = _uiState.value.savedKeys.toMutableSet()

        try {
          for (item in targets) {
            when (
              val outcome =
                repository.saveItem(
                  item = item,
                  alreadySavedKeys = savedKeysLocal,
                  duplicatePolicy = StatusDuplicatePolicy.SKIP_DUPLICATE,
                )
            ) {
              is StatusSaveOutcome.Saved -> {
                saved++
                savedKeysLocal.add(item.uriString)
              }
              is StatusSaveOutcome.SkippedDuplicate -> skipped++
              is StatusSaveOutcome.Failed -> {
                failed++
                if (firstError == null) firstError = outcome.reason
              }
            }
          }
        } catch (_: kotlinx.coroutines.CancellationException) {
          cancelled = true
        } finally {
          _uiState.update {
            it.copy(
              isSavingAll = false,
              savedKeys = savedKeysLocal,
              lastBatchSummary =
                StatusSaveBatchSummary(
                  savedCount = saved,
                  skippedCount = skipped,
                  failedCount = failed,
                  cancelled = cancelled,
                  firstFailure = firstError,
                ),
            )
          }
        }
      }
  }

  fun cancelSaveAll() {
    saveAllJob?.cancel()
    saveAllJob = null
  }

  fun onOpenWhatsAppMissing() {
    _uiState.update { it.copy(whatsAppMissingNotice = true) }
  }

  override fun onCleared() {
    stopObserving()
    saveAllJob?.cancel()
    super.onCleared()
  }

  companion object {
    fun factory(
      context: Context,
      repository: StatusSaverRepository,
      preferencesRepository: PreferencesRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          StatusSaverViewModel(context.applicationContext, repository, preferencesRepository) as T
      }
  }
}
