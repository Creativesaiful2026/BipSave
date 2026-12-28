package com.bipsave.app.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.HistoryDateBucket
import com.bipsave.app.domain.model.HistoryItem
import com.bipsave.app.domain.util.BrowserUrlPolicy
import com.bipsave.app.ui.browser.SiteMonogramBadge

/**
 * Date-grouped normal-tab Web History screen (S-13).
 * Supports tap to reopen in current tab, trailing button for new tab, single delete,
 * and confirmed clear-all. Incognito visits are never recorded here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebHistoryScreen(
  viewModel: WebHistoryViewModel,
  onNavigateBack: () -> Unit,
  onOpenUrl: (url: String, openInNewTab: Boolean) -> Unit,
) {
  val groups by viewModel.groupedHistory.collectAsStateWithLifecycle()
  val showClearDialog by viewModel.showClearDialog.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val colorScheme = MaterialTheme.colorScheme

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      when (effect) {
        WebHistoryEffect.HistoryCleared ->
          snackbarHostState.showSnackbar(context.getString(R.string.history_cleared_feedback))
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
            text = stringResource(R.string.history_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("history_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.search_back_description),
            )
          }
        },
        actions = {
          if (groups.isNotEmpty()) {
            IconButton(
              onClick = viewModel::onRequestClearAll,
              modifier = Modifier.testTag("history_clear_all_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteSweep,
                contentDescription = stringResource(R.string.history_clear_all),
                tint = colorScheme.error,
              )
            }
          }
        },
      )
    },
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("history_snackbar_host"),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_web_history"),
      contentAlignment = Alignment.TopCenter,
    ) {
      if (groups.isEmpty()) {
        HistoryEmptyState()
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("history_list"),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          groups.forEach { group ->
            val headerKey =
              when (val bucket = group.bucket) {
                HistoryDateBucket.Today -> "header_today"
                HistoryDateBucket.Yesterday -> "header_yesterday"
                is HistoryDateBucket.OlderDate -> "header_${bucket.formattedDate}"
              }
            item(key = headerKey) {
              val label =
                when (val bucket = group.bucket) {
                  HistoryDateBucket.Today -> stringResource(R.string.history_today)
                  HistoryDateBucket.Yesterday -> stringResource(R.string.history_yesterday)
                  is HistoryDateBucket.OlderDate -> bucket.formattedDate
                }
              Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp).semantics { heading() },
              )
            }
            items(items = group.items, key = { it.id }) { item ->
              HistoryRowCard(
                item = item,
                onOpenCurrent = { onOpenUrl(item.url, false) },
                onOpenNewTab = { onOpenUrl(item.url, true) },
                onDelete = { viewModel.onDeleteEntry(item.id) },
              )
            }
          }
        }
      }
    }
  }

  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = viewModel::onDismissClearDialog,
      modifier = Modifier.testTag("history_clear_dialog"),
      title = { Text(text = stringResource(R.string.history_clear_title)) },
      text = { Text(text = stringResource(R.string.history_clear_body)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmClearAll,
          modifier = Modifier.heightIn(min = 48.dp).testTag("history_clear_confirm"),
        ) {
          Text(text = stringResource(R.string.history_clear_all), color = colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissClearDialog,
          modifier = Modifier.heightIn(min = 48.dp).testTag("history_clear_cancel"),
        ) {
          Text(text = stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }
}

@Composable
private fun HistoryRowCard(
  item: HistoryItem,
  onOpenCurrent: () -> Unit,
  onOpenNewTab: () -> Unit,
  onDelete: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val title = BrowserUrlPolicy.displayHostOrTitle(item.title, item.url)

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("history_card_${item.id}"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable(onClick = onOpenCurrent)
          .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SiteMonogramBadge(title = title, url = item.url)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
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
      IconButton(
        onClick = onOpenNewTab,
        modifier = Modifier.testTag("history_new_tab_${item.id}"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
          contentDescription = stringResource(R.string.history_open_new_tab_description, title),
          tint = colorScheme.primary,
        )
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("history_delete_${item.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.history_delete_description, title),
          tint = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun HistoryEmptyState() {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp).testTag("history_empty_state"),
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
          imageVector = Icons.Outlined.History,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = stringResource(R.string.history_empty_title),
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.history_empty_body),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
