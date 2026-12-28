package com.bipsave.app.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.BrowserTab
import com.bipsave.app.domain.util.BrowserUrlPolicy

/**
 * Tabs switcher modal sheet showing Normal and Incognito groups separately,
 * plus new tab, new incognito tab, and close-all triggers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabsSheet(
  uiState: BrowserUiState,
  onDismiss: () -> Unit,
  onSelectTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewNormalTab: () -> Unit,
  onNewIncognitoTab: () -> Unit,
  onRequestCloseNormal: () -> Unit,
  onRequestCloseIncognito: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    modifier = Modifier.testTag("browser_tabs_sheet"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text =
          stringResource(
            R.string.browser_tabs_sheet_title,
            uiState.tabs.size,
            BrowserViewModel.MAX_TABS,
          ),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onNewNormalTab,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tabs_new_normal_button"),
        ) {
          Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = stringResource(R.string.browser_menu_new_tab), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
          onClick = onNewIncognitoTab,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tabs_new_incognito_button"),
        ) {
          Icon(imageVector = Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = stringResource(R.string.browser_group_incognito), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (uiState.incognitoTabs.isNotEmpty()) {
          item(key = "incognito_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.browser_group_incognito),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.tertiary,
              )
              TextButton(
                onClick = onRequestCloseIncognito,
                modifier = Modifier.heightIn(min = 48.dp).testTag("tabs_close_all_incognito"),
              ) {
                Text(text = stringResource(R.string.browser_menu_close_incognito))
              }
            }
          }
          items(items = uiState.incognitoTabs, key = { it.id }) { tab ->
            TabListItem(
              tab = tab,
              isSelected = tab.id == uiState.activeTabId,
              onSelect = { onSelectTab(tab.id) },
              onClose = { onCloseTab(tab.id) },
            )
          }
        }

        if (uiState.normalTabs.isNotEmpty()) {
          item(key = "normal_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.browser_group_normal),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.primary,
              )
              TextButton(
                onClick = onRequestCloseNormal,
                modifier = Modifier.heightIn(min = 48.dp).testTag("tabs_close_all_normal"),
              ) {
                Text(text = stringResource(R.string.browser_menu_close_normal))
              }
            }
          }
          items(items = uiState.normalTabs, key = { it.id }) { tab ->
            TabListItem(
              tab = tab,
              isSelected = tab.id == uiState.activeTabId,
              onSelect = { onSelectTab(tab.id) },
              onClose = { onCloseTab(tab.id) },
            )
          }
        }
      }
      Spacer(modifier = Modifier.size(12.dp))
    }
  }
}

@Composable
private fun TabListItem(
  tab: BrowserTab,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onClose: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val displayTitle =
    if (tab.title.isBlank() && tab.url.isBlank()) {
      stringResource(R.string.browser_new_tab_title)
    } else {
      BrowserUrlPolicy.displayHostOrTitle(tab.title, tab.url)
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("tab_row_${tab.id}")
        .clickable(onClick = onSelect),
    shape = MaterialTheme.shapes.medium,
    color =
      when {
        isSelected && tab.isIncognito -> colorScheme.tertiaryContainer
        isSelected -> colorScheme.primaryContainer
        else -> colorScheme.surfaceContainer
      },
    border =
      BorderStroke(
        width = if (isSelected) 1.5.dp else 1.dp,
        color =
          when {
            isSelected && tab.isIncognito -> colorScheme.tertiary
            isSelected -> colorScheme.primary
            else -> colorScheme.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (tab.isIncognito) Icons.Outlined.VisibilityOff else Icons.Outlined.Public,
        contentDescription = null,
        tint = if (tab.isIncognito) colorScheme.tertiary else colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = displayTitle,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (tab.url.isNotBlank()) {
          Text(
            text = BrowserUrlPolicy.sanitizeForLog(tab.url),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(onClick = onClose, modifier = Modifier.testTag("tab_close_${tab.id}")) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.browser_close_tab_description, displayTitle),
          tint = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * Shared Add/Edit site dialog used by both Speed Dial and Bookmarks screens.
 */
@Composable
fun SiteEditorDialog(
  dialogTitle: String,
  initialTitle: String,
  initialUrl: String,
  errorText: String?,
  onDismiss: () -> Unit,
  onSave: (String, String) -> Unit,
) {
  val titleState = androidx.compose.runtime.remember(initialTitle) {
    androidx.compose.runtime.mutableStateOf(initialTitle)
  }
  val urlState = androidx.compose.runtime.remember(initialUrl) {
    androidx.compose.runtime.mutableStateOf(initialUrl)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("site_editor_dialog"),
    title = { Text(text = dialogTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.material3.OutlinedTextField(
          value = titleState.value,
          onValueChange = { titleState.value = it },
          label = { Text(text = stringResource(R.string.sites_title_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("site_editor_title_input"),
        )
        androidx.compose.material3.OutlinedTextField(
          value = urlState.value,
          onValueChange = { urlState.value = it },
          label = { Text(text = stringResource(R.string.sites_url_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("site_editor_url_input"),
        )
        if (!errorText.isNullOrBlank()) {
          Text(
            text = errorText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("site_editor_error"),
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(titleState.value, urlState.value) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("site_editor_save"),
      ) {
        Text(text = stringResource(R.string.action_save))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("site_editor_cancel"),
      ) {
        Text(text = stringResource(R.string.clear_history_cancel))
      }
    },
  )
}

/**
 * Generated circular initial monogram icon for Speed Dial, Bookmarks, and History items
 * (never fetches or copies third-party APK icons).
 */
@Composable
fun SiteMonogramBadge(
  title: String,
  url: String,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val initial = BrowserUrlPolicy.siteInitial(title, url)
  val bucket = (title.hashCode() + url.hashCode()).mod(3)
  val (bg, fg) =
    when (bucket) {
      0 -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
      1 -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
      else -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
    }

  Surface(
    modifier = modifier.size(44.dp),
    shape = CircleShape,
    color = bg,
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = initial,
        style = MaterialTheme.typography.titleMedium,
        color = fg,
      )
    }
  }
}
