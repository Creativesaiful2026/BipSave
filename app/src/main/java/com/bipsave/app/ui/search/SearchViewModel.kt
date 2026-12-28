package com.bipsave.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bipsave.app.domain.model.MediaPlaceholderDetail
import com.bipsave.app.domain.model.SearchResultItem
import com.bipsave.app.domain.repository.SearchHistoryRepository
import com.bipsave.app.domain.repository.SearchRepository
import com.bipsave.app.domain.util.RecentSearchPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SearchResultsState {
  data object Idle : SearchResultsState

  data object Loading : SearchResultsState

  data class Content(
    val query: String,
    val items: List<SearchResultItem>,
    val currentPage: Int,
    val hasMore: Boolean,
    val isLoadingMore: Boolean = false,
  ) : SearchResultsState

  data class Empty(val query: String) : SearchResultsState

  data class Error(val query: String) : SearchResultsState
}

data class SearchUiState(
  val inputQuery: String = "",
  val resultsState: SearchResultsState = SearchResultsState.Idle,
  val selectedDetail: MediaPlaceholderDetail? = null,
)

/**
 * Manages the dedicated Phase 1 Search destination backed by [SearchRepository] with pagination,
 * honest empty/error/retry states, and Phase 3 playback placeholder detail sheet.
 */
class SearchViewModel(
  initialQuery: String,
  private val searchRepository: SearchRepository,
  private val searchHistoryRepository: SearchHistoryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SearchUiState(inputQuery = initialQuery))
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  init {
    val trimmed = RecentSearchPolicy.normalizeQuery(initialQuery)
    if (trimmed != null) {
      executeSearch(trimmed, saveToHistory = false)
    }
  }

  fun onInputChanged(value: String) {
    _uiState.update { it.copy(inputQuery = value) }
  }

  fun onSubmitSearch() {
    val trimmed = RecentSearchPolicy.normalizeQuery(_uiState.value.inputQuery) ?: return
    _uiState.update { it.copy(inputQuery = trimmed) }
    executeSearch(trimmed, saveToHistory = true)
  }

  fun onRetry() {
    val targetQuery =
      when (val state = _uiState.value.resultsState) {
        is SearchResultsState.Error -> state.query
        else -> RecentSearchPolicy.normalizeQuery(_uiState.value.inputQuery) ?: return
      }
    executeSearch(targetQuery, saveToHistory = false)
  }

  private fun executeSearch(query: String, saveToHistory: Boolean) {
    viewModelScope.launch {
      if (saveToHistory) {
        searchHistoryRepository.addSearch(query)
      }
      _uiState.update { it.copy(resultsState = SearchResultsState.Loading) }
      val result =
        searchRepository.search(
          query = query,
          page = 0,
          pageSize = SearchRepository.DEFAULT_PAGE_SIZE,
        )
      result
        .onSuccess { page ->
          val nextState =
            if (page.items.isEmpty()) {
              SearchResultsState.Empty(query)
            } else {
              SearchResultsState.Content(
                query = query,
                items = page.items,
                currentPage = page.page,
                hasMore = page.hasMore,
              )
            }
          _uiState.update { it.copy(resultsState = nextState) }
        }
        .onFailure {
          _uiState.update { it.copy(resultsState = SearchResultsState.Error(query)) }
        }
    }
  }

  fun onLoadMore() {
    val current = _uiState.value.resultsState as? SearchResultsState.Content ?: return
    if (!current.hasMore || current.isLoadingMore) return

    _uiState.update {
      it.copy(resultsState = current.copy(isLoadingMore = true))
    }

    viewModelScope.launch {
      val nextPage = current.currentPage + 1
      val result =
        searchRepository.search(
          query = current.query,
          page = nextPage,
          pageSize = SearchRepository.DEFAULT_PAGE_SIZE,
        )
      result
        .onSuccess { page ->
          val existingIds = current.items.map { it.id }.toSet()
          val appended = page.items.filterNot { it.id in existingIds }
          _uiState.update {
            it.copy(
              resultsState =
                current.copy(
                  items = current.items + appended,
                  currentPage = page.page,
                  hasMore = page.hasMore,
                  isLoadingMore = false,
                ),
            )
          }
        }
        .onFailure {
          _uiState.update {
            it.copy(resultsState = current.copy(isLoadingMore = false))
          }
        }
    }
  }

  fun onResultClicked(item: SearchResultItem) {
    _uiState.update {
      it.copy(
        selectedDetail =
          MediaPlaceholderDetail(
            title = item.title,
            subtitle = item.summary,
            category = item.category,
            durationLabel = item.durationLabel,
            sourceLabel = item.sourceLabel,
            placeholderTone = item.placeholderTone,
          ),
      )
    }
  }

  fun onDismissDetailSheet() {
    _uiState.update { it.copy(selectedDetail = null) }
  }

  companion object {
    fun factory(
      initialQuery: String,
      searchRepository: SearchRepository,
      searchHistoryRepository: SearchHistoryRepository,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        SearchViewModel(
          initialQuery = initialQuery,
          searchRepository = searchRepository,
          searchHistoryRepository = searchHistoryRepository,
        )
      }
    }
  }
}
