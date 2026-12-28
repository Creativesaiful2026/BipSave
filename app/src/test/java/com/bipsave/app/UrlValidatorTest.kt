package com.bipsave.app

import com.bipsave.app.data.repository.LocalSampleManifestRepository
import com.bipsave.app.domain.model.UrlValidationResult
import com.bipsave.app.domain.util.UrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for strict http/https URL validation and local sample-manifest matching.
 */
class UrlValidatorTest {

  @Test
  fun `empty and whitespace inputs return Empty`() {
    assertEquals(UrlValidationResult.Empty, UrlValidator.validate(null))
    assertEquals(UrlValidationResult.Empty, UrlValidator.validate(""))
    assertEquals(UrlValidationResult.Empty, UrlValidator.validate("   \n\t  "))
  }

  @Test
  fun `valid http and https URLs are normalized`() {
    val result = UrlValidator.validate("  HTTPS://Sample.BipSave.Local/media/coastal-walk  ")
    assertTrue(result is UrlValidationResult.Valid)
    val valid = result as UrlValidationResult.Valid
    assertEquals("https://sample.bipsave.local/media/coastal-walk", valid.normalizedUrl)
    assertEquals("sample.bipsave.local", valid.host)
  }

  @Test
  fun `extracts first http or https URL from surrounding share text`() {
    val result =
      UrlValidator.validate("Check this clip: https://example.org/videos/calm-rain.mp4.")
    assertTrue(result is UrlValidationResult.Valid)
    assertEquals(
      "https://example.org/videos/calm-rain.mp4",
      (result as UrlValidationResult.Valid).normalizedUrl,
    )
  }

  @Test
  fun `rejects unsafe or unsupported schemes`() {
    listOf("javascript:alert(1)", "file:///etc/passwd", "content://media/1", "intent://foo", "ftp://example.com/a")
      .forEach { bad ->
        val result = UrlValidator.validate(bad)
        assertTrue("Expected UnsupportedScheme for '$bad'", result is UrlValidationResult.UnsupportedScheme)
      }
  }

  @Test
  fun `rejects plain text and malformed URLs`() {
    listOf("hello world", "example.com/no-scheme", "https://", "https://nodot")
      .forEach { bad ->
        assertEquals("Expected InvalidSyntax for '$bad'", UrlValidationResult.InvalidSyntax, UrlValidator.validate(bad))
      }
  }

  @Test
  fun `local sample manifest matches canonical sample URL and rejects others`() {
    val manifest = LocalSampleManifestRepository()
    assertNotNull(manifest.matchUrl("https://sample.bipsave.local/media/coastal-walk/"))
    assertNull(manifest.matchUrl("https://example.net/not-in-manifest"))
  }
}
