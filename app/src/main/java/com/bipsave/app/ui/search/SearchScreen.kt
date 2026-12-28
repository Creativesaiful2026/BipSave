package com.bipsave.app.ui.search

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.SearchResultItem
import com.bipsave.app.ui.components.BipSaveSearchField
import com.bipsave.app.ui.components.MediaPlaceholderDetailSheet
import com.bipsave.app.ui.components.SampleMediaArtwork

/**
 * Dedicated Phase 1 Search destination (S-03) with loading, paginated results,
 * no-result guidance ("Try another search"), error/retry state, and Phase 3 playback notice sheet.
 */
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  onNavigateBack: () -> Unit,
  onPlaySampleForCard: ((cardId: String, isAudioHint: Boolean) -> Unit)? = null,
  onDownloadSampleForCard: ((cardId: String, isAudioHint: Boolean) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val keyboardController = LocalSoftwareKeyboardController.current
  val colorScheme = MaterialTheme.colorScheme

  Box(
    modifier = Modifier.fillMaxSize().testTag("screen_search"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
    ) {
      // Top search bar row
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier.testTag("search_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.search_back_description),
            tint = colorScheme.onBackground,
          )
        }
        BipSaveSearchField(
          query = uiState.inputQuery,
          onQueryChange = viewModel::onInputChanged,
          onSubmit = {
            keyboardController?.hide()
            viewModel.onSubmitSearch()
          },
          placeholderText = stringResource(R.string.search_field_placeholder),
          fieldTestTag = "search_screen_input",
          submitTestTag = "search_screen_submit",
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
      }

      when (val state = uiState.resultsState) {
        SearchResultsState.Idle -> {
          SearchMessagePane(
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.search_prompt_title),
            body = stringResource(R.string.search_prompt_body),
            testTag = "search_idle_state",
          )
        }

        SearchResultsState.Loading -> {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .testTag("search_loading_state")
                .semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator()
              Text(
                text = stringResource(R.string.search_loading),
                style = MaterialTheme.typography.bodyLarge,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        is SearchResultsState.Empty -> {
          SearchMessagePane(
            icon = Icons.Outlined.SearchOff,
            title = stringResource(R.string.search_empty_title),
            body = stringResource(R.string.search_empty_body),
            testTag = "search_empty_state",
          )
        }

        is SearchResultsState.Error -> {
          SearchMessagePane(
            icon = Icons.Outlined.ErrorOutline,
            title = stringResource(R.string.search_error_title),
            body = stringResource(R.string.search_error_body),
            actionLabel = stringResource(R.string.action_retry),
            onAction = viewModel::onRetry,
            testTag = "search_error_state",
          )
        }

        is SearchResultsState.Content -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("search_results_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = "result_count") {
              Text(
                text = stringResource(R.string.search_result_count, state.items.size, state.query),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant,
                modifier =
                  Modifier.padding(bottom = 4.dp).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                  },
              )
            }

            items(items = state.items, key = { it.id }) { item ->
              SearchResultCard(
                item = item,
                onClick = { viewModel.onResultClicked(item) },
              )
            }

            item(key = "pagination_footer") {
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                when {
                  state.isLoadingMore -> {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                      Text(
                        text = stringResource(R.string.search_loading_more),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  state.hasMore -> {
                    OutlinedButton(
                      onClick = viewModel::onLoadMore,
                      modifier = Modifier.heightIn(min = 48.dp).testTag("search_load_more_button"),
                    ) {
                      Text(text = stringResource(R.string.search_load_more))
                    }
                  }
                  else -> {
                    Text(
                      text = stringResource(R.string.search_end_of_results),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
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
private fun SearchResultCard(
  item: SearchResultItem,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .testTag("search_result_${item.id}")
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
        modifier = Modifier.size(width = 110.dp, height = 76.dp),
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
          text = item.creator,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
        Text(
          text = item.summary,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
            Text(
              text = item.category,
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Spacer(modifier = Modifier.width(2.dp))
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
private fun SearchMessagePane(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  testTag: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  val colorScheme = MaterialTheme.colorScheme

  Box(
    modifier =
      Modifier.fillMaxSize()
        .padding(24.dp)
        .testTag(testTag)
        .semantics { liveRegion = LiveRegionMode.Polite },
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = body,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
          Button(
            onClick = onAction,
            modifier = Modifier.heightIn(min = 48.dp).testTag("${testTag}_action"),
          ) {
            Text(text = actionLabel)
          }
        }
      }
    }
  }
}
