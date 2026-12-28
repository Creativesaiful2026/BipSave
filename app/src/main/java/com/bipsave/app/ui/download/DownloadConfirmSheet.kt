package com.bipsave.app.ui.download

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.domain.model.formatBytesHuman
import com.bipsave.app.ui.components.InfoKeyValueRow

/**
 * S-19 Download Confirmation sheet.
 * BipSave is permanently ad-free: contains NO ad gate, reward button, countdown, or placeholder ad space.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadConfirmSheet(
  title: String,
  format: FormatOption,
  destinationPath: String,
  isSubmitting: Boolean,
  onConfirmStart: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme
  val sizeSummary =
    format.estimatedBytes?.let { formatBytesHuman(it) }
      ?: stringResource(R.string.confirm_download_size_tbd)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    modifier = Modifier.testTag("confirm_download_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(R.string.confirm_download_title),
        style = MaterialTheme.typography.headlineSmall,
        color = colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
      )

      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("confirm_download_media_title"),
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
            label = stringResource(R.string.confirm_download_format_label),
            value = format.label,
          )
          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
          InfoKeyValueRow(
            label = stringResource(R.string.confirm_download_container_label),
            value = format.container,
          )
          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
          InfoKeyValueRow(
            label = stringResource(R.string.confirm_download_size_label),
            value = sizeSummary,
          )
          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.confirm_download_destination_label),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
            )
            Text(
              text = destinationPath,
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("confirm_download_destination_path"),
            )
          }
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.VerifiedUser,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(R.string.confirm_download_ad_free_note),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      Button(
        onClick = onConfirmStart,
        enabled = !isSubmitting,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("confirm_download_start_button"),
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = colorScheme.onPrimary,
          )
          Text(
            text = stringResource(R.string.confirm_download_starting),
            modifier = Modifier.padding(start = 8.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.confirm_download_start_button),
            modifier = Modifier.padding(start = 8.dp),
          )
        }
      }

      OutlinedButton(
        onClick = onDismiss,
        enabled = !isSubmitting,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("confirm_download_cancel_button"),
      ) {
        Text(text = stringResource(R.string.confirm_download_cancel_button))
      }
    }
  }
}

/**
 * Duplicate-identity confirmation dialog shown when an identical task already exists in Room.
 */
@Composable
fun DuplicateTaskDialog(
  existingTask: DownloadTask,
  onAddAgain: () -> Unit,
  onCancel: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onCancel,
    modifier = Modifier.testTag("duplicate_task_dialog"),
    title = { Text(text = stringResource(R.string.duplicate_task_title)) },
    text = {
      Text(
        text =
          stringResource(
            R.string.duplicate_task_body,
            existingTask.title,
            existingTask.formatLabel,
            existingTask.status.name,
          ),
      )
    },
    confirmButton = {
      TextButton(
        onClick = onAddAgain,
        modifier = Modifier.heightIn(min = 48.dp).testTag("duplicate_task_add_again"),
      ) {
        Text(text = stringResource(R.string.duplicate_task_add_again))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.heightIn(min = 48.dp).testTag("duplicate_task_cancel"),
      ) {
        Text(text = stringResource(R.string.duplicate_task_cancel))
      }
    },
  )
}
