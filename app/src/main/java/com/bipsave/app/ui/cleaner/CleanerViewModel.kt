package com.bipsave.app.ui.cleaner

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.cleaner.CleanerRepository
import com.bipsave.app.domain.cleaner.CleanerCategorySummary
import com.bipsave.app.domain.cleaner.CleanerCategoryType
import com.bipsave.app.domain.cleaner.CleanerDeletionResult
import com.bipsave.app.domain.cleaner.CleanerPolicy
import com.bipsave.app.domain.repository.DownloadTaskRepository
import com.bipsave.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CleanerUiState(
  val isScanning: Boolean = false,
  val isCleaning: Boolean = false,
  val hasScanned: Boolean = false,
  val categories: List<CleanerCategorySummary> = emptyList(),
  val selectedSafTreeUri: String? = null,
  val selectedSafTreeLabel: String? = null,
  val safErrorMessage: String? = null,
  val lastDeletionResult: CleanerDeletionResult? = null,
  val lastCleanedAtMillis: Long = 0L,
  val lastCleanedFreedBytes: Long = 0L,
) {
  val selectedBytes: Long get() = CleanerPolicy.totalSelectedBytes(categories)
  val totalFoundBytes: Long get() = categories.sumOf { it.totalBytes }
  val selectedItemCount: Int get() = categories.filter { it.isSelected }.sumOf { it.itemCount }
}

class CleanerViewModel(
  private val cleanerRepository: CleanerRepository,
  private val downloadTaskRepository: DownloadTaskRepository,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CleanerUiState())
  val uiState: StateFlow<CleanerUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      preferencesRepository.preferences.collect { prefs ->
        _uiState.update {
          it.copy(
            lastCleanedAtMillis = prefs.lastCleanedAtMillis,
            lastCleanedFreedBytes = prefs.lastCleanedFreedBytes,
          )
        }
      }
    }
  }

  fun scan() {
    if (_uiState.value.isScanning || _uiState.value.isCleaning) return
    val safUri = _uiState.value.selectedSafTreeUri?.let { Uri.parse(it) }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isScanning = true,
          safErrorMessage = null,
          lastDeletionResult = null,
        )
      }
      val output =
        cleanerRepository.scan(
          tasks = downloadTaskRepository.tasks.value,
          safTreeUri = safUri,
        )
      _uiState.update {
        it.copy(
          isScanning = false,
          hasScanned = true,
          categories = output.categories,
          safErrorMessage = output.safErrorMessage,
        )
      }
    }
  }

  fun onSafTreeSelected(uri: Uri, label: String?) {
    cleanerRepository.takePersistableReadWriteIfPossible(uri)
    _uiState.update {
      it.copy(
        selectedSafTreeUri = uri.toString(),
        selectedSafTreeLabel = label?.takeIf { s -> s.isNotBlank() } ?: uri.lastPathSegment,
        safErrorMessage = null,
      )
    }
    scan()
  }

  fun clearSafTree() {
    _uiState.update {
      it.copy(
        selectedSafTreeUri = null,
        selectedSafTreeLabel = null,
        safErrorMessage = null,
        categories = it.categories.filterNot { cat -> cat.type == CleanerCategoryType.SAF_TREE },
      )
    }
  }

  fun toggleCategory(type: CleanerCategoryType) {
    _uiState.update { state ->
      state.copy(
        categories =
          state.categories.map { cat ->
            if (cat.type == type) cat.copy(isSelected = !cat.isSelected) else cat
          },
      )
    }
  }

  fun cleanSelected() {
    val state = _uiState.value
    if (state.isCleaning || state.isScanning) return
    val toDelete = state.categories.filter { it.isSelected }.flatMap { it.entries }
    if (toDelete.isEmpty()) return

    viewModelScope.launch {
      _uiState.update { it.copy(isCleaning = true) }
      val result = cleanerRepository.deleteEntries(toDelete)
      if (result.measuredFreedBytes > 0L || result.deletedCount > 0) {
        preferencesRepository.recordCleanerRun(
          cleanedAtMillis = System.currentTimeMillis(),
          freedBytes = result.measuredFreedBytes,
        )
      }
      val safUri = _uiState.value.selectedSafTreeUri?.let { Uri.parse(it) }
      val refreshed =
        cleanerRepository.scan(
          tasks = downloadTaskRepository.tasks.value,
          safTreeUri = safUri,
        )
      _uiState.update {
        it.copy(
          isCleaning = false,
          hasScanned = true,
          categories = refreshed.categories,
          safErrorMessage = refreshed.safErrorMessage,
          lastDeletionResult = result,
        )
      }
    }
  }

  companion object {
    fun factory(
      cleanerRepository: CleanerRepository,
      downloadTaskRepository: DownloadTaskRepository,
      preferencesRepository: PreferencesRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          CleanerViewModel(
            cleanerRepository = cleanerRepository,
            downloadTaskRepository = downloadTaskRepository,
            preferencesRepository = preferencesRepository,
          ) as T
      }
  }
}
