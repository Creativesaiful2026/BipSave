package com.bipsave.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.MediaPlaceholderDetail
import com.bipsave.app.domain.model.PasteLinkOutcome
import com.bipsave.app.domain.model.PlaceholderTone
import com.bipsave.app.domain.model.SampleManifestEntry
import com.bipsave.app.ui.theme.BipSaveThemeTokens

/**
 * Reusable organic geometric thumbnail drawn locally with Compose Canvas (no external network calls).
 */
@Composable
fun SampleMediaArtwork(
  tone: PlaceholderTone,
  modifier: Modifier = Modifier,
  durationLabel: String? = null,
) {
  val colorScheme = MaterialTheme.colorScheme
  val extended = BipSaveThemeTokens.extendedColors

  val (baseColor, highlightColor, accentColor) =
    when (tone) {
      PlaceholderTone.TEAL ->
        Triple(colorScheme.primary, colorScheme.primaryContainer, colorScheme.secondary)
      PlaceholderTone.AMBER ->
        Triple(colorScheme.secondary, colorScheme.secondaryContainer, colorScheme.primary)
      PlaceholderTone.TERRACOTTA ->
        Triple(extended.accent, colorScheme.tertiaryContainer, colorScheme.primary)
      PlaceholderTone.SAND ->
        Triple(colorScheme.surfaceVariant, colorScheme.primaryContainer, extended.accent)
    }

  Box(
    modifier = modifier.clip(MaterialTheme.shapes.medium),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawRect(
        brush =
          Brush.linearGradient(
            colors = listOf(baseColor, highlightColor),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
          ),
      )
      drawCircle(
        color = accentColor.copy(alpha = 0.28f),
        radius = size.minDimension * 0.42f,
        center = Offset(size.width * 0.80f, size.height * 0.22f),
      )
      val hill =
        Path().apply {
          moveTo(0f, size.height)
          lineTo(0f, size.height * 0.68f)
          quadraticTo(
            size.width * 0.35f,
            size.height * 0.42f,
            size.width * 0.68f,
            size.height * 0.72f,
          )
          quadraticTo(
            size.width * 0.86f,
            size.height * 0.86f,
            size.width,
            size.height * 0.64f,
          )
          lineTo(size.width, size.height)
          close()
        }
      drawPath(path = hill, color = Color.Black.copy(alpha = 0.16f))
    }

    Icon(
      imageVector = Icons.Outlined.PlayCircle,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.90f),
      modifier = Modifier.align(Alignment.Center).size(28.dp),
    )

    if (!durationLabel.isNullOrBlank()) {
      Surface(
        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        shape = MaterialTheme.shapes.extraSmall,
        color = Color.Black.copy(alpha = 0.68f),
      ) {
        Text(
          text = durationLabel,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
  }
}

/**
 * Rounded search input supporting IME Search action, clear icon, and >=48dp interactive targets.
 */
@Composable
fun BipSaveSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  onSubmit: () -> Unit,
  placeholderText: String,
  fieldTestTag: String,
  submitTestTag: String,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    modifier = modifier.fillMaxWidth().testTag(fieldTestTag),
    singleLine = true,
    placeholder = {
      Text(
        text = placeholderText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Search,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
      )
    },
    trailingIcon = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (query.isNotEmpty()) {
          IconButton(
            onClick = { onQueryChange("") },
            modifier = Modifier.testTag("${fieldTestTag}_clear"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.search_clear_description),
              tint = colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = onSubmit,
          modifier = Modifier.testTag(submitTestTag),
        ) {
          Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = stringResource(R.string.search_submit_description),
            tint = colorScheme.primary,
          )
        }
      }
    },
    shape = MaterialTheme.shapes.extraLarge,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outlineVariant,
      ),
  )
}

/**
 * Media detail sheet presenting metadata and an honest Phase 3 sample playback trigger.
 * Never fakes playback or downloading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPlaceholderDetailSheet(
  detail: MediaPlaceholderDetail,
  onDismiss: () -> Unit,
  onPlaySample: (() -> Unit)? = null,
  onDownloadSample: (() -> Unit)? = null,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    modifier = Modifier.testTag("media_detail_sheet"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
        Text(
          text = stringResource(R.string.detail_sheet_badge),
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onTertiaryContainer,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }

      Text(
        text = detail.title,
        style = MaterialTheme.typography.headlineSmall,
        color = colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
      )

      Text(
        text = detail.subtitle,
        style = MaterialTheme.typography.bodyLarge,
        color = colorScheme.onSurfaceVariant,
      )

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          InfoKeyValueRow(
            label = stringResource(R.string.detail_category_label),
            value = detail.category,
          )
          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
          InfoKeyValueRow(
            label = stringResource(R.string.detail_duration_label),
            value = detail.durationLabel,
          )
          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
          InfoKeyValueRow(
            label = stringResource(R.string.detail_source_label),
            value = detail.sourceLabel,
          )
        }
      }

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text =
              stringResource(
                if (onPlaySample != null) {
                  R.string.detail_playback_phase3_note
                } else {
                  R.string.detail_playback_notice
                },
              ),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSecondaryContainer,
          )
        }
      }

      if (onPlaySample != null) {
        Button(
          onClick = onPlaySample,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detail_play_sample_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.detail_play_sample_button),
            modifier = Modifier.padding(start = 8.dp),
          )
        }
      }

      if (onDownloadSample != null) {
        OutlinedButton(
          onClick = onDownloadSample,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detail_download_sample_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.detail_download_sample_button),
            modifier = Modifier.padding(start = 8.dp),
          )
        }
      }

      OutlinedButton(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detail_sheet_close"),
      ) {
        Text(text = stringResource(R.string.paste_sheet_close_button))
      }
    }
  }
}

/**
 * Paste-link result sheet showing either a matched local sample (with Phase 4 format selection CTA)
 * or an honest unsupported-link explanation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteLinkResultSheet(
  outcome: PasteLinkOutcome,
  onDismiss: () -> Unit,
  onChooseFormat: ((SampleManifestEntry) -> Unit)? = null,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    modifier = Modifier.testTag("paste_link_result_sheet"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      when (outcome) {
        is PasteLinkOutcome.MatchedSample -> {
          val entry = outcome.entry
          Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Outlined.Link,
                contentDescription = null,
                tint = colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.paste_sheet_sample_badge),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onPrimaryContainer,
              )
            }
          }

          Text(
            text = stringResource(R.string.paste_sheet_sample_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
          )

          Surface(
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
              )
              InfoKeyValueRow(
                label = stringResource(R.string.detail_source_label),
                value = entry.sourceLabel,
              )
              InfoKeyValueRow(
                label = stringResource(R.string.detail_duration_label),
                value = entry.durationLabel,
              )
              Text(
                text = entry.formatSummary,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }

          Surface(
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = stringResource(R.string.paste_sheet_sample_note),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSecondaryContainer,
              )
            }
          }

          if (onChooseFormat != null) {
            Button(
              onClick = { onChooseFormat(entry) },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("paste_sheet_choose_format"),
            ) {
              Text(text = stringResource(R.string.paste_sheet_continue_format))
            }
          } else {
            Button(
              onClick = {},
              enabled = false,
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("paste_sheet_continue_disabled"),
            ) {
              Text(text = stringResource(R.string.paste_sheet_continue_phase4))
            }
          }

          OutlinedButton(
            onClick = onDismiss,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("paste_sheet_close"),
          ) {
            Text(text = stringResource(R.string.paste_sheet_close_button))
          }
        }

        is PasteLinkOutcome.UnsupportedLink -> {
          Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Outlined.LinkOff,
                contentDescription = null,
                tint = colorScheme.onTertiaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.paste_sheet_unsupported_badge),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onTertiaryContainer,
              )
            }
          }

          Text(
            text = stringResource(R.string.paste_sheet_unsupported_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
          )

          Text(
            text = stringResource(R.string.paste_sheet_unsupported_body, outcome.url),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
          )

          Text(
            text = stringResource(R.string.paste_sheet_host_label, outcome.host),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.onSurface,
          )

          Button(
            onClick = onDismiss,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("paste_sheet_close"),
          ) {
            Text(text = stringResource(R.string.paste_sheet_close_button))
          }
        }
      }
    }
  }
}
