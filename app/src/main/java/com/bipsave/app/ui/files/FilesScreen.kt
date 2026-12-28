package com.bipsave.app.ui.files

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.model.formatBytesHuman
import com.bipsave.app.domain.model.formatSpeedHuman
import com.bipsave.app.domain.util.LibraryFilter
import com.bipsave.app.domain.util.LibrarySortOrder
import com.bipsave.app.domain.util.LocalLibraryHelper
import com.bipsave.app.download.DownloadErrorCode
import com.bipsave.app.download.DownloadRetryPolicy
import com.bipsave.app.download.DownloadStateMachine
import com.bipsave.app.ui.components.BipSavePlaceholderScreen

/**
 * S-06 Files tab combining:
 * - Expandable live `Downloading` section bound to [FilesViewModel.tasks].
 * - Queue policy controls (`maxConcurrentDownloads` 1–3, mobile data toggle).
 * - Verified completed local library with filters, sort, local search, rename, delete, share,
 *   missing-file cleanup, "Download again", and multi-select mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
  viewModel: FilesViewModel? = null,
  onOpenMediaPlayer: (taskId: String) -> Unit = {},
  onOpenLocalPreview: (taskId: String) -> Unit = {},
  onDownloadAgain: (mediaId: String) -> Unit = {},
) {
  if (viewModel == null) {
    BipSavePlaceholderScreen(
      screenTag = "screen_files",
      title = stringResource(R.string.files_screen_title),
      subtitle = stringResource(R.string.files_screen_subtitle),
      emptyTitle = stringResource(R.string.files_empty_title),
      emptyBody = stringResource(R.string.files_empty_body),
      emblemContentDescription = stringResource(R.string.files_icon_description),
      icon = Icons.Outlined.FolderOpen,
    )
    return
  }

  val tasks by viewModel.tasks.collectAsStateWithLifecycle()
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val verifiedCompleted by viewModel.verifiedCompletedLibrary.collectAsStateWithLifecycle()
  val visibleCompleted by viewModel.visibleCompletedItems.collectAsStateWithLifecycle()
  val missingCompleted by viewModel.missingCompletedItems.collectAsStateWithLifecycle()
  val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
  val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val isDownloadingExpanded by viewModel.isDownloadingExpanded.collectAsStateWithLifecycle()
  val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
  val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
  val pendingRemove by viewModel.pendingRemove.collectAsStateWithLifecycle()
  val pendingRename by viewModel.pendingRename.collectAsStateWithLifecycle()
  val renameErrorRes by viewModel.renameErrorRes.collectAsStateWithLifecycle()
  val pendingBatchDelete by viewModel.pendingBatchDelete.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var sortMenuExpanded by remember { mutableStateOf(false) }

  val isSelectionMode = selectedIds.isNotEmpty()
  BackHandler(enabled = isSelectionMode) {
    viewModel.onClearSelection()
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { resId ->
      snackbarHostState.showSnackbar(context.getString(resId))
    }
  }

  val notificationsDenied =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) != PackageManager.PERMISSION_GRANTED

  val queueTasks = remember(tasks) {
    tasks.filter { it.status != DownloadTaskStatus.COMPLETED }
  }
  val hasActive = queueTasks.any { it.isActive }
  val hasPaused = queueTasks.any { it.status == DownloadTaskStatus.PAUSED }
  val availableFilters = remember(verifiedCompleted) {
    LocalLibraryHelper.availableFilters(verifiedCompleted.filterNot { it.isFileMissing })
  }

  Scaffold(
    containerColor = Color.Transparent,
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("files_snackbar_host"),
      )
    },
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = viewModel::onRefreshLibrary,
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_files"),
    ) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("files_queue_list"),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = stringResource(R.string.files_screen_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
              )
              Text(
                text = stringResource(R.string.files_queue_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }

          if (isSelectionMode) {
            item(key = "selection_bar") {
              SelectionActionBar(
                selectedCount = selectedIds.size,
                onSelectAll = viewModel::onSelectAllVisible,
                onClear = viewModel::onClearSelection,
                onShareSelected = { viewModel.onShareSelected(context) },
                onDeleteSelected = viewModel::onRequestBatchDelete,
              )
            }
          }

          if (hasActive || hasPaused) {
            item(key = "batch_controls") {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = viewModel::onPauseAll,
                  enabled = hasActive,
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("files_pause_all_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.files_action_pause_all),
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
                FilledTonalButton(
                  onClick = { viewModel.onContinueAll(context) },
                  enabled = hasPaused,
                  modifier =
                    Modifier.weight(1f).heightIn(min = 48.dp).testTag("files_continue_all_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.files_action_continue_all),
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }
            }
          }

          item(key = "policy_card") {
            QueuePolicyCard(
              prefs = prefs,
              notificationsDenied = notificationsDenied,
              onSelectMaxConcurrent = viewModel::onSetMaxConcurrent,
              onToggleMobileData = viewModel::onSetAllowMobileData,
            )
          }

          // --- Collapsible Downloading Section ---
          if (queueTasks.isNotEmpty()) {
            item(key = "downloading_header") {
              Surface(
                onClick = viewModel::onToggleDownloadingExpanded,
                shape = MaterialTheme.shapes.medium,
                color = colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("files_downloading_header"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(R.string.files_section_downloading, queueTasks.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                  )
                  Icon(
                    imageVector =
                      if (isDownloadingExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            if (isDownloadingExpanded) {
              items(items = queueTasks, key = { "q_${it.id}" }) { task ->
                DownloadTaskCard(
                  task = task,
                  onPause = { viewModel.onPauseTask(task.id) },
                  onResume = { viewModel.onResumeTask(context, task.id) },
                  onRetry = { viewModel.onRetryTask(context, task.id) },
                  onCancel = { viewModel.onCancelTask(task.id) },
                  onRemoveClick = { viewModel.onRequestRemove(task) },
                  onMarkRead = { viewModel.onMarkTaskRead(task.id) },
                )
              }
            }
          }

          // --- Completed Library Header, Search, Filter Chips, Sort ---
          item(key = "library_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text =
                  stringResource(
                    R.string.files_section_completed,
                    verifiedCompleted.count { !it.isFileMissing },
                  ),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
              )
              Box {
                IconButton(
                  onClick = { sortMenuExpanded = true },
                  modifier = Modifier.testTag("files_sort_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                    contentDescription = stringResource(R.string.files_sort_description),
                  )
                }
                DropdownMenu(
                  expanded = sortMenuExpanded,
                  onDismissRequest = { sortMenuExpanded = false },
                ) {
                  SortMenuItem(R.string.files_sort_newest, LibrarySortOrder.DATE_NEWEST, sortOrder) {
                    viewModel.onSelectSort(it)
                    sortMenuExpanded = false
                  }
                  SortMenuItem(R.string.files_sort_oldest, LibrarySortOrder.DATE_OLDEST, sortOrder) {
                    viewModel.onSelectSort(it)
                    sortMenuExpanded = false
                  }
                  SortMenuItem(R.string.files_sort_size_desc, LibrarySortOrder.SIZE_DESC, sortOrder) {
                    viewModel.onSelectSort(it)
                    sortMenuExpanded = false
                  }
                  SortMenuItem(R.string.files_sort_name, LibrarySortOrder.NAME_ASC, sortOrder) {
                    viewModel.onSelectSort(it)
                    sortMenuExpanded = false
                  }
                }
              }
            }
          }

          if (verifiedCompleted.any { !it.isFileMissing }) {
            item(key = "search_bar") {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.files_search_placeholder)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon =
                  if (searchQuery.isNotEmpty()) {
                    {
                      IconButton(
                        onClick = { viewModel.onSearchQueryChange("") },
                        modifier = Modifier.testTag("files_search_clear"),
                      ) {
                        Icon(
                          Icons.Outlined.Close,
                          contentDescription = stringResource(R.string.search_clear_description),
                        )
                      }
                    }
                  } else {
                    null
                  },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("files_search_input"),
              )
            }

            if (availableFilters.size > 1) {
              item(key = "filter_chips") {
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  availableFilters.forEach { filter ->
                    val labelRes =
                      when (filter) {
                        LibraryFilter.ALL -> R.string.files_filter_all
                        LibraryFilter.VIDEO -> R.string.format_category_video
                        LibraryFilter.AUDIO -> R.string.format_category_audio
                        LibraryFilter.IMAGE -> R.string.files_filter_image
                        LibraryFilter.OTHER -> R.string.files_filter_other
                      }
                    FilterChip(
                      selected = selectedFilter == filter,
                      onClick = { viewModel.onSelectFilter(filter) },
                      label = { Text(stringResource(labelRes)) },
                      modifier =
                        Modifier
                          .heightIn(min = 48.dp)
                          .testTag("files_filter_${filter.name.lowercase()}"),
                    )
                  }
                }
              }
            }
          }

          if (missingCompleted.isNotEmpty()) {
            items(items = missingCompleted, key = { "m_${it.task.id}" }) { missing ->
              MissingFileRow(
                item = missing,
                onCleanUp = { viewModel.onRemoveMissingRow(missing.task.id) },
              )
            }
          }

          when {
            verifiedCompleted.none { !it.isFileMissing } -> {
              item(key = "empty_completed") {
                Surface(
                  modifier = Modifier.fillMaxWidth().testTag("files_empty_completed"),
                  shape = MaterialTheme.shapes.large,
                  color = colorScheme.surface,
                  border = BorderStroke(1.dp, colorScheme.outlineVariant),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.FolderOpen,
                      contentDescription = null,
                      tint = colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(32.dp),
                    )
                    Text(
                      text = stringResource(R.string.files_empty_title),
                      style = MaterialTheme.typography.titleSmall,
                      color = colorScheme.onSurface,
                    )
                    Text(
                      text = stringResource(R.string.files_empty_body),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }

            visibleCompleted.isEmpty() -> {
              item(key = "empty_search_filter") {
                Surface(
                  modifier = Modifier.fillMaxWidth().testTag("files_no_results"),
                  shape = MaterialTheme.shapes.large,
                  color = colorScheme.surface,
                  border = BorderStroke(1.dp, colorScheme.outlineVariant),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = stringResource(R.string.files_no_search_results),
                      style = MaterialTheme.typography.bodyMedium,
                      color = colorScheme.onSurface,
                    )
                    TextButton(
                      onClick = viewModel::onClearFiltersAndSearch,
                      modifier = Modifier.heightIn(min = 48.dp).testTag("files_clear_filters_button"),
                    ) {
                      Text(stringResource(R.string.files_clear_filters))
                    }
                  }
                }
              }
            }

            else -> {
              items(items = visibleCompleted, key = { "c_${it.task.id}" }) { item ->
                val isSelected = item.task.id in selectedIds
                CompletedLibraryRow(
                  item = item,
                  isSelectionMode = isSelectionMode,
                  isSelected = isSelected,
                  onOpen = {
                    if (isSelectionMode) {
                      viewModel.onToggleSelection(item.task.id)
                    } else {
                      viewModel.onMarkTaskRead(item.task.id)
                      if (viewModel.isVideoOrAudio(item)) {
                        onOpenMediaPlayer(item.task.id)
                      } else {
                        onOpenLocalPreview(item.task.id)
                      }
                    }
                  },
                  onLongPress = { viewModel.onEnterSelection(item.task.id) },
                  onRename = { viewModel.onRequestRename(item.task) },
                  onShare = { viewModel.onShareSingle(context, item.task) },
                  onDownloadAgain = {
                    val sampleId = viewModel.resolveDownloadAgainMediaId(item.task)
                    if (sampleId != null) {
                      onDownloadAgain(sampleId)
                    }
                  },
                  onDelete = { viewModel.onRequestRemove(item.task) },
                )
              }
            }
          }

          item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }
    }
  }

  pendingRename?.let { target ->
    RenameFileDialog(
      task = target,
      errorRes = renameErrorRes,
      onConfirm = viewModel::onConfirmRename,
      onDismiss = viewModel::onDismissRename,
    )
  }

  if (pendingBatchDelete) {
    AlertDialog(
      onDismissRequest = viewModel::onDismissBatchDelete,
      modifier = Modifier.testTag("files_batch_delete_dialog"),
      title = { Text(stringResource(R.string.files_batch_delete_title, selectedIds.size)) },
      text = { Text(stringResource(R.string.files_batch_delete_body)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmBatchDelete,
          modifier = Modifier.heightIn(min = 48.dp).testTag("files_batch_delete_confirm"),
        ) {
          Text(stringResource(R.string.files_action_delete), color = colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissBatchDelete,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.confirm_download_cancel_button))
        }
      },
    )
  }

  pendingRemove?.let { target ->
    val isCompleted = target.status == DownloadTaskStatus.COMPLETED
    AlertDialog(
      onDismissRequest = viewModel::onDismissRemove,
      modifier = Modifier.testTag("files_remove_dialog"),
      title = { Text(text = stringResource(R.string.files_queue_remove_title)) },
      text = {
        Text(
          text =
            if (isCompleted) {
              stringResource(R.string.files_queue_remove_completed_body, target.title)
            } else {
              stringResource(R.string.files_queue_remove_body, target.title, target.formatLabel)
            },
        )
      },
      confirmButton = {
        TextButton(
          onClick = { viewModel.onConfirmRemove(deleteFinalFile = true) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("files_remove_confirm"),
        ) {
          Text(
            text =
              stringResource(
                if (isCompleted) R.string.files_queue_delete_with_file else R.string.confirm_download_cancel_button,
              ),
            color = colorScheme.error,
          )
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (isCompleted) {
            TextButton(
              onClick = { viewModel.onConfirmRemove(deleteFinalFile = false) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("files_remove_record_only"),
            ) {
              Text(text = stringResource(R.string.files_queue_delete_record_only))
            }
          }
          TextButton(
            onClick = viewModel::onDismissRemove,
            modifier = Modifier.heightIn(min = 48.dp).testTag("files_remove_cancel"),
          ) {
            Text(text = stringResource(R.string.duplicate_task_cancel))
          }
        }
      },
    )
  }
}

@Composable
private fun SortMenuItem(
  labelRes: Int,
  order: LibrarySortOrder,
  current: LibrarySortOrder,
  onSelect: (LibrarySortOrder) -> Unit,
) {
  DropdownMenuItem(
    text = {
      Text(
        text = stringResource(labelRes),
        color = if (order == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
      )
    },
    onClick = { onSelect(order) },
    modifier = Modifier.testTag("files_sort_${order.name.lowercase()}"),
  )
}

@Composable
private fun QueuePolicyCard(
  prefs: AppPreferences,
  notificationsDenied: Boolean,
  onSelectMaxConcurrent: (Int) -> Unit,
  onToggleMobileData: (Boolean) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("files_policy_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.files_policy_heading),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.files_policy_max_concurrent),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (AppPreferences.MIN_CONCURRENT_DOWNLOADS..AppPreferences.MAX_CONCURRENT_DOWNLOADS).forEach { value ->
            FilterChip(
              selected = prefs.maxConcurrentDownloads == value,
              onClick = { onSelectMaxConcurrent(value) },
              label = { Text(value.toString()) },
              modifier =
                Modifier.heightIn(min = 48.dp).testTag("files_max_concurrent_$value"),
            )
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.files_policy_mobile_data),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.files_policy_mobile_data_desc),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = prefs.allowMobileDataDownloads,
          onCheckedChange = onToggleMobileData,
          modifier = Modifier.testTag("files_mobile_data_switch"),
        )
      }
      if (notificationsDenied) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("files_notifications_off_hint"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.NotificationsOff,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(R.string.files_policy_notifications_off),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun DownloadTaskCard(
  task: DownloadTask,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  onRemoveClick: () -> Unit,
  onMarkRead: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isInterrupted =
    task.status == DownloadTaskStatus.PAUSED && task.errorCode == DownloadErrorCode.INTERRUPTED.code
  val statusLabel =
    when {
      task.isWaitingForNetwork -> stringResource(R.string.files_queue_status_waiting)
      isInterrupted -> stringResource(R.string.files_queue_status_interrupted)
      task.status == DownloadTaskStatus.PENDING -> stringResource(R.string.files_queue_status_pending)
      task.status == DownloadTaskStatus.PAUSED -> stringResource(R.string.files_queue_status_paused)
      task.status == DownloadTaskStatus.RUNNING -> stringResource(R.string.files_queue_status_running)
      task.status == DownloadTaskStatus.COMPLETED -> stringResource(R.string.files_queue_status_completed)
      task.status == DownloadTaskStatus.FAILED -> stringResource(R.string.files_queue_status_failed)
      task.status == DownloadTaskStatus.CANCELLED -> stringResource(R.string.files_queue_status_cancelled)
      else -> task.status.name
    }
  val statusIcon =
    when {
      task.isWaitingForNetwork -> Icons.Outlined.WifiOff
      task.status == DownloadTaskStatus.COMPLETED -> Icons.Outlined.CheckCircle
      task.status == DownloadTaskStatus.FAILED -> Icons.Outlined.ErrorOutline
      task.status == DownloadTaskStatus.PAUSED -> Icons.Outlined.Pause
      else -> Icons.Outlined.Schedule
    }
  val chipContainer =
    when {
      task.isWaitingForNetwork -> colorScheme.tertiaryContainer
      task.status == DownloadTaskStatus.COMPLETED -> colorScheme.primaryContainer
      task.status == DownloadTaskStatus.FAILED -> colorScheme.errorContainer
      task.status == DownloadTaskStatus.RUNNING -> colorScheme.primaryContainer
      else -> colorScheme.secondaryContainer
    }
  val chipContent =
    when {
      task.isWaitingForNetwork -> colorScheme.onTertiaryContainer
      task.status == DownloadTaskStatus.COMPLETED -> colorScheme.onPrimaryContainer
      task.status == DownloadTaskStatus.FAILED -> colorScheme.onErrorContainer
      task.status == DownloadTaskStatus.RUNNING -> colorScheme.onPrimaryContainer
      else -> colorScheme.onSecondaryContainer
    }

  val speedText = formatSpeedHuman(task.speedBytesPerSec)
  val progressText =
    buildString {
      if (task.totalBytes != null && task.totalBytes > 0L) {
        append("${formatBytesHuman(task.bytesDownloaded)} / ${formatBytesHuman(task.totalBytes)}")
      } else if (task.bytesDownloaded > 0L) {
        append(formatBytesHuman(task.bytesDownloaded))
      } else {
        append(stringResource(R.string.files_queue_progress_unknown))
      }
      if (task.status == DownloadTaskStatus.RUNNING && speedText.isNotEmpty()) {
        append(" • ")
        append(speedText)
      }
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("files_queue_task_${task.id}"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
    onClick = { if (task.isUnread) onMarkRead() },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = task.title,
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${task.formatLabel} • $progressText",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
          if (!task.errorMessage.isNullOrBlank()) {
            Text(
              text = task.errorMessage,
              style = MaterialTheme.typography.labelSmall,
              color = if (task.status == DownloadTaskStatus.FAILED) colorScheme.error else colorScheme.onSurfaceVariant,
            )
          }
          if (task.retryCount > 0 && task.status != DownloadTaskStatus.COMPLETED) {
            Text(
              text = stringResource(R.string.files_retry_count_note, task.retryCount, DownloadRetryPolicy.DEFAULT_MAX_AUTO_RETRIES),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
          Surface(shape = CircleShape, color = chipContainer) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(imageVector = statusIcon, contentDescription = null, tint = chipContent, modifier = Modifier.size(14.dp))
              Text(text = statusLabel, style = MaterialTheme.typography.labelSmall, color = chipContent)
            }
          }
        }
        IconButton(
          onClick = onRemoveClick,
          modifier = Modifier.testTag("files_queue_remove_${task.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.files_queue_remove_description, task.title),
            tint = colorScheme.onSurfaceVariant,
          )
        }
      }

      if (task.status == DownloadTaskStatus.RUNNING || task.status == DownloadTaskStatus.PENDING) {
        val fraction = task.progressFraction
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().testTag("files_progress_${task.id}"),
          )
        } else if (task.status == DownloadTaskStatus.RUNNING) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().testTag("files_progress_${task.id}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (DownloadStateMachine.canPause(task.status)) {
          OutlinedButton(
            onClick = onPause,
            modifier = Modifier.heightIn(min = 48.dp).testTag("files_pause_${task.id}"),
          ) {
            Icon(imageVector = Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = stringResource(R.string.files_action_pause), modifier = Modifier.padding(start = 4.dp))
          }
        }
        if (DownloadStateMachine.canResume(task.status)) {
          FilledTonalButton(
            onClick = onResume,
            modifier = Modifier.heightIn(min = 48.dp).testTag("files_resume_${task.id}"),
          ) {
            Icon(imageVector = Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = stringResource(R.string.files_action_resume), modifier = Modifier.padding(start = 4.dp))
          }
        }
        if (DownloadStateMachine.canRetry(task.status)) {
          FilledTonalButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = 48.dp).testTag("files_retry_${task.id}"),
          ) {
            Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = stringResource(R.string.files_action_retry), modifier = Modifier.padding(start = 4.dp))
          }
        }
        if (DownloadStateMachine.canCancel(task.status)) {
          TextButton(
            onClick = onCancel,
            modifier = Modifier.heightIn(min = 48.dp).testTag("files_cancel_${task.id}"),
          ) {
            Icon(imageVector = Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = stringResource(R.string.files_action_cancel), modifier = Modifier.padding(start = 4.dp))
          }
        }
      }
    }
  }
}
