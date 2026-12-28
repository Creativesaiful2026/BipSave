package com.bipsave.app.ui.status

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.status.StatusAccessSource
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusSaveFailureReason
import com.bipsave.app.domain.status.StatusSaveOutcome
import com.bipsave.app.status.StatusSaverRepository

/**
 * Status Saver screen (S-15):
 * - Zero new permissions (reuses READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE maxSdk 32).
 * - Clearly shows active access method (MediaStore / SAF Folder / Shared Import) and OS limits.
 * - Direct save with zero ad gates; Save All with cancellation & per-item summary.
 * - ContentObserver registered strictly while started/resumed.
 */
@Composable
fun StatusSaverScreen(
  viewModel: StatusSaverViewModel,
  onPauseMainPlayer: () -> Unit,
  onOpenHelp: () -> Unit,
  onNavigateBack: () -> Unit,
) {
  BackHandler(enabled = true) {
    if (viewModel.uiState.value.viewerInitialIndex != null) {
      viewModel.closeViewer()
    } else {
      onNavigateBack()
    }
  }

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme
  val gridState = rememberLazyGridState()

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      viewModel.onPermissionResult(granted)
    }

  val safLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
      if (uri != null) {
        viewModel.onSafFolderSelected(uri, uri.lastPathSegment)
      }
    }

  // Register ContentObserver ONLY while screen is visible (ON_START..ON_STOP).
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_START -> viewModel.startObserving()
          Lifecycle.Event.ON_STOP -> viewModel.stopObserving()
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      viewModel.startObserving()
    }
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.stopObserving()
    }
  }

  val openWhatsApp: () -> Unit = {
    val launchIntent = viewModel.repository.findLaunchableWhatsAppIntent()
    if (launchIntent != null) {
      runCatching { context.startActivity(launchIntent) }
    } else {
      viewModel.onOpenWhatsAppMissing()
    }
  }

  Box(modifier = Modifier.fillMaxSize().testTag("screen_status_saver")) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Header bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier.testTag("status_saver_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.vault_cd_back),
          )
        }
        Text(
          text = stringResource(R.string.status_saver_title),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f).semantics { heading() },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (uiState.currentTabItems.isNotEmpty()) {
          IconButton(
            onClick = {
              if (uiState.isSavingAll) viewModel.cancelSaveAll() else viewModel.saveAllVisible()
            },
            modifier = Modifier.testTag("status_save_all_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Download,
              contentDescription = stringResource(R.string.status_action_save_all),
            )
          }
        }
        IconButton(
          onClick = { viewModel.refresh(isObserverTrigger = false) },
          modifier = Modifier.testTag("status_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.status_action_refresh),
          )
        }
        IconButton(
          onClick = onOpenHelp,
          modifier = Modifier.testTag("status_help_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = stringResource(R.string.status_help_title),
          )
        }
      }

      if (uiState.isLoading || uiState.isSavingAll) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      if (uiState.isSavingAll) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.status_saving_all_progress),
            style = MaterialTheme.typography.labelMedium,
          )
          TextButton(
            onClick = viewModel::cancelSaveAll,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.vault_action_cancel))
          }
        }
      }

      // Transient banner: "%d status updated"
      if (uiState.newItemsBannerCount > 0) {
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("status_updated_banner")
              .clickable { viewModel.dismissNewItemsBanner() },
          shape = MaterialTheme.shapes.medium,
          color = colorScheme.tertiaryContainer,
        ) {
          Text(
            text = stringResource(R.string.status_updated_banner, uiState.newItemsBannerCount),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.onTertiaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      // Active access method & OS limit notice
      Surface(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("status_access_info_card"),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text =
              stringResource(
                R.string.status_active_method_label,
                formatActiveSources(uiState.activeSources, uiState.selectedSafLabel),
              ),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSecondaryContainer,
          )
          Text(
            text =
              stringResource(
                if (uiState.isLegacySaveMode) {
                  R.string.status_save_dest_legacy_note
                } else {
                  R.string.status_scoped_storage_note
                },
              ),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
          )
        }
      }

      // Quick access actions row (SAF folder picker + optional runtime media grant)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { safLauncher.launch(null) },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("status_pick_saf_button"),
        ) {
          Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.size(6.dp))
          Text(stringResource(R.string.status_action_choose_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!uiState.hasPermission) {
          OutlinedButton(
            onClick = { permissionLauncher.launch(viewModel.repository.requiredMediaReadPermission()) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("status_grant_permission_button"),
          ) {
            Text(stringResource(R.string.status_action_allow_media), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        } else if (uiState.selectedSafLabel != null) {
          OutlinedButton(
            onClick = viewModel::clearSafFolder,
            modifier = Modifier.heightIn(min = 48.dp).testTag("status_clear_saf_button"),
          ) {
            Text(stringResource(R.string.cleaner_action_remove_folder))
          }
        }
      }

      if (uiState.safError) {
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("status_saf_error"),
          shape = MaterialTheme.shapes.medium,
          color = colorScheme.errorContainer.copy(alpha = 0.7f),
        ) {
          Text(
            text = stringResource(R.string.status_saf_revoked_error),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (uiState.whatsAppMissingNotice) {
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("status_whatsapp_missing_notice"),
          shape = MaterialTheme.shapes.medium,
          color = colorScheme.errorContainer.copy(alpha = 0.65f),
        ) {
          Text(
            text = stringResource(R.string.status_whatsapp_not_installed),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      // Per-item / batch feedback banner
      val outcome = uiState.lastSaveOutcome
      if (outcome != null) {
        val message = formatSaveOutcome(outcome)
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("status_save_feedback")
              .clickable { viewModel.dismissFeedback() },
          shape = MaterialTheme.shapes.medium,
          color =
            if (outcome is StatusSaveOutcome.Failed) {
              colorScheme.errorContainer.copy(alpha = 0.7f)
            } else {
              colorScheme.primaryContainer.copy(alpha = 0.75f)
            },
        ) {
          Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (outcome is StatusSaveOutcome.Failed) {
                colorScheme.onErrorContainer
              } else {
                colorScheme.onPrimaryContainer
              },
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      val batch = uiState.lastBatchSummary
      if (batch != null) {
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("status_batch_feedback")
              .clickable { viewModel.dismissFeedback() },
          shape = MaterialTheme.shapes.medium,
          color = colorScheme.primaryContainer.copy(alpha = 0.75f),
        ) {
          Text(
            text =
              stringResource(
                R.string.status_batch_summary,
                batch.savedCount,
                batch.skippedCount,
                batch.failedCount,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      // Content: empty/rationale state OR tabs + grid
      if (uiState.allItems.isEmpty() && !uiState.isLoading) {
        Box(
          modifier = Modifier.fillMaxWidth().weight(1f),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .testTag("status_empty_state"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.PhotoLibrary,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(48.dp),
            )
            Text(
              text = stringResource(R.string.status_empty_title),
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center,
            )
            Text(
              text = stringResource(R.string.status_empty_body),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            if (uiState.permissionDeniedOnce && !uiState.hasPermission) {
              OutlinedButton(
                onClick = {
                  val intent =
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                      data = Uri.fromParts("package", context.packageName, null)
                    }
                  runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text(stringResource(R.string.photo_clean_action_open_settings))
              }
            }
            OutlinedButton(
              onClick = openWhatsApp,
              modifier = Modifier.heightIn(min = 48.dp).testTag("status_open_whatsapp_empty"),
            ) {
              Text(stringResource(R.string.status_action_open_whatsapp))
            }
            TextButton(
              onClick = onOpenHelp,
              modifier = Modifier.heightIn(min = 48.dp).testTag("status_how_to_empty"),
            ) {
              Text(stringResource(R.string.status_help_title))
            }
          }
        }
      } else {
        PrimaryTabRow(
          selectedTabIndex = if (uiState.selectedTab == StatusTab.IMAGES) 0 else 1,
          modifier = Modifier.fillMaxWidth().testTag("status_tabs"),
        ) {
          Tab(
            selected = uiState.selectedTab == StatusTab.IMAGES,
            onClick = { viewModel.selectTab(StatusTab.IMAGES) },
            text = { Text(stringResource(R.string.status_tab_images, uiState.images.size)) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("status_tab_images"),
          )
          Tab(
            selected = uiState.selectedTab == StatusTab.VIDEOS,
            onClick = { viewModel.selectTab(StatusTab.VIDEOS) },
            text = { Text(stringResource(R.string.status_tab_videos, uiState.videos.size)) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("status_tab_videos"),
          )
        }

        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 140.dp),
          state = gridState,
          contentPadding = PaddingValues(16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().weight(1f).testTag("status_grid"),
        ) {
          items(items = uiState.currentTabItems, key = { it.uriString }) { item ->
            StatusMediaTile(
              item = item,
              isSaved = item.uriString in uiState.savedKeys,
              isSaving = item.id in uiState.savingItemIds,
              repository = viewModel.repository,
              onClick = { viewModel.openViewer(item) },
              onSave = { viewModel.saveItem(item) },
            )
          }
        }
      }
    }

    // Full-screen swipeable viewer overlay preserving grid scroll underneath
    val viewerIndex = uiState.viewerInitialIndex
    if (viewerIndex != null && uiState.viewerItems.isNotEmpty()) {
      StatusViewerOverlay(
        items = uiState.viewerItems,
        initialIndex = viewerIndex,
        savedKeys = uiState.savedKeys,
        savingItemIds = uiState.savingItemIds,
        repository = viewModel.repository,
        onPauseMainPlayer = onPauseMainPlayer,
        onSaveItem = viewModel::saveItem,
        onClose = viewModel::closeViewer,
      )
    }
  }
}

@Composable
private fun StatusMediaTile(
  item: StatusMediaItem,
  isSaved: Boolean,
  isSaving: Boolean,
  repository: StatusSaverRepository,
  onClick: () -> Unit,
  onSave: () -> Unit,
) {
  var thumbnail by remember(item.uriString) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(item.uriString) {
    thumbnail = repository.loadThumbnail(item.uriString, item.mediaType, maxSizePx = 360)
  }

  DisposableEffect(item.uriString) {
    onDispose {
      thumbnail?.let { if (!it.isRecycled) it.recycle() }
      thumbnail = null
    }
  }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .testTag("status_tile_${item.id}")
        .clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      val bmp = thumbnail
      if (bmp != null && !bmp.isRecycled) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = item.displayName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Icon(
          imageVector =
            if (item.mediaType == StatusMediaType.VIDEO) {
              Icons.Outlined.PlayCircleOutline
            } else {
              Icons.Outlined.BrokenImage
            },
          contentDescription = item.displayName,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(36.dp).align(Alignment.Center),
        )
      }

      if (item.mediaType == StatusMediaType.VIDEO) {
        Icon(
          imageVector = Icons.Outlined.PlayCircleOutline,
          contentDescription = null,
          tint = Color.White,
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
              .background(Color.Black.copy(alpha = 0.5f), MaterialTheme.shapes.small)
              .padding(3.dp)
              .size(20.dp),
        )
      }

      IconButton(
        onClick = onSave,
        enabled = !isSaving,
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(2.dp)
            .testTag("status_tile_save_${item.id}"),
      ) {
        Box(
          modifier =
            Modifier
              .size(34.dp)
              .background(Color.Black.copy(alpha = 0.62f), MaterialTheme.shapes.small),
          contentAlignment = Alignment.Center,
        ) {
          when {
            isSaving -> CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            isSaved -> Icon(Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.status_saved_badge), tint = Color(0xFF4ADE80), modifier = Modifier.size(20.dp))
            else -> Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.status_action_save), tint = Color.White, modifier = Modifier.size(20.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun formatActiveSources(
  sources: Set<StatusAccessSource>,
  safLabel: String?,
): String {
  if (sources.isEmpty() && safLabel == null) {
    return stringResource(R.string.status_method_none)
  }
  val labels = mutableListOf<String>()
  if (StatusAccessSource.MEDIA_STORE_ALL in sources) labels.add(stringResource(R.string.status_method_mediastore_all))
  if (StatusAccessSource.MEDIA_STORE_IMAGES in sources) labels.add(stringResource(R.string.status_method_mediastore_images))
  if (StatusAccessSource.SAF_TREE in sources || safLabel != null) labels.add(stringResource(R.string.status_method_saf))
  if (StatusAccessSource.SHARED_IMPORT in sources) labels.add(stringResource(R.string.status_method_share_import))
  return labels.joinToString(" • ")
}

@Composable
private fun formatSaveOutcome(outcome: StatusSaveOutcome): String =
  when (outcome) {
    is StatusSaveOutcome.Saved ->
      stringResource(R.string.status_save_success, outcome.savedFileName, outcome.destinationLabel)
    is StatusSaveOutcome.SkippedDuplicate ->
      stringResource(R.string.status_save_duplicate_skipped, outcome.displayName)
    is StatusSaveOutcome.Failed ->
      when (outcome.reason) {
        StatusSaveFailureReason.INVALID_SOURCE -> stringResource(R.string.status_err_invalid_source)
        StatusSaveFailureReason.ZERO_BYTE_OR_CORRUPT -> stringResource(R.string.status_err_corrupt)
        StatusSaveFailureReason.UNSUPPORTED_MIME -> stringResource(R.string.status_err_unsupported)
        StatusSaveFailureReason.PERMISSION_REVOKED -> stringResource(R.string.status_err_permission)
        StatusSaveFailureReason.LOW_STORAGE -> stringResource(R.string.status_err_low_storage)
        StatusSaveFailureReason.READ_ONLY_OR_IO -> stringResource(R.string.status_err_io)
        StatusSaveFailureReason.ALREADY_IN_PROGRESS -> stringResource(R.string.status_err_in_progress)
      }
  }
