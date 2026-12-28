package com.bipsave.app.ui.bookmarks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.domain.model.BookmarkItem
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.repository.BookmarksRepository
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

data class BookmarkEditorState(
  val editingId: Long? = null,
  val initialTitle: String = "",
  val initialUrl: String = "",
  val error: SiteSaveResult? = null,
)

data class BookmarksUiState(
  val editor: BookmarkEditorState? = null,
  val pendingDelete: BookmarkItem? = null,
)

sealed interface BookmarksEffect {
  data object BookmarkDeleted : BookmarksEffect

  data object AddedToSpeedDial : BookmarksEffect

  data object SpeedDialDuplicate : BookmarksEffect
}

class BookmarksViewModel(
  private val bookmarksRepository: BookmarksRepository,
  private val speedDialRepository: SpeedDialRepository,
) : ViewModel() {

  val bookmarks: StateFlow<List<BookmarkItem>> =
    bookmarksRepository.bookmarks.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  private val _uiState = MutableStateFlow(BookmarksUiState())
  val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

  private val _effects = Channel<BookmarksEffect>(Channel.BUFFERED)
  val effects = _effects.receiveAsFlow()

  fun onOpenAddDialog() {
    _uiState.update { it.copy(editor = BookmarkEditorState()) }
  }

  fun onOpenEditDialog(item: BookmarkItem) {
    _uiState.update {
      it.copy(
        editor =
          BookmarkEditorState(
            editingId = item.id,
            initialTitle = item.title,
            initialUrl = item.url,
          ),
      )
    }
  }

  fun onDismissEditor() {
    _uiState.update { it.copy(editor = null) }
  }

  fun onSaveBookmark(title: String, url: String) {
    val editor = _uiState.value.editor ?: return
    if (title.trim().isEmpty()) {
      _uiState.update { state ->
        state.copy(editor = state.editor?.copy(error = SiteSaveResult.EmptyTitle))
      }
      return
    }
    viewModelScope.launch {
      val result =
        if (editor.editingId == null) {
          bookmarksRepository.addBookmark(title = title, url = url)
        } else {
          bookmarksRepository.updateBookmark(id = editor.editingId, title = title, url = url)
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

  fun onRequestDelete(item: BookmarkItem) {
    _uiState.update { it.copy(pendingDelete = item) }
  }

  fun onDismissDelete() {
    _uiState.update { it.copy(pendingDelete = null) }
  }

  fun onConfirmDelete() {
    val target = _uiState.value.pendingDelete ?: return
    _uiState.update { it.copy(pendingDelete = null) }
    viewModelScope.launch {
      bookmarksRepository.deleteBookmark(target.id)
      _effects.trySend(BookmarksEffect.BookmarkDeleted)
    }
  }

  fun onAddToSpeedDial(item: BookmarkItem) {
    viewModelScope.launch {
      when (speedDialRepository.addSite(title = item.title, url = item.url)) {
        SiteSaveResult.Success -> _effects.trySend(BookmarksEffect.AddedToSpeedDial)
        SiteSaveResult.DuplicateUrl -> _effects.trySend(BookmarksEffect.SpeedDialDuplicate)
        else -> Unit
      }
    }
  }

  companion object {
    fun factory(
      bookmarksRepository: BookmarksRepository,
      speedDialRepository: SpeedDialRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          BookmarksViewModel(bookmarksRepository, speedDialRepository) as T
      }
  }
}
