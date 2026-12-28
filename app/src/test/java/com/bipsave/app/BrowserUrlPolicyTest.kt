package com.bipsave.app

import com.bipsave.app.domain.model.AddressInputResult
import com.bipsave.app.domain.model.WebNavigationDecision
import com.bipsave.app.domain.util.BrowserUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserUrlPolicyTest {

  @Test
  fun `resolveAddressInput handles empty, full URL, bare domain, and search terms`() {
    assertEquals(AddressInputResult.Empty, BrowserUrlPolicy.resolveAddressInput("   "))

    val fullHttps = BrowserUrlPolicy.resolveAddressInput("https://Example.ORG/path?a=1")
    assertTrue(fullHttps is AddressInputResult.LoadUrl)
    assertEquals("https://example.org/path?a=1", (fullHttps as AddressInputResult.LoadUrl).url)
    assertEquals("example.org", fullHttps.host)

    val bareDomain = BrowserUrlPolicy.resolveAddressInput("developer.android.com/docs")
    assertTrue(bareDomain is AddressInputResult.LoadUrl)
    assertEquals("https://developer.android.com/docs", (bareDomain as AddressInputResult.LoadUrl).url)

    val search = BrowserUrlPolicy.resolveAddressInput("android compose webview")
    assertTrue(search is AddressInputResult.SearchQuery)
    assertTrue((search as AddressInputResult.SearchQuery).searchUrl.startsWith("https://"))
    assertTrue(search.searchUrl.contains("android+compose+webview"))
  }

  @Test
  fun `resolveAddressInput and classifyNavigationUrl block unsafe schemes and prompt mailto or tel`() {
    val blockedSchemes =
      listOf(
        "javascript:alert(1)" to "javascript",
        "file:///etc/passwd" to "file",
        "content://media/external/file/1" to "content",
        "intent://scan/#Intent;scheme=zxing;end" to "intent",
        "ftp://example.org/file.zip" to "ftp",
        "data:text/html,<h1>Hi</h1>" to "data",
      )
    blockedSchemes.forEach { (url, expectedScheme) ->
      val addr = BrowserUrlPolicy.resolveAddressInput(url)
      assertTrue("Expected BlockedScheme for $url, got $addr", addr is AddressInputResult.BlockedScheme)
      assertEquals(expectedScheme, (addr as AddressInputResult.BlockedScheme).scheme)

      val nav = BrowserUrlPolicy.classifyNavigationUrl(url)
      assertTrue(
        "Expected BlockUnsupportedScheme for $url, got $nav",
        nav is WebNavigationDecision.BlockUnsupportedScheme,
      )
      assertEquals(expectedScheme, (nav as WebNavigationDecision.BlockUnsupportedScheme).scheme)
      assertFalse(BrowserUrlPolicy.isHttpOrHttps(url))
    }

    val mailto = BrowserUrlPolicy.classifyNavigationUrl("mailto:support@example.org")
    assertTrue(mailto is WebNavigationDecision.PromptExternalApp)
    assertEquals("mailto", (mailto as WebNavigationDecision.PromptExternalApp).scheme)

    val tel = BrowserUrlPolicy.classifyNavigationUrl("tel:+8801700000000")
    assertTrue(tel is WebNavigationDecision.PromptExternalApp)
    assertEquals("tel", (tel as WebNavigationDecision.PromptExternalApp).scheme)
  }

  @Test
  fun `validateSiteUrl allows http or https and bare domains, rejects invalid strings`() {
    assertEquals("https://example.org", BrowserUrlPolicy.validateSiteUrl("example.org"))
    assertEquals("https://example.org/a", BrowserUrlPolicy.validateSiteUrl("https://Example.org/a"))
    assertNotNull(BrowserUrlPolicy.validateSiteUrl("http://example.org"))
    assertNull(BrowserUrlPolicy.validateSiteUrl("javascript:alert(1)"))
    assertNull(BrowserUrlPolicy.validateSiteUrl("not a url"))
    assertNull(BrowserUrlPolicy.validateSiteUrl("   "))
    assertNull(BrowserUrlPolicy.validateSiteUrl("https://nohost"))
  }

  @Test
  fun `canonicalKey normalizes www and trailing slash while sanitizeForLog strips path and query`() {
    assertEquals(
      BrowserUrlPolicy.canonicalKey("https://www.Example.org/"),
      BrowserUrlPolicy.canonicalKey("https://example.org"),
    )
    assertEquals(
      "https://example.org",
      BrowserUrlPolicy.sanitizeForLog("https://example.org/private/path?token=SECRET123#frag"),
    )
    assertEquals("<empty>", BrowserUrlPolicy.sanitizeForLog(""))
  }
}
