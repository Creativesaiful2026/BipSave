package com.bipsave.app.ui.cleaner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.cleaner.CleanerPolicy
import com.bipsave.app.domain.cleaner.DuplicateGroup
import com.bipsave.app.domain.cleaner.PhotoCleanPolicy
import com.bipsave.app.domain.cleaner.PhotoCleanTab
import com.bipsave.app.domain.cleaner.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PhotoCleanScreen(
  viewModel: PhotoCleanViewModel,
  onNavigateBack: () -> Unit,
) {
  BackHandler { onNavigateBack() }
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme

  val readPermission =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.READ_MEDIA_IMAGES
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }

  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, readPermission) == PackageManager.PERMISSION_GRANTED,
    )
  }
  var permissionDenied by remember { mutableStateOf(false) }
  var showConfirmDeleteDialog by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      hasPermission = granted
      permissionDenied = !granted
      if (granted) {
        viewModel.scanMediaStore()
      }
    }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.inspectPickedPhotos(uris)
      }
    }

  val systemDeleteLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
      viewModel.onSystemDeleteCompleted(activityResult.resultCode == Activity.RESULT_OK)
    }

  Column(modifier = Modifier.fillMaxSize().testTag("screen_photo_clean")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onNavigateBack,
        modifier = Modifier.testTag("photo_clean_back_button"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.photo_clean_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
    }

    if (uiState.isScanning) {
      if (uiState.scanProgressTotal > 0) {
        LinearProgressIndicator(
          progress = { uiState.scanProgressDone.toFloat() / uiState.scanProgressTotal.toFloat() },
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }

    if (!hasPermission && !uiState.hasScanned) {
      PhotoCleanPermissionRationale(
        permissionDenied = permissionDenied,
        onGrantAndScan = { permissionLauncher.launch(readPermission) },
        onPickPhotosInstead = {
          photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
          )
        },
        onOpenAppSettings = {
          val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = Uri.fromParts("package", context.packageName, null)
            }
          runCatching { context.startActivity(intent) }
        },
      )
      return
    }

    PrimaryTabRow(selectedTabIndex = uiState.activeTab.ordinal) {
      Tab(
        selected = uiState.activeTab == PhotoCleanTab.EXACT_DUPLICATES,
        onClick = { viewModel.setTab(PhotoCleanTab.EXACT_DUPLICATES) },
        modifier = Modifier.testTag("photo_clean_tab_duplicates"),
        text = { Text(stringResource(R.string.photo_clean_tab_duplicates, uiState.duplicateGroups.size)) },
      )
      Tab(
        selected = uiState.activeTab == PhotoCleanTab.SCREENSHOTS,
        onClick = { viewModel.setTab(PhotoCleanTab.SCREENSHOTS) },
        modifier = Modifier.testTag("photo_clean_tab_screenshots"),
        text = { Text(stringResource(R.string.photo_clean_tab_screenshots, uiState.screenshots.size)) },
      )
      Tab(
        selected = uiState.activeTab == PhotoCleanTab.LARGE_PHOTOS,
        onClick = { viewModel.setTab(PhotoCleanTab.LARGE_PHOTOS) },
        modifier = Modifier.testTag("photo_clean_tab_large"),
        text = { Text(stringResource(R.string.photo_clean_tab_large, uiState.largePhotos.size)) },
      )
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("photo_clean_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "scan_controls") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (hasPermission) {
              OutlinedButton(
                onClick = viewModel::scanMediaStore,
                enabled = !uiState.isScanning,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("photo_clean_rescan_button"),
              ) {
                Text(stringResource(R.string.photo_clean_action_rescan))
              }
            }
            OutlinedButton(
              onClick = {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              enabled = !uiState.isScanning,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("photo_clean_picker_button"),
            ) {
              Text(stringResource(R.string.photo_clean_action_pick_photos))
            }
          }
        }

        if (uiState.usedPhotoPickerMode) {
          item(key = "picker_notice") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.secondaryContainer.copy(alpha = 0.55f),
            ) {
              Text(
                text = stringResource(R.string.photo_clean_picker_mode_notice),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        if (uiState.guardWarningMessage == "KEEP_ONE_REQUIRED") {
          item(key = "guard_warning") {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("photo_clean_guard_warning"),
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.errorContainer.copy(alpha = 0.75f),
            ) {
              Text(
                text = stringResource(R.string.photo_clean_keep_one_warning),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        val statusMsg = uiState.statusMessage
        if (statusMsg != null) {
          item(key = "status_msg") {
            val formatted =
              when {
                statusMsg == "DELETE_CANCELLED" -> stringResource(R.string.photo_clean_delete_cancelled)
                statusMsg.startsWith("RESULT:") -> {
                  val parts = statusMsg.split(":")
                  val deleted = parts.getOrNull(1)?.toIntOrNull() ?: 0
                  val failed = parts.getOrNull(2)?.toIntOrNull() ?: 0
                  val freed = parts.getOrNull(3)?.toLongOrNull() ?: 0L
                  stringResource(
                    R.string.photo_clean_delete_result,
                    deleted,
                    CleanerPolicy.formatBytes(freed),
                    failed,
                  )
                }
                else -> statusMsg
              }
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("photo_clean_status_card"),
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.primaryContainer.copy(alpha = 0.65f),
            ) {
              Text(
                text = formatted,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        when (uiState.activeTab) {
          PhotoCleanTab.EXACT_DUPLICATES -> {
            val paged = PhotoCleanPolicy.paginate(uiState.duplicateGroups, uiState.pagesShown)
            if (paged.isEmpty() && !uiState.isScanning) {
              item(key = "empty_dup") {
                EmptyPhotoState(stringResource(R.string.photo_clean_empty_duplicates))
              }
            } else {
              items(items = paged, key = { it.sha256 }) { group ->
                DuplicateGroupCard(
                  group = group,
                  selectedIds = uiState.selectedIds,
                  onToggleItem = viewModel::toggleItemSelection,
                )
              }
              if (paged.size < uiState.duplicateGroups.size) {
                item(key = "load_more_dup") {
                  OutlinedButton(
                    onClick = viewModel::loadMore,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  ) {
                    Text(stringResource(R.string.photo_clean_load_more))
                  }
                }
              }
            }
          }
          PhotoCleanTab.SCREENSHOTS -> {
            val paged = PhotoCleanPolicy.paginate(uiState.screenshots, uiState.pagesShown)
            if (paged.isEmpty() && !uiState.isScanning) {
              item(key = "empty_shots") {
                EmptyPhotoState(stringResource(R.string.photo_clean_empty_screenshots))
              }
            } else {
              items(items = paged, key = { it.id }) { item ->
                PhotoCleanItemRow(
                  item = item,
                  selected = item.id in uiState.selectedIds,
                  onToggle = { viewModel.toggleItemSelection(item.id) },
                )
              }
              if (paged.size < uiState.screenshots.size) {
                item(key = "load_more_shots") {
                  OutlinedButton(
                    onClick = viewModel::loadMore,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  ) {
                    Text(stringResource(R.string.photo_clean_load_more))
                  }
                }
              }
            }
          }
          PhotoCleanTab.LARGE_PHOTOS -> {
            val paged = PhotoCleanPolicy.paginate(uiState.largePhotos, uiState.pagesShown)
            if (paged.isEmpty() && !uiState.isScanning) {
              item(key = "empty_large") {
                EmptyPhotoState(stringResource(R.string.photo_clean_empty_large))
              }
            } else {
              items(items = paged, key = { it.id }) { item ->
                PhotoCleanItemRow(
                  item = item,
                  selected = item.id in uiState.selectedIds,
                  onToggle = { viewModel.toggleItemSelection(item.id) },
                )
              }
              if (paged.size < uiState.largePhotos.size) {
                item(key = "load_more_large") {
                  OutlinedButton(
                    onClick = viewModel::loadMore,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  ) {
                    Text(stringResource(R.string.photo_clean_load_more))
                  }
                }
              }
            }
          }
        }
      }
    }

    val selectedCount = uiState.selectedIds.size
    val canDeleteDirect = uiState.selectedItems.any { it.supportsDirectMediaStoreDelete }
    if (selectedCount > 0) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 2.dp,
        color = colorScheme.surface,
      ) {
        Button(
          onClick = { showConfirmDeleteDialog = true },
          enabled = canDeleteDirect && !uiState.isScanning,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .heightIn(min = 48.dp)
              .testTag("photo_clean_delete_button"),
        ) {
          Text(
            stringResource(
              R.string.photo_clean_action_delete_selected,
              selectedCount,
              CleanerPolicy.formatBytes(uiState.selectedBytes),
            ),
          )
        }
      }
    }
  }

  if (showConfirmDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showConfirmDeleteDialog = false },
      modifier = Modifier.testTag("photo_clean_confirm_dialog"),
      title = { Text(stringResource(R.string.photo_clean_confirm_title)) },
      text = {
        Text(
          stringResource(
            R.string.photo_clean_confirm_body,
            uiState.selectedIds.size,
            CleanerPolicy.formatBytes(uiState.selectedBytes),
          ),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showConfirmDeleteDialog = false
            val sender = viewModel.prepareSystemDeleteRequest()
            if (sender != null) {
              runCatching {
                systemDeleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
              }
            } else {
              viewModel.deleteSelectedLegacy()
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("photo_clean_confirm_yes"),
        ) {
          Text(stringResource(R.string.photo_clean_confirm_yes))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showConfirmDeleteDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_action_cancel))
        }
      },
    )
  }
}

@Composable
private fun PhotoCleanPermissionRationale(
  permissionDenied: Boolean,
  onGrantAndScan: () -> Unit,
  onPickPhotosInstead: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(24.dp)
        .testTag("photo_clean_rationale"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Outlined.PhotoLibrary,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(56.dp),
    )
    Spacer(modifier = Modifier.size(16.dp))
    Text(
      text = stringResource(R.string.photo_clean_rationale_title),
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.size(8.dp))
    Text(
      text =
        if (permissionDenied) {
          stringResource(R.string.photo_clean_denied_guidance)
        } else {
          stringResource(R.string.photo_clean_rationale_body)
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.size(20.dp))
    Button(
      onClick = onGrantAndScan,
      modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).heightIn(min = 48.dp).testTag("photo_clean_grant_button"),
    ) {
      Text(stringResource(R.string.photo_clean_action_grant_scan))
    }
    Spacer(modifier = Modifier.size(10.dp))
    OutlinedButton(
      onClick = onPickPhotosInstead,
      modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).heightIn(min = 48.dp).testTag("photo_clean_picker_fallback"),
    ) {
      Text(stringResource(R.string.photo_clean_action_pick_photos))
    }
    if (permissionDenied) {
      Spacer(modifier = Modifier.size(8.dp))
      TextButton(
        onClick = onOpenAppSettings,
        modifier = Modifier.heightIn(min = 48.dp).testTag("photo_clean_open_settings"),
      ) {
        Text(stringResource(R.string.photo_clean_action_open_settings))
      }
    }
  }
}

@Composable
private fun DuplicateGroupCard(
  group: DuplicateGroup,
  selectedIds: Set<Long>,
  onToggleItem: (Long) -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("photo_dup_group_${group.sha256.take(8)}"),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text =
          stringResource(
            R.string.photo_clean_dup_group_header,
            group.items.size,
            CleanerPolicy.formatBytes(group.reclaimableBytes),
          ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      group.items.forEach { item ->
        PhotoCleanItemRow(
          item = item,
          selected = item.id in selectedIds,
          onToggle = { onToggleItem(item.id) },
          badgeText =
            if (item.id !in selectedIds) {
              stringResource(R.string.photo_clean_badge_keep)
            } else {
              stringResource(R.string.photo_clean_badge_delete)
            },
        )
      }
    }
  }
}

@Composable
private fun PhotoCleanItemRow(
  item: PhotoItem,
  selected: Boolean,
  onToggle: () -> Unit,
  badgeText: String? = null,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clickable(onClick = onToggle)
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Checkbox(checked = selected, onCheckedChange = { onToggle() })
    PhotoThumbnail(uriString = item.uriString, contentDescription = item.displayName)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = item.displayName,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          if (badgeText != null) {
            "${CleanerPolicy.formatBytes(item.sizeBytes)} • $badgeText"
          } else {
            CleanerPolicy.formatBytes(item.sizeBytes)
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun PhotoThumbnail(
  uriString: String,
  contentDescription: String,
) {
  val context = LocalContext.current
  var bitmap by remember(uriString) { mutableStateOf<Bitmap?>(null) }

  DisposableEffect(uriString) {
    onDispose {
      bitmap?.recycle()
      bitmap = null
    }
  }

  LaunchedEffect(uriString) {
    bitmap = withContext(Dispatchers.IO) { loadCompactThumbnail(context, Uri.parse(uriString)) }
  }

  if (bitmap != null) {
    Image(
      bitmap = bitmap!!.asImageBitmap(),
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small),
    )
  } else {
    Box(
      modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Outlined.BrokenImage,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun EmptyPhotoState(message: String) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.PhotoLibrary,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(40.dp),
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

private fun loadCompactThumbnail(context: Context, uri: Uri): Bitmap? =
  runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      context.contentResolver.loadThumbnail(uri, Size(144, 144), null)
    } else {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
      }
      var sample = 1
      while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 288) {
        sample *= 2
      }
      val opts = BitmapFactory.Options().apply { inSampleSize = sample }
      context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, opts)
      }
    }
  }.getOrNull()
