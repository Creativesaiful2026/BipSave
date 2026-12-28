package com.bipsave.app.ui.sites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.model.SpeedDialSite
import com.bipsave.app.domain.util.BrowserUrlPolicy
import com.bipsave.app.ui.browser.SiteEditorDialog
import com.bipsave.app.ui.browser.SiteMonogramBadge

/**
 * Speed Dial / Sites management screen (S-11) supporting add/edit/delete,
 * long-press drag reorder, and accessible Move Up / Move Down buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedDialScreen(
  viewModel: SpeedDialViewModel,
  onNavigateBack: () -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val persistedSites by viewModel.sites.collectAsStateWithLifecycle()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val colorScheme = MaterialTheme.colorScheme

  var localSites by remember { mutableStateOf(persistedSites) }
  var draggingId by remember { mutableStateOf<Long?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  val swapThresholdPx = with(LocalDensity.current) { 78.dp.toPx() }

  LaunchedEffect(persistedSites, draggingId) {
    if (draggingId == null) {
      localSites = persistedSites
    }
  }

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      when (effect) {
        SpeedDialEffect.SiteDeleted ->
          snackbarHostState.showSnackbar(context.getString(R.string.sites_deleted_feedback))
      }
    }
  }

  BackHandler(onBack = onNavigateBack)

  Scaffold(
    containerColor = colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.sites_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("sites_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.search_back_description),
            )
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = viewModel::onOpenAddDialog,
        modifier = Modifier.testTag("sites_add_fab"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Add,
          contentDescription = stringResource(R.string.sites_add_button),
        )
      }
    },
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("sites_snackbar_host"),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_speed_dial"),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (localSites.isEmpty()) {
        SpeedDialEmptyState(onAddClick = viewModel::onOpenAddDialog)
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("sites_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "sites_subtitle") {
            Text(
              text = stringResource(R.string.sites_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(bottom = 4.dp),
            )
          }

          itemsIndexed(items = localSites, key = { _, site -> site.id }) { index, site ->
            val isDragging = draggingId == site.id
            SpeedDialSiteCard(
              site = site,
              isFirst = index == 0,
              isLast = index == localSites.lastIndex,
              isDragging = isDragging,
              dragOffsetY = if (isDragging) dragOffsetY else 0f,
              onOpen = { onOpenUrl(site.url) },
              onEdit = { viewModel.onOpenEditDialog(site) },
              onDelete = { viewModel.onRequestDelete(site) },
              onMoveUp = { viewModel.onMoveUp(site.id) },
              onMoveDown = { viewModel.onMoveDown(site.id) },
              dragModifier =
                Modifier.pointerInput(site.id) {
                  detectDragGesturesAfterLongPress(
                    onDragStart = {
                      draggingId = site.id
                      dragOffsetY = 0f
                    },
                    onDragCancel = {
                      draggingId = null
                      dragOffsetY = 0f
                      localSites = persistedSites
                    },
                    onDragEnd = {
                      val orderedIds = localSites.map { it.id }
                      draggingId = null
                      dragOffsetY = 0f
                      viewModel.persistOrder(orderedIds)
                    },
                    onDrag = { change, dragAmount ->
                      change.consume()
                      dragOffsetY += dragAmount.y
                      val currentIndex = localSites.indexOfFirst { it.id == site.id }
                      if (currentIndex == -1) return@detectDragGesturesAfterLongPress
                      if (dragOffsetY > swapThresholdPx && currentIndex < localSites.lastIndex) {
                        val updated = localSites.toMutableList()
                        val moved = updated.removeAt(currentIndex)
                        updated.add(currentIndex + 1, moved)
                        localSites = updated
                        dragOffsetY -= swapThresholdPx
                      } else if (dragOffsetY < -swapThresholdPx && currentIndex > 0) {
                        val updated = localSites.toMutableList()
                        val moved = updated.removeAt(currentIndex)
                        updated.add(currentIndex - 1, moved)
                        localSites = updated
                        dragOffsetY += swapThresholdPx
                      }
                    },
                  )
                },
            )
          }
        }
      }
    }
  }

  uiState.editor?.let { editor ->
    val errorText =
      when (editor.error) {
        SiteSaveResult.EmptyTitle -> stringResource(R.string.sites_error_empty_title)
        SiteSaveResult.InvalidUrl -> stringResource(R.string.sites_error_invalid_url)
        SiteSaveResult.DuplicateUrl -> stringResource(R.string.sites_error_duplicate)
        else -> null
      }
    SiteEditorDialog(
      dialogTitle =
        stringResource(
          if (editor.editingId == null) R.string.sites_add_button else R.string.sites_edit_title,
        ),
      initialTitle = editor.initialTitle,
      initialUrl = editor.initialUrl,
      errorText = errorText,
      onDismiss = viewModel::onDismissEditor,
      onSave = viewModel::onSaveSite,
    )
  }

  uiState.pendingDelete?.let { site ->
    AlertDialog(
      onDismissRequest = viewModel::onDismissDelete,
      modifier = Modifier.testTag("sites_delete_dialog"),
      title = { Text(text = stringResource(R.string.sites_delete_title)) },
      text = { Text(text = stringResource(R.string.sites_delete_body, site.title)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmDelete,
          modifier = Modifier.heightIn(min = 48.dp).testTag("sites_delete_confirm"),
        ) {
          Text(
            text = stringResource(R.string.action_delete),
            color = colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissDelete,
          modifier = Modifier.heightIn(min = 48.dp).testTag("sites_delete_cancel"),
        ) {
          Text(text = stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }
}

@Composable
private fun SpeedDialSiteCard(
  site: SpeedDialSite,
  isFirst: Boolean,
  isLast: Boolean,
  isDragging: Boolean,
  dragOffsetY: Float,
  onOpen: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  dragModifier: Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val dragDesc = stringResource(R.string.sites_drag_hint, site.title)

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .zIndex(if (isDragging) 1f else 0f)
        .graphicsLayer {
          translationY = dragOffsetY
          scaleX = if (isDragging) 1.02f else 1f
          scaleY = if (isDragging) 1.02f else 1f
        }
        .then(dragModifier)
        .testTag("site_card_${site.id}"),
    shape = MaterialTheme.shapes.large,
    color = if (isDragging) colorScheme.primaryContainer else colorScheme.surface,
    border =
      BorderStroke(
        width = if (isDragging) 1.5.dp else 1.dp,
        color = if (isDragging) colorScheme.primary else colorScheme.outlineVariant,
      ),
    tonalElevation = if (isDragging) 4.dp else 1.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(enabled = !isDragging, onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.DragIndicator,
          contentDescription = dragDesc,
          tint = colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp).semantics { contentDescription = dragDesc },
        )
        SiteMonogramBadge(title = site.title, url = site.url)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = site.title,
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = BrowserUrlPolicy.sanitizeForLog(site.url),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onMoveUp,
          enabled = !isFirst,
          modifier = Modifier.testTag("site_move_up_${site.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(R.string.sites_move_up_description, site.title),
          )
        }
        IconButton(
          onClick = onMoveDown,
          enabled = !isLast,
          modifier = Modifier.testTag("site_move_down_${site.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.ArrowDownward,
            contentDescription = stringResource(R.string.sites_move_down_description, site.title),
          )
        }
        IconButton(
          onClick = onEdit,
          modifier = Modifier.testTag("site_edit_${site.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.sites_edit_description, site.title),
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.testTag("site_delete_${site.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.sites_delete_description, site.title),
            tint = colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun SpeedDialEmptyState(onAddClick: () -> Unit) {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp).testTag("sites_empty_state"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Web,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = stringResource(R.string.sites_empty_title),
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.sites_empty_body),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onAddClick,
          modifier = Modifier.heightIn(min = 48.dp).testTag("sites_empty_add_button"),
        ) {
          Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = stringResource(R.string.sites_add_button))
        }
      }
    }
  }
}
