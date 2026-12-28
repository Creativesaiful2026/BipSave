package com.bipsave.app.ui.download

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.model.DownloadPreconditionError
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.FormatCategory
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.domain.model.MediaRef
import com.bipsave.app.domain.model.ResolveError
import com.bipsave.app.domain.model.formatBytesHuman
import com.bipsave.app.ui.components.SampleMediaArtwork

/**
 * S-05 Format / Quality Selection screen.
 * Shows honest formats returned by [com.bipsave.app.domain.repository.FormatResolver],
 * never fabricates unavailable tiers, and never starts playback when cancelled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSelectionScreen(
  viewModel: FormatSelectionViewModel,
  onNavigateBack: () -> Unit,
  onTaskEnqueued: (DownloadTask) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme
  val context = LocalContext.current

  val pendingAllowDuplicate =
    androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
      // Continue starting the download regardless of allow/deny (no crash or loop).
      viewModel.onConfirmStartDownload(allowDuplicate = pendingAllowDuplicate.value)
    }

  val startDownloadWithPermissionCheck: (Boolean) -> Unit = { allowDuplicate ->
    val needsPermission =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    if (needsPermission) {
      pendingAllowDuplicate.value = allowDuplicate
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      viewModel.onConfirmStartDownload(allowDuplicate = allowDuplicate)
    }
  }

  LaunchedEffect(uiState.enqueuedTask) {
    val task = uiState.enqueuedTask
    if (task != null) {
      viewModel.onConsumeEnqueuedEvent()
      onTaskEnqueued(task)
    }
  }

  BackHandler {
    when {
      uiState.duplicateTask != null -> viewModel.onDismissDuplicateDialog()
      uiState.showConfirmSheet -> viewModel.onDismissConfirmSheet()
      else -> onNavigateBack()
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize().testTag("screen_format_selection"),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.format_screen_title),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("format_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.format_back_description),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colorScheme.background),
      )
    },
    bottomBar = {
      val ready = uiState.resolveState as? FormatResolveUiState.Ready
      if (ready != null) {
        val selected = ready.selectedFormat
        val ctaText =
          if (selected.estimatedBytes != null) {
            stringResource(
              R.string.format_continue_button_with_size,
              selected.label,
              formatBytesHuman(selected.estimatedBytes),
            )
          } else {
            stringResource(R.string.format_continue_button, selected.label)
          }
        Surface(
          color = colorScheme.surface,
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Button(
              onClick = viewModel::onContinueClicked,
              enabled = uiState.preconditionError == null,
              modifier =
                Modifier.fillMaxWidth()
                  .widthIn(max = 600.dp)
                  .heightIn(min = 48.dp)
                  .testTag("format_continue_button"),
            ) {
              Text(text = ctaText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when (val state = uiState.resolveState) {
        FormatResolveUiState.Loading -> {
          Column(
            modifier =
              Modifier.fillMaxSize()
                .padding(24.dp)
                .testTag("format_loading_state")
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = stringResource(R.string.format_loading_title),
              style = MaterialTheme.typography.titleMedium,
              color = colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.format_loading_body),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        is FormatResolveUiState.Error -> {
          FormatErrorStateCard(
            error = state.error,
            onRetry = viewModel::resolveFormats,
            onBack = onNavigateBack,
          )
        }

        is FormatResolveUiState.Ready -> {
          val activeGroup =
            state.groups.firstOrNull { it.category == state.selectedCategory } ?: state.groups.first()
          val primaryOptions = activeGroup.options.filter { it.isPrimary }.ifEmpty { activeGroup.options }
          val secondaryOptions = activeGroup.options.filter { !it.isPrimary }
          val totalOptionsCount = state.groups.sumOf { it.options.size }

          LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("format_options_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = "header") {
              MediaRefHeaderCard(mediaRef = uiState.mediaRef)
            }

            if (state.groups.size > 1) {
              item(key = "category_tabs") {
                SingleChoiceSegmentedButtonRow(
                  modifier = Modifier.fillMaxWidth().testTag("format_category_selector"),
                ) {
                  state.groups.forEachIndexed { index, group ->
                    val label =
                      when (group.category) {
                        FormatCategory.VIDEO -> stringResource(R.string.format_category_video)
                        FormatCategory.AUDIO -> stringResource(R.string.format_category_audio)
                      }
                    SegmentedButton(
                      selected = group.category == state.selectedCategory,
                      onClick = { viewModel.onSelectCategory(group.category) },
                      shape = SegmentedButtonDefaults.itemShape(index = index, count = state.groups.size),
                      modifier =
                        Modifier.heightIn(min = 48.dp)
                          .testTag("format_tab_${group.category.name.lowercase()}"),
                    ) {
                      Text(text = label)
                    }
                  }
                }
              }
            } else {
              item(key = "single_category_pill") {
                val category = state.groups.first().category
                val label =
                  when (category) {
                    FormatCategory.VIDEO -> stringResource(R.string.format_category_video)
                    FormatCategory.AUDIO -> stringResource(R.string.format_category_audio)
                  }
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                  )
                }
              }
            }

            uiState.preconditionError?.let { error ->
              item(key = "precondition_error") {
                PreconditionErrorBanner(
                  error = error,
                  onRetry = viewModel::resolveFormats,
                )
              }
            }

            items(items = primaryOptions, key = { it.id }) { option ->
              FormatOptionRow(
                option = option,
                category = activeGroup.category,
                selected = option.id == state.selectedFormat.id,
                onClick = { viewModel.onSelectFormat(option) },
              )
            }

            if (secondaryOptions.isNotEmpty()) {
              item(key = "more_formats_toggle") {
                TextButton(
                  onClick = viewModel::onToggleMoreFormats,
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("format_more_formats_toggle"),
                ) {
                  Text(
                    text =
                      stringResource(
                        if (state.showMoreFormats) {
                          R.string.format_hide_more_formats
                        } else {
                          R.string.format_more_formats
                        },
                      ),
                  )
                  Icon(
                    imageVector =
                      if (state.showMoreFormats) {
                        Icons.Outlined.ExpandLess
                      } else {
                        Icons.Outlined.ExpandMore
                      },
                    contentDescription = null,
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }

              item(key = "more_formats_list") {
                AnimatedVisibility(visible = state.showMoreFormats) {
                  Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("format_more_formats_container"),
                  ) {
                    secondaryOptions.forEach { option ->
                      FormatOptionRow(
                        option = option,
                        category = activeGroup.category,
                        selected = option.id == state.selectedFormat.id,
                        onClick = { viewModel.onSelectFormat(option) },
                      )
                    }
                  }
                }
              }
            }

            if (totalOptionsCount == 1) {
              item(key = "single_option_honesty_note") {
                Surface(
                  shape = MaterialTheme.shapes.medium,
                  color = colorScheme.surfaceContainer,
                  modifier = Modifier.fillMaxWidth().testTag("format_single_option_note"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Info,
                      contentDescription = null,
                      tint = colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = stringResource(R.string.format_single_option_note),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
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
  }

  val readyState = uiState.resolveState as? FormatResolveUiState.Ready
  if (uiState.showConfirmSheet && readyState != null) {
    DownloadConfirmSheet(
      title = uiState.mediaRef.title,
      format = readyState.selectedFormat,
      destinationPath = uiState.destinationPath.orEmpty(),
      isSubmitting = uiState.isSubmitting,
      onConfirmStart = { startDownloadWithPermissionCheck(false) },
      onDismiss = viewModel::onDismissConfirmSheet,
    )
  }

  uiState.duplicateTask?.let { existing ->
    DuplicateTaskDialog(
      existingTask = existing,
      onAddAgain = { startDownloadWithPermissionCheck(true) },
      onCancel = viewModel::onDismissDuplicateDialog,
    )
  }
}

@Composable
private fun MediaRefHeaderCard(mediaRef: MediaRef) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("format_media_header"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SampleMediaArtwork(
        tone = mediaRef.artworkTone,
        durationLabel = mediaRef.durationLabel,
        modifier = Modifier.size(width = 104.dp, height = 72.dp),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = mediaRef.title,
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = mediaRef.sourceLabel,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun FormatOptionRow(
  option: FormatOption,
  category: FormatCategory,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val sizeText =
    option.estimatedBytes?.let { formatBytesHuman(it) }
      ?: stringResource(R.string.format_size_unknown)
  val borderColor = if (selected) colorScheme.primary else colorScheme.outlineVariant
  val containerColor =
    if (selected) colorScheme.primaryContainer.copy(alpha = 0.45f) else colorScheme.surface

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 64.dp)
        .testTag("format_option_${option.id}")
        .clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    color = containerColor,
    border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector =
          if (category == FormatCategory.AUDIO) Icons.Outlined.AudioFile else Icons.Outlined.VideoFile,
        contentDescription = null,
        tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = option.label,
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
          )
          if (selected) {
            Surface(shape = CircleShape, color = colorScheme.primary) {
              Text(
                text = stringResource(R.string.format_selected_badge),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text = "${option.container} • ${option.qualityLabel} • $sizeText",
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
        if (option.requiresConversion) {
          Text(
            text = stringResource(R.string.format_requires_conversion),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.tertiary,
          )
        }
      }
      Icon(
        imageVector =
          if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun PreconditionErrorBanner(
  error: DownloadPreconditionError,
  onRetry: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val message =
    when (error) {
      DownloadPreconditionError.ResolutionFailed ->
        stringResource(R.string.format_precondition_unresolved)
      is DownloadPreconditionError.InsecureOrUnsupportedUrl ->
        stringResource(R.string.format_precondition_insecure_url)
      is DownloadPreconditionError.DestinationUnavailable ->
        stringResource(R.string.format_precondition_destination, error.path)
      is DownloadPreconditionError.InsufficientSpace ->
        stringResource(
          R.string.format_precondition_no_space,
          formatBytesHuman(error.requiredBytes),
          formatBytesHuman(error.availableBytes),
        )
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("format_precondition_error"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.errorContainer,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = colorScheme.onErrorContainer,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.format_precondition_title),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onErrorContainer,
        )
      }
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onErrorContainer,
      )
      TextButton(
        onClick = onRetry,
        modifier = Modifier.heightIn(min = 48.dp).testTag("format_precondition_retry"),
      ) {
        Text(
          text = stringResource(R.string.action_retry),
          color = colorScheme.onErrorContainer,
        )
      }
    }
  }
}

@Composable
private fun FormatErrorStateCard(
  error: ResolveError,
  onRetry: () -> Unit,
  onBack: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val body =
    when (error) {
      is ResolveError.UnsupportedLink -> stringResource(R.string.format_error_unsupported)
      ResolveError.LiveNotSupported -> stringResource(R.string.format_error_live)
      ResolveError.TorrentNotSupported -> stringResource(R.string.format_error_torrent)
      ResolveError.NetworkUnavailable -> stringResource(R.string.format_error_network)
      is ResolveError.MediaUnavailable -> stringResource(R.string.format_error_unavailable)
    }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .padding(24.dp)
        .testTag("format_error_state")
        .semantics { liveRegion = LiveRegionMode.Polite },
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = colorScheme.error,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = stringResource(R.string.format_error_title),
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = body,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = onBack,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("format_error_back"),
          ) {
            Text(text = stringResource(R.string.confirm_download_cancel_button))
          }
          Button(
            onClick = onRetry,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("format_error_retry"),
          ) {
            Text(text = stringResource(R.string.action_retry))
          }
        }
      }
    }
  }
}
