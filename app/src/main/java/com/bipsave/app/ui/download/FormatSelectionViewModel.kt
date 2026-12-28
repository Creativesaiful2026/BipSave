package com.bipsave.app.ui.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.data.download.DownloadPreconditionsValidator
import com.bipsave.app.domain.model.DownloadPreconditionError
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.EnqueueRequest
import com.bipsave.app.domain.model.EnqueueResult
import com.bipsave.app.domain.model.FormatCategory
import com.bipsave.app.domain.model.FormatGroup
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.domain.model.FormatResolveResult
import com.bipsave.app.domain.model.MediaRef
import com.bipsave.app.domain.model.ResolveError
import com.bipsave.app.domain.repository.DownloadTaskRepository
import com.bipsave.app.domain.repository.FormatResolver
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FormatResolveUiState {
  data object Loading : FormatResolveUiState

  data class Ready(
    val groups: List<FormatGroup>,
    val selectedCategory: FormatCategory,
    val selectedFormat: FormatOption,
    val showMoreFormats: Boolean = false,
  ) : FormatResolveUiState

  data class Error(val error: ResolveError) : FormatResolveUiState
}

data class FormatSelectionUiState(
  val mediaRef: MediaRef,
  val resolveState: FormatResolveUiState = FormatResolveUiState.Loading,
  val destinationPath: String? = null,
  val preconditionError: DownloadPreconditionError? = null,
  val showConfirmSheet: Boolean = false,
  val isSubmitting: Boolean = false,
  val duplicateTask: DownloadTask? = null,
  val enqueuedTask: DownloadTask? = null,
)

/**
 * State holder for S-05 Format Selection and S-19 Download Confirmation.
 * Guarantees idempotent single-enqueue via both an AtomicBoolean UI guard and repository Mutex.
 */
class FormatSelectionViewModel(
  private val mediaRef: MediaRef,
  private val formatResolver: FormatResolver,
  private val preconditionsValidator: DownloadPreconditionsValidator,
  private val downloadTaskRepository: DownloadTaskRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(FormatSelectionUiState(mediaRef = mediaRef))
  val uiState: StateFlow<FormatSelectionUiState> = _uiState.asStateFlow()

  private val submitInFlight = AtomicBoolean(false)

  init {
    resolveFormats()
  }

  fun resolveFormats() {
    _uiState.update {
      it.copy(
        resolveState = FormatResolveUiState.Loading,
        preconditionError = null,
        showConfirmSheet = false,
        duplicateTask = null,
      )
    }
    viewModelScope.launch {
      when (val result = formatResolver.resolve(mediaRef)) {
        is FormatResolveResult.Success -> {
          val nonEmpty = result.groups.filter { it.options.isNotEmpty() }
          if (nonEmpty.isEmpty()) {
            _uiState.update {
              it.copy(
                resolveState =
                  FormatResolveUiState.Error(
                    ResolveError.MediaUnavailable("No formats available."),
                  ),
              )
            }
            return@launch
          }
          val firstGroup = nonEmpty.first()
          val defaultFormat =
            firstGroup.options.firstOrNull { it.isPrimary } ?: firstGroup.options.first()
          val check = preconditionsValidator.validate(defaultFormat)
          _uiState.update {
            it.copy(
              resolveState =
                FormatResolveUiState.Ready(
                  groups = nonEmpty,
                  selectedCategory = firstGroup.category,
                  selectedFormat = defaultFormat,
                ),
              destinationPath =
                (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Passed)?.destinationPath,
              preconditionError =
                (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Failed)?.error,
            )
          }
        }

        is FormatResolveResult.Failure -> {
          _uiState.update {
            it.copy(
              resolveState = FormatResolveUiState.Error(result.error),
              destinationPath = null,
              preconditionError = null,
            )
          }
        }
      }
    }
  }

  fun onSelectCategory(category: FormatCategory) {
    val current = _uiState.value.resolveState as? FormatResolveUiState.Ready ?: return
    val group = current.groups.firstOrNull { it.category == category } ?: return
    val nextFormat =
      group.options.firstOrNull { it.isPrimary } ?: group.options.firstOrNull() ?: return
    val check = preconditionsValidator.validate(nextFormat)
    _uiState.update {
      it.copy(
        resolveState =
          current.copy(
            selectedCategory = category,
            selectedFormat = nextFormat,
            showMoreFormats = false,
          ),
        destinationPath =
          (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Passed)?.destinationPath,
        preconditionError =
          (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Failed)?.error,
      )
    }
  }

  fun onSelectFormat(option: FormatOption) {
    val current = _uiState.value.resolveState as? FormatResolveUiState.Ready ?: return
    val check = preconditionsValidator.validate(option)
    _uiState.update {
      it.copy(
        resolveState = current.copy(selectedFormat = option),
        destinationPath =
          (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Passed)?.destinationPath,
        preconditionError =
          (check as? DownloadPreconditionsValidator.PreconditionCheckResult.Failed)?.error,
      )
    }
  }

  fun onToggleMoreFormats() {
    val current = _uiState.value.resolveState as? FormatResolveUiState.Ready ?: return
    _uiState.update { it.copy(resolveState = current.copy(showMoreFormats = !current.showMoreFormats)) }
  }

  fun onContinueClicked() {
    val current = _uiState.value.resolveState as? FormatResolveUiState.Ready ?: return
    val check = preconditionsValidator.validate(current.selectedFormat)
    when (check) {
      is DownloadPreconditionsValidator.PreconditionCheckResult.Passed -> {
        _uiState.update {
          it.copy(
            destinationPath = check.destinationPath,
            preconditionError = null,
            showConfirmSheet = true,
          )
        }
      }

      is DownloadPreconditionsValidator.PreconditionCheckResult.Failed -> {
        _uiState.update {
          it.copy(
            preconditionError = check.error,
            showConfirmSheet = false,
          )
        }
      }
    }
  }

  fun onDismissConfirmSheet() {
    if (_uiState.value.isSubmitting) return
    _uiState.update { it.copy(showConfirmSheet = false) }
  }

  fun onConfirmStartDownload(allowDuplicate: Boolean = false) {
    val currentState = _uiState.value
    val ready = currentState.resolveState as? FormatResolveUiState.Ready ?: return
    if (!submitInFlight.compareAndSet(false, true)) return

    _uiState.update { it.copy(isSubmitting = true, duplicateTask = null) }

    viewModelScope.launch {
      try {
        val format = ready.selectedFormat
        val identityKey = downloadTaskRepository.makeIdentityKey(format.sourceUrlRef, format.id)
        val request =
          EnqueueRequest(
            identityKey = identityKey,
            title = currentState.mediaRef.title,
            sourceUrl = format.sourceUrlRef,
            format = format,
            destinationPath = currentState.destinationPath.orEmpty(),
            allowDuplicate = allowDuplicate,
          )
        when (val outcome = downloadTaskRepository.enqueueTask(request)) {
          is EnqueueResult.Enqueued -> {
            _uiState.update {
              it.copy(
                isSubmitting = false,
                showConfirmSheet = false,
                duplicateTask = null,
                enqueuedTask = outcome.task,
              )
            }
          }

          is EnqueueResult.DuplicateFound -> {
            _uiState.update {
              it.copy(
                isSubmitting = false,
                showConfirmSheet = false,
                duplicateTask = outcome.existingTask,
              )
            }
          }

          is EnqueueResult.Rejected -> {
            _uiState.update {
              it.copy(
                isSubmitting = false,
                showConfirmSheet = false,
                preconditionError = outcome.error,
              )
            }
          }
        }
      } finally {
        submitInFlight.set(false)
      }
    }
  }

  fun onDismissDuplicateDialog() {
    _uiState.update { it.copy(duplicateTask = null) }
  }

  fun onConsumeEnqueuedEvent() {
    _uiState.update { it.copy(enqueuedTask = null) }
  }

  companion object {
    fun factory(
      mediaRef: MediaRef,
      formatResolver: FormatResolver,
      preconditionsValidator: DownloadPreconditionsValidator,
      downloadTaskRepository: DownloadTaskRepository,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          FormatSelectionViewModel(
            mediaRef = mediaRef,
            formatResolver = formatResolver,
            preconditionsValidator = preconditionsValidator,
            downloadTaskRepository = downloadTaskRepository,
          ) as T
      }
  }
}
