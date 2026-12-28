package com.bipsave.app.domain.util

import com.bipsave.app.domain.model.UrlValidationResult
import java.net.URI
import java.util.Locale

/**
 * Strict pure-Kotlin validator for user-pasted links.
 * Accepts only http/https URLs with a non-empty host. Never logs raw clipboard content.
 */
object UrlValidator {
  private val ALLOWED_SCHEMES = setOf("http", "https")
  private val SCHEME_PREFIX_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")
  private val EMBEDDED_URL_REGEX = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
  private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ')', ']', '}')

  fun validate(rawInput: String?): UrlValidationResult {
    val trimmed = rawInput?.trim().orEmpty()
    if (trimmed.isEmpty()) return UrlValidationResult.Empty

    // If the clipboard contains surrounding share text, extract the first http/https URL only.
    val candidate = extractCandidate(trimmed)

    val schemeMatch = SCHEME_PREFIX_REGEX.find(candidate)
    if (schemeMatch != null) {
      val scheme = schemeMatch.groupValues[1].lowercase(Locale.US)
      if (scheme !in ALLOWED_SCHEMES) {
        return UrlValidationResult.UnsupportedScheme(scheme)
      }
    } else {
      return UrlValidationResult.InvalidSyntax
    }

    val uri = runCatching { URI(candidate) }.getOrNull() ?: return UrlValidationResult.InvalidSyntax
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return UrlValidationResult.InvalidSyntax
    if (scheme !in ALLOWED_SCHEMES) {
      return UrlValidationResult.UnsupportedScheme(scheme)
    }

    val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
      ?: return UrlValidationResult.InvalidSyntax

    // Reject single-label gibberish hosts without a dot unless it is localhost for explicit tests.
    if (!host.contains('.') && host != "localhost") {
      return UrlValidationResult.InvalidSyntax
    }

    val normalizedPath = uri.rawPath.orEmpty()
    val normalizedQuery = uri.rawQuery?.let { "?$it" }.orEmpty()
    val portPart = if (uri.port != -1) ":${uri.port}" else ""
    val normalized = "$scheme://$host$portPart$normalizedPath$normalizedQuery"
    return UrlValidationResult.Valid(normalizedUrl = normalized, host = host)
  }

  private fun extractCandidate(trimmed: String): String {
    val embedded = EMBEDDED_URL_REGEX.find(trimmed)?.value ?: return trimmed
    return embedded.trimEnd { it in TRAILING_PUNCTUATION }
  }

  /**
   * Normalizes a URL for exact sample-manifest comparison (strips trailing slash and fragments).
   */
  fun canonicalKey(url: String): String {
    return when (val result = validate(url)) {
      is UrlValidationResult.Valid -> result.normalizedUrl.trimEnd('/')
      else -> url.trim().trimEnd('/').lowercase(Locale.US)
    }
  }
}
