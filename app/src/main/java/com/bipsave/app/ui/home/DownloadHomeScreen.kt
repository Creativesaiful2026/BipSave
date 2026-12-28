package com.bipsave.app.ui.home

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.FeedCardItem
import com.bipsave.app.domain.model.OwnMediaItem
import com.bipsave.app.domain.model.SampleManifestEntry
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.ui.components.BipSaveBrandEmblem
import com.bipsave.app.ui.components.BipSaveSearchField
import com.bipsave.app.ui.components.MediaPlaceholderDetailSheet
import com.bipsave.app.ui.components.PasteLinkResultSheet
import com.bipsave.app.ui.components.SampleMediaArtwork
import com.bipsave.app.ui.theme.BipSaveThemeTokens

/**
 * Download/Home destination (S-01/S-02): branded header, search bar, explicit tap-only Paste link
 * action, recent searches (max 10), hot searches, and local pull-to-refresh sample feed.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadHomeScreen(
  viewModel: DownloadHomeViewModel,
  isLocalProfileActive: Boolean,
  sampleItems: List<OwnMediaItem> = emptyList(),
  onNavigateToSearch: (String) -> Unit,
  onOpenBrowser: () -> Unit = {},
  onOpenSites: () -> Unit = {},
  onOpenBookmarks: () -> Unit = {},
  onOpenHistory: () -> Unit = {},
  onOpenPlayer: (String) -> Unit = {},
  onDownloadSample: (String) -> Unit = {},
  onPlaySampleForCard: ((cardId: String, isAudioHint: Boolean) -> Unit)? = null,
  onDownloadSampleForCard: ((cardId: String, isAudioHint: Boolean) -> Unit)? = null,
  onChooseFormatForManifest: ((SampleManifestEntry) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val snackbarHostState = remember { SnackbarHostState() }
  val colorScheme = MaterialTheme.colorScheme
  val extended = BipSaveThemeTokens.extendedColors

  LaunchedEffect(viewModel, context) {
    viewModel.events.collect { event ->
      val message =
        when (event) {
          HomeFeedbackEvent.ClipboardEmpty -> context.getString(R.string.paste_clipboard_empty)
          HomeFeedbackEvent.ClipboardInvalid -> context.getString(R.string.paste_clipboard_invalid)
          is HomeFeedbackEvent.ClipboardUnsupportedScheme ->
            context.getString(R.string.paste_clipboard_unsupported_scheme, event.scheme)
          HomeFeedbackEvent.HistoryCleared -> context.getString(R.string.clear_history_done)
          HomeFeedbackEvent.RefreshFailed -> context.getString(R.string.feed_error_body)
        }
      snackbarHostState.showSnackbar(message)
    }
  }

  val primaryGlow = colorScheme.primary.copy(alpha = if (extended.isDark) 0.14f else 0.08f)
  val secondaryGlow = colorScheme.secondary.copy(alpha = if (extended.isDark) 0.10f else 0.15f)

  Scaffold(
    containerColor = Color.Transparent,
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("home_snackbar_host"),
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .testTag("screen_download_home")
          .drawBehind {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(secondaryGlow, Color.Transparent),
                  center = Offset(size.width * 0.90f, size.height * 0.06f),
                  radius = size.maxDimension * 0.40f,
                ),
              center = Offset(size.width * 0.90f, size.height * 0.06f),
              radius = size.maxDimension * 0.40f,
            )
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(primaryGlow, Color.Transparent),
                  center = Offset(size.width * 0.10f, size.height * 0.24f),
                  radius = size.maxDimension * 0.34f,
                ),
              center = Offset(size.width * 0.10f, size.height * 0.24f),
              radius = size.maxDimension * 0.34f,
            )
          },
      contentAlignment = Alignment.TopCenter,
    ) {
      PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = viewModel::onRefreshFeed,
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("home_pull_to_refresh"),
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("home_feed_list"),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Branded header
          item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                BipSaveBrandEmblem(
                  size = 48.dp,
                  contentDescription = stringResource(R.string.home_icon_description),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.home_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                  )
                  Text(
                    text = stringResource(R.string.home_screen_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                  )
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                HomeBadgePill(
                  text = stringResource(R.string.badge_ad_free),
                  containerColor = colorScheme.primaryContainer,
                  contentColor = colorScheme.onPrimaryContainer,
                )
                if (isLocalProfileActive) {
                  HomeBadgePill(
                    text = stringResource(R.string.badge_local_profile),
                    containerColor = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                  )
                }
                HomeBadgePill(
                  text = stringResource(R.string.badge_sample_preview),
                  containerColor = colorScheme.tertiaryContainer,
                  contentColor = colorScheme.onTertiaryContainer,
                )
              }
            }
          }

          // Search box + explicit Paste link button
          item(key = "search_and_paste") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              BipSaveSearchField(
                query = uiState.searchQuery,
                onQueryChange = viewModel::onSearchQueryChanged,
                onSubmit = {
                  val submitted = viewModel.submitSearch()
                  if (submitted != null) {
                    keyboardController?.hide()
                    onNavigateToSearch(submitted)
                  }
                },
                placeholderText = stringResource(R.string.search_field_placeholder),
                fieldTestTag = "home_search_input",
                submitTestTag = "home_search_submit",
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FilledTonalButton(
                  onClick = {
                    val clipboardText = readClipboardTextOnTap(context)
                    viewModel.onClipboardTextPasted(clipboardText)
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("home_paste_link_button"),
                  shape = MaterialTheme.shapes.large,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(text = stringResource(R.string.paste_link_button))
                }

                Text(
                  text = stringResource(R.string.paste_link_hint),
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          // Phase 2 quick access bar (Browser, Sites, Bookmarks, History)
          item(key = "quick_access") {
            QuickAccessRow(
              onOpenBrowser = onOpenBrowser,
              onOpenSites = onOpenSites,
              onOpenBookmarks = onOpenBookmarks,
              onOpenHistory = onOpenHistory,
            )
          }

          // Phase 3 authorised sample media player triggers (MP4, MP3, HLS)
          if (sampleItems.isNotEmpty()) {
            item(key = "sample_player") {
              SamplePlayerSection(
                sampleItems = sampleItems,
                onOpenPlayer = onOpenPlayer,
                onDownloadSample = onDownloadSample,
              )
            }
          }

          // Recent searches (max 10, newest first, delete one, clear all with confirmation)
          item(key = "recent_searches") {
            RecentSearchesCard(
              recentSearches = recentSearches,
              onItemClick = { query ->
                val submitted = viewModel.submitSearch(query)
                if (submitted != null) {
                  keyboardController?.hide()
                  onNavigateToSearch(submitted)
                }
              },
              onDeleteItem = viewModel::onDeleteRecentSearch,
              onClearAllClick = viewModel::onRequestClearAllHistory,
            )
          }

          // Hot searches
          item(key = "hot_searches") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = stringResource(R.string.hot_searches_heading),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
              )
              if (uiState.hotSearches.isEmpty()) {
                Text(
                  text = stringResource(R.string.hot_searches_empty),
                  style = MaterialTheme.typography.bodyMedium,
                  color = colorScheme.onSurfaceVariant,
                )
              } else {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.testTag("hot_searches_container"),
                ) {
                  uiState.hotSearches.forEachIndexed { index, topic ->
                    SuggestionChip(
                      onClick = {
                        val submitted = viewModel.submitSearch(topic)
                        if (submitted != null) {
                          keyboardController?.hide()
                          onNavigateToSearch(submitted)
                        }
                      },
                      label = { Text(text = topic, style = MaterialTheme.typography.labelLarge) },
                      modifier =
                        Modifier.heightIn(min = 48.dp).testTag("hot_search_chip_$index"),
                    )
                  }
                }
              }
            }
          }

          // Feed section header
          item(key = "feed_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.feed_section_heading),
                  style = MaterialTheme.typography.titleMedium,
                  color = colorScheme.onBackground,
                  modifier = Modifier.semantics { heading() },
                )
                Text(
                  text = stringResource(R.string.feed_section_caption),
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = viewModel::onRefreshFeed,
                modifier = Modifier.testTag("home_feed_refresh_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Refresh,
                  contentDescription = stringResource(R.string.action_refresh),
                  tint = colorScheme.primary,
                )
              }
            }
          }

          // Feed state content
          when (val feedState = uiState.feedState) {
            HomeFeedState.Loading -> {
              item(key = "feed_loading") {
                Surface(
                  modifier =
                    Modifier.fillMaxWidth()
                      .testTag("home_feed_loading")
                      .semantics { liveRegion = LiveRegionMode.Polite },
                  shape = MaterialTheme.shapes.large,
                  color = colorScheme.surface,
                  border = BorderStroke(1.dp, colorScheme.outlineVariant),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(24.dp),
                      strokeWidth = 2.5.dp,
                    )
                    Text(
                      text = stringResource(R.string.feed_loading),
                      style = MaterialTheme.typography.bodyMedium,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }

            HomeFeedState.Empty -> {
              item(key = "feed_empty") {
                HomeStateMessageCard(
                  icon = Icons.Outlined.SearchOff,
                  title = stringResource(R.string.feed_empty_title),
                  body = stringResource(R.string.feed_empty_body),
                  actionLabel = stringResource(R.string.action_refresh),
                  onAction = viewModel::onRefreshFeed,
                  testTag = "home_feed_empty",
                )
              }
            }

            HomeFeedState.Error -> {
              item(key = "feed_error") {
                HomeStateMessageCard(
                  icon = Icons.Outlined.ErrorOutline,
                  title = stringResource(R.string.feed_error_title),
                  body = stringResource(R.string.feed_error_body),
                  actionLabel = stringResource(R.string.action_retry),
                  onAction = viewModel::onRetryFeed,
                  testTag = "home_feed_error",
                )
              }
            }

            is HomeFeedState.Content -> {
              items(items = feedState.items, key = { it.id }) { item ->
                FeedPreviewCard(
                  item = item,
                  onClick = { viewModel.onFeedCardClicked(item) },
                )
              }
            }
          }

          item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(8.dp))
          }
        }
      }
    }
  }

  // Clear-all confirmation dialog (cancel changes nothing)
  if (uiState.showClearHistoryDialog) {
    AlertDialog(
      onDismissRequest = viewModel::onDismissClearHistoryDialog,
      modifier = Modifier.testTag("clear_history_dialog"),
      title = { Text(text = stringResource(R.string.clear_history_dialog_title)) },
      text = { Text(text = stringResource(R.string.clear_history_dialog_body)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmClearAllHistory,
          modifier = Modifier.heightIn(min = 48.dp).testTag("clear_history_confirm_button"),
        ) {
          Text(
            text = stringResource(R.string.clear_history_confirm),
            color = colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissClearHistoryDialog,
          modifier = Modifier.heightIn(min = 48.dp).testTag("clear_history_cancel_button"),
        ) {
          Text(text = stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }

  uiState.pasteLinkOutcome?.let { outcome ->
    PasteLinkResultSheet(
      outcome = outcome,
      onDismiss = viewModel::onDismissPasteLinkSheet,
      onChooseFormat =
        if (onChooseFormatForManifest != null) {
          { entry ->
            viewModel.onDismissPasteLinkSheet()
            onChooseFormatForManifest(entry)
          }
        } else {
          null
        },
    )
  }

  uiState.selectedDetail?.let { detail ->
    val isAudioHint =
      detail.category.contains("audio", ignoreCase = true) ||
        detail.category.contains("music", ignoreCase = true) ||
        detail.title.contains("audio", ignoreCase = true) ||
        detail.title.contains("rain", ignoreCase = true) ||
        detail.title.contains("acoustic", ignoreCase = true)
    MediaPlaceholderDetailSheet(
      detail = detail,
      onDismiss = viewModel::onDismissDetailSheet,
      onPlaySample =
        if (onPlaySampleForCard != null) {
          {
            viewModel.onDismissDetailSheet()
            onPlaySampleForCard(detail.title, isAudioHint)
          }
        } else {
          null
        },
      onDownloadSample =
        if (onDownloadSampleForCard != null) {
          {
            viewModel.onDismissDetailSheet()
            onDownloadSampleForCard(detail.title, isAudioHint)
          }
        } else {
          null
        },
    )
  }
}

@Composable
private fun RecentSearchesCard(
  recentSearches: List<String>,
  onItemClick: (String) -> Unit,
  onDeleteItem: (String) -> Unit,
  onClearAllClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("recent_searches_section"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.recent_searches_heading),
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
          modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (recentSearches.isNotEmpty()) {
          TextButton(
            onClick = onClearAllClick,
            modifier = Modifier.heightIn(min = 48.dp).testTag("recent_searches_clear_all"),
          ) {
            Text(text = stringResource(R.string.recent_searches_clear_all))
          }
        }
      }

      if (recentSearches.isEmpty()) {
        Text(
          text = stringResource(R.string.recent_searches_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 6.dp).testTag("recent_searches_empty_state"),
        )
      } else {
        recentSearches.forEachIndexed { index, query ->
          val runDesc = stringResource(R.string.recent_search_run_description, query)
          val deleteDesc = stringResource(R.string.recent_search_delete_description, query)
          if (index > 0) {
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
          }
          Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier =
                Modifier.weight(1f)
                  .heightIn(min = 48.dp)
                  .clickable { onItemClick(query) }
                  .semantics { contentDescription = runDesc }
                  .testTag("recent_search_item_$index")
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = query,
                style = MaterialTheme.typography.bodyLarge,
                color = colorScheme.onSurface,
              )
            }
            IconButton(
              onClick = { onDeleteItem(query) },
              modifier = Modifier.testTag("recent_search_delete_$index"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = deleteDesc,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FeedPreviewCard(
  item: FeedCardItem,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("feed_card_${item.id}")
        .clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
    tonalElevation = 1.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      SampleMediaArtwork(
        tone = item.placeholderTone,
        durationLabel = item.durationLabel,
        modifier = Modifier.size(width = 112.dp, height = 78.dp),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
        )
        Text(
          text = item.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(top = 4.dp),
        ) {
          HomeBadgePill(
            text = item.category,
            containerColor = colorScheme.surfaceVariant,
            contentColor = colorScheme.onSurfaceVariant,
          )
          Text(
            text = item.sourceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun HomeStateMessageCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  actionLabel: String,
  onAction: () -> Unit,
  testTag: String,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag(testTag)
        .semantics { liveRegion = LiveRegionMode.Polite },
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.size(28.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onAction,
        modifier = Modifier.heightIn(min = 48.dp).testTag("${testTag}_action"),
      ) {
        Text(text = actionLabel)
      }
    }
  }
}

@Composable
private fun HomeBadgePill(
  text: String,
  containerColor: Color,
  contentColor: Color,
) {
  Surface(shape = CircleShape, color = containerColor) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun QuickAccessRow(
  onOpenBrowser: () -> Unit,
  onOpenSites: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenHistory: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("home_quick_access_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.quick_access_heading),
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QuickAccessAction(
          icon = Icons.Outlined.Public,
          label = stringResource(R.string.quick_access_browser),
          onClick = onOpenBrowser,
          testTag = "quick_access_browser",
          modifier = Modifier.weight(1f),
        )
        QuickAccessAction(
          icon = Icons.Outlined.Web,
          label = stringResource(R.string.quick_access_sites),
          onClick = onOpenSites,
          testTag = "quick_access_sites",
          modifier = Modifier.weight(1f),
        )
        QuickAccessAction(
          icon = Icons.Outlined.Bookmarks,
          label = stringResource(R.string.quick_access_bookmarks),
          onClick = onOpenBookmarks,
          testTag = "quick_access_bookmarks",
          modifier = Modifier.weight(1f),
        )
        QuickAccessAction(
          icon = Icons.Outlined.History,
          label = stringResource(R.string.quick_access_history),
          onClick = onOpenHistory,
          testTag = "quick_access_history",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun QuickAccessAction(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    modifier = modifier.heightIn(min = 64.dp).testTag(testTag),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SamplePlayerSection(
  sampleItems: List<OwnMediaItem>,
  onOpenPlayer: (String) -> Unit,
  onDownloadSample: (String) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("home_sample_player_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.player_sample_section_title),
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = stringResource(R.string.player_sample_section_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        sampleItems.forEach { item ->
          val (icon, labelRes) =
            when (item.mediaType) {
              SampleMediaType.VIDEO_MP4 -> Icons.Outlined.PlayCircle to R.string.player_type_mp4
              SampleMediaType.AUDIO -> Icons.Outlined.Headphones to R.string.player_type_audio
              SampleMediaType.VIDEO_HLS -> Icons.Outlined.VideoLibrary to R.string.player_type_hls
            }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            QuickAccessAction(
              icon = icon,
              label = stringResource(labelRes),
              onClick = { onOpenPlayer(item.id) },
              testTag = "home_sample_${item.id}",
              modifier = Modifier.fillMaxWidth(),
            )
            Surface(
              onClick = { onDownloadSample(item.id) },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("home_download_sample_${item.id}"),
              shape = MaterialTheme.shapes.small,
              color = colorScheme.primaryContainer.copy(alpha = 0.55f),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Download,
                  contentDescription = stringResource(R.string.download_action_label),
                  tint = colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = stringResource(R.string.download_action_label),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onPrimaryContainer,
                  maxLines = 1,
                  overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Reads clipboard strictly on explicit user tap. Stores nothing and logs nothing.
 */
private fun readClipboardTextOnTap(context: Context): String? {
  return runCatching {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    clip.getItemAt(0)?.coerceToText(context)?.toString()
  }.getOrNull()
}
