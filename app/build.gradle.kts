plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.bipsave.app"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.bipsave.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 11
    versionName = "1.3.0"

    buildConfigField("boolean", "IS_AD_FREE", "true")
    buildConfigField("String", "BUILD_TRACK", "\"personal\"")
    // Non-secret owned/authorised public sample HTTPS streams for Phase 3 playback only.
    buildConfigField(
      "String",
      "SAMPLE_MP4_URL",
      "\"https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4\"",
    )
    buildConfigField(
      "String",
      "SAMPLE_MP3_URL",
      "\"https://storage.googleapis.com/exoplayer-test-media-0/play.mp3\"",
    )
    buildConfigField(
      "String",
      "SAMPLE_HLS_URL",
      "\"https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8\"",
    )

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Root APK copy task for BipSave Track B (personal build).
// Universal artifact name is used across clean core phases (no ABI filter).
val bipVersionName: String = android.defaultConfig.versionName ?: "1.3.0"
val bipApkSuffix: String = providers.gradleProperty("bipSaveApkSuffix").orElse("personal-debug").get()
val bipDebugApkDir = layout.buildDirectory.dir("outputs/apk/debug")
val bipRootApkFile = rootProject.layout.projectDirectory.file("BipSave-v${bipVersionName}-${bipApkSuffix}.apk")

tasks.register("copyDebugApkToRoot") {
  dependsOn("assembleDebug")
  inputs.dir(bipDebugApkDir)
  outputs.file(bipRootApkFile)
  val srcDirProvider = bipDebugApkDir
  val dstFileProvider = bipRootApkFile
  doLast {
    val srcApk =
      srcDirProvider.get().asFile.listFiles()?.firstOrNull { it.isFile && it.extension == "apk" }
        ?: error("No debug APK found in ${srcDirProvider.get().asFile}")
    val dstFile = dstFileProvider.asFile
    srcApk.copyTo(dstFile, overwrite = true)
    logger.lifecycle("Copied debug APK to root: ${dstFile.absolutePath} (${dstFile.length()} bytes)")
  }
}

// Note: BipSave is permanently ad-free. Never add ad SDKs, advertising-ID, or UMP dependencies.
// Do not add YouTube/yt-dlp/FFmpeg/GPL extraction dependencies.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  implementation(libs.tink.android)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.okhttp.mockwebserver)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
}
