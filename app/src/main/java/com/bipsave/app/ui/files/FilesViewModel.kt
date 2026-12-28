package com.bipsave.app.ui.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.R
import com.bipsave.app.data.download.DownloadStorage
import com.bipsave.app.data.download.StorageFailureReason
import com.bipsave.app.data.download.StorageOpResult
import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.repository.DownloadTaskRepository
import com.bipsave.app.domain.repository.PreferencesRepository
import com.bipsave.app.domain.util.FileRenameValidator
import com.bipsave.app.domain.util.LibraryFilter
import com.bipsave.app.domain.util.LibraryItem
import com.bipsave.app.domain.util.LibrarySortOrder
import com.bipsave.app.domain.util.LocalLibraryHelper
import com.bipsave.app.domain.util.MediaFileType
import com.bipsave.app.domain.util.RenameValidationResult
import com.bipsave.app.download.DownloadEngine
import com.bipsave.app.download.DownloadForegroundService
import com.bipsave.app.player.PlayerSessionManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel backing S-06 Files tab:
 * - Live `Downloading` queue merged with throttled [DownloadEngine] progress snapshots.
 * - Verified completed local library (Room metadata + disk/SAF existence reconciliation).
 * - Filter chips, sorting, local search, rename validation, delete (stopping active playback),
 *   scoped FileProvider/SAF sharing, multi-select mode, and "Download again" checks.
 */
class FilesViewModel(
  private val downloadTaskRepository: DownloadTaskRepository,
  private val downloadEngine: DownloadEngine? = null,
  private val preferencesRepository: PreferencesRepository? = null,
  private val downloadStorage: DownloadStorage? = null,
  private val playerSessionManager: PlayerSessionManager? = null,
  private val ownMediaRepository: OwnMediaRepository? = null,
) : ViewModel() {

  val tasks: StateFlow<List<DownloadTask>> =
    if (downloadEngine != null) {
      combine(downloadTaskRepository.tasks, downloadEngine.progressFlow) { rows, progressMap ->
        rows.map { task ->
          val snap = progressMap[task.id]
          if (snap != null) {
            task.copy(
              bytesDownloaded = snap.bytesDownloaded,
              totalBytes = snap.totalBytes ?: task.totalBytes,
              speedBytesPerSec = snap.speedBytesPerSec,
            )
          } else {
            task
          }
        }
      }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = downloadTaskRepository.tasks.value,
      )
    } else {
      downloadTaskRepository.tasks
    }

  val preferences: StateFlow<AppPreferences> =
    preferencesRepository?.preferences?.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = AppPreferences(),
    ) ?: MutableStateFlow(AppPreferences()).asStateFlow()

  private val _pendingRemove = MutableStateFlow<DownloadTask?>(null)
  val pendingRemove: StateFlow<DownloadTask?> = _pendingRemove.asStateFlow()

  private val _pendingRename = MutableStateFlow<DownloadTask?>(null)
  val pendingRename: StateFlow<DownloadTask?> = _pendingRename.asStateFlow()

  private val _renameErrorRes = MutableStateFlow<Int?>(null)
  val renameErrorRes: StateFlow<Int?> = _renameErrorRes.asStateFlow()

  private val _pendingBatchDelete = MutableStateFlow(false)
  val pendingBatchDelete: StateFlow<Boolean> = _pendingBatchDelete.asStateFlow()

  private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
  val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

  private val _sortOrder = MutableStateFlow(LibrarySortOrder.DATE_NEWEST)
  val sortOrder: StateFlow<LibrarySortOrder> = _sortOrder.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _isDownloadingExpanded = MutableStateFlow(true)
  val isDownloadingExpanded: StateFlow<Boolean> = _isDownloadingExpanded.asStateFlow()

  private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
  val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

  private val _isRefreshing = MutableStateFlow(false)
  val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

  private val _refreshTick = MutableStateFlow(0)

  private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
  val messages: SharedFlow<Int> = _messages.asSharedFlow()

  val verifiedCompletedLibrary: StateFlow<List<LibraryItem>> =
    combine(downloadTaskRepository.tasks, _refreshTick) { rows, _ ->
      rows.filter { it.status == DownloadTaskStatus.COMPLETED }
    }.combine(MutableStateFlow(Unit)) { completed, _ ->
      withContext(Dispatchers.IO) {
        completed.map { task ->
          val storage = downloadStorage
          val exists =
            if (storage != null) {
              storage.exists(task.filePath)
            } else {
              !task.filePath.isNullOrBlank() && File(task.filePath).exists()
            }
          val diskSize =
            if (exists) {
              if (storage != null) storage.fileSize(task.filePath) else task.filePath?.let { File(it).length() }
            } else {
              null
            }
          LibraryItem(
            task = task,
            fileType = LocalLibraryHelper.classifyType(task.mimeType, task.container),
            displayFileName =
              task.targetFileName
                ?.takeIf { it.isNotBlank() }
                ?: task.filePath?.substringAfterLast('/')?.substringAfterLast('\\')
                ?: task.title,
            sizeBytes = diskSize ?: task.bytesDownloaded.coerceAtLeast(0L),
            isFileMissing = !exists,
            completedAtMillis = task.finishedAt ?: task.updatedAt,
          )
        }
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  val visibleCompletedItems: StateFlow<List<LibraryItem>> =
    combine(verifiedCompletedLibrary, _selectedFilter, _searchQuery, _sortOrder) { items, filter, query, sort ->
      val onlyExisting = items.filterNot { it.isFileMissing }
      LocalLibraryHelper.applyFilterSearchSort(onlyExisting, filter, query, sort)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  val missingCompletedItems: StateFlow<List<LibraryItem>> =
    verifiedCompletedLibrary
      .combine(MutableStateFlow(Unit)) { items, _ -> items.filter { it.isFileMissing } }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
      )

  fun onRefreshLibrary() {
    _isRefreshing.value = true
    _refreshTick.update { it + 1 }
    viewModelScope.launch {
      kotlinx.coroutines.delay(250L)
      _isRefreshing.value = false
    }
  }

  fun onToggleDownloadingExpanded() {
    _isDownloadingExpanded.update { !it }
  }

  fun onSelectFilter(filter: LibraryFilter) {
    _selectedFilter.value = filter
  }

  fun onSelectSort(order: LibrarySortOrder) {
    _sortOrder.value = order
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun onClearFiltersAndSearch() {
    _selectedFilter.value = LibraryFilter.ALL
    _searchQuery.value = ""
  }

  // --- Multi-select ---
  fun onEnterSelection(taskId: String) {
    _selectedIds.update { it + taskId }
  }

  fun onToggleSelection(taskId: String) {
    _selectedIds.update { current ->
      if (taskId in current) current - taskId else current + taskId
    }
  }

  fun onSelectAllVisible() {
    _selectedIds.value = visibleCompletedItems.value.map { it.task.id }.toSet()
  }

  fun onClearSelection() {
    _selectedIds.value = emptySet()
  }

  fun onRequestBatchDelete() {
    if (_selectedIds.value.isNotEmpty()) {
      _pendingBatchDelete.value = true
    }
  }

  fun onDismissBatchDelete() {
    _pendingBatchDelete.value = false
  }

  fun onConfirmBatchDelete() {
    val ids = _selectedIds.value.toList()
    _pendingBatchDelete.value = false
    _selectedIds.value = emptySet()
    viewModelScope.launch {
      var anyFailure = false
      for (id in ids) {
        val task = downloadTaskRepository.getById(id) ?: continue
        stopPlaybackIfMatching(task.id)
        val ok = deleteTaskInternal(task, deleteFinalFile = true)
        if (!ok) anyFailure = true
      }
      _refreshTick.update { it + 1 }
      _messages.tryEmit(
        if (anyFailure) R.string.files_delete_partial_error else R.string.files_queue_removed_feedback,
      )
    }
  }

  fun onShareSelected(context: Context) {
    val storage = downloadStorage ?: return
    val ids = _selectedIds.value
    val selected = visibleCompletedItems.value.filter { it.task.id in ids }
    if (selected.isEmpty()) return

    val uris = ArrayList<Uri>()
    var mimeTypes = mutableSetOf<String>()
    selected.forEach { item ->
      val uri = storage.createShareableUri(item.task.filePath)
      if (uri != null) {
        uris.add(uri)
        mimeTypes.add(item.task.mimeType.ifBlank { "*/*" })
      }
    }
    if (uris.isEmpty()) {
      _messages.tryEmit(R.string.files_file_missing_error)
      return
    }
    val sharedMime = if (mimeTypes.size == 1) mimeTypes.first() else "*/*"
    val intent =
      if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
          type = sharedMime
          putExtra(Intent.EXTRA_STREAM, uris.first())
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
          type = sharedMime
          putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
    runCatching {
      context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.files_action_share)),
      )
      _selectedIds.value = emptySet()
    }.onFailure {
      _messages.tryEmit(R.string.files_share_error)
    }
  }

  // --- Single item actions ---
  fun onShareSingle(context: Context, task: DownloadTask) {
    val storage = downloadStorage ?: return
    val uri = storage.createShareableUri(task.filePath)
    if (uri == null) {
      _messages.tryEmit(R.string.files_file_missing_error)
      _refreshTick.update { it + 1 }
      return
    }
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = task.mimeType.ifBlank { "*/*" }
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching {
      context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.files_action_share)),
      )
    }.onFailure {
      _messages.tryEmit(R.string.files_share_error)
    }
  }

  fun onRequestRename(task: DownloadTask) {
    _renameErrorRes.value = null
    _pendingRename.value = task
  }

  fun onDismissRename() {
    _pendingRename.value = null
    _renameErrorRes.value = null
  }

  fun onConfirmRename(rawInput: String) {
    val task = _pendingRename.value ?: return
    val storage = downloadStorage
    val currentFileName =
      task.targetFileName?.takeIf { it.isNotBlank() }
        ?: task.filePath?.substringAfterLast('/')
        ?: "${task.title}.${task.container.lowercase()}"
    val ext = currentFileName.substringAfterLast('.', task.container.lowercase())
    val existingNames =
      verifiedCompletedLibrary.value
        .filter { it.task.id != task.id }
        .map { it.displayFileName.lowercase() }
        .toSet()

    when (val validation = FileRenameValidator.validate(rawInput, ext, currentFileName, existingNames)) {
      RenameValidationResult.Empty -> {
        _renameErrorRes.value = R.string.files_rename_error_empty
        return
      }
      RenameValidationResult.TooLong -> {
        _renameErrorRes.value = R.string.files_rename_error_too_long
        return
      }
      RenameValidationResult.Collision -> {
        _renameErrorRes.value = R.string.files_rename_error_collision
        return
      }
      is RenameValidationResult.Valid -> {
        viewModelScope.launch {
          val location = task.filePath
          if (storage == null || location.isNullOrBlank()) {
            _renameErrorRes.value = R.string.files_file_missing_error
            return@launch
          }
          val renameResult =
            withContext(Dispatchers.IO) {
              storage.renameFile(location, validation.sanitizedFileName)
            }
          when (renameResult) {
            is StorageOpResult.Ok -> {
              downloadTaskRepository.updateRenamedFile(
                id = task.id,
                title = validation.displayTitle,
                targetFileName = renameResult.value.second,
                filePath = renameResult.value.first,
              )
              _pendingRename.value = null
              _renameErrorRes.value = null
              _refreshTick.update { it + 1 }
              _messages.tryEmit(R.string.files_rename_success)
            }
            is StorageOpResult.Failure -> {
              _renameErrorRes.value =
                when (renameResult.reason) {
                  StorageFailureReason.NAME_COLLISION -> R.string.files_rename_error_collision
                  StorageFailureReason.FILE_NOT_FOUND -> R.string.files_file_missing_error
                  StorageFailureReason.PERMISSION_REVOKED -> R.string.settings_download_path_error_body
                  StorageFailureReason.IO_ERROR -> R.string.files_rename_error_failed
                }
            }
          }
        }
      }
    }
  }

  fun onRemoveMissingRow(taskId: String) {
    viewModelScope.launch {
      downloadTaskRepository.removeTask(taskId)
      _refreshTick.update { it + 1 }
      _messages.tryEmit(R.string.files_missing_cleaned)
    }
  }

  fun resolveDownloadAgainMediaId(task: DownloadTask): String? {
    val samples = ownMediaRepository?.getAllSamples() ?: return null
    val match = samples.firstOrNull { it.url.equals(task.sourceUrl, ignoreCase = true) }
    if (match == null) {
      _messages.tryEmit(R.string.files_source_unavailable)
    }
    return match?.id
  }

  fun onRequestRemove(task: DownloadTask) {
    _pendingRemove.value = task
  }

  fun onDismissRemove() {
    _pendingRemove.value = null
  }

  fun onConfirmRemove(deleteFinalFile: Boolean = true) {
    val target = _pendingRemove.value ?: return
    _pendingRemove.value = null
    viewModelScope.launch {
      if (deleteFinalFile) {
        stopPlaybackIfMatching(target.id)
      }
      val ok = deleteTaskInternal(target, deleteFinalFile)
      _refreshTick.update { it + 1 }
      _messages.tryEmit(
        if (ok) R.string.files_queue_removed_feedback else R.string.files_delete_error_retry,
      )
    }
  }

  private suspend fun deleteTaskInternal(task: DownloadTask, deleteFinalFile: Boolean): Boolean {
    if (deleteFinalFile && task.status == DownloadTaskStatus.COMPLETED && downloadStorage != null) {
      if (downloadStorage.exists(task.filePath)) {
        val result = withContext(Dispatchers.IO) { downloadStorage.deleteFile(task.filePath) }
        if (result is StorageOpResult.Failure && result.reason != StorageFailureReason.FILE_NOT_FOUND) {
          return false
        }
      }
    }
    if (downloadEngine != null) {
      downloadEngine.deleteTask(task.id, deleteFinalFile = deleteFinalFile)
    } else {
      downloadTaskRepository.removeTask(task.id)
    }
    return true
  }

  private fun stopPlaybackIfMatching(taskId: String) {
    val activeId = playerSessionManager?.snapshot?.value?.currentMedia?.id ?: return
    if (activeId == "local_$taskId") {
      playerSessionManager.stopAndClose()
    }
  }

  // --- Queue actions ---
  fun onPauseTask(taskId: String) {
    val engine = downloadEngine ?: return
    viewModelScope.launch { engine.pauseTask(taskId) }
  }

  fun onResumeTask(context: Context, taskId: String) {
    val engine = downloadEngine ?: return
    viewModelScope.launch {
      engine.resumeTask(taskId)
      DownloadForegroundService.startFromUserAction(context.applicationContext)
    }
  }

  fun onRetryTask(context: Context, taskId: String) {
    val engine = downloadEngine ?: return
    viewModelScope.launch {
      engine.retryTask(taskId)
      DownloadForegroundService.startFromUserAction(context.applicationContext)
    }
  }

  fun onCancelTask(taskId: String) {
    val engine = downloadEngine ?: return
    viewModelScope.launch { engine.cancelTask(taskId) }
  }

  fun onPauseAll() {
    val engine = downloadEngine ?: return
    viewModelScope.launch { engine.pauseAll() }
  }

  fun onContinueAll(context: Context) {
    val engine = downloadEngine ?: return
    viewModelScope.launch {
      engine.continueAll()
      DownloadForegroundService.startFromUserAction(context.applicationContext)
    }
  }

  fun onSetMaxConcurrent(limit: Int) {
    val prefs = preferencesRepository ?: return
    viewModelScope.launch { prefs.setMaxConcurrentDownloads(limit) }
  }

  fun onSetAllowMobileData(allowed: Boolean) {
    val prefs = preferencesRepository ?: return
    viewModelScope.launch { prefs.setAllowMobileDataDownloads(allowed) }
  }

  fun onMarkTaskRead(taskId: String) {
    viewModelScope.launch {
      if (downloadEngine != null) {
        downloadEngine.markTaskRead(taskId)
      } else {
        downloadTaskRepository.markRead(taskId)
      }
    }
  }

  fun isVideoOrAudio(item: LibraryItem): Boolean =
    item.fileType == MediaFileType.VIDEO || item.fileType == MediaFileType.AUDIO

  companion object {
    fun factory(
      downloadTaskRepository: DownloadTaskRepository,
      downloadEngine: DownloadEngine? = null,
      preferencesRepository: PreferencesRepository? = null,
      downloadStorage: DownloadStorage? = null,
      playerSessionManager: PlayerSessionManager? = null,
      ownMediaRepository: OwnMediaRepository? = null,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          FilesViewModel(
            downloadTaskRepository = downloadTaskRepository,
            downloadEngine = downloadEngine,
            preferencesRepository = preferencesRepository,
            downloadStorage = downloadStorage,
            playerSessionManager = playerSessionManager,
            ownMediaRepository = ownMediaRepository,
          ) as T
      }
  }
}
