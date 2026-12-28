package com.bipsave.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.ui.theme.BipSaveThemeTokens

/**
 * Shared atmospheric warm-organic layout wrapper used by the three Phase 0 placeholder screens.
 * Supports light/dark modes, 200% font scaling via vertical scroll, and tablet width constraints.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BipSavePlaceholderScreen(
  screenTag: String,
  title: String,
  subtitle: String,
  emptyTitle: String,
  emptyBody: String,
  emblemContentDescription: String,
  icon: ImageVector? = null,
  showBrandMark: Boolean = false,
  showPolicyBadges: Boolean = false,
  isLocalProfileActive: Boolean = true,
  extraContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
  val colorScheme = MaterialTheme.colorScheme
  val extended = BipSaveThemeTokens.extendedColors
  val scrollState = rememberScrollState()

  val primaryGlow = colorScheme.primary.copy(alpha = if (extended.isDark) 0.14f else 0.08f)
  val secondaryGlow = colorScheme.secondary.copy(alpha = if (extended.isDark) 0.10f else 0.16f)
  val accentGlow = extended.accent.copy(alpha = if (extended.isDark) 0.08f else 0.10f)

  Box(
    modifier =
      Modifier.fillMaxSize()
        .testTag(screenTag)
        .drawBehind {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(secondaryGlow, Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.06f),
                radius = size.maxDimension * 0.42f,
              ),
            center = Offset(size.width * 0.92f, size.height * 0.06f),
            radius = size.maxDimension * 0.42f,
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(primaryGlow, Color.Transparent),
                center = Offset(size.width * 0.08f, size.height * 0.24f),
                radius = size.maxDimension * 0.36f,
              ),
            center = Offset(size.width * 0.08f, size.height * 0.24f),
            radius = size.maxDimension * 0.36f,
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(accentGlow, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.82f),
                radius = size.maxDimension * 0.30f,
              ),
            center = Offset(size.width * 0.85f, size.height * 0.82f),
            radius = size.maxDimension * 0.30f,
          )
        },
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 600.dp)
          .verticalScroll(scrollState)
          .padding(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      // Top screen header
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.displaySmall,
          color = colorScheme.onBackground,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyLarge,
          color = colorScheme.onSurfaceVariant,
        )
      }

      if (showPolicyBadges) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PolicyPill(
            text = stringResource(R.string.badge_ad_free),
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
          )
          if (isLocalProfileActive) {
            PolicyPill(
              text = stringResource(R.string.badge_local_profile),
              containerColor = colorScheme.secondaryContainer,
              contentColor = colorScheme.onSecondaryContainer,
            )
          }
          PolicyPill(
            text = stringResource(R.string.badge_personal_track),
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
          )
        }
      }

      // Elevated honest empty-state card
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        tonalElevation = 1.dp,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          horizontalAlignment = Alignment.Start,
        ) {
          if (showBrandMark) {
            BipSaveBrandEmblem(
              size = 64.dp,
              contentDescription = emblemContentDescription,
            )
          } else if (icon != null) {
            Surface(
              shape = CircleShape,
              color = colorScheme.primaryContainer,
              modifier = Modifier.size(56.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = icon,
                  contentDescription = emblemContentDescription,
                  tint = colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          }

          Surface(
            shape = MaterialTheme.shapes.small,
            color = colorScheme.tertiaryContainer,
          ) {
            Text(
              text = stringResource(R.string.status_coming_soon_chip),
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = emptyTitle,
              style = MaterialTheme.typography.headlineSmall,
              color = colorScheme.onSurface,
              modifier = Modifier.semantics { heading() },
            )
            Text(
              text = emptyBody,
              style = MaterialTheme.typography.bodyLarge,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (extraContent != null) {
        extraContent()
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun PolicyPill(
  text: String,
  containerColor: Color,
  contentColor: Color,
) {
  Surface(
    shape = CircleShape,
    color = containerColor,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

/**
 * Clean geometric BipSave mark drawn with Compose Canvas (organic leaf tray + rounded amber arrow).
 */
@Composable
fun BipSaveBrandEmblem(
  size: Dp,
  contentDescription: String,
  modifier: Modifier = Modifier,
) {
  val extended = BipSaveThemeTokens.extendedColors
  val secondary = MaterialTheme.colorScheme.secondary

  Surface(
    modifier = modifier.size(size).semantics { this.contentDescription = contentDescription },
    shape = MaterialTheme.shapes.large,
    color = extended.brandDeepTeal,
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
      val w = this.size.width
      val h = this.size.height

      // Soft cream organic leaf tray
      val tray =
        Path().apply {
          moveTo(w * 0.14f, h * 0.56f)
          cubicTo(w * 0.14f, h * 0.80f, w * 0.30f, h * 0.88f, w * 0.50f, h * 0.88f)
          cubicTo(w * 0.72f, h * 0.88f, w * 0.88f, h * 0.76f, w * 0.88f, h * 0.48f)
          lineTo(w * 0.88f, h * 0.36f)
          lineTo(w * 0.68f, h * 0.36f)
          cubicTo(w * 0.68f, h * 0.62f, w * 0.58f, h * 0.72f, w * 0.44f, h * 0.72f)
          cubicTo(w * 0.30f, h * 0.72f, w * 0.24f, h * 0.64f, w * 0.24f, h * 0.50f)
          close()
        }
      drawPath(path = tray, color = extended.brandCream)

      // Golden amber rounded downward arrow
      val shaftWidth = w * 0.22f
      val shaftLeft = (w - shaftWidth) / 2f
      drawRoundRect(
        color = secondary,
        topLeft = Offset(shaftLeft, h * 0.10f),
        size = Size(shaftWidth, h * 0.40f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
      )

      val arrowHead =
        Path().apply {
          moveTo(w * 0.27f, h * 0.42f)
          lineTo(w * 0.73f, h * 0.42f)
          lineTo(w * 0.50f, h * 0.67f)
          close()
        }
      drawPath(path = arrowHead, color = secondary)
      drawPath(
        path = arrowHead,
        color = secondary,
        style = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

@Composable
fun InfoKeyValueRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 16.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
