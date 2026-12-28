package com.bipsave.app.ui.status

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.bipsave.app.status.StatusSaverRepository

/**
 * Scrollable localized "How to download / save" help screen (F14.4).
 * Includes honest Android scoped-storage explanation and an Open WhatsApp launcher using narrow <queries>.
 */
@Composable
fun StatusHelpScreen(
  repository: StatusSaverRepository,
  onNavigateBack: () -> Unit,
) {
  BackHandler { onNavigateBack() }
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var showMissingNotice by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("screen_status_help")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onNavigateBack,
        modifier = Modifier.testTag("status_help_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(R.string.vault_cd_back),
        )
      }
      Text(
        text = stringResource(R.string.status_help_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
    }

    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("status_help_scroll"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        HelpStepCard(
          title = stringResource(R.string.status_help_step_1_title),
          body = stringResource(R.string.status_help_step_1_body),
        )
        HelpStepCard(
          title = stringResource(R.string.status_help_step_2_title),
          body = stringResource(R.string.status_help_step_2_body),
        )
        HelpStepCard(
          title = stringResource(R.string.status_help_step_3_title),
          body = stringResource(R.string.status_help_step_3_body),
        )

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = colorScheme.secondaryContainer.copy(alpha = 0.5f),
        ) {
          Text(
            text = stringResource(R.string.status_help_scoped_note),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(14.dp),
          )
        }

        if (showMissingNotice) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("status_help_whatsapp_missing"),
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.errorContainer.copy(alpha = 0.7f),
          ) {
            Text(
              text = stringResource(R.string.status_whatsapp_not_installed),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Button(
          onClick = {
            val intent = repository.findLaunchableWhatsAppIntent()
            if (intent != null) {
              runCatching { context.startActivity(intent) }
              showMissingNotice = false
            } else {
              showMissingNotice = true
            }
          },
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("status_help_open_whatsapp_button"),
        ) {
          Text(stringResource(R.string.status_action_open_whatsapp))
        }
      }
    }
  }
}

@Composable
private fun HelpStepCard(
  title: String,
  body: String,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
