package com.bipsave.app.ui.cleaner

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.domain.cleaner.CleanerCategorySummary
import com.bipsave.app.domain.cleaner.CleanerCategoryType
import com.bipsave.app.domain.cleaner.CleanerPolicy
import java.text.DateFormat
import java.util.Date

@Composable
fun CleanerScreen(
  viewModel: CleanerViewModel,
  onNavigateBack: () -> Unit,
) {
  BackHandler { onNavigateBack() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colorScheme = MaterialTheme.colorScheme
  var showConfirmDialog by remember { mutableStateOf(false) }

  val safLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
      if (uri != null) {
        viewModel.onSafTreeSelected(uri, uri.lastPathSegment)
      }
    }

  Column(modifier = Modifier.fillMaxSize().testTag("screen_cleaner")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onNavigateBack,
        modifier = Modifier.testTag("cleaner_back_button"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.cleaner_screen_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
    }

    if (uiState.isScanning || uiState.isCleaning) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("cleaner_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "honesty_banner") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.secondaryContainer.copy(alpha = 0.5f),
          ) {
            Text(
              text = stringResource(R.string.cleaner_honesty_notice),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        if (uiState.lastCleanedAtMillis > 0L) {
          item(key = "last_cleaned") {
            val formattedDate =
              remember(uiState.lastCleanedAtMillis) {
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                  .format(Date(uiState.lastCleanedAtMillis))
              }
            Text(
              text =
                stringResource(
                  R.string.cleaner_last_cleaned_summary,
                  formattedDate,
                  CleanerPolicy.formatBytes(uiState.lastCleanedFreedBytes),
                ),
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("cleaner_last_cleaned_text"),
            )
          }
        }

        item(key = "actions_row") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = viewModel::scan,
              enabled = !uiState.isScanning && !uiState.isCleaning,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cleaner_scan_button"),
            ) {
              if (uiState.isScanning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.cleaner_action_scan))
              }
            }
            OutlinedButton(
              onClick = { safLauncher.launch(null) },
              enabled = !uiState.isScanning && !uiState.isCleaning,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cleaner_pick_saf_button"),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text(stringResource(R.string.cleaner_action_pick_folder))
            }
          }
        }

        if (uiState.selectedSafTreeLabel != null) {
          item(key = "saf_chip") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = stringResource(R.string.cleaner_saf_selected_label, uiState.selectedSafTreeLabel!!),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = viewModel::clearSafTree,
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text(stringResource(R.string.cleaner_action_remove_folder))
              }
            }
          }
        }

        if (uiState.safErrorMessage != null) {
          item(key = "saf_error") {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("cleaner_saf_error"),
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.errorContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = uiState.safErrorMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        val result = uiState.lastDeletionResult
        if (result != null) {
          item(key = "clean_result") {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("cleaner_result_card"),
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.primaryContainer.copy(alpha = 0.65f),
            ) {
              Text(
                text =
                  stringResource(
                    R.string.cleaner_result_summary,
                    result.deletedCount,
                    CleanerPolicy.formatBytes(result.measuredFreedBytes),
                    result.failedCount,
                  ),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(14.dp),
              )
            }
          }
        }

        when {
          !uiState.hasScanned && !uiState.isScanning -> {
            item(key = "initial_prompt") {
              Text(
                text = stringResource(R.string.cleaner_tap_scan_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
              )
            }
          }
          uiState.hasScanned && uiState.categories.isEmpty() -> {
            item(key = "empty_clean") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp).testTag("cleaner_empty_state"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CleaningServices,
                  contentDescription = null,
                  tint = colorScheme.primary,
                  modifier = Modifier.size(44.dp),
                )
                Text(
                  text = stringResource(R.string.cleaner_empty_title),
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = stringResource(R.string.cleaner_empty_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
          else -> {
            items(items = uiState.categories, key = { it.type.name }) { cat ->
              CleanerCategoryCard(
                summary = cat,
                onToggle = { viewModel.toggleCategory(cat.type) },
              )
            }
          }
        }
      }
    }

    if (uiState.categories.isNotEmpty()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 2.dp,
        color = colorScheme.surface,
      ) {
        Button(
          onClick = { showConfirmDialog = true },
          enabled = uiState.selectedItemCount > 0 && !uiState.isCleaning && !uiState.isScanning,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .heightIn(min = 48.dp)
              .testTag("cleaner_delete_button"),
        ) {
          Text(
            stringResource(
              R.string.cleaner_action_clean_selected,
              CleanerPolicy.formatBytes(uiState.selectedBytes),
            ),
          )
        }
      }
    }
  }

  if (showConfirmDialog) {
    val selectedCats = uiState.categories.filter { it.isSelected }
    val details = buildString {
      selectedCats.forEachIndexed { index, cat ->
        if (index > 0) append('\n')
        append("• ")
        append(categoryLabel(cat.type))
        append(": ")
        append(
          stringResource(
            R.string.cleaner_category_subtitle,
            cat.itemCount,
            CleanerPolicy.formatBytes(cat.totalBytes),
          ),
        )
      }
    }
    AlertDialog(
      onDismissRequest = { showConfirmDialog = false },
      modifier = Modifier.testTag("cleaner_confirm_dialog"),
      title = { Text(stringResource(R.string.cleaner_confirm_title)) },
      text = {
        Text(
          text =
            stringResource(
              R.string.cleaner_confirm_body,
              details,
              CleanerPolicy.formatBytes(uiState.selectedBytes),
            ),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showConfirmDialog = false
            viewModel.cleanSelected()
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("cleaner_confirm_delete"),
        ) {
          Text(stringResource(R.string.cleaner_confirm_yes))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showConfirmDialog = false },
          modifier = Modifier.heightIn(min = 48.dp).testTag("cleaner_confirm_cancel"),
        ) {
          Text(stringResource(R.string.vault_action_cancel))
        }
      },
    )
  }
}

@Composable
private fun CleanerCategoryCard(
  summary: CleanerCategorySummary,
  onToggle: () -> Unit,
) {
  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("cleaner_category_${summary.type.name.lowercase()}")
        .clickable(onClick = onToggle),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 10.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Checkbox(
        checked = summary.isSelected,
        onCheckedChange = { onToggle() },
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = categoryLabel(summary.type),
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text =
            stringResource(
              R.string.cleaner_category_subtitle,
              summary.itemCount,
              CleanerPolicy.formatBytes(summary.totalBytes),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun categoryLabel(type: CleanerCategoryType): String =
  when (type) {
    CleanerCategoryType.APP_CACHE -> stringResource(R.string.cleaner_cat_app_cache)
    CleanerCategoryType.EXTERNAL_CACHE -> stringResource(R.string.cleaner_cat_ext_cache)
    CleanerCategoryType.STALE_PARTS -> stringResource(R.string.cleaner_cat_stale_parts)
    CleanerCategoryType.SAF_TREE -> stringResource(R.string.cleaner_cat_saf_folder)
  }
