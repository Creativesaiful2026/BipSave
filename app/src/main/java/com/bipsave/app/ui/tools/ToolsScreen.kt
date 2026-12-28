package com.bipsave.app.ui.tools

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bipsave.app.BuildConfig
import com.bipsave.app.R
import com.bipsave.app.core.AppPolicy
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.ui.components.InfoKeyValueRow

/**
 * Tools top-level hub (S-08) exposing ONLY functional entries (Settings, About, Share app)
 * and clearly labelled disabled debug-only cards for unbuilt future modules (no dead cards).
 */
@Composable
fun ToolsScreen(
  activeLanguage: AppLanguage = AppLanguage.ENGLISH,
  onOpenVault: () -> Unit = {},
  onOpenCleaner: () -> Unit = {},
  onOpenPhotoClean: () -> Unit = {},
  onOpenAppStorage: () -> Unit = {},
  onOpenStatusSaver: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var showAboutDialog by remember { mutableStateOf(false) }

  val languageLabel =
    when (activeLanguage) {
      AppLanguage.ENGLISH -> stringResource(R.string.info_language_english)
      AppLanguage.BENGALI -> stringResource(R.string.info_language_bengali)
    }

  Box(
    modifier = Modifier.fillMaxSize().testTag("screen_tools"),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("tools_list"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(R.string.tools_screen_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = stringResource(R.string.tools_screen_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      item(key = "vault_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.Lock,
          title = stringResource(R.string.vault_title),
          subtitle = stringResource(R.string.tools_vault_subtitle),
          tag = "tools_open_vault_card",
          onClick = onOpenVault,
        )
      }

      item(key = "cleaner_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.CleaningServices,
          title = stringResource(R.string.cleaner_screen_title),
          subtitle = stringResource(R.string.tools_cleaner_subtitle),
          tag = "tools_open_cleaner_card",
          onClick = onOpenCleaner,
        )
      }

      item(key = "photo_clean_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.PhotoLibrary,
          title = stringResource(R.string.photo_clean_title),
          subtitle = stringResource(R.string.tools_photo_clean_subtitle),
          tag = "tools_open_photo_clean_card",
          onClick = onOpenPhotoClean,
        )
      }

      item(key = "app_storage_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.Storage,
          title = stringResource(R.string.app_storage_title),
          subtitle = stringResource(R.string.tools_app_storage_subtitle),
          tag = "tools_open_app_storage_card",
          onClick = onOpenAppStorage,
        )
      }

      item(key = "status_saver_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.PhotoLibrary,
          title = stringResource(R.string.status_saver_title),
          subtitle = stringResource(R.string.tools_status_saver_subtitle),
          tag = "tools_open_status_saver_card",
          onClick = onOpenStatusSaver,
        )
      }

      item(key = "settings_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.Settings,
          title = stringResource(R.string.settings_screen_title),
          subtitle = stringResource(R.string.tools_settings_subtitle),
          tag = "tools_open_settings_card",
          onClick = onOpenSettings,
        )
      }

      item(key = "share_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.Share,
          title = stringResource(R.string.tools_share_app_title),
          subtitle = stringResource(R.string.tools_share_app_subtitle),
          tag = "tools_share_app_card",
          onClick = {
            val shareIntent =
              Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                  Intent.EXTRA_TEXT,
                  context.getString(R.string.tools_share_app_text, BuildConfig.VERSION_NAME),
                )
              }
            runCatching {
              context.startActivity(
                Intent.createChooser(shareIntent, context.getString(R.string.tools_share_app_title)),
              )
            }
          },
        )
      }

      item(key = "about_entry") {
        ToolsActionCard(
          icon = Icons.Outlined.Info,
          title = stringResource(R.string.settings_section_about),
          subtitle = stringResource(R.string.info_version_value, AppPolicy.VERSION_NAME, AppPolicy.VERSION_CODE),
          tag = "tools_about_card",
          onClick = { showAboutDialog = true },
        )
      }

      item(key = "build_info") {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("tools_build_info_card"),
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = stringResource(R.string.info_card_heading),
              style = MaterialTheme.typography.titleMedium,
              color = colorScheme.onSurface,
              modifier = Modifier.semantics { heading() },
            )
            InfoKeyValueRow(
              label = stringResource(R.string.info_version_label),
              value = stringResource(R.string.info_version_value, AppPolicy.VERSION_NAME, AppPolicy.VERSION_CODE),
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            InfoKeyValueRow(
              label = stringResource(R.string.info_track_label),
              value = stringResource(R.string.info_track_value),
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            InfoKeyValueRow(
              label = stringResource(R.string.info_language_label),
              value = languageLabel,
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            InfoKeyValueRow(
              label = stringResource(R.string.info_ads_label),
              value = stringResource(R.string.info_ads_value),
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            InfoKeyValueRow(
              label = stringResource(R.string.info_profile_label),
              value = stringResource(R.string.info_profile_value),
            )
            Text(
              text = stringResource(R.string.info_privacy_note),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 4.dp),
            )
          }
        }
      }

      item(key = "bottom_spacer") {
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      modifier = Modifier.testTag("tools_about_dialog"),
      title = { Text(stringResource(R.string.app_name)) },
      text = {
        Text(
          text =
            "${stringResource(R.string.info_version_value, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)}\n\n${stringResource(R.string.info_privacy_note)}",
          style = MaterialTheme.typography.bodySmall,
        )
      },
      confirmButton = {
        TextButton(
          onClick = { showAboutDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.settings_ok))
        }
      },
    )
  }
}

@Composable
private fun ToolsActionCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.size(24.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
      )
    }
  }
}
