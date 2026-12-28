package com.bipsave.app.domain.util

import com.bipsave.app.domain.model.AddressInputResult
import com.bipsave.app.domain.model.WebNavigationDecision
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Strict pure-Kotlin URL normalisation, scheme allowlist, and log-sanitisation helper for Phase 2.
 * Ensures only http/https URLs load inside WebView and never logs paths, tokens, or query strings.
 */
object BrowserUrlPolicy {
  private val ALLOWED_WEB_SCHEMES = setOf("http", "https")
  private val EXTERNAL_PROMPT_SCHEMES = setOf("mailto", "tel")
  private val SCHEME_PREFIX_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")
  private val DOMAIN_LIKE_REGEX =
    Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d{1,5})?(/.*)?$")
  private const val SEARCH_ENGINE_PREFIX = "https://duckduckgo.com/?q="

  fun resolveAddressInput(rawInput: String?): AddressInputResult {
    val trimmed = rawInput?.trim().orEmpty()
    if (trimmed.isEmpty()) return AddressInputResult.Empty

    val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed)
    if (schemeMatch != null) {
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.US)
      return when {
        scheme in ALLOWED_WEB_SCHEMES -> parseWebUrl(trimmed)
        scheme in EXTERNAL_PROMPT_SCHEMES -> AddressInputResult.ExternalSchemePrompt(scheme, trimmed)
        else -> AddressInputResult.BlockedScheme(scheme)
      }
    }

    // Domain-like text without scheme upgrades to HTTPS automatically.
    if (!trimmed.contains(' ') && DOMAIN_LIKE_REGEX.matches(trimmed)) {
      return parseWebUrl("https://$trimmed")
    }

    // Otherwise treat input as a search term over a privacy-friendly HTTPS endpoint.
    val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
    return AddressInputResult.SearchQuery(
      query = trimmed,
      searchUrl = "$SEARCH_ENGINE_PREFIX$encoded",
    )
  }

  /**
   * Validates an explicit site URL entered in Speed Dial / Bookmark forms.
   * Allows http/https URLs or bare domains (upgraded to https://); rejects everything else.
   */
  fun validateSiteUrl(rawInput: String?): String? {
    val trimmed = rawInput?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.contains(' ')) return null

    val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed)
    val candidate =
      when {
        schemeMatch == null -> {
          if (DOMAIN_LIKE_REGEX.matches(trimmed)) "https://$trimmed" else return null
        }
        schemeMatch.groupValues[1].lowercase(Locale.US) in ALLOWED_WEB_SCHEMES -> trimmed
        else -> return null
      }

    return when (val parsed = parseWebUrl(candidate)) {
      is AddressInputResult.LoadUrl -> parsed.url
      else -> null
    }
  }

  /**
   * Classifies any URL intercepted inside WebViewClient.shouldOverrideUrlLoading.
   */
  fun classifyNavigationUrl(rawUrl: String?): WebNavigationDecision {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) return WebNavigationDecision.BlockUnsupportedScheme("empty")

    val schemeMatch = SCHEME_PREFIX_REGEX.find(trimmed)
      ?: return WebNavigationDecision.BlockUnsupportedScheme("unknown")
    val scheme = schemeMatch.groupValues[1].lowercase(Locale.US)

    return when {
      scheme in ALLOWED_WEB_SCHEMES -> {
        val parsed = parseWebUrl(trimmed)
        if (parsed is AddressInputResult.LoadUrl) {
          WebNavigationDecision.AllowInWebView
        } else {
          WebNavigationDecision.BlockUnsupportedScheme(scheme)
        }
      }
      scheme in EXTERNAL_PROMPT_SCHEMES -> WebNavigationDecision.PromptExternalApp(scheme, trimmed)
      else -> WebNavigationDecision.BlockUnsupportedScheme(scheme)
    }
  }

  fun isHttpOrHttps(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    return classifyNavigationUrl(url) is WebNavigationDecision.AllowInWebView
  }

  fun canonicalKey(rawUrl: String): String {
    val valid = validateSiteUrl(rawUrl) ?: rawUrl.trim()
    val uri = runCatching { URI(valid) }.getOrNull() ?: return valid.lowercase(Locale.US).trimEnd('/')
    val scheme = uri.scheme?.lowercase(Locale.US) ?: "https"
    val host = uri.host?.lowercase(Locale.US)?.removePrefix("www.") ?: ""
    val port = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
    val path = uri.rawPath.orEmpty().trimEnd('/')
    val query = uri.rawQuery?.let { "?$it" }.orEmpty()
    return "$scheme://$host$port$path$query"
  }

  /**
   * Safe host-only summary for diagnostics so tokens, paths, and queries are never logged.
   */
  fun sanitizeForLog(rawUrl: String?): String {
    if (rawUrl.isNullOrBlank()) return "<empty>"
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return "<invalid>"
    val scheme = uri.scheme?.lowercase(Locale.US) ?: "<unknown>"
    val host = uri.host?.lowercase(Locale.US) ?: "<no-host>"
    return "$scheme://$host"
  }

  fun displayHostOrTitle(title: String, url: String): String {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isNotEmpty()) return trimmedTitle
    return runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()?.takeIf { it.isNotBlank() }
      ?: url
  }

  fun siteInitial(title: String, url: String): String {
    val label = displayHostOrTitle(title, url).trim()
    return label.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
  }

  private fun parseWebUrl(candidate: String): AddressInputResult {
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return AddressInputResult.InvalidAddress
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return AddressInputResult.InvalidAddress
    if (scheme !in ALLOWED_WEB_SCHEMES) return AddressInputResult.BlockedScheme(scheme)

    val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
      ?: return AddressInputResult.InvalidAddress
    if (!host.contains('.') && host != "localhost") {
      return AddressInputResult.InvalidAddress
    }

    val portPart = if (uri.port != -1) ":${uri.port}" else ""
    val pathPart = uri.rawPath.orEmpty()
    val queryPart = uri.rawQuery?.let { "?$it" }.orEmpty()
    val fragmentPart = uri.rawFragment?.let { "#$it" }.orEmpty()
    return AddressInputResult.LoadUrl(
      url = "$scheme://$host$portPart$pathPart$queryPart$fragmentPart",
      host = host,
    )
  }
}
