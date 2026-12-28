package com.bipsave.app.ui.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.formatBytesHuman
import com.bipsave.app.domain.util.LibraryItem
import com.bipsave.app.domain.util.MediaFileType
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompletedLibraryRow(
  item: LibraryItem,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onOpen: () -> Unit,
  onLongPress: () -> Unit,
  onRename: () -> Unit,
  onShare: () -> Unit,
  onDownloadAgain: () -> Unit,
  onDelete: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  var menuExpanded by remember { mutableStateOf(false) }
  val dateText = remember(item.completedAtMillis) {
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.completedAtMillis))
  }
  val typeIcon =
    when (item.fileType) {
      MediaFileType.VIDEO -> Icons.Outlined.VideoFile
      MediaFileType.AUDIO -> Icons.Outlined.AudioFile
      MediaFileType.IMAGE -> Icons.Outlined.Image
      MediaFileType.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("files_completed_item_${item.task.id}")
        .combinedClickable(
          onClick = onOpen,
          onLongClick = onLongPress,
        ),
    shape = MaterialTheme.shapes.large,
    color = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surface,
    border =
      BorderStroke(
        width = if (isSelected) 1.5.dp else 1.dp,
        color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              if (isSelected) colorScheme.primary else colorScheme.surfaceVariant,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isSelected) Icons.Outlined.CheckCircle else typeIcon,
          contentDescription = null,
          tint = if (isSelected) colorScheme.onPrimary else colorScheme.primary,
          modifier = Modifier.size(24.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = item.task.title,
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (item.task.isUnread) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = colorScheme.secondaryContainer,
            ) {
              Text(
                text = stringResource(R.string.files_unread_badge),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text =
            "${item.task.container.uppercase()} • ${formatBytesHuman(item.sizeBytes)} • $dateText",
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = item.displayFileName,
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (!isSelectionMode) {
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("files_item_menu_${item.task.id}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.MoreVert,
              contentDescription = stringResource(R.string.files_item_actions_description),
              tint = colorScheme.onSurfaceVariant,
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
          ) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.files_action_share)) },
              leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onShare()
              },
              modifier = Modifier.testTag("files_action_share_${item.task.id}"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.files_action_rename)) },
              leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRename()
              },
              modifier = Modifier.testTag("files_action_rename_${item.task.id}"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.files_action_download_again)) },
              leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDownloadAgain()
              },
              modifier = Modifier.testTag("files_action_download_again_${item.task.id}"),
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.files_action_delete)) },
              leadingIcon = {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = null,
                  tint = colorScheme.error,
                )
              },
              onClick = {
                menuExpanded = false
                onDelete()
              },
              modifier = Modifier.testTag("files_action_delete_${item.task.id}"),
            )
          }
        }
      }
    }
  }
}

@Composable
fun MissingFileRow(
  item: LibraryItem,
  onCleanUp: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("files_missing_item_${item.task.id}"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.errorContainer.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.BrokenImage,
        contentDescription = null,
        tint = colorScheme.error,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.task.title,
          style = MaterialTheme.typography.labelLarge,
          color = colorScheme.onErrorContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.files_missing_row_label),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onErrorContainer,
        )
      }
      TextButton(
        onClick = onCleanUp,
        modifier = Modifier.heightIn(min = 48.dp).testTag("files_missing_cleanup_${item.task.id}"),
      ) {
        Text(stringResource(R.string.files_action_remove_record))
      }
    }
  }
}

@Composable
fun SelectionActionBar(
  selectedCount: Int,
  onSelectAll: () -> Unit,
  onClear: () -> Unit,
  onShareSelected: () -> Unit,
  onDeleteSelected: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("files_selection_bar"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.primaryContainer,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onClear,
        modifier = Modifier.testTag("files_selection_clear"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.files_selection_clear_desc),
          tint = colorScheme.onPrimaryContainer,
        )
      }
      Text(
        text = stringResource(R.string.files_selection_count, selectedCount),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onPrimaryContainer,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onSelectAll,
        modifier = Modifier.testTag("files_selection_select_all"),
      ) {
        Icon(
          imageVector = Icons.Outlined.SelectAll,
          contentDescription = stringResource(R.string.files_selection_select_all),
          tint = colorScheme.onPrimaryContainer,
        )
      }
      IconButton(
        onClick = onShareSelected,
        modifier = Modifier.testTag("files_selection_share"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Share,
          contentDescription = stringResource(R.string.files_action_share),
          tint = colorScheme.onPrimaryContainer,
        )
      }
      IconButton(
        onClick = onDeleteSelected,
        modifier = Modifier.testTag("files_selection_delete"),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.files_action_delete),
          tint = colorScheme.error,
        )
      }
    }
  }
}

@Composable
fun RenameFileDialog(
  task: DownloadTask,
  errorRes: Int?,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var value by remember(task.id) { mutableStateOf(task.title) }
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("files_rename_dialog"),
    title = { Text(stringResource(R.string.files_rename_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = value,
          onValueChange = { value = it },
          singleLine = true,
          label = { Text(stringResource(R.string.files_rename_label)) },
          isError = errorRes != null,
          supportingText =
            errorRes?.let { res ->
              { Text(text = stringResource(res)) }
            },
          modifier = Modifier.fillMaxWidth().testTag("files_rename_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(value) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("files_rename_confirm"),
      ) {
        Text(stringResource(R.string.files_rename_save))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("files_rename_cancel"),
      ) {
        Text(stringResource(R.string.confirm_download_cancel_button))
      }
    },
  )
}
