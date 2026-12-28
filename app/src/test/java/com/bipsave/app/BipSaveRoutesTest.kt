package com.bipsave.app

import com.bipsave.app.core.AppPolicy
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode
import com.bipsave.app.ui.shell.BipSaveDestination
import com.bipsave.app.ui.shell.buildBrowserRoute
import com.bipsave.app.ui.shell.buildFormatSelectRoute
import com.bipsave.app.ui.shell.buildLocalPreviewRoute
import com.bipsave.app.ui.shell.buildPlayerRoute
import com.bipsave.app.ui.shell.buildSearchRoute
import com.bipsave.app.ui.shell.decodeBrowserUrl
import com.bipsave.app.ui.shell.decodeFormatParam
import com.bipsave.app.ui.shell.decodePlayerMediaId
import com.bipsave.app.ui.shell.decodeSearchQuery
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3 unit tests validating tab routes, search/browser/player route encoding, locked policies,
 * version bump, Gradle/manifest hygiene, FGS mediaPlayback setup, and static WebView invariants.
 */
class BipSaveRoutesTest {

  @Test
  fun `top level destinations are ordered Download, Files, Tools with unique routes`() {
    val ordered = BipSaveDestination.ordered
    assertEquals(3, ordered.size)
    assertEquals(
      listOf(BipSaveDestination.DOWNLOAD, BipSaveDestination.FILES, BipSaveDestination.TOOLS),
      ordered,
    )
    assertEquals(3, ordered.map { it.graphRoute }.toSet().size)
    assertEquals(3, ordered.map { it.startRoute }.toSet().size)
    assertEquals(3, ordered.map { it.testTag }.toSet().size)
  }

  @Test
  fun `search route encodes and decodes spaces and Bengali text safely`() {
    val query = "বাংলা গল্প nature"
    val route = buildSearchRoute("  $query  ")
    val encodedPart = route.removePrefix("search/")
    assertEquals(query, decodeSearchQuery(encodedPart))
  }

  @Test
  fun `fromGraphRoute falls back safely to Download for unknown values`() {
    assertEquals(BipSaveDestination.DOWNLOAD, BipSaveDestination.fromGraphRoute(null))
    assertEquals(BipSaveDestination.DOWNLOAD, BipSaveDestination.fromGraphRoute("unknown_route"))
    assertEquals(BipSaveDestination.FILES, BipSaveDestination.fromGraphRoute("files_graph"))
    assertEquals(BipSaveDestination.TOOLS, BipSaveDestination.fromGraphRoute("tools_graph"))
  }

  @Test
  fun `browser route encodes and decodes URLs safely`() {
    val url = "https://example.org/docs?a=1&b=hello"
    val route = buildBrowserRoute(url = url, openInNewTab = true)
    val encoded = route.substringAfter("url=").substringBefore("&newTab=")
    assertEquals(url, decodeBrowserUrl(encoded))
    assertNull(decodeBrowserUrl(""))
    assertNull(decodeBrowserUrl(null))
  }

  @Test
  fun `player route encodes and decodes media ID and optional localTaskId safely`() {
    val route = buildPlayerRoute("sample_hls_demo")
    val encoded = route.substringAfter("mediaId=").substringBefore("&localTaskId=")
    assertEquals("sample_hls_demo", decodePlayerMediaId(encoded))

    val localRoute = buildPlayerRoute(mediaId = null, localTaskId = "task-123")
    assertEquals("task-123", decodeFormatParam(localRoute.substringAfter("localTaskId=")))

    val previewRoute = buildLocalPreviewRoute("img-42")
    assertTrue(previewRoute.startsWith("local_preview/"))
    assertEquals("img-42", decodeFormatParam(previewRoute.removePrefix("local_preview/")))

    assertNull(decodePlayerMediaId(""))
    assertNull(decodePlayerMediaId(null))
  }

  @Test
  fun `format select route encodes and decodes parameters safely`() {
    val route =
      buildFormatSelectRoute(
        mediaId = "sample_mp4_demo",
        sourceUrl = "https://example.org/demo.mp4?v=1",
        title = "বাংলা স্যাম্পল",
      )
    val idPart = route.substringAfter("mediaId=").substringBefore("&sourceUrl=")
    val urlPart = route.substringAfter("sourceUrl=").substringBefore("&title=")
    val titlePart = route.substringAfter("title=")
    assertEquals("sample_mp4_demo", decodeFormatParam(idPart))
    assertEquals("https://example.org/demo.mp4?v=1", decodeFormatParam(urlPart))
    assertEquals("বাংলা স্যাম্পল", decodeFormatParam(titlePart))
    assertNull(decodeFormatParam(""))
    assertNull(decodeFormatParam(null))
  }

  @Test
  fun `locked product policy and defaults match Phase 10 spec`() {
    assertEquals("BipSave", AppPolicy.APP_NAME)
    assertEquals("com.bipsave.app", AppPolicy.PACKAGE_ID)
    assertTrue(AppPolicy.IS_AD_FREE)
    assertEquals("personal", AppPolicy.BUILD_TRACK)
    assertEquals("1.3.0", AppPolicy.VERSION_NAME)
    assertEquals(11, AppPolicy.VERSION_CODE)

    val defaults = AppPreferences()
    assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
    assertEquals(AppLanguage.ENGLISH, defaults.language)
    assertFalse(defaults.hasCompletedOnboarding)
    assertTrue(defaults.isLocalProfileSignedIn)
    assertFalse(defaults.pipEnabled)
    assertTrue(defaults.lockScreenAudioEnabled)
  }

  @Test
  fun `gradle build, root build, catalog, and manifest are clean of ads, unused template SDKs, and extraction libs`() {
    val appGradle = stripComments(findProjectFile("build.gradle.kts").readLines(), "//")
    val rootGradle = stripComments(findRootFile("build.gradle.kts").readLines(), "//")
    val catalog = stripComments(findRootFile("gradle/libs.versions.toml").readLines(), "#")
    val manifest = findProjectFile("src/main/AndroidManifest.xml").readText()

    val forbiddenTokens =
      listOf(
        "play-services-ads",
        "com.google.android.ump",
        "ca-app-pub-",
        "applovin",
        "unity-ads",
        "inmobi",
        "vungle",
        "mbridge",
        "pangle",
        "youtubedl-android",
        "yt-dlp",
        "ffmpeg",
        "firebase",
        "google-services",
        "retrofit",
        "moshi",
      )

    forbiddenTokens.forEach { token ->
      assertFalse(
        "Forbidden token '$token' found in app/build.gradle.kts",
        appGradle.contains(token, ignoreCase = true),
      )
      assertFalse(
        "Forbidden token '$token' found in root build.gradle.kts",
        rootGradle.contains(token, ignoreCase = true),
      )
      assertFalse(
        "Forbidden token '$token' found in gradle/libs.versions.toml",
        catalog.contains(token, ignoreCase = true),
      )
      assertFalse(
        "Forbidden token '$token' found in AndroidManifest.xml",
        manifest.contains(token, ignoreCase = true),
      )
    }

    val forbiddenPermissions =
      listOf(
        "com.google.android.gms.permission.AD_ID",
        "ACCESS_ADSERVICES_AD_ID",
        "ACCESS_ADSERVICES_ATTRIBUTION",
        "ACCESS_ADSERVICES_CONFIG",
        "MANAGE_EXTERNAL_STORAGE",
        "SYSTEM_ALERT_WINDOW",
        "QUERY_ALL_PACKAGES",
        "REQUEST_INSTALL_PACKAGES",
        "PACKAGE_USAGE_STATS",
        "MODIFY_PHONE_STATE",
        "WRITE_EXTERNAL_STORAGE",
        "READ_MEDIA_VIDEO",
        "READ_MEDIA_AUDIO",
        "READ_MEDIA_VISUAL_USER_SELECTED",
      )

    forbiddenPermissions.forEach { perm ->
      assertFalse(
        "Unexpected permission '$perm' found in AndroidManifest.xml",
        manifest.contains(perm),
      )
    }

    // Phase 9 permits READ_EXTERNAL_STORAGE strictly capped at maxSdkVersion="32".
    if (manifest.contains("READ_EXTERNAL_STORAGE")) {
      val readExtTag =
        manifest.substringAfter("android.permission.READ_EXTERNAL_STORAGE").substringBefore("/>")
      assertTrue(
        "READ_EXTERNAL_STORAGE must declare android:maxSdkVersion=\"32\"",
        readExtTag.contains("android:maxSdkVersion=\"32\""),
      )
    }

    assertTrue(
      "Expected FOREGROUND_SERVICE permission in AndroidManifest.xml",
      manifest.contains("android.permission.FOREGROUND_SERVICE\""),
    )
    assertTrue(
      "Expected FOREGROUND_SERVICE_MEDIA_PLAYBACK permission in AndroidManifest.xml",
      manifest.contains("android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"),
    )
    assertTrue(
      "Expected POST_NOTIFICATIONS permission in AndroidManifest.xml",
      manifest.contains("android.permission.POST_NOTIFICATIONS"),
    )
    assertTrue(
      "Expected foregroundServiceType=\"mediaPlayback\" in AndroidManifest.xml",
      manifest.contains("android:foregroundServiceType=\"mediaPlayback\""),
    )
    assertTrue(
      "Expected FOREGROUND_SERVICE_DATA_SYNC permission in AndroidManifest.xml",
      manifest.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"),
    )
    assertTrue(
      "Expected foregroundServiceType=\"dataSync\" in AndroidManifest.xml",
      manifest.contains("android:foregroundServiceType=\"dataSync\""),
    )
    assertTrue(
      "Expected supportsPictureInPicture=\"true\" in AndroidManifest.xml",
      manifest.contains("android:supportsPictureInPicture=\"true\""),
    )

    // Phase 10 narrow <queries> strictly for WhatsApp & WhatsApp Business.
    val queriesBlock = manifest.substringAfter("<queries>").substringBefore("</queries>")
    assertTrue(queriesBlock.contains("com.whatsapp"))
    assertTrue(queriesBlock.contains("com.whatsapp.w4b"))
    assertEquals(2, Regex("<package\\s+android:name=").findAll(queriesBlock).count())

    // Phase 10 ACTION_SEND routed strictly through existing exported MainActivity (no new exported activities).
    assertEquals(1, Regex("<activity\\b").findAll(manifest).count())
    assertTrue(manifest.contains("android.intent.action.SEND"))
    assertTrue(manifest.contains("android:mimeType=\"image/*\""))
    assertTrue(manifest.contains("android:mimeType=\"video/*\""))

    // Phase 6 FileProvider invariants: non-exported, grantUriPermissions=true, scoped paths only.
    assertTrue(
      "Expected FileProvider declaration in AndroidManifest.xml",
      manifest.contains("androidx.core.content.FileProvider"),
    )
    assertTrue(
      "Expected FileProvider authority \${applicationId}.fileprovider",
      manifest.contains("android:authorities=\"\${applicationId}.fileprovider\""),
    )
    val providerBlock =
      manifest.substringAfter("androidx.core.content.FileProvider").substringBefore("</provider>")
    assertTrue(
      "FileProvider must have android:exported=\"false\"",
      providerBlock.contains("android:exported=\"false\""),
    )
    assertTrue(
      "FileProvider must have android:grantUriPermissions=\"true\"",
      providerBlock.contains("android:grantUriPermissions=\"true\""),
    )

    val filePathsXml =
      findProjectFile("src/main/res/xml/file_paths.xml")
        .readText()
        .replace(Regex("<!--[\\s\\S]*?-->"), "")
    assertFalse("file_paths.xml must never declare root-path", filePathsXml.contains("root-path"))
    assertFalse("file_paths.xml must never expose path=\".\"", filePathsXml.contains("path=\".\""))
    assertTrue(
      "file_paths.xml must scope external-files-path to Download/",
      filePathsXml.contains("path=\"Download/\""),
    )
    assertTrue(
      "file_paths.xml must scope files-path to downloads/",
      filePathsXml.contains("path=\"downloads/\""),
    )

    val mainKotlinFiles =
      findProjectFile("src/main/java")
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .toList()
    assertTrue("Expected Kotlin source files under src/main/java", mainKotlinFiles.isNotEmpty())

    val forbiddenWebViewPatterns =
      listOf(
        "addJavascriptInterface",
        "MIXED_CONTENT_ALWAYS_ALLOW",
        "allowFileAccess = true",
        "allowContentAccess = true",
        "allowUniversalAccessFromFileURLs = true",
        "allowFileAccessFromFileURLs = true",
        "handler?.proceed()",
        "handler.proceed()",
      )
    mainKotlinFiles.forEach { file ->
      val code = stripComments(file.readLines(), "//")
      forbiddenWebViewPatterns.forEach { pattern ->
        assertFalse(
          "Forbidden WebView pattern '$pattern' found in ${file.name}",
          code.contains(pattern),
        )
      }
    }
  }

  private fun findProjectFile(relativeToApp: String): File {
    val direct = File(relativeToApp)
    if (direct.exists()) return direct
    val fromRoot = File("app/$relativeToApp")
    if (fromRoot.exists()) return fromRoot
    throw IllegalStateException("Could not locate $relativeToApp from ${File(".").absolutePath}")
  }

  private fun stripComments(lines: List<String>, prefix: String): String =
    lines.filterNot { it.trimStart().startsWith(prefix) }.joinToString("\n")

  private fun findRootFile(relativeToRoot: String): File {
    val direct = File(relativeToRoot)
    if (direct.exists()) return direct
    val fromApp = File("../$relativeToRoot")
    if (fromApp.exists()) return fromApp
    throw IllegalStateException("Could not locate $relativeToRoot from ${File(".").absolutePath}")
  }
}
