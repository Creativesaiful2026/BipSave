package com.bipsave.app.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.bipsave.app.domain.model.AppLanguage
import java.util.Locale

/**
 * Applies the selected [AppLanguage] immediately to Compose resources and configuration
 * without forcing an Activity restart, while keeping Activity/Window unwrapping intact.
 */
@Composable
fun ProvideAppLocale(
  language: AppLanguage,
  content: @Composable () -> Unit,
) {
  val baseContext = LocalContext.current
  val baseConfiguration = LocalConfiguration.current

  val (localizedConfig, localizedContext) =
    remember(baseContext, baseConfiguration, language) {
      val locale = Locale.forLanguageTag(language.tag)
      val config = Configuration(baseConfiguration).apply { setLocale(locale) }
      val configContext = baseContext.createConfigurationContext(config)
      val wrapped = LocalizedContextWrapper(base = baseContext, localized = configContext)
      config to wrapped
    }

  CompositionLocalProvider(
    LocalConfiguration provides localizedConfig,
    LocalContext provides localizedContext,
    LocalResources provides localizedContext.resources,
    content = content,
  )
}

private class LocalizedContextWrapper(
  base: Context,
  private val localized: Context,
) : ContextWrapper(base) {
  override fun getResources(): Resources = localized.resources

  override fun getAssets(): AssetManager = localized.assets
}
