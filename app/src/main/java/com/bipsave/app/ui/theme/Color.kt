package com.bipsave.app.ui.theme

import androidx.compose.ui.graphics.Color

// Core BipSave brand palette (AI_STUDIO_BUILD_GUIDE.md §0.4.3)
val BipSavePrimaryBrand = Color(0xFF0F3D3A)
val BipSaveSecondaryBrand = Color(0xFFF4B13B)
val BipSaveAccentBrand = Color(0xFFE0745E)
val BipSaveBackgroundBrand = Color(0xFFF2E6D6)

// Light theme accessible tokens (WCAG AA contrast verified per §0.4.3)
val LightPrimary = BipSavePrimaryBrand
val LightOnPrimary = Color(0xFFFFFFFF) // ~12.0:1 on #0F3D3A
val LightPrimaryContainer = Color(0xFFCBE8E2)
val LightOnPrimaryContainer = Color(0xFF00201D)

val LightSecondary = BipSaveSecondaryBrand
val LightOnSecondary = BipSavePrimaryBrand // ~6.4:1 on #F4B13B
val LightSecondaryContainer = Color(0xFFFCE4B3)
val LightOnSecondaryContainer = Color(0xFF332100)

// Derived accentText for legible small text/icons on light surfaces (>= 5.1:1 on #F2E6D6)
val LightAccentText = Color(0xFF9E4434)
val LightTertiary = LightAccentText
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFF8DCD5)
val LightOnTertiaryContainer = Color(0xFF2B0F0A)

val LightBackground = BipSaveBackgroundBrand
val LightOnBackground = BipSavePrimaryBrand // ~9.8:1 on #F2E6D6
val LightSurface = Color(0xFFFFF9F1)
val LightOnSurface = Color(0xFF14201F)
val LightSurfaceVariant = Color(0xFFE9DCCB)
val LightOnSurfaceVariant = Color(0xFF3B4947)
val LightOutline = Color(0xFF6B7875)
val LightOutlineVariant = Color(0xFFC9BCAE)

val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFF9DEDC)
val LightOnErrorContainer = Color(0xFF410E0B)

// Dark theme accessible tokens (§0.4.3)
val DarkPrimary = Color(0xFF7FD1C7)
val DarkOnPrimary = Color(0xFF00201D)
val DarkPrimaryContainer = Color(0xFF0A4F4A)
val DarkOnPrimaryContainer = Color(0xFFCBE8E2)

val DarkSecondary = BipSaveSecondaryBrand
val DarkOnSecondary = BipSavePrimaryBrand
val DarkSecondaryContainer = Color(0xFF573C00)
val DarkOnSecondaryContainer = Color(0xFFFCE4B3)

val DarkTertiary = BipSaveAccentBrand
val DarkOnTertiary = Color(0xFF2B0F0A)
val DarkTertiaryContainer = Color(0xFF6B2A1E)
val DarkOnTertiaryContainer = Color(0xFFF8DCD5)

val DarkBackground = Color(0xFF0E1514)
val DarkOnBackground = BipSaveBackgroundBrand
val DarkSurface = Color(0xFF14201F)
val DarkOnSurface = BipSaveBackgroundBrand
val DarkSurfaceVariant = Color(0xFF1E2C2A)
val DarkOnSurfaceVariant = Color(0xFFC4D0CD)
val DarkOutline = Color(0xFF889693)
val DarkOutlineVariant = Color(0xFF2B3B38)

val DarkError = Color(0xFFF2B8B5)
val DarkOnError = Color(0xFF601410)
val DarkErrorContainer = Color(0xFF8C1D18)
val DarkOnErrorContainer = Color(0xFFF9DEDC)
