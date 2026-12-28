package com.bipsave.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.ui.components.BipSaveBrandEmblem
import com.bipsave.app.ui.theme.BipSaveTheme
import com.bipsave.app.ui.theme.BipSaveThemeTokens

/**
 * First-run language selection screen (F1.1).
 * Persists user choice in DataStore and applies immediately.
 * Pressing Back keeps default/system language and opens the shell without repeating this prompt.
 */
@Composable
fun OnboardingScreen(
  initialLanguage: AppLanguage,
  onLanguagePreview: (AppLanguage) -> Unit,
  onConfirm: (AppLanguage) -> Unit,
  onDismissWithDefault: () -> Unit,
) {
  var selectedTag by rememberSaveable { mutableStateOf(initialLanguage.tag) }
  val selectedLanguage = AppLanguage.fromTag(selectedTag)

  // T-0104: Back on onboarding keeps default/system language and proceeds to shell.
  BackHandler { onDismissWithDefault() }

  val colorScheme = MaterialTheme.colorScheme
  val extended = BipSaveThemeTokens.extendedColors
  val scrollState = rememberScrollState()

  val primaryGlow = colorScheme.primary.copy(alpha = if (extended.isDark) 0.18f else 0.10f)
  val secondaryGlow = colorScheme.secondary.copy(alpha = if (extended.isDark) 0.12f else 0.18f)
  val accentGlow = extended.accent.copy(alpha = if (extended.isDark) 0.10f else 0.12f)

  Surface(
    modifier = Modifier.fillMaxSize().testTag("screen_onboarding"),
    color = colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .drawBehind {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(secondaryGlow, Color.Transparent),
                  center = Offset(size.width * 0.88f, size.height * 0.08f),
                  radius = size.maxDimension * 0.45f,
                ),
              center = Offset(size.width * 0.88f, size.height * 0.08f),
              radius = size.maxDimension * 0.45f,
            )
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(primaryGlow, Color.Transparent),
                  center = Offset(size.width * 0.12f, size.height * 0.30f),
                  radius = size.maxDimension * 0.38f,
                ),
              center = Offset(size.width * 0.12f, size.height * 0.30f),
              radius = size.maxDimension * 0.38f,
            )
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(accentGlow, Color.Transparent),
                  center = Offset(size.width * 0.80f, size.height * 0.88f),
                  radius = size.maxDimension * 0.34f,
                ),
              center = Offset(size.width * 0.80f, size.height * 0.88f),
              radius = size.maxDimension * 0.34f,
            )
          }
          .windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 560.dp)
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          BipSaveBrandEmblem(
            size = 56.dp,
            contentDescription = stringResource(R.string.home_icon_description),
          )
          Column {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
            )
            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
              Text(
                text = stringResource(R.string.badge_ad_free),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.displaySmall,
            color = colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = stringResource(R.string.onboarding_bilingual_hint),
            style = MaterialTheme.typography.titleMedium,
            color = extended.accentText,
          )
          Text(
            text = stringResource(R.string.onboarding_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
          )
        }

        Column(
          modifier = Modifier.fillMaxWidth().selectableGroup(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          LanguageOptionCard(
            title = stringResource(R.string.onboarding_lang_english_title),
            subtitle = stringResource(R.string.onboarding_lang_english_subtitle),
            selected = selectedLanguage == AppLanguage.ENGLISH,
            testTag = "onboarding_lang_en",
            onClick = {
              selectedTag = AppLanguage.ENGLISH.tag
              onLanguagePreview(AppLanguage.ENGLISH)
            },
          )
          LanguageOptionCard(
            title = stringResource(R.string.onboarding_lang_bengali_title),
            subtitle = stringResource(R.string.onboarding_lang_bengali_subtitle),
            selected = selectedLanguage == AppLanguage.BENGALI,
            testTag = "onboarding_lang_bn",
            onClick = {
              selectedTag = AppLanguage.BENGALI.tag
              onLanguagePreview(AppLanguage.BENGALI)
            },
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
          onClick = { onConfirm(selectedLanguage) },
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 52.dp)
              .testTag("onboarding_continue_button"),
          shape = MaterialTheme.shapes.extraLarge,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
            ),
        ) {
          Text(
            text = stringResource(R.string.onboarding_continue_button),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(vertical = 4.dp),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
          )
          Text(
            text = stringResource(R.string.onboarding_footer_note),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun LanguageOptionCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val selectedDesc = stringResource(R.string.onboarding_selected_description)

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 68.dp)
        .testTag(testTag)
        .semantics { if (selected) stateDescription = selectedDesc }
        .selectable(
          selected = selected,
          role = Role.RadioButton,
          onClick = onClick,
        ),
    shape = MaterialTheme.shapes.large,
    color = if (selected) colorScheme.primaryContainer else colorScheme.surface,
    border =
      BorderStroke(
        width = if (selected) 2.dp else 1.dp,
        color = if (selected) colorScheme.primary else colorScheme.outlineVariant,
      ),
    tonalElevation = if (selected) 2.dp else 0.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (selected) {
              colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            } else {
              colorScheme.onSurfaceVariant
            },
        )
      }
      Icon(
        imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
        contentDescription = null,
        tint = if (selected) colorScheme.primary else colorScheme.outline,
        modifier = Modifier.size(26.dp),
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
  BipSaveTheme {
    OnboardingScreen(
      initialLanguage = AppLanguage.ENGLISH,
      onLanguagePreview = {},
      onConfirm = {},
      onDismissWithDefault = {},
    )
  }
}
