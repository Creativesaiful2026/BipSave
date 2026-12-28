package com.bipsave.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lightweight CI guard enforcing Phase 7 hardening and Phase 12C permanently ad-free invariants.
 * Fails immediately if ad SDKs, ad permissions, ad unit IDs, analytics, extraction libraries,
 * unsafe FileProvider roots, mutable PendingIntents, or weak backup/cleartext settings appear.
 */
class Phase12CAdFreeAuditTest {

  @Test
  fun `no ad, mediation, consent, analytics, or extraction SDKs in Gradle files or catalog`() {
    val sources =
      listOf(
        "app/build.gradle.kts" to findProjectFile("build.gradle.kts").readLines(),
        "build.gradle.kts" to findRootFile("build.gradle.kts").readLines(),
        "gradle/libs.versions.toml" to findRootFile("gradle/libs.versions.toml").readLines(),
      )
    val bannedSdkTokens =
      listOf(
        "com.google.android.gms:play-services-ads",
        "play-services-ads",
        "com.google.android.ump",
        "admob",
        "adsense",
        "applovin",
        "unity-ads",
        "ironsource",
        "inmobi",
        "vungle",
        "mbridge",
        "pangle",
        "firebase-analytics",
        "crashlytics",
        "mixpanel",
        "amplitude",
        "appsflyer",
        "adjust",
        "youtubedl-android",
        "yt-dlp",
        "ffmpeg",
      )

    sources.forEach { (name, lines) ->
      val commentPrefix = if (name.endsWith(".toml")) "#" else "//"
      val stripped = lines.filterNot { it.trimStart().startsWith(commentPrefix) }.joinToString("\n")
      bannedSdkTokens.forEach { token ->
        assertFalse(
          "Banned SDK token '$token' found in $name",
          stripped.contains(token, ignoreCase = true),
        )
      }
    }
  }

  @Test
  fun `no ad unit IDs, ad UI, ad consent code, secrets, or mutable PendingIntents in src main`() {
    val mainDir = findProjectFile("src/main")
    val files =
      mainDir.walkTopDown()
        .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
        .toList()
    assertTrue("Expected source files under src/main", files.isNotEmpty())

    val bannedPatterns =
      listOf(
        "ca-app-pub-",
        "com.google.android.gms.ads",
        "com.google.android.ump",
        "AdView",
        "InterstitialAd",
        "RewardedAd",
        "watch ad",
        "Ad privacy settings",
        "FLAG_MUTABLE",
        "AIza",
      )

    files.forEach { file ->
      val raw = file.readText()
      val stripped =
        when (file.extension) {
          "xml" -> raw.replace(Regex("<!--[\\s\\S]*?-->"), "")
          else -> raw.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
        }
      bannedPatterns.forEach { pattern ->
        assertFalse(
          "Banned pattern '$pattern' found in ${file.path}",
          stripped.contains(pattern, ignoreCase = true),
        )
      }
    }
  }

  @Test
  fun `manifest, FileProvider, backup rules, and network security config match Phase 7 hardening`() {
    val manifest =
      findProjectFile("src/main/AndroidManifest.xml")
        .readText()
        .replace(Regex("<!--[\\s\\S]*?-->"), "")

    assertTrue("allowBackup must be false", manifest.contains("android:allowBackup=\"false\""))
    assertTrue("usesCleartextTraffic must be false", manifest.contains("android:usesCleartextTraffic=\"false\""))

    val bannedPermissions =
      listOf(
        "AD_ID",
        "ACCESS_ADSERVICES_",
        "SYSTEM_ALERT_WINDOW",
        "MANAGE_EXTERNAL_STORAGE",
        "QUERY_ALL_PACKAGES",
        "REQUEST_INSTALL_PACKAGES",
        "PACKAGE_USAGE_STATS",
        "MODIFY_PHONE_STATE",
        "WRITE_EXTERNAL_STORAGE",
        "READ_MEDIA_VIDEO",
        "READ_MEDIA_AUDIO",
        "READ_MEDIA_VISUAL_USER_SELECTED",
      )
    bannedPermissions.forEach { perm ->
      assertFalse("Forbidden permission fragment '$perm' in AndroidManifest.xml", manifest.contains(perm))
    }
    if (manifest.contains("READ_EXTERNAL_STORAGE")) {
      val readExtTag =
        manifest.substringAfter("android.permission.READ_EXTERNAL_STORAGE").substringBefore("/>")
      assertTrue(
        "READ_EXTERNAL_STORAGE must stay capped at android:maxSdkVersion=\"32\"",
        readExtTag.contains("android:maxSdkVersion=\"32\""),
      )
    }

    val filePaths =
      findProjectFile("src/main/res/xml/file_paths.xml")
        .readText()
        .replace(Regex("<!--[\\s\\S]*?-->"), "")
    assertFalse("file_paths.xml must not use <root-path>", filePaths.contains("root-path"))
    assertFalse("file_paths.xml must not use <external-path>", filePaths.contains("external-path"))
    assertFalse("file_paths.xml must not expose path=\".\"", filePaths.contains("path=\".\""))

    val backupRules = findProjectFile("src/main/res/xml/backup_rules.xml").readText()
    assertTrue(backupRules.contains("exclude domain=\"database\""))
    assertTrue(backupRules.contains("exclude domain=\"sharedpref\""))
    assertTrue(backupRules.contains("exclude domain=\"file\""))

    val dataExtractionRules = findProjectFile("src/main/res/xml/data_extraction_rules.xml").readText()
    assertTrue(dataExtractionRules.contains("<cloud-backup>"))
    assertTrue(dataExtractionRules.contains("<device-transfer>"))

    val netConfig = findProjectFile("src/main/res/xml/network_security_config.xml").readText()
    assertTrue(netConfig.contains("cleartextTrafficPermitted=\"false\""))
  }

  @Test
  fun `EN and BN privacy copy honestly documents local-only data and permanently ad-free policy`() {
    val en = findProjectFile("src/main/res/values/strings.xml").readText()
    val bn = findProjectFile("src/main/res/values-bn/strings.xml").readText()

    assertTrue(en.contains("Permanently ad-free"))
    assertTrue(en.contains("no advertising SDKs"))
    assertTrue(en.contains("no advertising ID"))
    assertTrue(en.contains("no account or backend server"))

    assertTrue(bn.contains("স্থায়ীভাবে বিজ্ঞাপনমুক্ত"))
    assertTrue(bn.contains("বিজ্ঞাপন SDK"))
    assertTrue(bn.contains("বিজ্ঞাপন আইডি"))
  }

  private fun findProjectFile(relativeToApp: String): File {
    val direct = File(relativeToApp)
    if (direct.exists()) return direct
    val fromRoot = File("app/$relativeToApp")
    if (fromRoot.exists()) return fromRoot
    throw IllegalStateException("Could not locate $relativeToApp from ${File(".").absolutePath}")
  }

  private fun findRootFile(relativeToRoot: String): File {
    val direct = File(relativeToRoot)
    if (direct.exists()) return direct
    val fromApp = File("../$relativeToRoot")
    if (fromApp.exists()) return fromApp
    throw IllegalStateException("Could not locate $relativeToRoot from ${File(".").absolutePath}")
  }
}
