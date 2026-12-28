package com.bipsave.app.ui.cleaner

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.cleaner.AppStorageInspector
import com.bipsave.app.cleaner.BipSaveStorageBreakdown
import com.bipsave.app.domain.cleaner.CleanerPolicy
import com.bipsave.app.ui.components.InfoKeyValueRow

/**
 * Platform-honest App Storage overview (omits all-apps list to avoid `QUERY_ALL_PACKAGES`
 * and `PACKAGE_USAGE_STATS`). Shows BipSave's own real storage breakdown plus links to
 * Android's system App Info and device Storage settings.
 */
@Composable
fun AppStorageScreen(
  inspector: AppStorageInspector,
  onNavigateBack: () -> Unit,
) {
  BackHandler { onNavigateBack() }
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var breakdown by remember { mutableStateOf<BipSaveStorageBreakdown?>(null) }

  LaunchedEffect(inspector) {
    breakdown = inspector.measureOwnStorage()
  }

  Column(modifier = Modifier.fillMaxSize().testTag("screen_app_storage")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onNavigateBack,
        modifier = Modifier.testTag("app_storage_back_button"),
      ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.vault_cd_back))
      }
      Text(
        text = stringResource(R.string.app_storage_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("app_storage_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "policy_note") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.secondaryContainer.copy(alpha = 0.5f),
          ) {
            Text(
              text = stringResource(R.string.app_storage_policy_note),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        item(key = "own_breakdown") {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("app_storage_breakdown_card"),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Outlined.Storage, contentDescription = null, tint = colorScheme.primary)
                Text(
                  text = stringResource(R.string.app_storage_own_heading),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              val data = breakdown
              if (data == null) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
              } else {
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_internal_cache),
                  value = CleanerPolicy.formatBytes(data.internalCacheBytes),
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_external_cache),
                  value = CleanerPolicy.formatBytes(data.externalCacheBytes),
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_downloads),
                  value = CleanerPolicy.formatBytes(data.downloadsBytes),
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_vault),
                  value = CleanerPolicy.formatBytes(data.encryptedVaultBytes),
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_database),
                  value = CleanerPolicy.formatBytes(data.databaseBytes),
                )
                HorizontalDivider(color = colorScheme.outlineVariant)
                InfoKeyValueRow(
                  label = stringResource(R.string.app_storage_row_total),
                  value = CleanerPolicy.formatBytes(data.totalBytes),
                )
              }
            }
          }
        }

        item(key = "all_apps_unavailable") {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("app_storage_other_apps_note"),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surfaceVariant.copy(alpha = 0.5f),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = stringResource(R.string.app_storage_other_apps_title),
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = stringResource(R.string.app_storage_other_apps_desc),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        item(key = "system_settings_actions") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = {
                val intent =
                  Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                  }
                runCatching { context.startActivity(intent) }
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("app_storage_open_app_info"),
            ) {
              Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text(stringResource(R.string.app_storage_open_app_info))
            }
            OutlinedButton(
              onClick = {
                val intent = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                runCatching { context.startActivity(intent) }
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("app_storage_open_device_storage"),
            ) {
              Icon(Icons.Outlined.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text(stringResource(R.string.app_storage_open_device_storage))
            }
          }
        }

        item(key = "bottom_pad") { Spacer(modifier = Modifier.height(16.dp)) }
      }
    }
  }
}
