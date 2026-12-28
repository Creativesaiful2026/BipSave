package com.bipsave.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.domain.model.HistoryDateGroup
import com.bipsave.app.domain.repository.WebHistoryRepository
import com.bipsave.app.domain.util.HistoryGrouper
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface WebHistoryEffect {
  data object HistoryCleared : WebHistoryEffect
}

class WebHistoryViewModel(
  private val historyRepository: WebHistoryRepository,
) : ViewModel() {

  val groupedHistory: StateFlow<List<HistoryDateGroup>> =
    historyRepository.history
      .map { items -> HistoryGrouper.groupByDate(items) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  private val _showClearDialog = MutableStateFlow(false)
  val showClearDialog: StateFlow<Boolean> = _showClearDialog.asStateFlow()

  private val _effects = Channel<WebHistoryEffect>(Channel.BUFFERED)
  val effects = _effects.receiveAsFlow()

  fun onDeleteEntry(id: Long) {
    viewModelScope.launch {
      historyRepository.deleteEntry(id)
    }
  }

  fun onRequestClearAll() {
    _showClearDialog.value = true
  }

  fun onDismissClearDialog() {
    _showClearDialog.value = false
  }

  fun onConfirmClearAll() {
    _showClearDialog.value = false
    viewModelScope.launch {
      historyRepository.clearAll()
      _effects.trySend(WebHistoryEffect.HistoryCleared)
    }
  }

  companion object {
    fun factory(historyRepository: WebHistoryRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          WebHistoryViewModel(historyRepository) as T
      }
  }
}
