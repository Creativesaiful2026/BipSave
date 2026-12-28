package com.bipsave.app.ui.bookmarks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.BookmarkItem
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.util.BrowserUrlPolicy
import com.bipsave.app.ui.browser.SiteEditorDialog
import com.bipsave.app.ui.browser.SiteMonogramBadge

/**
 * Bookmarks management screen (S-12) with reactive updates, CRUD, duplicate checks,
 * and one-tap promotion to Speed Dial.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
  viewModel: BookmarksViewModel,
  onNavigateBack: () -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val colorScheme = MaterialTheme.colorScheme

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      val message =
        when (effect) {
          BookmarksEffect.BookmarkDeleted -> context.getString(R.string.bookmarks_deleted_feedback)
          BookmarksEffect.AddedToSpeedDial -> context.getString(R.string.browser_speed_dial_added)
          BookmarksEffect.SpeedDialDuplicate -> context.getString(R.string.browser_site_already_exists)
        }
      snackbarHostState.showSnackbar(message)
    }
  }

  BackHandler(onBack = onNavigateBack)

  Scaffold(
    containerColor = colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.bookmarks_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("bookmarks_back_button"),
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
        modifier = Modifier.testTag("bookmarks_add_fab"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Add,
          contentDescription = stringResource(R.string.bookmarks_add_button),
        )
      }
    },
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("bookmarks_snackbar_host"),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_bookmarks"),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (bookmarks.isEmpty()) {
        BookmarksEmptyState(onAddClick = viewModel::onOpenAddDialog)
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("bookmarks_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(items = bookmarks, key = { it.id }) { item ->
            BookmarkCard(
              item = item,
              onOpen = { onOpenUrl(item.url) },
              onAddToSpeedDial = { viewModel.onAddToSpeedDial(item) },
              onEdit = { viewModel.onOpenEditDialog(item) },
              onDelete = { viewModel.onRequestDelete(item) },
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
        SiteSaveResult.DuplicateUrl -> stringResource(R.string.bookmarks_already_exists)
        else -> null
      }
    SiteEditorDialog(
      dialogTitle =
        stringResource(
          if (editor.editingId == null) R.string.bookmarks_add_button else R.string.bookmarks_edit_title,
        ),
      initialTitle = editor.initialTitle,
      initialUrl = editor.initialUrl,
      errorText = errorText,
      onDismiss = viewModel::onDismissEditor,
      onSave = viewModel::onSaveBookmark,
    )
  }

  uiState.pendingDelete?.let { item ->
    AlertDialog(
      onDismissRequest = viewModel::onDismissDelete,
      modifier = Modifier.testTag("bookmarks_delete_dialog"),
      title = { Text(text = stringResource(R.string.bookmarks_delete_title)) },
      text = { Text(text = stringResource(R.string.bookmarks_delete_body, item.title)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmDelete,
          modifier = Modifier.heightIn(min = 48.dp).testTag("bookmarks_delete_confirm"),
        ) {
          Text(text = stringResource(R.string.action_delete), color = colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissDelete,
          modifier = Modifier.heightIn(min = 48.dp).testTag("bookmarks_delete_cancel"),
        ) {
          Text(text = stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }
}

@Composable
private fun BookmarkCard(
  item: BookmarkItem,
  onOpen: () -> Unit,
  onAddToSpeedDial: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("bookmark_card_${item.id}"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
    tonalElevation = 1.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SiteMonogramBadge(title = item.title, url = item.url)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = BrowserUrlPolicy.sanitizeForLog(item.url),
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
          onClick = onAddToSpeedDial,
          modifier = Modifier.testTag("bookmark_speed_dial_${item.id}"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.AddToHomeScreen,
            contentDescription = stringResource(R.string.bookmarks_add_to_speed_dial_description, item.title),
            tint = colorScheme.primary,
          )
        }
        IconButton(
          onClick = onEdit,
          modifier = Modifier.testTag("bookmark_edit_${item.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.sites_edit_description, item.title),
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.testTag("bookmark_delete_${item.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.sites_delete_description, item.title),
            tint = colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun BookmarksEmptyState(onAddClick: () -> Unit) {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp).testTag("bookmarks_empty_state"),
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
          imageVector = Icons.Outlined.Bookmarks,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = stringResource(R.string.bookmarks_empty_title),
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.bookmarks_empty_body),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onAddClick,
          modifier = Modifier.heightIn(min = 48.dp).testTag("bookmarks_empty_add_button"),
        ) {
          Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = stringResource(R.string.bookmarks_add_button))
        }
      }
    }
  }
}
