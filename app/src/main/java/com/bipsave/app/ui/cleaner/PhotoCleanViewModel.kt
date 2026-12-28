package com.bipsave.app.ui.cleaner

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.cleaner.PhotoCleanRepository
import com.bipsave.app.domain.cleaner.DuplicateGroup
import com.bipsave.app.domain.cleaner.PhotoCleanPolicy
import com.bipsave.app.domain.cleaner.PhotoCleanTab
import com.bipsave.app.domain.cleaner.PhotoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotoCleanUiState(
  val isScanning: Boolean = false,
  val scanProgressDone: Int = 0,
  val scanProgressTotal: Int = 0,
  val hasScanned: Boolean = false,
  val usedPhotoPickerMode: Boolean = false,
  val activeTab: PhotoCleanTab = PhotoCleanTab.EXACT_DUPLICATES,
  val totalScanned: Int = 0,
  val unreadableCount: Int = 0,
  val duplicateGroups: List<DuplicateGroup> = emptyList(),
  val screenshots: List<PhotoItem> = emptyList(),
  val largePhotos: List<PhotoItem> = emptyList(),
  val selectedIds: Set<Long> = emptySet(),
  val pagesShown: Int = 1,
  val guardWarningMessage: String? = null,
  val statusMessage: String? = null,
) {
  val allKnownItems: List<PhotoItem>
    get() =
      (duplicateGroups.flatMap { it.items } + screenshots + largePhotos)
        .distinctBy { it.id }

  val selectedItems: List<PhotoItem>
    get() = allKnownItems.filter { it.id in selectedIds }

  val selectedBytes: Long
    get() = selectedItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
}

class PhotoCleanViewModel(
  private val repository: PhotoCleanRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PhotoCleanUiState())
  val uiState: StateFlow<PhotoCleanUiState> = _uiState.asStateFlow()

  private var pendingSystemDeleteItems: List<PhotoItem> = emptyList()

  fun scanMediaStore() {
    if (_uiState.value.isScanning) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isScanning = true,
          scanProgressDone = 0,
          scanProgressTotal = 0,
          guardWarningMessage = null,
          statusMessage = null,
        )
      }
      val result =
        repository.scanMediaStore { done, total ->
          _uiState.update { it.copy(scanProgressDone = done, scanProgressTotal = total) }
        }
      applyScanResult(result)
    }
  }

  fun inspectPickedPhotos(uris: List<Uri>) {
    if (uris.isEmpty() || _uiState.value.isScanning) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isScanning = true,
          scanProgressDone = 0,
          scanProgressTotal = 0,
          guardWarningMessage = null,
          statusMessage = null,
        )
      }
      val result =
        repository.inspectPickedUris(uris) { done, total ->
          _uiState.update { it.copy(scanProgressDone = done, scanProgressTotal = total) }
        }
      applyScanResult(result)
    }
  }

  fun setTab(tab: PhotoCleanTab) {
    _uiState.update { it.copy(activeTab = tab, pagesShown = 1, guardWarningMessage = null) }
  }

  fun loadMore() {
    _uiState.update { it.copy(pagesShown = it.pagesShown + 1) }
  }

  fun toggleItemSelection(itemId: Long) {
    _uiState.update { state ->
      val (next, blocked) =
        PhotoCleanPolicy.toggleSelectionWithDuplicateGuard(
          currentSelection = state.selectedIds,
          itemId = itemId,
          groups = state.duplicateGroups,
        )
      state.copy(
        selectedIds = next,
        guardWarningMessage =
          if (blocked) {
            "KEEP_ONE_REQUIRED"
          } else {
            null
          },
      )
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(guardWarningMessage = null, statusMessage = null) }
  }

  fun prepareSystemDeleteRequest(): IntentSender? {
    val selected = _uiState.value.selectedItems
    if (selected.isEmpty()) return null
    val sender = repository.buildSystemDeleteRequest(selected)
    if (sender != null) {
      pendingSystemDeleteItems = selected
    }
    return sender
  }

  fun onSystemDeleteCompleted(approved: Boolean) {
    val pending = pendingSystemDeleteItems
    pendingSystemDeleteItems = emptyList()
    if (!approved) {
      _uiState.update { it.copy(statusMessage = "DELETE_CANCELLED") }
      return
    }
    val removedIds = pending.map { it.id }.toSet()
    val freed = pending.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    removeDeletedIds(removedIds, pending.size, 0, freed)
  }

  fun deleteSelectedLegacy() {
    val selected = _uiState.value.selectedItems
    if (selected.isEmpty()) return
    viewModelScope.launch {
      val result = repository.deleteLegacyItems(selected)
      removeDeletedIds(
        deletedIds = result.deletedIds,
        deletedCount = result.deletedCount,
        failedCount = result.failedCount,
        freedBytes = result.freedBytes,
      )
    }
  }

  private fun removeDeletedIds(
    deletedIds: Set<Long>,
    deletedCount: Int,
    failedCount: Int,
    freedBytes: Long,
  ) {
    _uiState.update { state ->
      val nextGroups =
        state.duplicateGroups
          .map { g -> g.copy(items = g.items.filterNot { it.id in deletedIds }) }
          .filter { it.items.size >= 2 }
      state.copy(
        duplicateGroups = nextGroups,
        screenshots = state.screenshots.filterNot { it.id in deletedIds },
        largePhotos = state.largePhotos.filterNot { it.id in deletedIds },
        selectedIds = state.selectedIds - deletedIds,
        statusMessage = "RESULT:$deletedCount:$failedCount:$freedBytes",
      )
    }
  }

  private fun applyScanResult(result: PhotoCleanRepository.PhotoScanResult) {
    val defaultSelection = PhotoCleanPolicy.defaultDuplicateSelection(result.duplicateGroups)
    _uiState.update {
      it.copy(
        isScanning = false,
        hasScanned = true,
        usedPhotoPickerMode = result.usedPhotoPickerMode,
        totalScanned = result.totalScanned,
        unreadableCount = result.unreadableCount,
        duplicateGroups = result.duplicateGroups,
        screenshots = result.screenshots,
        largePhotos = result.largePhotos,
        selectedIds = defaultSelection,
        pagesShown = 1,
      )
    }
  }

  companion object {
    fun factory(repository: PhotoCleanRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          PhotoCleanViewModel(repository) as T
      }
  }
}
