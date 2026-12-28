package com.bipsave.app.ui.sites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.model.SpeedDialSite
import com.bipsave.app.domain.repository.SpeedDialRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SpeedDialEditorState(
  val editingId: Long? = null,
  val initialTitle: String = "",
  val initialUrl: String = "",
  val error: SiteSaveResult? = null,
)

data class SpeedDialUiState(
  val editor: SpeedDialEditorState? = null,
  val pendingDelete: SpeedDialSite? = null,
)

sealed interface SpeedDialEffect {
  data object SiteDeleted : SpeedDialEffect
}

class SpeedDialViewModel(
  private val speedDialRepository: SpeedDialRepository,
) : ViewModel() {

  val sites: StateFlow<List<SpeedDialSite>> =
    speedDialRepository.sites.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  private val _uiState = MutableStateFlow(SpeedDialUiState())
  val uiState: StateFlow<SpeedDialUiState> = _uiState.asStateFlow()

  private val _effects = Channel<SpeedDialEffect>(Channel.BUFFERED)
  val effects = _effects.receiveAsFlow()

  init {
    viewModelScope.launch {
      speedDialRepository.ensureSeeded()
    }
  }

  fun onOpenAddDialog() {
    _uiState.update { it.copy(editor = SpeedDialEditorState()) }
  }

  fun onOpenEditDialog(site: SpeedDialSite) {
    _uiState.update {
      it.copy(
        editor =
          SpeedDialEditorState(
            editingId = site.id,
            initialTitle = site.title,
            initialUrl = site.url,
          ),
      )
    }
  }

  fun onDismissEditor() {
    _uiState.update { it.copy(editor = null) }
  }

  fun onSaveSite(title: String, url: String) {
    val editor = _uiState.value.editor ?: return
    viewModelScope.launch {
      val result =
        if (editor.editingId == null) {
          speedDialRepository.addSite(title = title, url = url)
        } else {
          speedDialRepository.updateSite(id = editor.editingId, title = title, url = url)
        }
      when (result) {
        SiteSaveResult.Success -> _uiState.update { it.copy(editor = null) }
        else ->
          _uiState.update { state ->
            state.copy(editor = state.editor?.copy(error = result))
          }
      }
    }
  }

  fun onRequestDelete(site: SpeedDialSite) {
    _uiState.update { it.copy(pendingDelete = site) }
  }

  fun onDismissDelete() {
    _uiState.update { it.copy(pendingDelete = null) }
  }

  fun onConfirmDelete() {
    val target = _uiState.value.pendingDelete ?: return
    _uiState.update { it.copy(pendingDelete = null) }
    viewModelScope.launch {
      speedDialRepository.deleteSite(target.id)
      _effects.trySend(SpeedDialEffect.SiteDeleted)
    }
  }

  fun onMoveUp(siteId: Long) {
    val current = sites.value
    val index = current.indexOfFirst { it.id == siteId }
    if (index <= 0) return
    val mutable = current.toMutableList()
    val item = mutable.removeAt(index)
    mutable.add(index - 1, item)
    persistOrder(mutable.map { it.id })
  }

  fun onMoveDown(siteId: Long) {
    val current = sites.value
    val index = current.indexOfFirst { it.id == siteId }
    if (index < 0 || index >= current.lastIndex) return
    val mutable = current.toMutableList()
    val item = mutable.removeAt(index)
    mutable.add(index + 1, item)
    persistOrder(mutable.map { it.id })
  }

  fun persistOrder(orderedIds: List<Long>) {
    if (orderedIds.isEmpty()) return
    viewModelScope.launch {
      speedDialRepository.reorderSites(orderedIds)
    }
  }

  companion object {
    fun factory(speedDialRepository: SpeedDialRepository): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          SpeedDialViewModel(speedDialRepository) as T
      }
  }
}
