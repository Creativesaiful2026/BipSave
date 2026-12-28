package com.bipsave.app.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.BuildConfig
import com.bipsave.app.R
import com.bipsave.app.data.download.DownloadPathStatus
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode

/**
 * Core Settings screen (S-09 / S-18) backed strictly by DataStore and real OS APIs.
 * Contains zero fake toggles, zero ad-consent entries, zero dead account/update buttons,
 * and supports 200% font scale and RTL cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val pathStatus by viewModel.pathStatus.collectAsStateWithLifecycle()
  val showLicenses by viewModel.showLicensesDialog.collectAsStateWithLifecycle()
  val showAbout by viewModel.showAboutDialog.collectAsStateWithLifecycle()
  val pathErrorFeedback by viewModel.pathErrorFeedback.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val folderPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
      viewModel.onCustomFolderPicked(uri)
    }

  val notificationsDenied =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) != PackageManager.PERMISSION_GRANTED

  Scaffold(
    modifier = Modifier.fillMaxSize().testTag("screen_settings"),
    containerColor = colorScheme.background,
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colorScheme.surface,
            titleContentColor = colorScheme.onSurface,
          ),
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.settings_back_description),
            )
          }
        },
        title = {
          Text(
            text = stringResource(R.string.settings_screen_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("settings_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // --- Download Settings ---
        item(key = "section_download") {
          SettingsSectionCard(
            icon = Icons.Outlined.Download,
            title = stringResource(R.string.settings_section_download),
            tag = "settings_section_download",
          ) {
            val isSafError = pathStatus is DownloadPathStatus.CustomSafError || pathErrorFeedback
            val pathSummary =
              when (val s = pathStatus) {
                is DownloadPathStatus.AppDefault -> stringResource(R.string.settings_download_path_default)
                is DownloadPathStatus.CustomSafReady -> s.label
                is DownloadPathStatus.CustomSafError ->
                  stringResource(R.string.settings_download_path_error_title)
              }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = stringResource(R.string.settings_download_path_title),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
              )
              Text(
                text = pathSummary,
                style = MaterialTheme.typography.bodySmall,
                color = if (isSafError) colorScheme.error else colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("settings_download_path_summary"),
              )
              if (isSafError) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.testTag("settings_download_path_error"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = stringResource(R.string.settings_download_path_error_body),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.error,
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    viewModel.onDismissPathErrorFeedback()
                    folderPickerLauncher.launch(null)
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("settings_pick_folder_button"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.settings_choose_folder),
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
                if (prefs.customDownloadTreeUri != null) {
                  TextButton(
                    onClick = viewModel::onResetDownloadFolderToDefault,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_reset_folder_button"),
                  ) {
                    Text(stringResource(R.string.settings_reset_folder))
                  }
                }
              }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = stringResource(R.string.files_policy_max_concurrent),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.settings_max_concurrent_summary, prefs.maxConcurrentDownloads),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (AppPreferences.MIN_CONCURRENT_DOWNLOADS..AppPreferences.MAX_CONCURRENT_DOWNLOADS).forEach { count ->
                  FilterChip(
                    selected = prefs.maxConcurrentDownloads == count,
                    onClick = { viewModel.onSetMaxConcurrent(count) },
                    label = { Text(count.toString()) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_concurrent_$count"),
                  )
                }
              }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

            SettingsSwitchRow(
              title = stringResource(R.string.files_policy_mobile_data),
              subtitle = stringResource(R.string.files_policy_mobile_data_desc),
              checked = prefs.allowMobileDataDownloads,
              onCheckedChange = viewModel::onSetAllowMobileData,
              tag = "settings_mobile_data_switch",
            )
          }
        }

        // --- Notifications Settings ---
        item(key = "section_notifications") {
          SettingsSectionCard(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_section_notifications),
            tag = "settings_section_notifications",
          ) {
            if (notificationsDenied) {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = colorScheme.errorContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("settings_notif_os_off_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = colorScheme.error,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = stringResource(R.string.settings_notif_system_off),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onErrorContainer,
                    )
                  }
                  TextButton(
                    onClick = {
                      val intent =
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                      runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text(stringResource(R.string.player_notif_enable_action))
                  }
                }
              }
            }

            SettingsSwitchRow(
              title = stringResource(R.string.settings_notif_progress_title),
              subtitle = stringResource(R.string.settings_notif_progress_desc),
              checked = prefs.downloadProgressNotificationsEnabled,
              onCheckedChange = viewModel::onSetDownloadProgressNotifications,
              tag = "settings_notif_progress_switch",
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            SettingsSwitchRow(
              title = stringResource(R.string.settings_notif_completed_title),
              subtitle = stringResource(R.string.settings_notif_completed_desc),
              checked = prefs.downloadCompletedNotificationsEnabled,
              onCheckedChange = viewModel::onSetDownloadCompletedNotifications,
              tag = "settings_notif_completed_switch",
            )
          }
        }

        // --- Playback Settings ---
        item(key = "section_playback") {
          SettingsSectionCard(
            icon = Icons.Outlined.PlayCircleOutline,
            title = stringResource(R.string.settings_section_playback),
            tag = "settings_section_playback",
          ) {
            SettingsSwitchRow(
              title = stringResource(R.string.settings_pip_title),
              subtitle = stringResource(R.string.settings_pip_desc),
              checked = prefs.pipEnabled,
              onCheckedChange = viewModel::onSetPipEnabled,
              tag = "settings_pip_switch",
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            SettingsSwitchRow(
              title = stringResource(R.string.settings_lockscreen_audio_title),
              subtitle = stringResource(R.string.settings_lockscreen_audio_desc),
              checked = prefs.lockScreenAudioEnabled,
              onCheckedChange = viewModel::onSetLockScreenAudioEnabled,
              tag = "settings_lockscreen_audio_switch",
            )
          }
        }

        // --- Appearance Settings ---
        item(key = "section_appearance") {
          SettingsSectionCard(
            icon = Icons.Outlined.Palette,
            title = stringResource(R.string.settings_section_appearance),
            tag = "settings_section_appearance",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = stringResource(R.string.settings_theme_title),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                  val labelRes =
                    when (mode) {
                      ThemeMode.SYSTEM -> R.string.settings_theme_system
                      ThemeMode.LIGHT -> R.string.settings_theme_light
                      ThemeMode.DARK -> R.string.settings_theme_dark
                    }
                  FilterChip(
                    selected = prefs.themeMode == mode,
                    onClick = { viewModel.onSetThemeMode(mode) },
                    label = { Text(stringResource(labelRes)) },
                    modifier =
                      Modifier.heightIn(min = 48.dp).testTag("settings_theme_${mode.storageKey}"),
                  )
                }
              }
            }
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = stringResource(R.string.info_language_label),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                  val labelRes =
                    when (lang) {
                      AppLanguage.ENGLISH -> R.string.info_language_english
                      AppLanguage.BENGALI -> R.string.info_language_bengali
                    }
                  FilterChip(
                    selected = prefs.language == lang,
                    onClick = { viewModel.onSetLanguage(lang) },
                    label = { Text(stringResource(labelRes)) },
                    modifier =
                      Modifier.heightIn(min = 48.dp).testTag("settings_lang_${lang.tag}"),
                  )
                }
              }
            }
          }
        }

        // --- Profile (Local, no login wall) ---
        item(key = "section_profile") {
          SettingsSectionCard(
            icon = Icons.Outlined.Person,
            title = stringResource(R.string.info_profile_label),
            tag = "settings_section_profile",
          ) {
            Text(
              text = stringResource(R.string.info_profile_value),
              style = MaterialTheme.typography.titleSmall,
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.settings_profile_local_note),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        // --- About & Licenses (no ads, no dead URLs, no Check for updates until Phase 12) ---
        item(key = "section_about") {
          SettingsSectionCard(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.settings_section_about),
            tag = "settings_section_about",
          ) {
            Text(
              text =
                stringResource(
                  R.string.info_version_value,
                  BuildConfig.VERSION_NAME,
                  BuildConfig.VERSION_CODE,
                ),
              style = MaterialTheme.typography.titleSmall,
              color = colorScheme.onSurface,
              modifier = Modifier.testTag("settings_version_text"),
            )
            Text(
              text = stringResource(R.string.info_privacy_note),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("settings_ad_free_privacy_note"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { viewModel.onShowLicenses(true) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_licenses_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Description,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(R.string.settings_oss_licenses),
                  modifier = Modifier.padding(start = 6.dp),
                )
              }
              TextButton(
                onClick = { viewModel.onShowAbout(true) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_about_dialog_button"),
              ) {
                Text(stringResource(R.string.settings_about_details))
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

  if (showLicenses) {
    AlertDialog(
      onDismissRequest = { viewModel.onShowLicenses(false) },
      modifier = Modifier.testTag("settings_licenses_dialog"),
      title = { Text(stringResource(R.string.settings_oss_licenses)) },
      text = {
        Text(
          text = stringResource(R.string.settings_oss_licenses_body),
          style = MaterialTheme.typography.bodySmall,
        )
      },
      confirmButton = {
        TextButton(
          onClick = { viewModel.onShowLicenses(false) },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.settings_ok))
        }
      },
    )
  }

  if (showAbout) {
    AlertDialog(
      onDismissRequest = { viewModel.onShowAbout(false) },
      modifier = Modifier.testTag("settings_about_dialog"),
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
          onClick = { viewModel.onShowAbout(false) },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.settings_ok))
        }
      },
    )
  }
}

@Composable
private fun SettingsSectionCard(
  icon: ImageVector,
  title: String,
  tag: String,
  content: @Composable () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth().testTag(tag),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
          modifier = Modifier.semantics { heading() },
        )
      }
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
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
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
    )
  }
}
