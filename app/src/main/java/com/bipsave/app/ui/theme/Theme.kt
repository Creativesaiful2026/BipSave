package com.bipsave.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.bipsave.app.domain.model.ThemeMode

private val BipSaveLightColorScheme =
  lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = LightSurface,
    surfaceContainer = Color(0xFFF6EFE4),
    surfaceContainerHigh = Color(0xFFEDE4D6),
    surfaceContainerHighest = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
  )

private val BipSaveDarkColorScheme =
  darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF0A100F),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = Color(0xFF192624),
    surfaceContainerHigh = Color(0xFF20302E),
    surfaceContainerHighest = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
  )

@Immutable
data class BipSaveExtendedColors(
  val accent: Color,
  val accentText: Color,
  val brandDeepTeal: Color,
  val brandCream: Color,
  val isDark: Boolean,
)

val LocalBipSaveExtendedColors =
  staticCompositionLocalOf {
    BipSaveExtendedColors(
      accent = BipSaveAccentBrand,
      accentText = LightAccentText,
      brandDeepTeal = BipSavePrimaryBrand,
      brandCream = BipSaveBackgroundBrand,
      isDark = false,
    )
  }

object BipSaveThemeTokens {
  val extendedColors: BipSaveExtendedColors
    @Composable get() = LocalBipSaveExtendedColors.current
}

/**
 * Central BipSave Material 3 theme using locked brand colors (dynamic colors disabled so the
 * warm-sand / deep-teal / amber / terracotta identity remains consistent across devices).
 */
@Composable
fun BipSaveTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val useDark =
    when (themeMode) {
      ThemeMode.SYSTEM -> systemDark
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val colorScheme = if (useDark) BipSaveDarkColorScheme else BipSaveLightColorScheme
  val extendedColors =
    if (useDark) {
      BipSaveExtendedColors(
        accent = BipSaveAccentBrand,
        accentText = BipSaveAccentBrand,
        brandDeepTeal = BipSavePrimaryBrand,
        brandCream = BipSaveBackgroundBrand,
        isDark = true,
      )
    } else {
      BipSaveExtendedColors(
        accent = BipSaveAccentBrand,
        accentText = LightAccentText,
        brandDeepTeal = BipSavePrimaryBrand,
        brandCream = BipSaveBackgroundBrand,
        isDark = false,
      )
    }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).apply {
          isAppearanceLightStatusBars = !useDark
          isAppearanceLightNavigationBars = !useDark
        }
      }
    }
  }

  CompositionLocalProvider(LocalBipSaveExtendedColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = BipSaveTypography,
      shapes = BipSaveShapes,
      content = content,
    )
  }
}
