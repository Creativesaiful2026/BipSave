package com.bipsave.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bipsave.app.domain.model.FeedCardItem
import com.bipsave.app.domain.model.MediaPlaceholderDetail
import com.bipsave.app.domain.model.PasteLinkOutcome
import com.bipsave.app.domain.model.UrlValidationResult
import com.bipsave.app.domain.repository.HomeRepository
import com.bipsave.app.domain.repository.SampleLinkManifestRepository
import com.bipsave.app.domain.repository.SearchHistoryRepository
import com.bipsave.app.domain.util.RecentSearchPolicy
import com.bipsave.app.domain.util.UrlValidator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomeFeedState {
  data object Loading : HomeFeedState

  data class Content(val items: List<FeedCardItem>) : HomeFeedState

  data object Empty : HomeFeedState

  data object Error : HomeFeedState
}

sealed interface HomeFeedbackEvent {
  data object ClipboardEmpty : HomeFeedbackEvent

  data object ClipboardInvalid : HomeFeedbackEvent

  data class ClipboardUnsupportedScheme(val scheme: String) : HomeFeedbackEvent

  data object HistoryCleared : HomeFeedbackEvent

  data object RefreshFailed : HomeFeedbackEvent
}

data class DownloadHomeUiState(
  val searchQuery: String = "",
  val feedState: HomeFeedState = HomeFeedState.Loading,
  val isRefreshing: Boolean = false,
  val hotSearches: List<String> = emptyList(),
  val showClearHistoryDialog: Boolean = false,
  val pasteLinkOutcome: PasteLinkOutcome? = null,
  val selectedDetail: MediaPlaceholderDetail? = null,
)

/**
 * Coordinates Download/Home feed, hot & recent searches, clipboard paste validation,
 * and Phase 1 placeholder detail modals. Performs zero network calls and logs no clipboard data.
 */
class DownloadHomeViewModel(
  private val homeRepository: HomeRepository,
  private val searchHistoryRepository: SearchHistoryRepository,
  private val sampleManifestRepository: SampleLinkManifestRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(DownloadHomeUiState())
  val uiState: StateFlow<DownloadHomeUiState> = _uiState.asStateFlow()

  val recentSearches: StateFlow<List<String>> =
    searchHistoryRepository.recentSearches.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  private val _events = MutableSharedFlow<HomeFeedbackEvent>()
  val events: SharedFlow<HomeFeedbackEvent> = _events.asSharedFlow()

  init {
    loadInitialData()
  }

  private fun loadInitialData() {
    viewModelScope.launch {
      val hot = homeRepository.getHotSearches()
      _uiState.update { it.copy(hotSearches = hot) }
      fetchFeed(isRefresh = false)
    }
  }

  fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  /**
   * Validates and persists a submitted search query. Returns the trimmed query or null if blank.
   */
  fun submitSearch(rawQuery: String = _uiState.value.searchQuery): String? {
    val trimmed = RecentSearchPolicy.normalizeQuery(rawQuery) ?: return null
    _uiState.update { it.copy(searchQuery = trimmed) }
    viewModelScope.launch { searchHistoryRepository.addSearch(trimmed) }
    return trimmed
  }

  fun onRefreshFeed() {
    viewModelScope.launch { fetchFeed(isRefresh = true) }
  }

  fun onRetryFeed() {
    viewModelScope.launch { fetchFeed(isRefresh = false) }
  }

  private suspend fun fetchFeed(isRefresh: Boolean) {
    if (isRefresh) {
      _uiState.update { it.copy(isRefreshing = true) }
    } else {
      _uiState.update { it.copy(feedState = HomeFeedState.Loading) }
    }

    val result = homeRepository.loadFeed(isRefresh = isRefresh)
    result
      .onSuccess { items ->
        val nextState = if (items.isEmpty()) HomeFeedState.Empty else HomeFeedState.Content(items)
        _uiState.update { it.copy(feedState = nextState, isRefreshing = false) }
      }
      .onFailure {
        if (isRefresh && _uiState.value.feedState is HomeFeedState.Content) {
          _uiState.update { it.copy(isRefreshing = false) }
          _events.emit(HomeFeedbackEvent.RefreshFailed)
        } else {
          _uiState.update { it.copy(feedState = HomeFeedState.Error, isRefreshing = false) }
        }
      }
  }

  fun onDeleteRecentSearch(query: String) {
    viewModelScope.launch { searchHistoryRepository.removeSearch(query) }
  }

  fun onRequestClearAllHistory() {
    _uiState.update { it.copy(showClearHistoryDialog = true) }
  }

  fun onDismissClearHistoryDialog() {
    _uiState.update { it.copy(showClearHistoryDialog = false) }
  }

  fun onConfirmClearAllHistory() {
    _uiState.update { it.copy(showClearHistoryDialog = false) }
    viewModelScope.launch {
      searchHistoryRepository.clearAll()
      _events.emit(HomeFeedbackEvent.HistoryCleared)
    }
  }

  /**
   * Validates raw text obtained strictly from an explicit user tap on "Paste link".
   * Stores nothing and logs nothing.
   */
  fun onClipboardTextPasted(rawText: String?) {
    when (val validation = UrlValidator.validate(rawText)) {
      UrlValidationResult.Empty -> {
        viewModelScope.launch { _events.emit(HomeFeedbackEvent.ClipboardEmpty) }
      }
      UrlValidationResult.InvalidSyntax -> {
        viewModelScope.launch { _events.emit(HomeFeedbackEvent.ClipboardInvalid) }
      }
      is UrlValidationResult.UnsupportedScheme -> {
        viewModelScope.launch {
          _events.emit(HomeFeedbackEvent.ClipboardUnsupportedScheme(validation.scheme))
        }
      }
      is UrlValidationResult.Valid -> {
        val sampleMatch = sampleManifestRepository.matchUrl(validation.normalizedUrl)
        val outcome =
          if (sampleMatch != null) {
            PasteLinkOutcome.MatchedSample(sampleMatch)
          } else {
            PasteLinkOutcome.UnsupportedLink(
              url = validation.normalizedUrl,
              host = validation.host,
            )
          }
        _uiState.update { it.copy(pasteLinkOutcome = outcome) }
      }
    }
  }

  fun onDismissPasteLinkSheet() {
    _uiState.update { it.copy(pasteLinkOutcome = null) }
  }

  fun onFeedCardClicked(item: FeedCardItem) {
    _uiState.update {
      it.copy(
        selectedDetail =
          MediaPlaceholderDetail(
            title = item.title,
            subtitle = item.subtitle,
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
      homeRepository: HomeRepository,
      searchHistoryRepository: SearchHistoryRepository,
      sampleManifestRepository: SampleLinkManifestRepository,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        DownloadHomeViewModel(
          homeRepository = homeRepository,
          searchHistoryRepository = searchHistoryRepository,
          sampleManifestRepository = sampleManifestRepository,
        )
      }
    }
  }
}
