# MASTER_SPEC.md — Snaptube (Static Reverse-Engineering Blueprint)

**Target analysed:** `/storage/emulated/0/REA/Snaptube.apk` (original file, untouched)
**Document purpose:** Implementation-ready specification of the observed product behaviour for a clean-room rebuild (e.g. with Google AI Studio), derived from static analysis only.
**Companion documents:** `FUNCTIONAL_SPEC.md` (interaction-level requirements), `TESTING_CHECKLIST.md` (verification plan).

> **Clean-room notice.** This document records observed behaviour and data structures for interoperability/rebuild planning. It does not authorise copying proprietary code, brand assets, obfuscated plugin logic, or bypassing platform/website terms. A rebuild must use its own branding/assets, licensed libraries, official/authorised content APIs, and must not reuse embedded vendor SDK keys or third-party server endpoints as its own.

---

## 0. Document Control

| Field | Value |
|---|---|
| Analysis date | 2026-12-25 |
| Analysis mode | Static only (no device attached; `adb devices` via REA returned empty) |
| Tooling | Apktool 2.11.1 (full resource/manifest decode), JADX 1.5.1 (partial full run + targeted single-class decompilation), Python 3.14 resource resolver over decoded resources, OpenJDK 17 |
| Evidence labels | `VERIFIED`, `PARTIALLY VERIFIED`, `INFERRED`, `UNKNOWN` |

### 0.1 Evidence Labels Used Throughout

| Label | Meaning |
|---|---|
| `VERIFIED` | Directly observed in the decoded manifest, resources, assets, or decompiled/disassembled code; identifier or literal quoted. |
| `PARTIALLY VERIFIED` | Core fact observed, but the full call path/behaviour was not traced end-to-end (obfuscated chain, non-decompiled class, or server-dependent branch). |
| `INFERRED` | Logical consequence of verified evidence; runtime appearance/behaviour not executed. |
| `UNKNOWN` | Not determinable from statically accessible artefacts; listed in §20 and mapped to tests in `TESTING_CHECKLIST.md`. |

### 0.2 What "VERIFIED" Does and Does Not Mean

- "VERIFIED" for a visual description means the corresponding layout XML/attribute or code call exists in the decoded APK. It does **not** mean the screen was rendered, measured, or interacted with on a device.
- All runtime visuals, animation timing, exact pixel results, device-dependent behaviour, server responses, ad creatives, and permission-dialog sequences are `INFERRED` or `UNKNOWN` unless the behaviour is encoded in a static literal/code path.
- The full JADX run did not complete during analysis (reached 63% of 18,229 classes). Conclusions are based on decoded resources/manifest plus ~22k partially decompiled sources and targeted single-class decompilations of core classes. Non-decompiled obfuscated classes remain `PARTIALLY VERIFIED`/`UNKNOWN`.

---

## 1. APK Identity & Integrity Baseline

| Attribute | Value | Evidence |
|---|---|---|
| File path | `/storage/emulated/0/REA/Snaptube.apk` | VERIFIED |
| Size | 32,192,970 bytes | VERIFIED |
| SHA-256 | `00036bca3670302fa298d7761249a1b9d1807a5f18f35cfaf3c88a9214e29610` | VERIFIED |
| App label | Snaptube (`@string/app_name`) | VERIFIED |
| Package name | `com.snaptube.premium` | VERIFIED |
| versionName | `7.70.0.77069310` | VERIFIED |
| versionCode | `77069310` | VERIFIED |
| minSdk / targetSdk / compileSdk | 21 / 36 / 36 | VERIFIED |
| installLocation | auto | VERIFIED |
| Zip entries | 3,837 | VERIFIED |
| Code | 5 DEX files (`classes.dex` ~9 MB, `classes2.dex` ~8.8 MB, `classes3.dex` ~8.4 MB, `classes4.dex` ~11.1 MB, `classes5.dex` ~4.4 MB) | VERIFIED |
| Resource table | `resources.arsc` ~4.9 MB | VERIFIED |
| Native ABIs | `arm64-v8a` (17 `.so`), `armeabi-v7a` (19 `.so`); no x86/x86_64 | VERIFIED |
| Locales | 89 `values-*` configurations incl. `values-bn` | VERIFIED |
| Deep-link scheme | `snaptube://`, `app://speeddial`, `app://credits`, plus HTTPS hosts listed in §6.5 | VERIFIED |

### 1.1 Signing Certificate

| Field | Value | Evidence |
|---|---|---|
| Owner / Issuer | `CN=wandoujia, OU=wandoujia, O=wandoulabs, L=beijing, C=CN` | VERIFIED |
| Serial | `4c864e0c` | VERIFIED |
| Validity | 2010-09-07 → 2060-08-25 | VERIFIED |
| Signature algorithm / key | SHA1withRSA, 1024-bit RSA (legacy/weak by current standards) | VERIFIED |
| Certificate SHA-1 | `BE:13:53:53:43:7D:70:4F:3A:37:E2:B4:13:D0:40:A5:DD:FF:4F:19` | VERIFIED |
| Certificate SHA-256 | `1B:B6:85:4E:6A:5D:AC:4C:08:AF:DE:81:67:AC:51:3B:C9:94:D9:E7:77:5A:79:5C:8B:88:2F:DE:D3:34:FE:9E` | VERIFIED |

> Rebuild implication: do not reuse this certificate or package name. Use a modern signing key (RSA ≥2048 or EC P-256, SHA-256) and your own application ID.

### 1.2 Native Libraries (VERIFIED filenames)

`arm64-v8a`: `libbuffer_pgl.so`, `libcrashlytics-common.so`, `libcrashlytics-handler.so`, `libcrashlytics-trampoline.so`, `libcrashlytics.so`, `libdaemon_api20.so`, `libdaemon_api21.so`, `libfastmd5_v1.so`, `libfile_lock_pgl.so`, `libimagehash.so`, `libmmkv.so`, `libmp3cvt.so`, `libnms.so`, `libpglarmor.so`, `libtt_ugen_layout.so`, `libvideo_v1.so`, `libzstd-jni-1.5.7-11.so`.

`armeabi-v7a` includes the above family plus `libmatrix-hookcommon.so`, `libmatrix-pthreadhook.so`, `libvideo_v1_v7a.so` (19 total).

| Library | Likely role | Evidence |
|---|---|---|
| `libmmkv.so` | Key-value storage (MMKV) | VERIFIED file; usage INFERRED |
| `libmp3cvt.so`, `libvideo_v1*.so` | Audio/video transcoding and remux used by download conversion | PARTIALLY VERIFIED (filename + task types TASK_MP3/M4A/WEBM/EXTRACT_AUDIO; native call sites not traced) |
| `libimagehash.so` | Perceptual image hashing for duplicate/similar photo cleaner | INFERRED (filename + photo cleaner feature) |
| `libcrashlytics*.so` | Firebase Crashlytics NDK crash capture | VERIFIED (name); config INFERRED |
| `libpglarmor.so`, `libbuffer_pgl.so`, `libfile_lock_pgl.so` | Ad-SDK (Pangle/PGL) protection helpers | INFERRED |
| `libdaemon_api20/21.so`, `libnms.so`, `libtt_ugen_layout.so` | Process keeper / ad SDK support (ByteDance/Pangle) | INFERRED |
| `libzstd-jni` | Zstandard compression | VERIFIED |

No `lib/` for x86 emulators: an x86_64 emulator requires translation (ARM-on-x86) or will fail to load native components used by ads/conversion.

---

## 2. Package Contents & Resource Inventory

### 2.1 Resource counts (VERIFIED)

| Resource type | Count |
|---|---|
| `layout` | 1,051 |
| `drawable` | 1,627 |
| `style` | 805 |
| `string` | 1,972 |
| `mipmap` | 5 |
| `menu` | 17 |
| `xml` (incl. preferences, provider paths, network config) | 11 |
| `animator` | 27 |
| `navigation` graphs | 4 (`0x7f100000`–`0x7f100003`) |
| `R.java` constants | 12,764 (`id` 3,448; `layout` 1,055; `drawable` 1,987; `string` 1,972; `color` 855; `dimen` 657; `style` 805) |

Most framework/app resource **file names are obfuscated** (`APKTOOL_DUMMYVAL_0x...` after Apktool decode); resource **IDs referenced from code are semantic** (`R.id.downloaded_container`, `R.id.main_tab_strip`, etc.). Resource names with readable text are mostly third-party SDK (Huawei, Pangle, MBridge, InMobi, Zendesk, Intercom, Matisse) resources. All UI identification in this document therefore comes from layout IDs + child IDs + literals.

### 2.2 Assets (VERIFIED)

- `assets/full_sites.json`: 48 site entries with `title`, `url`, `largeIconUrl`, `smallIconUrl` (e.g. YouTube `https://m.youtube.com`, Vimeo `https://vimeo.com/`, Instagram `https://www.instagram.com/`, Facebook, Twitter, Dailymotion, etc.). Used for the video-sites/speed-dial catalogue.
- `assets/languages.json`, `assets/country_languages.json`: language/locale metadata.
- `assets/lang.pack` (zip): `index.txt`, `keys.txt`, per-locale files such as `bn.txt` — downloadable/overlaid translation pack.
- Lottie JSON animations, toolbar assets, HTML/JS resources under `res/raw` (e.g. `0x7f13000a.js`, `0x7f13000f.json`, `0x7f130012.html`).
- No `.ttf`/`.otf` font files in the APK: typography relies on platform fonts plus weighted `textStyle`/`textSize` (`INFERRED` for system default family; `VERIFIED` for absence of bundled fonts).

### 2.3 Manifest-embedded metadata feature flags (VERIFIED keys)

Playback/extraction flags: shorts, multi-format-ins, HLS, YT post, mp4 mock m4a/mp3, photo music/video, YT live/album track/multi-audio, YT SABR/plugin, YT JS inject CSP fix, TikTok photo alias, movie/tv extract, m3u8/m4s, Cronet, Meta search (`com.facebook.katana`-related), route-intent extract. Analytics/ads SDK metadata: Firebase, Facebook SDK, SensorsData, Pangle 8.1.6.8, Huawei Ads, Crashlytics, Intercom, Zendesk, ExoPlayer, WorkManager, MMKV.

---

## 3. Technology Stack

| Layer | Observed technology | Evidence |
|---|---|---|
| Language | Kotlin (majority of app classes, `@Metadata`, coroutines/Flow, `kotlin.a.b` lazy) + Java | VERIFIED |
| UI | Android Views/XML layouts, ViewBinding (generated binding classes such as `C0821gl0` for `FilesFragment`), Material Components, AndroidX AppCompat, CoordinatorLayout, ViewPager/ViewPager2, RecyclerView, ConstraintLayout, Lottie, MotionLayout (`res/xml/*` MotionScene `0x7f150000`) | VERIFIED |
| Navigation | AndroidX Navigation component (`NavHostFragment`, 4 nav graphs) for the three bottom tabs + custom `navigator.b` path router (`/search_home`, `/play_home`, `/tools_home`, `/search_hot_query`, `/setting_2.0`, `/setting_theme_day_night`, `/files_downloading`) | VERIFIED |
| DI | Service-locator style: `getSystemService("o.cQ")` returning `YP`/`ZP` with lazy providers; custom `"user_scope_injector_service"`; constructor injection via generated `bn0` lambdas | VERIFIED (`cQ` obfuscated class name) |
| Reactive | RxJava (`rx.subjects.b`, `com.trello.rxlifecycle` fragment binding) + Kotlin coroutines/Flow (`AbstractC1558t4.O`, `StateFlow`-like persistence) | VERIFIED |
| Image loading | Glide (`com.bumptech.glide.a.f(...)`), Picasso provider present (`com.squareup.picasso.PicassoProvider`) | VERIFIED |
| Media playback | ExoPlayer (`com.google.android.exoplayer2`, `BasePlayerView`, custom player wrappers), MediaSession (`FullMediaSessionMediator`) | VERIFIED |
| Local DB | Room (`AppGenericDatabase`, version 5) + raw `SQLiteOpenHelper` `snaptube.db` (version 21, table `taskinfo`, exposed via `SnaptubeContentProvider`) | VERIFIED |
| Key-value | SharedPreferences (many files, §15.2) + MMKV native lib | VERIFIED / usage INFERRED |
| Background | Foreground services (dataSync / mediaPlayback / specialUse), WorkManager (`androidx.work` receivers/services incl. ExoPlayer download service), JobService (`RebirthJobService`), AlarmManager (`AlarmService`), clipboard service (`ClipMonitorService`), listener services (`ToolbarService`) | VERIFIED |
| Networking | OkHttp/HttpURLConnection-style clients (observed use of HTTP Range headers), WebView + Cronet provider (`com.google.android.gms.net.PlayServicesCronetProvider` literal), Firebase Messaging | VERIFIED / specific clients PARTIALLY VERIFIED |
| Analytics/crash | Firebase, Crashlytics, SensorsData, Facebook SDK | VERIFIED (libraries) |
| Ads | Pangle 8.1.6.8, Huawei Ads (PPS kit, `com.huawei.openalliance.*`), Meta Audience Network (Facebook), InMobi, Vungle, MBridge, self-built ad stack (`com.snaptube.ads.*`) | VERIFIED |
| Support/feedback | Intercom (`io.intercom.*`), Zendesk (`com.wandoujia.zendesk.*`, themed activity) | VERIFIED |
| Image picker | Matisse (`com.zhihu.matisse.*`) | VERIFIED |
| Security libs | Matrix hooks (v7a only), ad-verification/anti-tamper helpers | VERIFIED filenames; behaviour UNKNOWN |

### 3.1 Libraries not present (worth knowing for rebuild)

- No Jetpack Compose (all UI is XML Views) — `VERIFIED` by layout inventory and absence of Compose metadata usage.
- No bundled custom fonts.
- No media3 (`androidx.media3`) top-level package observed; player stack is ExoPlayer2 (`com.google.android.exoplayer2`). `PARTIALLY VERIFIED`.

---

## 4. Manifest & Component Architecture

Application attributes (VERIFIED):
`android:name="com.snaptube.premium.app.PhoenixApplication"`, `allowBackup=false`, `extractNativeLibs=true`, `largeHeap=true`, `hardwareAccelerated=true`, `persistent=true`, `requestLegacyExternalStorage=true`, `preserveLegacyExternalStorage=true`, `usesCleartextTraffic=true`, `supportsRtl=true`, `networkSecurityConfig=@xml/0x7f150006`, `appComponentFactory=androidx.core.app.CoreComponentFactory`, `theme=@style/0x7f1201d1`, `testOnly=false`, `security="activity"`.
Meta-data entries: 61. `uses-library`: `org.apache.http.legacy`, `androidx.window.extensions`, `androidx.window.sidecar`.

> `usesCleartextTraffic=true` + release network-security-config with `<base-config cleartextTrafficPermitted="true">` and only system CA trust anchors is a security weakness: the app accepts plaintext HTTP to any host and does not pin certificates. A rebuild should default to HTTPS-only and narrowly scope any cleartext exception.

### 4.1 Component Totals (VERIFIED)

149 activities + 3 activity-aliases, 29 services, 29 receivers, 13 providers (includes third-party SDK components).

### 4.2 Own Activities (package `com.snaptube.premium.*` unless noted)

| Component | Role / key manifest facts | Evidence |
|---|---|---|
| `activity.ExploreActivity` | Exported, `singleTop`, portrait, theme `0x7f1201e6`. Filters: `com.snaptube.MULTI_PKG_ACTION`, `phoenix.intent.action.EXPLORE_NAVIGATE` (scheme `navigation`), `ACTION_SELF_UPDATE_AVAILABLE`, `MY_THINGS_NAVIGATE`, `VAULT_SHORTCUT`, `navigation://mything`. Main host for `HomePageFragment`. | VERIFIED |
| `activity.MainExploreAlias` (alias → `ExploreActivity`) | Enabled, exported, MAIN/LAUNCHER/DEFAULT/BROWSABLE. | VERIFIED |
| `activity.OldVersionExploreAlias` / `OldVersionExploreActivity` | Disabled legacy launcher alias/activity. | VERIFIED |
| `linkhook.LinkHandleActivity` (alias → `activity.DeepLinkActivity`) | Exported deep-link entry (Facebook/fb.watch/fb.me/fb.audio, TikTok, YouTube, Instagram, `snaptube://deeplink`, `https://www.thedylink.com`, `share.getsnap.link`, `getsnap.link`, `www.snaptubeapp.com`, generic http/https VIEW, `WEB_SEARCH`). | VERIFIED |
| `activity.WebTabsActivity` (`webview.tab.WebTabsActivity`, package in manifest `com.snaptube.premium.webview.tab`) | Browser tab UI (Normal/Incognito). | VERIFIED |
| `activity.VideoPlaybackActivity` (+ `VideoPlaybackActivityTransTheme`) | `singleTop`, portrait, PIP enabled (`supportsPictureInPicture`), taskAffinity `com.snaptube.player`. | VERIFIED |
| `activity.VideoWebViewActivity`, `activity.YoutubeVideoWebViewActivity`, `hybrid.HybridWebViewActivity`, `webview.common.CommonWebActivity` | WebView hosts (singleTask/standard, portrait). | VERIFIED |
| `sites.SpeedDialActivity` | Exported, label "Video Sites", filter `app://speeddial` VIEW. | VERIFIED |
| `sites.BookmarkActivity` | Bookmark manager, label "Bookmark". | VERIFIED |
| `search.MixedSearchActivity` | `singleTop`, portrait, `ACTION_SEARCH` filter. | VERIFIED |
| `activity.ChooseFormatActivity`, `plugin.extension.chooseformat.SingleAllFormatActivity`, `ExternalYoutubeAllFormatActivity`, `chooseformat.subtitles.SubtitleChoiceActivity`, `chooseformat.language.LanguageChoiceActivity`, `chooseformat.audio.AudioTrackChoiceActivity` | Format/quality/subtitle/audio-language/audio-track selection screens (plugin extension package). | VERIFIED |
| `activity.DownloadDialogWrapperActivity`, `ExternalDownloadDialogWrapperActivity` | Translucent ad-gated wrappers around download confirmation; onTouch outside finishes; pre-download ad logic (`StartDownloadAdViewModel`). | VERIFIED |
| `activity.VaultActivity`, `SingleVaultActivity` (exported), `vault.ui.ImagePreviewActivity` (exported, VIEW content image), `vault.ui.ImageChooseActivity`, `ImageChooseLandingActivity`, `activity.LockFromSendActivity` (exported, SEND/SEND_MULTIPLE), `LockFromInsideActivity`, `activity.SingleVaultActivity` | Vault / private locker. | VERIFIED |
| `whatsapp.WhatsAppStatusActivity`, `whatsapp.gallery.GalleryActivity` | WhatsApp status browser/saver and its full-screen gallery. | VERIFIED |
| `activity.CleanActivity`, `CleanSettingActivity`, `PhoneBoostActivity` (label/main filter), `OuterScanActivity` (exported), `InsideScanActivity`, `activity.CleanAdRedirectActivity`, `CleanSplashAdActivity`, `clean.base.CleanDetailActivity` (exported), `clean.base.PhotoCleanDetailActivity` (exported), `dayuwuxian.clean.ui.base.CleanBaseActivity`, `dayuwuxian.clean.ui.permission.GuidePermissionActivity`, `dayuwuxian.clean.ui.SettingsGuideActivity` | Cleaner / device tools family. | VERIFIED |
| `preview.audio.LocalMediaPreviewActivity` (exported, VIEW content video/audio), `activity.MultiSelectActivity`, `CommonMultiTabActivity`, `CommonMixedListActivity` | Local media preview/selection. | VERIFIED |
| `activity.DownloadDialogWrapperActivity`, `ChooseDownloadPathActivity`, `SwitchStorageActivity`, `activity.DeepLinkActivity`, `LandingActivity` (exported), `CreditsActivity` (exported, `app://credits`), `ActionSendDispatchActivity` (exported, SEND), `Share` receivers | Download path selection / deep links / share dispatch. | VERIFIED |
| `activity.YouTubeLoginActivity`, `MeAboutActivity`, `MePoliciesActivity`, `ThemeChangeActivity`, `ZendeskPushActivity`, `user.*` | Account/login, About, Policies, theme change, support. | VERIFIED |
| `selfupgrade.ForceUpdateActivity`, `NormalUpdateActivity`, `InstallNewPackageActivity`, `utils.install.ui.InstallActivity`, `InstallGuideOverlayActivity`, `GPInstallTipActivity`, `PlayerGuideActivity`, `dialog.WindowPermissionActivity` | Self-upgrade, APK install guidance, overlay/PIP permission helper. | VERIFIED |
| `guide.launch.LaunchLanguageSettingActivity` | First-launch language picker (portrait, singleTop). | VERIFIED |
| `search.local.LocalSearchActivity`, `VaultLocalSearchActivity`, `log.report.LogReportActivity`, `alarm`, `ads.*` (`SplashAdActivity`, `AdsBrowser`, `AdFeedbackActivity`, `RewardSplashAdActivity`, `MediationTestSuitActivity`, `WaterfallEditActivity`, `FrequencyTestSuitActivity`) | Local search / logs / ad activities. | VERIFIED |
| `SimpleInterstitialAdActivity` (singleTask, portrait, translucent theme `0x7f1201ea`) | Ad interstitial container. | VERIFIED |

Activity list also contains 100+ third-party SDK activities (Huawei OpenAlliance, ByteDance/Pangle, MBridge, InMobi, Vungle, Matisse pickers, Intercom input gallery, Zendesk activities, SensorsData, `com.dayuwuxian.safebox.*`).

### 4.3 Own Services

| Service | Facts |
|---|---|
| `playback.window.WindowPlaybackService` | FGS `mediaPlayback`; hosts floating playback window using RemoteViews (layout `0x7f0c04a0`) and notification id 101; handles `com.snaptube.premium.WINDOW_CLOSE`; reacts to configuration changes. `VERIFIED` |
| `service.PlayerService` | FGS `mediaPlayback`, not exported; media playback service bound by `FilesFragment` (`bindService`), used for local audio/video and mini player. `VERIFIED` (binding) / `PARTIALLY VERIFIED` (session details) |
| `com.phoenix.download.DownloadService` | Declared in manifest; orchestrates download foreground notification and task observers. `VERIFIED` |
| `localplay.download.BackgroundDownloadService` | FGS `specialUse`; exported=false; filter `com.google.android.exoplayer.downloadService.action.RESTART`. `VERIFIED` |
| `notification.ToolbarService` | FGS `specialUse`; custom notification listener service for quick tools bar (`Channel_Id_Tools_Bar`). `VERIFIED` |
| `push.fcm.FcmService` | Exported, `MESSAGING_EVENT`; Firebase push receiving. `VERIFIED` |
| `push.parser.PushEntityParseService`, `alarm.AlarmService`, `ClipMonitor.ClipMonitorService` | FGS `specialUse`: push parsing, scheduled alarms, clipboard monitoring (clipboard link → download suggestion). `VERIFIED` |
| `ads.anomaly.AdCloseTaskMonitorService` | Internal ad-close monitor. `VERIFIED` |
| `ads.selfbuild.AdRedirectService` | **Exported** (no permission declared). `VERIFIED` (security-relevant) |
| `ads.daemon.RebirthJobService` | JobService with `BIND_JOB_SERVICE`. `VERIFIED` |
| `ads.keeper.StubService`, `ads.keeper.KeeperService` (:keeper process), `ads.keeper.StubReceiver`, `ads.keeper.KeeperReceiver` | Process-keeper pattern (`:keeper` process). `VERIFIED` (components) |
| `com.snaptube.titan.carrier.CarrierReceiver` (exported) | Package-change carrier receiver. `VERIFIED` |

### 4.4 Own Receivers

`taskManager.notification.TaskReceiver` (download actions: `phoenix.intent.action.DOWNLOAD_OPEN`, `DOWNLOAD_LIST`, `DOWNLOAD_HIDE`, `DOWNLOAD_LIST_HIDE`, `DOWNLOAD_OPEN_SELF_UPGRADE_APK`), `receiver.MediaMountReceiver` (exported; MEDIA_MOUNTED/UNMOUNTED), `onlineconfig.SnapTubeOnlineConfigScheduleReceiver`, `selfupgrade.CheckSelfUpgradeReceiver`, `receiver.MediaScannerReceiver` (exported; scanner actions), `receiver.AppFirstStartReceiver` (exported; `APP_FIRST_START`), `notification.NotificationTimeoutReceiver` (exported), `notification.NotificationToolBarReceiver`, `notification.ToolbarSelfUpdateReceiver` (MY_PACKAGE_REPLACED), `utils.install.InstallResultReceiver` (exported), `ads.selfbuild.request.verify.StaticAppInstalledReceiver` (exported; PACKAGE_ADDED/REPLACED/REMOVED/FIRST_LAUNCH), `ads.infomobi.receiver.ReceiverDelegate` (exported; PACKAGE_*, USER_PRESENT, DOWNLOAD_COMPLETE, POWER_CONNECTED/DISCONNECTED), `ads.infomobi.receiver.InitReceiver`, `ads.keeper.StubReceiver`, `ads.keeper.KeeperReceiver` (:keeper), `titan.carrier.CarrierReceiver` (exported).

### 4.5 Providers

| Provider | Authority | Exported | Notes |
|---|---|---|---|
| `taskManager.provider.SnaptubeContentProvider` | `com.snaptube.premium.provider.SnaptubeContentProvider` | false | SQLite `taskinfo` (table path `taskinfo`, `taskinfo/*`); backs download queue/task DataSet. `VERIFIED` |
| `provider.SnaptubeExportedProvider` | `com.snaptube.premium.provider.SnaptubeExportedProvider` | **true** | Purpose not traced; exported without permission — verify data exposure. `UNKNOWN` |
| `share.GenericFileProvider` | `com.snaptube.premium.fileprovider` | false | FileProvider paths: `files-path .`, `external-files-path .`, `root-path .` (very broad `root-path`, security concern). `VERIFIED` |
| `ipc.MainProcessProvider` | `com.snaptube.premium.mainProcessProvider` | false | IPC bridge main process. `VERIFIED` |
| `ipc.MessageProcessProvider` (:message) | `com.snaptube.premium.messageProcessProvider` | false | IPC bridge push process. `VERIFIED` |
| `dywx.premium.core.udid.impl.UDIDProvider` | `com.snaptube.premium.provider.UDIDProvider` | **true** | Device-ID provider. `VERIFIED` |
| `hybrid.InitProvider`, `FirebasePerfProvider`, `SensorsDataContentProvider`, `PicassoProvider`, `InitializationProvider`, `hms InnerApiProvider`, `PPSECProvider` (exported) | various | mixed | SDK providers. `VERIFIED` |

### 4.6 `<queries>` (VERIFIED)

26 explicit package queries (Instagram, Facebook, WhatsApp, Twitter, Line, TikTok, YouTube, Telegram, Lark Player, root managers, Huawei HMS) and 14 intent queries; combined with `QUERY_ALL_PACKAGES`, the app can enumerate installed apps (used for package-specific speed-dial entries, share targets, and cleaner app management).

---

## 5. Permissions & Runtime Access Model

### 5.1 Declared Permissions (VERIFIED)

| Permission | Max SDK | Primary feature / reason | Mandatory for rebuild? | On denial (observed/spec) |
|---|---|---|---|---|
| `INTERNET` | — | All online features, extraction, downloads, ads | Yes | Online features fail with "Snaptube can't connect, check your network" / "No network connection" (`0x7f110543`, `0x7f11050c`) |
| `ACCESS_NETWORK_STATE` | — | `NetworkMonitorImpl` connected/type detection; mobile-vs-Wi-Fi download policy | Yes | Download-on-mobile logic cannot run; required |
| `ACCESS_WIFI_STATE` | — | Wi-Fi state for downloads/autoplay policies | Yes | Policy decisions degrade; required |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | 32 | Legacy storage access (Android ≤12) for media/files/downloads | Yes on API ≤32 | Storage-dependent screens prompt for access; save/clean/vault blocked with allow-access prompts |
| `MANAGE_EXTERNAL_STORAGE` | — | "All files access": save downloads to arbitrary folders, file manager, cleaner, WhatsApp status copy, vault | Effectively yes for full parity; could be replaced by SAF/MediaStore with reduced scope | Screens show "Allow all file access" (`0x7f11002a`) / "Allow files access to …" (`0x7f11005f`–`0x7f110064`) guidance; features unavailable until granted |
| `POST_NOTIFICATIONS` | — | Download progress/completion, push, cleaner, playback controls | No (app usable without) | No notifications shown; in-app prompt "Allow notification / Show it in the notification bar?" (`0x7f110528`/`0x7f110529`); downloads continue |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_SPECIAL_USE` | — | Download FGS, player FGS, floating window, toolbar/cleaner/push/clipboard services | Yes (API 28+/34+) | Starting FGS without type throws; service start failure handled silently/logged (`window_startForeground_failed` observed in `WindowPlaybackService`) |
| `WAKE_LOCK` | — | Keep CPU/network during downloads/playback | Yes (downloads) | Downloads may stall when screen off (INFERRED) |
| `REQUEST_INSTALL_PACKAGES` | — | Install downloaded APKs / self-upgrade | No | "Install unknown apps" prompt; APK install blocked with guidance |
| `REQUEST_DELETE_PACKAGES` | — | Uninstall apps from App Manager / APK cleaner | No | Uninstall intent fails / no-op (INFERRED) |
| `QUERY_ALL_PACKAGES` | — | Installed-app list for App Manager/cleaner/speed dial/share/ads | Needed for app-manager features | App list empty/unavailable on API 30+ without it |
| `com.android.permission.GET_INSTALLED_APPS` | — | OEM package listing | Optional | — |
| `PACKAGE_USAGE_STATS` (special app access) | — | "Seldom used apps" app manager, last-used sorting | No | Screen shows "Usage access required" / "Please enable usage access for Snaptube to better manage apps" (`0x7f110147`/`0x7f110148`); guides to Settings |
| `GET_PACKAGE_SIZE` | — | App size calculation in App Manager | No | App sizes show unknown/0 (INFERRED) |
| `KILL_BACKGROUND_PROCESSES` | — | Phone Boost "free up memory" | No | Boost frees less memory; still shows result (INFERRED) |
| `SYSTEM_ALERT_WINDOW` (special) | — | Floating video window over other apps | No | Playback falls back to in-app/PIP; string: "You might need to manually grant the \"Draw over other apps\" permission…" (`0x7f110525`); `WindowPermissionActivity` guides |
| `REORDER_TASKS` | — | Bring existing task to front / task reuse | No | Navigation still works, may duplicate tasks (INFERRED) |
| `RECEIVE_BOOT_COMPLETED` | — | Re-schedule config/clean/notification jobs after reboot (WorkManager receivers) | No | Jobs rescheduled lazily on next launch (INFERRED) |
| `com.google.android.gms.permission.AD_ID` | — | Advertising ID for ad SDKs | Only for ads | Ads non-personalised/less relevant |
| `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` | — | Install referrer attribution (Facebook SDK) | No | Attribution missing |
| `com.google.android.c2dm.permission.RECEIVE` | — | FCM push | Only for push | No push notifications |
| `com.snaptube.premium.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature, declared) | — | Internal broadcast protection | N/A | — |
| Huawei/Honor: `com.huawei.permission.sec.MDM.v2`, `com.hihonor.permission.sec.MDM.v2`, `ACCESS_UDID`, `app.DOWNLOAD`, `MANAGE_FOLD_SCREEN*` | — | Huawei/Honor device ID, HMS ads, fold-screen handling | No | OEM-only paths unavailable |
| `com.snaptube.premium.com.huawei.openaliance.ad.app.ins` (signature, declared) | — | Huawei Ads PPS internal | N/A | — |

No `CAMERA`, `RECORD_AUDIO`, `LOCATION`, `READ_CONTACTS`, or `READ_PHONE_STATE` permissions are declared. (Location strings `0x7f110451 SHARE_LOCATION` belong to ad SDK creative templates, `INFERRED`.)

### 5.2 Permission-UX Behaviour (from string + preference evidence)

- Storage/all-files prompts are contextual per feature: save downloads, change download path, clean junk, clean WhatsApp, use vault, view download status, show downloaded files (`0x7f11005f`–`0x7f110066`, `0x7f110029`, `0x7f110060`, `0x7f110061`, `0x7f11002a` "Allow all file access", `0x7f11002c` "Access required", `0x7f110065` "Allow permission"). [PARTIALLY VERIFIED for exact trigger mapping; UI flows re-open system settings, per strings `0x7f11040c` "App settings", `0x7f11040f` "To allow access, go to your device app settings' permissions menu", `0x7f110767` "Go to Settings".]
- Photo access: `0x7f110409` "Access your photos", `0x7f11040a` "Allow access", `0x7f110411` "You denied access to your photos", `0x7f110412` "To see your photos you need to allow access to storage" — denial state is an inline screen with settings shortcut, not a crash. [VERIFIED strings; flow INFERRED]
- Denial for notification: in-app explanatory prompt (strings `0x7f110528`–`0x7f11052b`, `0x7f11052d`) introduced on Android 13+. [VERIFIED strings; sequencing INFERRED]
- Overlay (floating window) denial: `0x7f110525` instructs manual grant. [VERIFIED string]

---

## 6. High-Level Architecture

### 6.1 Layers

```
┌──────────────────────────────────────────────────────────────────────┐
│ UI Layer (Activities, Fragments, XML layouts, ViewBinding, Nav graphs)│
│  ExploreActivity → HomePageFragment → 3 nav hosts                     │
│   ├─ Download tab (SearchTabNavigationFragment, graph 0x7f100002)     │
│   ├─ File tab     (FilesTabNavigationFragment, graph 0x7f100000)      │
│   └─ Tools tab    (SettingTabNavigationFragment, graph 0x7f100003)    │
│  Feature activities: WebTabs, VideoPlayback, ChooseFormat, Vault,    │
│  WhatsAppStatus, Clean*, Settings*, WebView hosts, Download wrappers  │
├──────────────────────────────────────────────────────────────────────┤
│ Presentation logic: ViewModels (SearchHomeViewModel, ToolsViewModel, │
│  ChooseFormatViewModel, CleanHomeV3ViewModel…), Flow/StateFlow,       │
│  RxJava streams, adapters/binders, view holders                       │
├──────────────────────────────────────────────────────────────────────┤
│ Domain/Feature services                                               │
│  Navigator (path router), OnlineConfig, SelfUpgrade, AdsController,   │
│  TaskManager (download queue), Extractor plugin layer, PlayerControl, │
│  MediaLibrary/DB, Vault password helper, Clean repositories           │
├──────────────────────────────────────────────────────────────────────┤
│ Data layer                                                            │
│  SQLite: snaptube.db (taskinfo) via ContentProvider; Room DB (v5:     │
│  history, offline_video, user_sync, BannerExposureRecord…); ad DBs    │
│  (ad_guardian.db, ad_resource.db); SharedPreferences; MMKV; files     │
├──────────────────────────────────────────────────────────────────────┤
│ Platform/Engine layer                                                 │
│  WebView (+ Cronet provider), ExoPlayer2 + MediaSession, Download     │
│  workers (HTTP Range, HLS/m3u8 merger), FFmpeg-like native converters │
│  (mp3cvt/video_v1), image hash, notifications, FGS, WorkManager       │
└──────────────────────────────────────────────────────────────────────┘
```

### 6.2 App Startup (`PhoenixApplication`)

`VERIFIED` fragments: registers `SensorsDataLifecycleMonitorManager` callbacks; initializes `TaskNotificationManager`, `TaskReceiver`, user components, Glide resource loading, `NotificationPermissionLoggerTask`; processes UI/ads/push/self-upgrade; processes a debug/activation key literal (`back#door.add_debug#_param_in##_request` obfuscated) and has a static `Handler` (`z`); builds runtime theme/locale via `ZI0`; application `onCreate` is heavy (multiple SDK init) — a rebuild should defer non-critical SDK init off the main thread for startup performance.

### 6.3 Multi-process

`:message` process for FCM/push parsing (`MessageProcessProvider`, FCM service); `:keeper` process for ad keeper services; main process otherwise. IPC providers bridge main/message. [VERIFIED components; protocol UNKNOWN]

### 6.4 Theming & Locale Application

- Base application theme `@style/0x7f1201d1` (AppCompat DayNight-style family). `ExploreActivity` theme `0x7f1201e6` → parent `0x7f120364` (splash theme) → `0x7f12007f`; v31 overrides add transparent status bar, navigation bar color `@color/0x7f0603ed`, `windowSplashScreenBackground`/`AnimatedIcon`/`AnimationDuration` (Android 12 splash screen), splash branding drawables `0x7f0807bb`/`0x7f0807bd`. [VERIFIED style refs]
- Theme setting (`setting_night_mode`): system / light / dark via `ThemeDayNightSettingFragment`; `ThemeChangeActivity` applies change. `AppCompatDelegate`-style day/night application is `INFERRED` from resource qualifiers `values-night`, `drawable-night`, `color-night` being present. [VERIFIED resources]
- Locale: 89 `values-*`; in-app language list (`LanguageListFragment`, `settings/language/*`), language pack (`lang.pack`) overlay with "Restart Snaptube to apply the new language?" (`0x7f11007d`), "Restarting to apply changes…" (`0x7f1102a7`); first-launch picker `LaunchLanguageSettingActivity`. [VERIFIED strings/classes]
- RTL support enabled (`supportsRtl=true`, `layoutDirection` in configChanges). [VERIFIED]

### 6.5 Deep Links, Intents, Share Entry Points

`VERIFIED` in manifest + `DeepLinkActivity`:
- `MainExploreAlias` MAIN/LAUNCHER.
- `ExploreActivity` external actions: `phoenix.intent.action.EXPLORE_NAVIGATE` with extra `arg_init_tab` (e.g. Download tab), `url`, `tab_name`, `launch_from=notification_push`; `ACTION_SELF_UPDATE_AVAILABLE`; `MY_THINGS_NAVIGATE` (File tab); `VAULT_SHORTCUT`; `SEARCH_TAB_NAVIGATE`; `ME_NAVIGATE`; `RESTART_ACTIVITY`; `EXIT_PROCESS`; `SHOW_UPGRADE_DIALOG`; actions `SEND`, `HOME`, `MY_FILES`, `SEARCH`, `CLEAN`, `BOOST`, `MORE`, `BLANK_TOOLBAR`.
- Deep links handled by `DeepLinkActivity`: hosts `getsnap.link`, `share.getsnap.link`, `www.snaptubeapp.com`, `www.snaptube.com`, `thedylink.com`; params `url`, `title`, `utm_source`, `utm_campaign`; converts `snap` scheme to `https`; routes to `LandingActivity`, `NavigationManager` (video/playlist/web view) or `ExploreActivity`; appends referrer.
- App-links wrappers: Facebook (`fb.watch`, `fb.me`, `fb.audio`), TikTok, YouTube, Instagram → intercepted share links to offer download.
- `ActionSendDispatchActivity` (exported SEND) and `LockFromSendActivity` (exported SEND/SEND_MULTIPLE) receive shared text/media from other apps; `LocalMediaPreviewActivity` and `ImagePreviewActivity` expose VIEW of `content://` media/images (exported).
- Share links out: strings `Share audio via`, `Share video via`, `Share APK`, `Share download link`, `Share with friend nearby` (nearby share likely system ShareSheet / Wi-Fi Direct; mechanism `PARTIALLY VERIFIED`).

---

## 7. Navigation & Screen Map

### 7.1 Top-level shell (`ExploreActivity` + `HomePageFragment`)

- `ExploreActivity` root layout `0x7f0c01a3`: `FrameLayout` → `multi_tab_fragment` (fragment container) + bottom `bottom_btn_container` (hidden by default; `TextView tv_action` "Delete"; container 60dp / button 44dp, 16dp margins) + `ViewStub view_stub_outside_home` + hidden `fl_container`. Installs `HomePageFragment` immediately; honours deep-link extras; tracks launch count for delayed popups/splash/notification-permission prompts; can exit on "debug not allowed" (`0x7f11019b` "Debug mode is not allowed, exit app"). [VERIFIED]
- `HomePageFragment` layout `0x7f0c01c8`: `FrameLayout` → `CommonViewPager` (`common_view_pager`, offscreenPageLimit 3) + bottom `main_tab_container` containing divider + `PagerSlidingTabStrip` (`main_tab_strip`, white background, fixed tabs, non-scrollable). Three tabs:
  0. **Download** — `SearchTabNavigationFragment`, title "Download" (`0x7f11072e`), nav id `0x7f100002` (resolver `2131755010`).
  1. **File** — `FilesTabNavigationFragment`, title default "Play" (`0x7f11042e`), type `File`, resolver `2131755008`; accepts arguments bundle, routes to `/play_home` or `/files_downloading` when extras contain an active task.
  2. **Me (Tools)** — `SettingTabNavigationFragment`, default title "Tools" (`0x7f1106b0` resolved at 2131822256 in settings screen; tab label is configurable via `BottomTabConfig`), resolver `2131755011`, routes to `/tools_home`.
- Titles/icons can be overridden by online `BottomTabConfig`; aliases `home`→Download, `myfiles`→File, `me`→Tools. Tab icons have 4 states: normal(0), pressed(1), pressed-dark(2), normal-dark(3). Selection triggers red-dot/self-upgrade and mini-bar restore logic (`C4922q01`). [VERIFIED class logic]
- Back handling: pop fragment back stack; child fragments get first chance; back on root tab follows system. [VERIFIED]

### 7.2 Tab navigation graphs (VERIFIED destinations)

**Graph `0x7f100000` (File tab)**: `files_tab_home` → `FilesFragment`; `search_local` → `LocalSearchFragment`; `files_downloading` → `DownloadingTaskFragment`.

**Graph `0x7f100001` (Photo cleaner)**: `photo_result` → `PhotoResultFragment`; `photo_preview` → `PhotoPreviewFragment`; `photo_similar` → `SimilarPhotoFragment`; `photo_same` → `DuplicatePhotoFragment`; `photo_screenshot` → `ScreenShotFragment`; `photo_keep` → `KeepListFragment`; `photo_transfer` → `TransferPhotoFragment`.

**Graph `0x7f100002` (Download tab)**: `search_hot_query` → `HotQueryFragment`; `search_speed_dial` → `SpeedDialFragment`; `search_web_history` → `WebHistoryFragment`; `search_mixed_result` → `MixedSearchResultFragment`; `search_tab_home` → `SearchTabHomeFragment`; `search_ytb_user` → `YtbUserFragment`; `search_video_play` → `VideoPlaybackFragment`; `path_videos` → `PlaylistVideoFragment`; `shorts_play` → `ShortsPlayFragment`; `sub_list` → `SubscriptionListFragment`; `whatsapp_download` → `WhatsAppDownloadFragment`; `search_web` → `SearchWebViewFragment`.

**Graph `0x7f100003` (Tools tab)**: `tools_tab_home` → `ToolsFragment`; `setting_tab_home` → `SettingsHomeFragment`; `setting_download` → `DownloadSettingFragment`; `setting_notification` → `NotificationSettingFragment`; `setting_language_list` → `LanguageListFragment`; `setting_account_profile` → `MeYouTubeLibraryFragment`; `setting_youtube_history` → `PlaylistVideoFragment`; `setting_theme_day_night` → `ThemeDayNightSettingFragment`.

Navigator path strings observed: `/search_home`, `/search_hot_query`, `/play_home`, `/files_downloading`, `/tools_home`, `/setting_2.0`, `/setting_theme_day_night` (and `trigger_tag=manual` for hot query). [VERIFIED from single-class decompiles]

### 7.3 Screen catalogue (IDs used across docs)

| Screen ID | Screen | Host | Primary evidence |
|---|---|---|---|
| S-01 | Launcher shell (ExploreActivity/HomePageFragment) | `ExploreActivity` | layout `0x7f0c01a3`, `0x7f0c01c8` |
| S-02 | Download tab root (SearchTabHomeFragment) | nav `0x7f100002` | layout `0x7f0c01f3` |
| S-03 | Search home (SearchHomeFragment) | nav `search_tab_home` child | layout `0x7f0c01ef` |
| S-04 | Video playback (VideoPlaybackActivity/Fragment) | `VideoPlaybackActivity` | layouts `0x7f0c0036`, `0x7f0c020c` |
| S-05 | Choose format/quality/subtitle/language/audio | `ChooseFormatActivity`, `SingleAllFormatActivity`, `*ChoiceActivity` | manifest + classes |
| S-06 | File tab home (FilesFragment) | nav `0x7f100000` | layout `0x7f0c01c5` |
| S-07 | Local search | `LocalSearchFragment` | nav |
| S-08 | Tools tab (ToolsFragment) | nav `0x7f100003` | layout `0x7f0c01fe` |
| S-09 | Settings list (SettingsHomeFragment/PreferenceFragment) | nav `setting_tab_home` | layout binding `Fl0`; pref keys |
| S-10 | WebTabs (browser tabs) | `WebTabsActivity` | layout `0x7f0c0324` |
| S-11 | Video Sites / Speed dial | `SpeedDialActivity`/`SpeedDialFragment` | layouts `0x7f0c0051`, `0x7f0c0420` |
| S-12 | Bookmarks | `BookmarkActivity` | manifest |
| S-13 | Web history | `WebHistoryFragment` | nav |
| S-14 | Vault | `VaultActivity` | layouts `0x7f0c01e5`, `0x7f0c01bc`, `0x7f0c0188` |
| S-15 | WhatsApp Status Saver | `WhatsAppStatusActivity` | layout `0x7f0c020f` |
| S-16 | Gallery viewer | `GalleryActivity` + gallery fragments | manifest + classes |
| S-17 | Cleaner home / detail / photo clean / boost / app manager | `CleanActivity`, `CleanDetailActivity`, `PhotoCleanDetailActivity`, `PhoneBoostActivity` | manifest + nav `0x7f100001` + strings |
| S-18 | Notification settings / Download settings / Playback settings / Theme / Language | preference XML `0x7f150001/009/00a/011` + fragments | XML |
| S-19 | Download confirmation/ad wrapper | `DownloadDialogWrapperActivity` | class |
| S-20 | About/Policies/Feedback | `MeAboutActivity`, `MePoliciesActivity`, Zendesk/Intercom | manifest |
| S-21 | Self-upgrade screens | `ForceUpdateActivity`, `NormalUpdateActivity`, `InstallNewPackageActivity` | manifest |

---

## 8. Design System & UI/UX Specification

> All visual values below are `VERIFIED` as literals in decoded layouts/styles/colors. Rendered appearance is `INFERRED`.

### 8.1 Color Tokens (sample of VERIFIED literals)

| Token / usage | Value |
|---|---|
| Screen/surface light | `#ffffffff` (also `0x7f060034/057/049` → white) |
| Primary dark text | `#ff2f2f2f` (`0x7f060393`), `#ff333333` (`0x7f060072`) |
| Near-black / player chrome | `#ff171717` (fake status bar, vault background), `#ff1c1c1c` (`0x7f060070`) |
| Secondary gray | `#ff929292`, `#fff7f7f7` (text on orange), `#33b2b2b2` (divider) |
| Accent yellow | `#ffffcd22` (`0x7f060404`) |
| Error/alert red | `#ffe74b3c` (`0x7f06010f`) |
| WhatsApp highlight banner | `#ffffa100` (`tv_added` background) |
| Transparent | `#00000000` (`0x7f060437`) |
| Text on dark | `#fff7f7f7` (vault dialog title) |
| Search field background | `@drawable/bg_home_search_edit` (used in `SearchHomeFragment`) |
| Theme splash colors | `@color/0x7f0603ed` navigation bar; status bar transparent on v31 |

Dark palette exists via `values-night` / `color-night` / `drawable-night` resource qualifiers (`VERIFIED` directories). Exact dark token values were not enumerated (`UNKNOWN`); implement via DayNight theme tokens matching the light palette's roles.

### 8.2 Typography (VERIFIED attributes, INFERRED rendered look)

- No bundled fonts; platform default sans-serif. Styles use `textStyle=bold`, `textSize` in `sp` (e.g., vault dialog title 16sp bold, subtitle 14sp, body 14sp, video title 14sp, notification text 11sp–14sp, browser tab title 16sp, tab strip indicator text 14sp).
- Buttons: 14sp bold on rounded pill drawables (e.g., vault dialog `tv_dialog_password_set` 14sp bold `#ff171717` on `@drawable/0x7f080785`).
- Section headers on Tools tab use `textAppearance=0x7f12053e`, 16sp-ish, `#ff2f2f2f`, left margin 16dp (`INFERRED` exact size from style).

### 8.3 Spacing, Shape, Elevation (VERIFIED layout values)

- Screen horizontal margin baseline: 16dp (cards, section titles, Tools grid, vault lock button, bottom action bar); search field 24dp side margins; browser tab strip starts at 46dp.
- Grid gaps: 12dp between two-column cards (6dp inner margins around a 50% guideline).
- Cards: white rounded backgrounds from drawable resources (e.g., `0x7f080741` for vault dialog card, `0x7f080766`/`0x7f08076d` for photo-clean selector); buttons use rounded pill drawables (`0x7f080177`, `0x7f080785`).
- Section vertical rhythm: 16dp top padding for first section; 20dp between section headers; 12–16dp header-to-content.
- Tab strip: white background, indicator color from theme, fixed non-scrollable, text 14sp for Download tab inner tabs (`0x7f0c01f3`); main bottom tab strip in `HomePageFragment`.
- Bottom action bar (ExploreActivity): container 60dp tall, action button 44dp tall, 16dp horizontal margins.
- Standard window insets: status bar spacer views (`status_bar_space`, `view_fake_status_bar` 24dp status-height helper in FilesFragment) and `fitsSystemWindows` handling in translucent wrappers.

### 8.4 Motion & Feedback (VERIFIED resources / INFERRED usage)

- Lottie animations on search home background/logo (`lottie_bg`, `lottie_logo`) and vault password dialog (`lt_animation`); MotionLayout scene `0x7f150000` (start/end constraint sets with alpha/scale/translationY, 600ms transition); 27 animator XMLs; `res/anim` transition resources (`myfile_pull_down`, `safe_box`, `transition_web_tab`).
- Download tab uses pull-to-refresh ("Pull Down To Refresh / Release To Refresh / Refreshing…" `0x7f110700`–`0x7f110703`; "Release To Second Floor" suggests two-stage pull to enter search).
- Tab transitions use ViewPager; `ExploreActivity` uses a fragment container (no shared-element evidence beyond `WebTabsActivity` toolbar callback `init` with share-element support).

### 8.5 Component Library

Standard Material/AppCompat widgets: `MaterialToolbar`/`Toolbar`, `TabLayout`, `ViewPager`/`CommonViewPager`/`ViewPager2`, `PagerSlidingTabStrip` (custom), `RecyclerView`/`NestRecyclerViewFrameLayout`, `CoordinatorLayout` + `AppBarLayout` + custom behaviors (`FixAppBarBehavior`, `ControllableLayoutScrollingBehavior`), `NestedScrollView`, `SwipeRefreshLayout`-style pull-to-refresh, `FABBatchDownload` (custom FAB), `DownloadEmptyView`, `HomeSearchView`/`HomeSearchTextViewSwitcher`, `DragSortListView`, `SettingSwitchPreference`/`DyPreference`/`SettingSelectCompatSvgPreference`/`SettingPreferenceCategory`, `CheckBox` with custom background, `LottieAnimationView`, `BasePlayerView` (custom ExoPlayer view), `FloatBarView`, `WindowPlayerView`, `BadgeTextView`, `RoundCornerImageView`, `FixedAspectRatioFrameLayout`, `NoCrashWebView`/`RoundCornerWebView`/`VideoEnabledWebView`, `SeekbarWrapperView`.

### 8.6 Responsive / Orientation / Large-screen Rules (VERIFIED manifest)

- `ExploreActivity`, `VideoWebViewActivity`, `MixedSearchActivity`, `ChooseFormatActivity`, `SpeedDialActivity` are portrait-locked (or lack `orientation` in configChanges, causing recreation on rotation).
- `VideoPlaybackActivity` supports orientation changes and PIP; `layout-land` resources exist for player layouts (`res/layout-land`), confirming landscape player UI variants.
- `configChanges` includes `locale`, `layoutDirection`, `uiMode` for most app activities (manual locale/theme application).
- `supportsRtl=true`. Fold-screen handling hooks on Honor/Huawei are declared via permissions and configChanges (`screenSize`). Large-screen layout adaptation beyond `layout-land`/`sw600dp` resources: not specifically verified (`UNKNOWN`).

### 8.7 Accessibility & Internationalisation

- 89 locales including Bengali (`values-bn`), language pack overlay. String resources use positional format specifiers (`%1$s`, `%1$d`) — preserve ordering.
- Content descriptions: many ImageViews rely on drawable/`foreground` tinting; accessibility labels are not consistently set in the inspected layouts (`PARTIALLY VERIFIED`). Rebuild should add contentDescription for all icon-only controls and meet 48dp touch targets (some layouts specify 44dp buttons — treat as minimum).

---

## 9. Screen-by-Screen Specification

Each screen: purpose, layout hierarchy (VERIFIED ids/attrs), behaviour, evidence.

### S-01 Launcher Shell — `ExploreActivity` / `HomePageFragment`

- **Layout `0x7f0c01a3`**: `FrameLayout` → `FrameLayout id=multi_tab_fragment` (fragment container, fills) → bottom `LinearLayout/Framelayout id=bottom_btn_container` (visibility gone; `TextView id=tv_action` text "Delete", container 60dp, button 44dp, margins 16dp) → `ViewStub id=view_stub_outside_home` (outside-home overlay) → `FrameLayout id=fl_container` (gone). [VERIFIED]
- **Layout `0x7f0c01c8` (HomePageFragment)**: `FrameLayout` → `CommonViewPager id=common_view_pager` (offscreenPageLimit 3) + `main_tab_container` (bottom) with divider + `PagerSlidingTabStrip id=main_tab_strip` (white bg, fixed tabs, non-scrollable). [VERIFIED]
- **Behaviour**: onCreate installs HomePageFragment; handles intents listed in §6.5; `KEY_LAUNCH_COUNT` drives delayed splash/popups and notification-permission prompt; onNewIntent re-routes tabs; back pops child stack. [VERIFIED for intent actions in `ExploreActivity`; timing/popups INFERRED]
- **Dynamic tabs**: `BottomTabConfig` overrides tab titles/icons from online config; fallback titles Download / Play / Tools. [VERIFIED]

### S-02 Download Tab Root — `SearchTabHomeFragment`

- **Layout `0x7f0c01f3`**: `FrameLayout id=content` → `CommonViewPager id=common_view_pager` + `PagerSlidingTabStrip id=tabs` (gravity top|center, paddingTop 48dp, textSize 14dp, indicator color transparent?/`0x7f060437`, non-scrollable style `0x7f120536`). Tabs are dynamic content categories; observed literals "YouTube" (`0x7f11090d`) and "Sub" (`0x7f11071d`). [VERIFIED layout + string refs in smali; exact tab set is server/config-driven — UNKNOWN]
- **Behaviour**: hosts nested navigation `0x7f100002`; initial destination `search_tab_home` → `SearchTabHomeFragment` (feed/search entry); pull-to-refresh strings; FAB batch-download available on tab host (layout `0x7f0c01f4` has `NavHostFragment id=nav_container` + `FABBatchDownload id=fab_batch_download` visibility gone). [VERIFIED]
- The "Download" tab is the app's home/discovery surface (not only a download list): it hosts search home, hot queries, speed dial sites, web history, mixed search results, YouTube user/subscriptions/shorts, playback, and WhatsApp download destination. [VERIFIED from graph]

### S-03 Search Home — `SearchHomeFragment` (layout `0x7f0c01ef`)

- **Hierarchy**:
  - `RelativeLayout`
    - `ImageView id=iv_bg` (adjustViewBounds) — static background
    - `LottieAnimationView id=lottie_bg` (gone) — animated background
    - `HomeSearchView id=search_view` — marginLeft/Right 24dp, centered in parent, style `0x7f120194` (search box)
    - `ImageView id=iv_logo` — marginBottom 32dp, above search view, horizontally centered, drawable `0x7f0807b6`
    - `LottieAnimationView id=lottie_logo` (gone) — same placement, animated logo
    - `ViewStub id=stub_social_list` → layout `0x7f0c0316` (RecyclerView), marginTop 16dp below search view, `inflatedId=layout_social_list` — social platforms/paste-download shortcuts
  - [VERIFIED]
- **Behaviour**: two visual modes — static (`iv_bg`+`iv_logo`) and animated (`lottie_bg`+`lottie_logo`), switched at runtime (`F1()` hides one pair and shows the other, sets search background `bg_home_search_edit`, adjusts text colors from color resources). Search box click opens search; trailing icons handle voice/search; social list (ViewStub) shows social shortcuts and paste-link download. Hot-query screen opens via nav `/search_hot_query` with `SEARCH_TYPE=VIDEO`, optional `SEARCH_HOT_QUERY_SWITCH` hint. Fragment removes saved child-fragment state (`android:support:fragments`) to avoid restore crashes. [VERIFIED]
- **Strings**: "Search…", "Search", "Voice search", "Enter search terms", "Hot searches", "Recent searches", "Clear recent searches", "Clear search history" / "Are you sure you want to clear your search history?" / "Search history cleared", "Paste link to download", "Paste link to download" (`0x7f11058c`/`0x7f11058d`), "Download from the link you copied?", "Link you copied", "Link you shared", "Add to speed dial as well", "Search to download". [VERIFIED]

### S-04 Video Playback — `VideoPlaybackActivity` + `VideoPlaybackFragment`

- **Activity layout `0x7f0c0036`**: `RelativeLayout` → `FrameLayout id=root_container` + `LinearLayout id=ll_image_container` (hidden; holds `view_fake_status_bar` bg `#ff171717` and `ImageView id=iv_cover`). Adds `VideoPlaybackFragment` tag `playback_fragment`. PIP state hides cover container. Extras: `is_enter_pip_immediately`, `key_history_id`, `cover_url`, `playlistUrl`, `video_is_live`, `author_is_live`, `author_avtar`, `video_play_info`. `onNewIntent` forwards to fragment; back exits via `NavigationManager.e` when task root. Task affinity `com.snaptube.player`, PIP enabled. [VERIFIED]
- **Fragment layout `0x7f0c020c`**:
  - `LinearLayout id=ll_root` (vertical)
    - `View id=view_fake_status_bar` bg `#ff171717`
    - `CoordinatorLayout id=layout` bg `#ffffffff`
      - `AppBarLayout id=top_container` (transparent; custom `FixAppBarBehavior`)
        - `FixedAspectRatioFrameLayout id=fakeContainer` bg `@android:color/black`, aspect mode `snap` — video surface area (16:9-class)
      - `NestRecyclerViewFrameLayout id=animate_wrapper` (vertical; custom scroll behavior) → `FrameLayout id=listView` (details/comments) + `FrameLayout id=playlist`
      - `include id=playerContainer` (layout `0x7f0c0481`) — player controls overlay
      - `FABBatchDownload id=fab_batch_download` (gone; top-right anchored, style `0x7f1204cd`) — batch/playlist download
  - [VERIFIED]
- **Behaviour** (from `VideoPlaybackFragment`, 2,231 lines, and strings):
  - Player controller exposes `A1(boolean)` orientation/PIP setup; orientation helper `DeviceOrientationHelper` enables sensor when needed; lifecycle-aware playback pause/resume; `onDestroyView` decides mini-player/back-play mode (`VideoPlaybackController$BackPlayMode`) based on config `com.snaptube.premium.configs.a.n()` (mini-bar enabled) and player state; `onStop`/`onUserLeaveHint` enter PIP or floating window depending on settings.
  - Detail tabs: `YtbVideoDetailTabFragment` (info/related), `YtbPlaylistTabFragment` (playlist list), `YtbWaterFallCommentsFragment` (comments bottom sheet; dismisses on page change); `SharePopupFragment` for sharing.
  - Controls & gestures: double-tap left/right to skip 10s (`0x7f1101f3`); fit modes Auto fit / Fit to height / Fit to width / Original; playback speed 0.5X, 0.75X, 1.0X, 1.25X, 1.5X, 2.0X (plus "1.0X(%s)"); loop video; shuffle/next/previous/repeat (none/one/all); captions on/off with selected language; audio language selection; quality selection; "Play as audio"/"Playing as audio for preview"; lock? (not observed in this fragment); autoplay; chapters; like/unlike; add to Watch Later; subscribe/unsubscribe; comments and replies; share; download FAB; mini player; floating window (PiP/floating); "Failed to load video." (`0x7f110252`); live indicator "LIVE"; "Live video download is currently not supported." (`0x7f11044c`). [VERIFIED strings/dialog classes; visual control layout in `0x7f0c0481` not fully enumerated]
  - Playback options dialogs (plugin package): `PlaybackOptionsDialog`, `PlaybackQualitySelectDialog` (`RichQuality`), `PlaySpeedSelectDialog`, `CaptionsSelectDialog`, `AudioTrackSelectDialog`, `PlaybackOnOffDialog`, base `BaseOptionsDialog`. Error strings: "No audio tracks available for this video.", "No available subtitles/cc", "No captions available for this video.", "Failed to load the selected audio language.", "Failed to load the selected subtitles.", "Current subtitle is unavailable", "Subtitles/CC turned on (%s)." [VERIFIED]
  - PiP/floating: `VideoPlaybackActivity` supports PiP; `setting_enable_window_play` default false; `WindowPermissionActivity` for overlay permission; `WindowPlaybackService` for floating window; `setting_experiments_music_locker` default true ("Play music on lockscreen"); `setting_wifi_autoplay` default false ("Autoplay on Wi-Fi only"). [VERIFIED prefs/classes]

### S-05 Format / Quality Selection (Choose Format)

- `ChooseFormatActivity` hosts `plugin.extension.nonlifecycle.root.ChooseFormatFragment` with `ChooseFormatViewModel` (parse YouTube playlist, chapter route check, ad-reward view binder `ChooseFormatAdRewardViewBinder`/`ChooseFormatAdRewardViewModel`, loading view `ChooseFormatLoadingView`); `SingleAllFormatActivity` (viewModels), `ExternalYoutubeAllFormatActivity`, `SubtitleChoiceActivity`, `LanguageChoiceActivity`, `AudioTrackChoiceActivity`. `ChooseFormatStyle` enum controls presentation variant. [VERIFIED classes; layout IDs not extracted before full-run cutoff — `PARTIALLY VERIFIED`]
- Strings governing content: "Download video as", "More formats", "Choose Again", "Start Download", "Start downloading…", "Confirm Download", "Preparing to download...", "Confirming file size", "Watch ad to download" (reward-gated downloads), "Select a subtitle language", "Video language", "Audio language", "Subtitles/CC", "High quality", "Classic MP3", "M4A, best choice for mobile phone", "MP3 (160K), support Bluetooth speaker, mobile phone, car, watch etc.", "M4A (128K), best for mobile play", "Supports Bluetooth speakers, phones, car stereos, smartwatches, etc", "Watch full status you want to download", "Watch status you want to save", "This is a torrent file. Please download BT plugin to download movies through torrent." [VERIFIED]
- `DownloadDialogWrapperActivity`: transparent wrapper (`windowBackground` drawable `0x7f08012d`? resource `2131232685`), posts a runnable to show the dialog after decor attach; on start shows pre-download ad path via `StartDownloadAdViewModel` unless `key_skip_start_download_ad=true`; finishing with slide transition `2130771988`→`2130771990`; touch outside finishes. [VERIFIED]

### S-06 File Tab — `FilesFragment` (layout `0x7f0c01c5`)

- **Hierarchy**:
  - `LinearLayout` (vertical)
    - `View id=status_bar_space` (top inset)
    - `FrameLayout`
      - `LinearLayout id=status_layout` (vertical, bg white, gone) → `AppCompatTextView` text "Downloaded" (16dp start margin, style `0x7f1203be`) + `DownloadEmptyView id=download_empty_view`
      - `CoordinatorLayout id=files_coordinator_layout`
        - `AppBarLayout id=app_bar_layout` (transparent, `0x7f0401c8=0dp`) → `DownloadingHeaderView id=downloading_container` (gone; scroll|exitUntilCollapsed) — expandable "Downloading" header
        - `FrameLayout id=downloaded_container` (scroll behavior `@string/0x7f11007a` = `com.google.android.material.appbar.AppBarLayout$ScrollingViewBehavior`) — hosts `DownloadedTaskFragment`
      - `FrameLayout id=music_bar_container` (bottom gravity) — hosts `MusicBarFragment` mini player
      - `ProgressBar id=downloaded_pb_loading` (center, gone, indeterminate)
  - [VERIFIED]
- **Behaviour**: `y1()` attaches the app-bar offset listener, status-bar spacing, and installs `DownloadedTaskFragment` with arguments from intent extras; if a `DownloadedTaskFragment` exists it is reused. `onCreate` binds `PlayerService`; registers a `MediaFileScanner` first-launch scan; creates `SN0` view model; child fragment `DownloadingTaskFragment` is hosted/updated dynamically (ViewPager or container inside coordinator, `updateDownloading` coroutines); `MusicBarFragment` is added when playback starts (state observed via service) and removed/hidden otherwise; empty state (`DownloadEmptyView`) configures title/image/subtitle/icon/click listener; two empty-state variants observed: no-files state (title "No files yet" `0x7f11027e`? + image `2131232447` + subtitle "Try the ways below to download" `0x7f110279`? + CTA icon `2131231919` + "Go"/"How to download" `0x7f110848`? and `0x7f1104af` More) and storage-permission state (title "Allow storage access to show downloaded files" `0x7f110066`, button "Allow" `0x7f11005c`, body "Allow files access to save downloaded files" `0x7f110062`). [VERIFIED from IDs 2131821177=`0x7f110279`, 2131822664=`0x7f110848`, 2131820642=`0x7f110062`, 2131820646=`0x7f110066`, 2131820636=`0x7f11005c`; exact mapping of empty-state variant to string ids INFERRED]
- **Downloaded list**: `DownloadedTaskFragment`, adapters/viewholders `DownloadedItemViewHolder`, `DownloadingViewHolder`, `ApkAdViewHolder` (ad row injected into file list), `DownloadItemActionDialog` (per-item actions), `DownloadedSelectFragment` (multi-select), helper `DownloadedTaskFragment` selection & delete/restore; filter chips: All (`0x7f110283`), Music only (`0x7f110285`), Picture etc. (`0x7f110286`), Video only (`0x7f110287`), Cancel filter (`0x7f110284`); sort options (strings "Sort", "Date", "Size", "Title", "Duration", "Format", "Source" in details); file-name edit dialog (`Edit file name`, max-length validation "File name can't exceed %d characters"); delete confirmation ("The item will be deleted immediately. You can't undo this action."); share; open; "Open %s."; "File not found, failed to open"; "The file does not exist."; "Unsupported file type"; "The format is not supported."; "No App found supporting video preview"; "View download history"; "Check deleted download history to find more."; "Download again"; "Delete record"; empty-folder strings; new folder dialog ("Create new folder", "Enter a name for the new folder", "Please input folder name here", "Failed to create folder"); rename/delete/share via `FilesDialogHelper`. [VERIFIED strings/classes]
- **Music mini bar**: `MusicBarFragment` in `music_bar_container`, bound to `PlayerService`; controls prev/play-pause/next/close; opens audio preview (`LocalMediaPreviewActivity`). [VERIFIED class names + PlayerService binding; control layout PARTIALLY VERIFIED]
- **Local search**: `LocalSearchFragment` / `LocalSearchActivity` — "Search local files" (`0x7f1104f0`), "Can not find the result you want? Search %s online" (`0x7f1104f1`), "No result found, search for %s online" (`0x7f1104f2`), voice/local media. [VERIFIED strings/nav]

### S-07 Local Media Preview & Gallery

- `LocalMediaPreviewActivity` (exported; VIEW `content://` video/audio): audio/video preview with ExoPlayer; strings "Can't play this file", "Unable to access, please try other files", "The file you selected exceeds the size limit", "This file has been deleted.", "This file has been restored.", "Failed to play", "The music is playing.", "Play All", "Playing as audio for preview", "Play music offline, with themes, equalizer, lyrics etc." (Lark Player cross-promo). [VERIFIED manifest/strings]
- `ImagePreviewActivity` (exported; VIEW content image), `ImagePreviewFragment`, `vault.ui.ImagePreviewActivity`; gallery viewer for WhatsApp (`GalleryActivity`, `ImageGalleryView`, `VideoGalleryView` with `SeekbarWrapperView`, `VideoCoverView`, `GalleryItemFragment`). [VERIFIED]

### S-08 Tools Tab — `ToolsFragment` (layout `0x7f0c01fe`)

- **Hierarchy**: `LinearLayout id=ll_container` (bg white, vertical) → `NestedScrollView id=nsv_content` → `LinearLayout` (vertical, paddingBottom 24dp):
  - `TextView id=tv_whatsapp_clean_title` "WhatsApp clean" (style `0x7f12053e`, `#ff2f2f2f`, 16dp start, top 16dp)
  - `ConstraintLayout id=cl_whatsapp_clean_cards` (12dp top, 16dp side) with vertical guideline 0.5: `include id=card_whatsapp_cache` (layout `0x7f0c0476`, end margin 6dp) + `include id=card_whatsapp_more` (start 6dp) — two WhatsApp cleaner cards
  - `TextView id=tv_system_clean_title` "System clean" (20dp top)
  - `ConstraintLayout id=cl_system_clean_cards`: `card_system_junk` + `card_system_more` (layout `0x7f0c0476`)
  - `TextView id=tv_tools_title` "Tools" (20dp top)
  - Grid rows (`ConstraintLayout`, 16dp top, 16dp side, guideline 0.5, cards layout `0x7f0c02e3`, 6dp gap):
    - Row 1: `tool_vault` (Vault, `0x7f110431`), `tool_status_saver` (Status Saver, `0x7f1108d8`)
    - Row 2: `tool_file_recover` (Recover deleted files, `0x7f1105f7`), `tool_account` (YouTube account, `0x7f110497`)
    - Row 3: `tool_language` (Language, `0x7f110432`), `tool_settings` (Settings, `0x7f1106b0`)
    - Row 4: `tool_share` (Share Snaptube, `0x7f1101f6`), `tool_feedback` (Feedback, `0x7f1106a7`)
  - [VERIFIED layout + string mapping; the smali maps ids 0x7f110431/8d8/5f7/497/432/6b0/1f6/6a7 and cleaner strings 0x7f11013f "Clean", 0x7f1100c2 "Cache", 0x7f110904 "WhatsApp used", 0x7f110071 "App junks", 0x7f110716 "Storage", 0x7f110127 "?" (large files) to these cards]
- **Behaviour**: cards open respective features (`CleanActivity` with `clean_from` entry type, `VaultActivity`, `WhatsAppStatusActivity`, deleted-file recovery/trash, `MeYouTubeLibraryFragment`/YouTube login, `LanguageListFragment`, `SettingsHomeFragment`, share sheet, feedback via Zendesk/Intercom). Clicking YouTube account while signed out shows "Sign in with YouTube" (`0x7f11002c`) and benefits list ("History and Watch Later", "Sync your YouTube Library", "Like videos with your YouTube account", "Sync all the channels you subscribed", "Add to your Watch Later list"). [VERIFIED strings/layout; click wiring PARTIALLY VERIFIED via smali string refs]

### S-09 Settings — `SettingsHomeFragment` + `SettingsPreferenceFragment`

- **Layout**: `LinearLayout` with `Toolbar` (title "Settings" `0x7f1106b0`, navigation click) + `FrameLayout id=fragment_container` hosting `SettingsPreferenceFragment` tag `"SettingsPreferenceFragment"`; system-bar insets applied (`iU1.d(view,true,false,true)`). Back press handled by toolbar navigation listener. [VERIFIED from single-class decompile]
- **Preference keys found in `SettingsPreferenceFragment` smali**: `setting_max_download_task`, `setting_toolsbar_on`, `setting_page_toggle`, `setting_page_open_unchange`, `setting_download_path`, `setting_setting_channel_push`, `setting_setting_channel_download`, `setting_setting_channel_cleaner`, `setting_setting_channel_download_complete`, `setting_show_music_tools_bar`, `setting_page_open_update`, `setting_night_mode`, `setting_about`, `setting_speed_limit`, `setting_enable_download_via_mobile_data`, `setting_enable_wifi_only`; nav path `/setting_2.0`, `/setting_theme_day_night`. [VERIFIED]
- **Tools/notification channels mapped to switches**: `Channel_Id_Tools_Bar` (`setting_show_music_tools_bar` default true, `setting_toolsbar_on`), `Channel_Id_Push` (`setting_setting_channel_push`), `A_Channel_Id_Download_Progress` (`setting_setting_channel_download`), `B_Channel_Id_Download_Completed` (`setting_setting_channel_download_complete`), `Channel_Id_Cleaner` (`setting_setting_channel_cleaner`). [VERIFIED smali constants]
- **Tools bar preference**: turning off prompts dialog: "Once you turn off ToolBar, you can't quick access to clean tools (Not Suggested)" with options "Keep it on" (`0x7f110874`) / "Turn off" (`0x7f110875`); on-enable copy "Toolbar, keep it on to clean faster" (`0x7f110788`). [VERIFIED]
- **Download path preference**: tapping shows storage permission rationale if lacking ("Allow files access to change download path" `0x7f11005f`); opens `ChooseDownloadPathActivity`/`SwitchStorageActivity` folder picker ("Do you want to use this folder as your download path?", "Select Folder"); SD-card notice strings ("According to Android policy, files on SD card will be lost when you uninstall Snaptube" `0x7f11062a`, "SD card usage notice", "Continue with SD card"); scoped-storage warning "Due to Android restrictions, once you save to this folder: You will lose all these files once Snaptube is uninstalled. Files cannot be opened by other apps or media players. ⚠️ Important warning !" (`0x7f1101da`–`0x7f1101dd`); errors "Snaptube cannot access the download path: %s, please pick another one.", "The download path you've chosen is missing, possibly due to SD card being removed or damaged", "Download Path Error", "At least %1$s%2$s is required, please change the storage path". [VERIFIED strings]
- **About**: shows "Version %s" (`0x7f110894`), "Check for updates", "This is the newest version", "Checking for update…", "Snaptube updates", policies (`MePoliciesActivity`), open source licenses, "Statement About Ads and Privacy"/"Ads and privacy"/"Reset Ad-ID"/"Disable collection of Ad-ID statistics", Huawei OAID statement, "About OAID". [VERIFIED strings]
- **Other rows** (from strings/tools): Feedback (`Feedback`, "Tell us a bit more about your questions or suggestions."), Share Snaptube, Language, Theme, Restricted mode, Playback settings, Notification settings, Download settings, "Open Source Licenses", "Policies & Guidelines", "Privacy Policy", "Community Policies". [VERIFIED strings; exact row order in SettingsPreferenceFragment UNKNOWN]

### S-10 WebTabsActivity — Browser Tab Shell

- **Layout `0x7f0c0324`**: vertical `LinearLayout` → `Toolbar id=toolbar` → `PagerSlidingTabStrip id=browser_tabs` (start margin 46dp, textSize 16sp, indicator height 10dp) → `ViewPager id=tab_content_viewpager`. [VERIFIED]
- **Behaviour**: two logical tab groups "Normal" (`0x7f1100b2`) and "Incognito" (`0x7f1100b1`) via custom adapter `C1502s8`; options menu: "New tab" (`0x7f110501`, icon) and "More" (`0x7f1104af`, custom action view from layout `0x7f0c02b5`); `init` sets toolbar home-as-up and share-element callback; if an incognito tab exists, `Eq.e.I0()` selects tab index 1; back closes incognito tabs first (with confirm "Close incognito tabs" `0x7f11015e`; normal tabs "Close normal tabs" `0x7f11015b`); "New incognito tab" (`0x7f1104ff`); "Only %d tabs can be created" (`0x7f110750`). [VERIFIED]
- "More" menu entries (strings): Add to bookmark / Add to speed dial / Bookmark / "Add to speed dial", "Add to bookmark", "You can add a website to bookmark", "Sites you bookmarked will show up here", "View sites", "My websites", "Incognito Mode", "History", "Downloads", "Homepage", "Share", "Refresh". [VERIFIED strings; exact menu item set PARTIALLY VERIFIED]

### S-11 Video Sites (Speed Dial) — `SpeedDialActivity`/`SpeedDialFragment`

- `SpeedDialActivity`: `BaseSwipeBackActivity`, layout `0x7f0c0051` = `RelativeLayout` → `FrameLayout id=fragment`; label "Video Sites" (`0x7f110765`); adds `SpeedDialFragment` with intent extras; exported via `app://speeddial` VIEW. [VERIFIED]
- `SpeedDialFragment` (490 lines): inflates layout `0x7f0c0420` (`0x7f0c0420` = toolbar, `DragSortListView id=drag_sort_listview`, empty `lay_empty`); toolbar title "Sites" (`0x7f1100af`) or "Video Sites"; icon drawable `0x7f0803e4`; options menu `0x7f0d0019`; action mode (`ActionModeCallbackC4235yQ1`) for multi-select deletion; items from `SpeedDialUtil$SpeedDial` enum plus user-added sites; long-press drag reorder; `onItemClick` opens site in browser with speed-dial context; `onMenuItemClick` handles menu ids `2131298230`, `2131298219`, `2131298240` (delete/select-all style actions); list page response annotation ids 20005/20006/20090/20103; default icon fallback `https://img-click.thejeu.com/image/em-video/87383944815f5fc5091ab9454a058e2f_%d.jpeg`; title default from config `key.speeddial_title`, icon `key.speeddial_icon`. [VERIFIED]
- Strings: "Add a new site", "Add Sites", "Enter title here" / "Please enter a title", "Enter web address here" / "Please enter a valid web address", "Site already exists.", "Remove saved site?", "Delete bookmark(s) ?", "Add to speed dial", "Bookmark added to speed dial", "Failed to add to speed dial", "Failing to delete from speed dial", "No bookmark added to speed dial", "%1$s bookmark(s) added to speed dial", "Bookmark deleted from speed dial", "%1$s bookmark(s) deleted", "Sites", "My websites". [VERIFIED]

### S-12 Bookmarks

- `BookmarkActivity` ("Bookmark"): list of bookmarks, add/edit via title+URL with validation strings above, delete confirmation, "Add to speed dial" action. [VERIFIED manifest/strings; layout UNKNOWN]

### S-13 Web History

- `WebHistoryFragment` (nav `search_web_history`): browser history list grouped by date (`HistoryDate` class), clear history, open/delete; history also searchable in local/online search suggestions. [VERIFIED classes/strings; layout UNKNOWN]

### S-14 Vault

- **Vault main layout `0x7f0c01e5`**: `ConstraintLayout` → `Toolbar id=safe_box_tool_bar` (title "Vault" `0x7f110431`, nav icon `0x7f0803e5`, 8dp end padding) → anchor `view_more_anchor` → `TabLayout id=tab_media` (custom tab bg `0x7f0807aa`, non-scrollable) → `CommonViewPager id=vp_medias` (4dp top margin) → `include id=view_lock_tip_container` (layout `0x7f0c0302`, invisible; slide-down-to-lock hint "Slide down into Vault" `0x7f11088a`) → `include id=include_float` (layout `0x7f0c0296`) → `FrameLayout id=music_control_bar_container`. [VERIFIED]
- **Vault "select to lock" layout `0x7f0c01bc`** (bg `#ff171717`): `Toolbar id=safe_box_tool_bar` title "Vault" → `TextView id=tv_go_locking` ("Lock" `0x7f11042a`, disabled state, style `0x7f1204cd`, 16dp margin) → `TabLayout id=tl_fragment_download_media_tab` (custom tab bg, non-scrollable) → divider `#33b2b2b2` → `ViewPager id=rv_media` → `ProgressBar id=pb_loading` (gone). [VERIFIED]
- **Password-set dialog layout `0x7f0c0188`**: `ConstraintLayout` card (drawable `0x7f080741`, padding 16dp/24dp) → `LottieAnimationView id=lt_animation` → `TextView id=title` 16sp bold `#fff7f7f7` "Protect private files" → `TextView id=subtitle` 14sp `#ff929292` "We suggest that you set a password for Vault" → `TextView id=tv_dialog_password_set` 14sp bold `#ff171717` "Set password" (pill drawable `0x7f080785`, 24dp top) → `TextView id=tv_dialog_password_exit` 14sp `#ff929292` "Exit anyway" (14dp top). [VERIFIED]
- **Behaviour**: `VaultActivity extends BaseSafeBoxActivity`; theme bar colors from color `0x7f110...` (2131099743 = `0x7f06005f`); if `vault_from=homescreen` it finishes `ExploreActivity` when vault finishes; transition `myfile_pull_down`/`safe_box`; media DB helper `Ke2`; entry via tools card, exported `LockFromSendActivity` (share-to-vault), `SingleVaultActivity` (exported), `VAULT_SHORTCUT` intent action, slide-down from home ("Slide down into Vault"), and photo picker "Lock into Vault"/"Lock %d files"/"Lock 1 file". [VERIFIED]
- **Security model (strings/code)**: password required before locking; password set / change password (`Change password`, "Change your password"); forgot password via security email (`Forgot password`, "Please set security email to help you retrieve password if necessary", "Security email set", "Select an email to set as the security email in case you forget your password", "Log in to your security email account to verify and reset your password", "Verify your security email to reset your password."); verification status "Security verified. Update in snaptube" (`0x7f110637`); "Files in Vault won't be seen in Play tab" (`0x7f11087b`); "Lock mode is ON. This file will be downloaded privately and locked into Vault." (`0x7f11087d`); "To download files into Vault, please set password first" (`0x7f110890`); "How to lock files from gallery" (`0x7f11087e`); "No access to lock system files" (`0x7f11087f`); "Lock failed"/"Unlock failed"; "Unlocking..." / "Locking...". Unlock restores to original path or backup folder ("The original path is unavailable. Do you want to unlock the file(s) to the backup folder?" `0x7f11088f`; "File has been unlocked to the following folder." `0x7f11027b`); trash/recycle 30 days: "Files will be permanently deleted after 30 days." (`0x7f1101a9`), "No recently deleted files found." (`0x7f110517`), "Trash is empty" (`0x7f110790`), "This file has been deleted."/"This file has been restored.", "Recover deleted files" (`0x7f1105f7`); Vault local search `VaultLocalSearchActivity`. [VERIFIED strings/classes; encryption mechanism `UNKNOWN` — no evidence of file encryption vs. private directory + media-store hiding; rebuild should encrypt at rest with a user-derived key]

### S-15 WhatsApp Status Saver

- **Activity/Fragment**: `WhatsAppStatusActivity` hosts `WhatsAppStatusFragment` (layout `0x7f0c020f`): `ConstraintLayout id=container` (bg white) → `LinearLayout id=title_bar` (horizontal, centered, clipChildren=false, fitsSystemWindows) with `FrameLayout id=fl_close` (8dp start; `ImageView id=iv_close` drawable `0x7f0803e4` tinted) → `TextView` "How to download" (`#ff2f2f2f`, weight 1, style `0x7f12053d`) → `ImageView id=iv_download` (22dp side margins, drawable `0x7f08036d`) → `ImageView id=iv_how_to_use` (16dp end margin, drawable `0x7f08048d`) → `include layout=0x7f0c0160` (content list/grid) → `TextView id=tv_added` ("%s status updated" `0x7f1108d9`, center, `#fff7f7f7`, bg `#ffffa100`, alpha 0, anchored to title bar — transient toast-like banner). [VERIFIED]
- **Behaviour**: requests storage/all-files access with rationale "Please allow Snaptube to access media and files so that you can save WhatsApp status." (`0x7f1108d7`); on grant scans WhatsApp status directories and lists image/video statuses; header download icon triggers "save all"/download mode; `iv_how_to_use` opens `WhatsAppHowToUseFragment` ("Open WhatsApp Status" `0x7f110902`; steps "Open WhatsApp, click Share"-style tutorials for other platforms; "1. Play the video you want to download. 2. Ready to download!"); no-permission state `WhatsAppNoPermissionFragment`; `WhatsAppHelpFragment`; `WhatsAppDownloadFragment`; item click opens `GalleryActivity` full-screen viewer with image/video pager and seekbar video controls; saving copies to device gallery/downloads and fires `MediaScanner`; ad gating possible ("Watch status you want to save" `0x7f1108f6`); items added notification banner `%s status updated`; "Download viewed status from %s" (`0x7f1101ec`). [VERIFIED strings/layout/classes; exact WhatsApp directory paths `PARTIALLY VERIFIED` (whatsapp/b.java references external storage root; specific `.Statuses`/`Android/media` paths UNKNOWN)]

### S-16 WhatsApp / Gallery viewer

- `GalleryActivity` + `GalleryItemFragment` + `ImageGalleryView`/`VideoGalleryView` with `SeekbarWrapperView`, `VideoCoverView`, `BaseGalleryView` — pager of status media, video play/pause via ExoPlayer, seekbar, save/share. [VERIFIED classes; layout UNKNOWN]

### S-17 Cleaner, Boost, Photo Clean, App Manager

- **Entry points**: `CleanActivity` (supports fragments `CleanHomeV3Fragment`, `BoostFragment`, `AppManageFragment`, `LargeFilesCleanFragment`, `NewTrashFragment`, `TrashPreviewFragment`, `WhatsAppCacheQuickCleanFragment`, photo clean detail; `BaseScanActivity` routes `clean_from`: `shortcut_entrance`, `clean_notification_entrance`, `clean_from_toolbar` (toolbar clean/whatsapp/large_files/trash), `homescreen`); `PhoneBoostActivity`; `OuterScanActivity`; `InsideScanActivity`; `CleanDetailActivity`; `PhotoCleanDetailActivity`; `CleanSettingActivity`. [VERIFIED classes]
- **Cleaner home content** (strings/layout `0x7f0c01e0` belongs to photo preview, not cleaner home; cleaner-home layout not enumerated → `UNKNOWN` exact): sections Junk files (`0x7f110134`), App Cache, App Data, Residual files, Large files clean, WhatsApp clean (cache/more cards), Photos clean, Phone boost, Trash, App manager; scan states "Scanning for issues & optimizations...", "Calculating…", "Scanning files", "Ready to boost", "Preparing to boost", "No junk found", "Phone Runs well", "Optimized with one tap", "Clean up", "Cleaned: %s", "Tap to clean junk files", "Tap to clean and free up storage", "Quick clean to release phone space", "Cleaner Notification" (cleaner notification toggle), "Last cleaned: %s", "No cleanup history yet". [VERIFIED strings]
- **Clean categories**: Junk/Cache/App junks/Ad junk/Residual APKs/APK files/Compressed files/Empty folders/Large files/WhatsApp files (Images, Videos, Audios, Documents, Stickers, Voice notes) with counts/sizes: "%s junk files found", "%s residual APKs found", "Tap to uninstall them to free up space", "%s seldom used apps are taking %s space", "%s WhatsApp junk files found", "WhatsApp files take up %s storage", "No WhatsApp files take up phone storage", "WhatsApp files scanned", "It comes back if you view it in WhatsApp" (WhatsApp cache note), "Cleaned". [VERIFIED strings]
- **App Manager**: lists installed apps with icon/name/size/last-used; sort: last used / name A-Z / size; flags "Never used", "Unused for %s days", "Last used: %s"; multi-select uninstall ("Uninstall %s apps", "Uninstall %s", "Select to uninstall rarely-used apps"); requires `PACKAGE_USAGE_STATS` ("Usage access required" / "Please enable usage access for Snaptube to better manage apps", "Quickly scan seldom used apps and accurately calculate app storage data."). [VERIFIED strings]
- **Boost**: "Free up memory", "No app using memory", "No app using battery", "Battery is about to run out", "Tap to freeze apps to charge faster", "Tap to freeze battery draining app", "%s Apps are slowing down charging speed", "Freeze %s Apps", "Memory has exceeded %s", "Boost to free up", "Phone boost". [VERIFIED strings]
- **Photo cleaner** (nav `0x7f100001`): PhotoResult / PhotoPreview / SimilarPhoto / DuplicatePhoto / Screenshot / KeepList / TransferPhoto; photo preview layout `0x7f0c01e0`: `ViewPager2 id=vp_photos`, `MaterialToolbar id=tb_header`, `ConstraintLayout id=cl_selector` (bg `0x7f080766`) with `TextView tv_keep` "Keep", `CheckBox cb_select`, `TextView tv_select` "Select", `GestureOverlayView vp_photo_gesture`, `ViewPager2 vp_photo_indicator`, `ImageFilterView iv_photo`, `CheckBox cb_bottom`, `View border`; selection limits: "Can't select the images larger than %1$d MB", "Can't select images and videos at the same time", "The number of photos/videos exceeds the limit", "Delete %d photos?", "You can't recover these files after deletion"; strings "Photos clean", "Photos to clean", "%1$d images over %2$d MB. Original will be unchecked". [VERIFIED layout + strings]
- **Cleaner settings** (`CleanSettingActivity` / `dayuwuxian.clean.ui.SettingsGuideActivity`): cleaner notification on/off, shortcut/permissions guidance; "Upgrade Cleaner to get deeper cleaning"/"Upgrade cleaner"/"Cleaner Notification"/"Upgrading Cleaner, please wait..."/"99% of users have already upgraded" suggests an upsell flow (purpose `PARTIALLY VERIFIED`). [VERIFIED strings]
- **Ads in cleaner**: `CleanAdRedirectActivity`, `CleanSplashAdActivity`, `Cleaner Notification` strings, "Upgrade cleaner" — cleaner is monetised via ads/upsell. [VERIFIED components/strings]

### S-18 Settings Sub-screens (Preference XMLs)

Preference XML `0x7f150001` — **Download settings** (`DownloadSettingFragment`):
- `DyPreference` "Download path" key `setting_download_path`
- `DyPreference` "Max download tasks" key `setting_max_download_task`
- `DyPreference` "Download speed limit" key `setting_speed_limit`, summary "Unlimited"
- `SettingSwitchPreference` "Download via mobile data" key `setting_enable_download_via_mobile_data`, summary "Media will be downloaded using cellular data", default `true`
- (In-fragment dialog for threads: see §11.4; `setting_enable_wifi_only` used as inverse-policy toggle in smali.)

Preference XML `0x7f150009` — **Notification settings** (`NotificationSettingFragment`):
- Category "Download notifications": "Download progress" (`setting_setting_channel_download`, summary "Notify me of download progress"), "Download completed" (`setting_setting_channel_download_complete`, summary "Notify me when download is complete")
- Category (unnamed) + Category "Push notifications": "Recommended content" (`setting_setting_channel_push`, "Notify me of videos and music I might like"), "Snaptube updates" (`setting_setting_channel_upgrade`, "Notify me of Snaptube new version"), "Tool notifications" (`setting_setting_channel_cleaner`, "Notify me when new tools are released"), "Toolbar" (`setting_show_music_tools_bar`, "Quick access to tools in notification bar", default `true`)

Preference XML `0x7f15000a` — **Playback settings** (`PlaybackSettingFragment`):
- "Picture in Picture Mode" (`setting_enable_window_play`, "Enable to play videos in floating window", default `false`)
- "Play music on lockscreen" (`setting_experiments_music_locker`, "Enable to play music on locked screen", default `true`)
- "Autoplay on Wi-Fi only" (`setting_wifi_autoplay`, "Play status automatically only on Wi-Fi", default `false`)

Preference XML `0x7f150011` — **Theme / homepage** (`ThemeDayNightSettingFragment` / `ThemeChangeActivity`):
- Category "App theme": "Use system setting" (`setting_system_setting_theme`), "Light" (`setting_theme_light`), "Dark" (`setting_theme_dark`) — `SettingSelectCompatSvgPreference`
- Category "Homepage": "Homepage decoration" (`setting_home_decoration`) switch (`setting_home_title`, divider keys)

`LanguageListFragment` — "Choose your language", "Confirm your language", "All languages", "Suggested languages", "Confirm" / "Restart Snaptube to apply the new language?" / "Apply now"; `settings/language/*` lists and applies `lang.pack`.

`MeYouTubeLibraryFragment` — signed-in YouTube library (history, watch later, subscriptions, liked videos, mixes, playlists), sign-in CTA, restricted-mode note "Restart app to turn on restricted mode" (`0x7f110030`), "This helps hide potentially mature content. No filter is 100% accurate" (`0x7f1106be`), "Sign in now to get your favorite YouTube videos." (`0x7f1103e7`), "Log in to get more accurate search results", "Log in to download"/"Login required". [VERIFIED strings]

### S-19 Download Confirmation Wrapper

See S-05; additionally `DownloadDialogWrapperActivity` handles "Start Download" ads and `ExternalDownloadDialogWrapperActivity` for external intents. [VERIFIED]

### S-20 About / Policies / Feedback

- `MeAboutActivity`: "About", "Version %s", "Check for updates", "Open Source Licenses", "Share Snaptube", "Feedback", "Policies & Guidelines", "Privacy Policy", "Community Policies", "Ads and privacy" (Ad-ID/OAID statements), "Copyright/thanks" text ("Thanks to all the volunteers for helping the developers…"). [VERIFIED strings]
- Feedback: in-app feedback form with title/description, character counters (`Characters entered %1$d of %2$d`, `Character limit exceeded %1$d of %2$d`), attachments via Zendesk (`ZendeskActivity`, file/image chooser, `ZendeskPushActivity`) and Intercom (`IntercomFcmMessengerService`, input gallery activities), rate limit "Your feedback was sent too frequently, please try again later", replies "Reply to feedback"/"Your feedback has new reply", discard confirmation "Discard feedback?". [VERIFIED]

### S-21 Self-upgrade Screens

`ForceUpdateActivity` (mandatory: "Current version is no longer supported" `0x7f110298`, "Please update to latest version %s", "Please download the new version on Snaptube official page and reinstall."), `NormalUpdateActivity` ("New version is available", "Discover new version V%1$s", "Update now", "Download APK to upgrade", "Update to official version", "Please update to the latest version of Snaptube.", "Not enough storage to update, please clear storage first", download progress "Downloading new update for better experience: %1$d%%", "Update download succeeded.", "Update download failed. Please try again."), `InstallNewPackageActivity`/`InstallGuideOverlayActivity`/`GPInstallTipActivity` ("Install new Snaptube", "Open new Snaptube", "Google Security Update", "To follow Google's new rules, please install the new Snaptube to continue.", "Verified by Android Security Standards", "Installation only needs 10s, cancel it now?", "Unable to launch the new version", "Unable to open download link", "Missing download link"), `CheckSelfUpgradeReceiver` (action `phoenix.intent.action.CHECK_SELF_UPGRADE`), `SnapTubeOnlineConfigScheduleReceiver` (`CHECK_ONLINE_CONFIG`). [VERIFIED strings/manifest; layouts UNKNOWN]

---

## 10. Browser Subsystem

### 10.1 Components (VERIFIED)

| Component | Role |
|---|---|
| `WebTabsActivity` | Tabbed browser host; normal + incognito tab groups; toolbar, tab strip, view pager, "New tab", "More" menu |
| `SearchWebViewFragment` | Web search/embedded browser destination in Download tab graph |
| `VideoWebViewActivity` | Single web page viewer used for video site pages; layout `0x7f0c0053` (toolbar + divider + `fragment` FrameLayout); hosts `VideoWebViewFragment`; handles `VIEW` and `snaptube.intent.action.OPEN_WEBVIEW`; extras `finish_on_back_pressed`, `show_actionbar`, `allow_swipeback`, `show_address_bar`, `show_toolbar`; `onResume` → fragment `l0()`, back → `G1()`, options menu home-as-up/back-to-home. |
| `YoutubeVideoWebViewActivity` | YouTube page WebView for login/playback handoff |
| `HybridWebViewActivity` / `BaseHybridWebViewFragment` / `BuildinHybridImpl` / `CustomWebViewContent` / `BaseWebViewCompatContent` / `SimpleChromeClient` / `WebViewProgressBar` | Hybrid web container with JS bridge handlers (`hybrid/handler/AccountHandler`) for account/payment-like pages |
| `CommonWebActivity` | Generic in-app web page (policies, help, ads privacy) |
| `web.NoCrashWebView`, `RoundCornerWebView`, `WebChromeClientProxy`, `BaseWebChromeClient`, `NoWebViewAlertView`, `VideoEnabledWebView` (+ `VideoEnabledWebChromeClient`) | WebView wrappers: crash guards, fullscreen video support, JS bridge |
| `dataadapter/plugin/login/YTWebViewSignInPluginImpl`, `WebViewClientDelegate` | YouTube sign-in interception (cookie capture), WebViewClient delegation |
| `sites.SpeedDialFragment`, `BookmarkActivity`, `WebHistoryFragment`, `SpeedDialUtil` | Site launcher, bookmarks, history |

### 10.2 WebView Configuration (VERIFIED/PARTIAL)

- `VideoEnabledWebView`: sets `setJavaScriptEnabled(true)`; lazily registers JS interface `_VideoEnabledWebView` (`addJavascriptInterface(new C3641bg2(this), "_VideoEnabledWebView")`) before `loadUrl`; wraps the WebViewClient with the plugin's YouTube login observer client (`getYTLoginObserverClientFixed`); intercepts touch to disallow parent interception when `k` flag set; extends `NestedScrollWebView`. [VERIFIED]
- `NoCrashWebView` installs a custom `WebViewClient` (`C5446jr`). [VERIFIED]
- `shouldInterceptRequest` used for YouTube sign-in relocation handling (`YTWebViewSignInPluginImpl`). [PARTIALLY VERIFIED]
- Cronet: string `CronetProviderClassName = com.google.android.gms.net.PlayServicesCronetProvider` (used by ad/browser networking via Cronet provider selection; exact usage `PARTIALLY VERIFIED`).
- WebView media sniffing: the app discovers downloadable video resources from pages (strings "Please choose a video you want to download. After that, Snaptube will automatically find the video resource for you to download!", "Please visit a video site and play the video first…", "No video resource found", "Check video", "Finding...", "Find and click \"%s\""). Mechanism: JS injection/hybrid bridge + network response inspection + plugin extractors (`com.snaptube.extractor.pluginlib.*`). Exact sniff rules are inside obfuscated/plugin code — `PARTIALLY VERIFIED`/`UNKNOWN`. [VERIFIED strings/classes]
- Incognito: separate tab group; incognito tabs likely use a non-persistent WebView/cookie store (`cookieStore` SharedPreferences exists); back closes incognito first. Exact incognito data-isolation mechanism `PARTIALLY VERIFIED`.
- Error handling: `NoWebViewAlertView` with strings "The WebView component of your device is installed abnormally and the page can't be loaded properly." (`0x7f110404`), "No browser installed on your phone." / "Install a browser app first." (for external browser launches), "Snaptube can't connect, check your network", "Please check your network connection and tap to retry".
- URL handling: http/https links open in WebTabs; package-specific links (Instagram/TikTok/YouTube/Facebook) from share intercepts; `market://`/Play Store fallback strings ("Failed to launch Google Play", "Please install %s first", "Install From Google Play").

### 10.3 Browser UX Requirements for Rebuild

- Tab strip at top with Normal/Incognito sections, "New tab" (+) and overflow; max-tab cap with message.
- Per-tab WebView state (back/forward, title, favicon, progress).
- Menu: bookmark, add to speed dial, history, downloads, homepage, share, refresh, incognito switch.
- External intents/links must be validated (http/https only, or allow-listed schemes) before loading; JS bridge must be origin-restricted and expose minimal API (rebuild should not copy `_VideoEnabledWebView`).

---

## 11. Download Subsystem

### 11.1 Purpose & Scope

Snaptube downloads media discovered via its browser/feed, direct links, shared intents, WhatsApp statuses, and self-upgrade APKs. It supports direct HTTP(S) downloads, segmented multi-connection downloads, HLS/m3u8 tasks with merge, audio extraction/conversion to MP3/M4A, video remux, subtitles, playlists/batch, and plugin/patch resources.

### 11.2 Task Data Model (VERIFIED enums/classes)

- `TaskInfo$TaskStatus`: `RUNNING`, `PENDING`, `ERROR`, `PAUSED`, `FINISH`, `DELETED`, `WARNING`; `l()` returns true for `FINISH`/`ERROR`.
- `TaskInfo$TaskType`: `UNKNOWN`, `TASK_DIRECT_DOWNLOAD`, `TASK_VIDEO`, `TASK_1080P`, `TASK_APK`, `TASK_MP3`, `TASK_M4A`, `TASK_PLUGIN`, `TASK_PATCH`, `TASK_WEBM`, `TASK_WEBM_MP3`, `TASK_EXTRACT_AUDIO`, `TASK_WHATSAPP`, `TASK_BT`, `TASK_LYRIC`, `TASK_BLOB`, `TASK_SUBTITLE`.
- `TaskInfo$ContentType`: `VIDEO`, `AUDIO`, `IMAGE`, `APK`, `SELF_UPGRADE_APK`, `PLUGIN`, `UNKNOWN`, `PATCH`, `EXTENSION`, `LYRIC`, `SUBTITLE`.
- `TaskInfo$FailReason` (code): `UNDEFINED(0)`, `EXTRACT_TIMEOUT(-1)`, `EXTRACT_UNPLAYABLE(-2)`, `EXTRACT_STATUS_ERROR(-3)`, `EXTRACT_LOGIN_REQUIRED(-4)`, `EXTRACT_LIVE_STREAM_OFFLINE(-5)`, `EXTRACT_HTTP_UNAUTHORIZED(-6)`, `EXTRACT_MEDIA_UNAVAILABLE(-7)`, `EXTRACT_LIVE_UNAVAILABLE(-8)`, `EXTRACT_SIGN_IN_EXPIRED(-9)`, `EXTRACT_UNKNOWN(-10)`, `DOWNLOAD_TIMEOUT(-100…HistoryError codes: -100..-102)`, `DOWNLOAD_NO_SPACE(-103)`, `DOWNLOAD_403(-104)`, `DOWNLOAD_491(-105)`, `DOWNLOAD_492(-106)`, `DOWNLOAD_498(-107)`, `DOWNLOAD_501`? (observed), `DOWNLOAD_CONVERT(-108)`. (`HistoryError` constant names are misleading: e.g. `DOWNLOAD_TIMEOUT(HistoryError.ERROR_UPLOAD_INTERVAL)`.)
- `TaskError`: enum with `FILE_PATH_EMPTY(1, …)` etc. (message-coded task validation errors).
- Old/general download model `com.phoenix.download.DownloadInfo$Status`: `SUCCESS, FAILED, DELETED, CANCELED, PENDING, PAUSED, CREATED, DOWNLOADING`; `DownloadInfo$ContentType`: `APP, AUDIO, VIDEO, IMAGE, COMIC, PATCH, MISC, DATA_PACKET, VIDEO_YOUTUBE, UNKNOWN, CAPTION, BT_MOVIE, EXTENSION, LYRIC, SUBTITLE`; `DownloadRequest$VerifyType`.
- Low-level `com.wandoujia.mtdownload.c` dispatcher states: `ST_CONFIRMING_TOTAL_SIZE`, `ST_TOTAL_SIZE_CONFIRMED`, `ST_CREATING_FILE`, `ST_FILE_CREATED`, `ST_DOWNLOADING`, `ST_FINISHED`, `ST_ERROR`; `com.wandoujia.m3u8download.TaskState`; `MergeStrategy`; `MediaRemuxer$Result`.
- FfmpegTaskScheduler: `Status`, `TaskType` enums for post-processing jobs.

### 11.3 Persistence — `taskinfo` table (VERIFIED columns from `XZ1.smali`)

Table `taskinfo` in `snaptube.db` (SQLiteOpenHelper version 21). Columns (name → type/default):

| Column | Type / default | Notes |
|---|---|---|
| `type` | TEXT | task type |
| `progress` | INTEGER | 0–100 (or permille internally; `INFERRED`) |
| `total_bytes` | INTEGER | content length when known |
| `download_speed` | INTEGER | bytes/s sampling |
| `current_bytes` | INTEGER | downloaded bytes |
| `referer` | TEXT | HTTP Referer/header context |
| `status` | INTEGER | TaskStatus ordinal or code |
| `runningDescription` | TEXT | UI status text (e.g. "Converting %d%%") |
| `title` | TEXT | media title |
| `thumbnailUrl` | TEXT | cover URL |
| `createdTime` | INTEGER | epoch ms |
| `filePath` | TEXT | final location |
| `requestUrl` | TEXT | source URL |
| `formatTag` | TEXT | requested format (e.g. 1080p, mp3_160) |
| `finalFormatTag` | TEXT | resolved format after conversion (`UPDATE taskinfo SET finalFormatTag = formatTag`) |
| `yt_audio_track_id` | TEXT DEFAULT '' | selected YouTube audio track |
| `contentType` | TEXT/INTEGER | ContentType |
| `media_duration` | INTEGER | ms |
| `unread` | INTEGER | notification/read flag |
| `current_download_id` | INTEGER | system DownloadManager id if used |
| `md5` | TEXT | integrity hash when computed |
| `extra` | TEXT | serialized extras (JSON/bundle) |
| `identity` | TEXT | dedupe/identity key |
| `visible` | INTEGER DEFAULT 1 | shown in UI list |
| `meta_key`, `has_mp3_meta`, `app_version`, `content_type2`, `task_fail_times`, `ad_pos_name`, `category`, `lock` INTEGER DEFAULT 0 (vault download), `originPath`, `app_guide_home_install_times`, `lockTime`, `notification_send_status`, `start_times`, `has_auto_retry`, `has_manual_retry`, `plugin_message`, `finishedTime` | various | added across DB migrations (v1..v21) |

Exposure: `SnaptubeContentProvider` (`content://com.snaptube.premium.provider.SnaptubeContentProvider/taskinfo[/<id>]`) supports `query`, `insert`, `update`, `delete`; `query` sets notification URI on the cursor so observers get change notifications; not exported. `TO1` helper: `onCreate` drops `taskinfo` when a task schema provider is present and calls each schema provider to create; `onDowngrade` recreates; migrations via `TR` (`ALTER TABLE taskinfo ADD COLUMN …`). [VERIFIED]

### 11.4 Queue, Scheduling & Concurrency

- `com.phoenix.download.DownloadService` (declared service) keeps a foreground notification while active tasks exist (visible/running/pending/…) or playback state is active; content observers on task provider; suspends/stops itself when no running task and playback state is not 2; start/stop of FGS via `STNotification.DOWNLOAD_AND_PLAY` / grouped `group_key_downloading`; `ToolbarService` variant AB-tested; sets `DownloadManager.e().g = true/false`; schedules a repeating poll every 200 ms (`Uc1(200L)`). [VERIFIED]
- `DownloadManager` (`com.snaptube.premium.download.DownloadManager`) coordinates enqueue/cancel; `DownloadSettingFragment`/config: `download_threads_per_task` default 4, clamped 1..10; Wi-Fi threads default from config (`C3276a00.m`), cellular threads default 2; stored via SharedPreferences helper (`XY`/`com.snaptube.premium.configs.a`). Speed-limit SeekBar dialog layout `0x7f0c0072` (dialog width 300dp; `thread_seekbar_wifi`, `thread_seekbar_cellular` max 9; `threadnum_wifi`, `threadnum_cellular`; notice `0x7f110051` "Notice: Turning up this number might slow down your phone."). [VERIFIED]
- Settings semantics: "Max download tasks" (`setting_max_download_task`) caps simultaneous tasks; "Download speed limit" defaults to Unlimited; "Download via mobile data" default enabled; when disabled/no Wi-Fi, downloads wait ("Waiting for network" `0x7f11070e`); "Download via mobile data" toggle copy "Media will be downloaded using cellular data". [VERIFIED prefs/strings]
- HTTP engine: segmented Range downloads with resume (Range/Content-Range handling observed in `o/C8265wd2`, `o/Nl2`, `o/C7160rd2`, `o/C7823ud2`, `o/C8895zU`, `o/C4057da1`); M3U8/HLS downloader (`com.wandoujia.m3u8download`, `MediaRemuxer`, `MergeStrategy`); final merge/conversion to MP4/MP3/M4A via native Ffmpeg task scheduler. [PARTIALLY VERIFIED]
- Retry model: manual and automatic retry flags on task (`has_auto_retry`, `has_manual_retry`, `task_fail_times`); UI "Retry", "Retry download", "Download failed, click to retry", "Failed, click to retry"; fail reasons distinguish extract vs download vs convert; HTTP 403/491/492/498/501 codes mapped. [VERIFIED columns/strings/enum]
- Disk-space checks before start and during: "Not enough storage to download. Clean up or retry?", "Please choose another path or clean some large files.", "The current download path is not available. Please choose another one with enough space.", "(Not enough space)%1$s", "Not enough space on SD card, unable to complete task. Clear some space and try again.", "Not enough space, only %1$s %2$s left", "Failed, not enough storage space", "There is not enough storage space. This may seriously affect your experience of Snaptube. Please clean your phone first.", "Phone storage less than %s", "Not enough space to convert", "Not enough space, please free up your phone storage". [VERIFIED strings]
- Storage path errors: "Fail to save file to SD card. Remove SD card and put it back in to try again.", "The SD card is pulled out and the downloaded file will be stored in the Internal Storage", "Continue with SD card", "SD card removed", "Snaptube cannot access the download path: %s, please pick another one.", "The download path you've chosen is missing, possibly due to SD card being removed or damaged", "Download Path Error". [VERIFIED]

### 11.5 Download Lifecycle (state machine, INFERRED from enums/fields/strings)

```
(enqueue validation: URL/path/permission/storage/format)
   → PENDING (or PAUSED if policy blocks: mobile data/Wi-Fi-only)
   → RUNNING: CONFIRMING_TOTAL_SIZE → TOTAL_SIZE_CONFIRMED
              → CREATING_FILE → FILE_CREATED → DOWNLOADING (segments, progress, speed)
              → [HLS: download segments → merge]
              → FINISHED (raw) → [convert/remux if TASK_MP3/M4A/EXTRACT_AUDIO]
              → FINISH (final file registered, media scan, history insert)
   on failure: ERROR (fail reason; retry allowed manual/auto) or WARNING
   user: PAUSED (resumable) / DELETED (with-file or record-only) / CANCELED
```

- Download items in File tab expose pause/resume/cancel/delete; "Pause all" (`0x7f1101e5`), "Continue all" (`0x7f1101d5`), "Quit downloading" confirm "Sure to quit downloading the selected videos?" (`0x7f11015c`/`0x7f11015d`), "Delete Task"/"Are you sure you want to delete this task?", "Processing file %1$d%%", "Preparing %s", "Downloading %1$s %2$s", "Converting %1$s %2$s", "Converting %d%%…", "Download completed, converting" (`0x7f110527`), "Conversion started" (`0x7f110706`), "Download started!", "Download started" (`0x7f1105f9`), "Start downloading %1$s …", "Preparing to download...", "Start downloading…". [VERIFIED strings]
- **Download notifications** (`TaskNotificationManager`, `CacheNotificationHelper`): group key `group_key_downloading`; channel IDs `A_Channel_Id_Download_Progress` (ongoing/in-progress, low importance, not dismissible style) and `B_Channel_Id_Download_Completed` (completed, default importance), titles "Downloading %1$s %2$s", "Download complete", "Download completed, click to play/check/install", "Download failed, click to retry", "Failed to add download tasks.", action intents via `TaskReceiver`: open, list, hide, list-hide, open self-upgrade APK; multiple-completion summary "%d download tasks finished!". [VERIFIED channels/strings; channel importance INFERRED from names/typical setup]
- Completed-file media scan broadcast ensures files appear in gallery/music apps (`MediaScannerReceiver`/`MediaFileScanner`). [PARTIALLY VERIFIED]

### 11.6 Format Selection, Quality & Conversion

- Format options inferred from task types/literals: video MP4 up to 1080p (plus source formats), WebM (+ MP3 variant), MP3 (160 kbps "Classic MP3"), M4A (128 kbps "best for mobile play"/"M4A, best choice for mobile phone"), audio extraction from video (`TASK_EXTRACT_AUDIO`), subtitle sidecar (`TASK_SUBTITLE`), audio-track selection for multi-audio/language YouTube videos (`yt_audio_track_id`), HLS/m3u8 sources, playlist download (`TASK_VIDEO` batch), live streams not downloadable. [VERIFIED enums/strings; exact option ladder per site is server/plugin-driven — `UNKNOWN`]
- UI copy: "Download video as" (`0x7f1101d1`), "More formats" (`0x7f1104b0`), "High quality (%s)" (`0x7f1108b4`), "High quality" (`0x7f1103db`), "Convert to audio" (`0x7f110256`), "Playlist download" (`0x7f1101e7`), "Download and play" (`0x7f1101e6`), "Download all" (`0x7f1101cf`), "Download (%d)" (`0x7f110090`), "More songs" (`0x7f1104b2`), "Album/Artist/Cover" metadata fields, "Supports Bluetooth speakers, phones, car stereos, smartwatches, etc", "Lyrics" (`0x7f11045e`), "Save videos to Watch later and watch whenever you want". [VERIFIED]
- Plugin/patch: extractor is pluggable (`com.snaptube.extractor.pluginlib.PluginProvider`, `ExtractorWrapper`, `VideoAudioMuxImpl`, `AvailabilityChecker`, `QuickDownloadConfigProvider`, `pluginlib.common.*`, `datasource.impl.SabrPlaybackDataSource`); metadata flags `TASK_PLUGIN`, `TASK_PATCH`, plugin online resource/prefs (`pref.content_config`, `pref.sites_replace_rules`). [VERIFIED classes/flags; plugin protocol `UNKNOWN`]
- Download-from-browser follow-up: when user shares/opens a link from a supported site, `DeepLinkActivity`/`ActionSendDispatchActivity` resolves it and offers download ("Download from all social media", "Download viewed status from %s"); copy-link monitor (`ClipMonitorService`) shows "Download from the link you copied?" (`0x7f110189`). [VERIFIED strings/components]
- Download history: `history` table (Room) — see §20.1; file-tab "Downloaded" list comes from media/task stores; "View download history", "Check deleted download history to find more.", "Downloaded files" empty state. [PARTIALLY VERIFIED mapping between Room `history` and downloaded list]

### 11.7 Download from Vault mode

- Task column `lock` (default 0), `originPath`, `lockTime`; when "Lock mode" enabled, downloads go privately into Vault and are hidden from Play tab; requires Vault password set first. [VERIFIED]

---

## 12. Local Media & File Management

- Scope: downloaded files (video/audio/image/APK), all local media tabs (Music, Picture, Video, All), local file browser, rename/delete/share/create folder, preview (`LocalMediaPreviewActivity`, `ImagePreviewActivity`), music mini-player, filters, sort, multi-select, file-name limits ("File name exceeds limit.", "File name can't exceed %d characters"), duplicate names ("File already exists"? not observed), and restored/deleted-file recovery (trash).
- Media indexing: `MediaFileScanner` runs on application first launch (`MediaFileScanner$From.APPLICATION_FIRST_LAUNCH`) and listens to media mount/unmount/scanner broadcasts (`MediaMountReceiver`, `MediaScannerReceiver`); local DB `Ke2` (media DB) backs vault and files. [VERIFIED classes/receivers; schema `UNKNOWN`]
- Playback of local audio continues via `PlayerService` + mini bar (`MusicBarFragment`); full-screen audio preview `LocalMediaPreviewActivity`; lock-screen music via player notification ("Play music on lockscreen" default true). [PARTIALLY VERIFIED]
- Playback of local files when "Player Component" missing: strings "This component is required for playing downloaded music and video.", "Would you like to install the component necessary to play the downloaded music and video?", "Player Component Not Installed", "Install to Play", "Install Lark Player to Play the Song/Video", "Please install %1$s in order to play %2$s", "Please install %s first" (Lark Player cross-promotion/plugin model). [VERIFIED strings]

---

## 13. Error Handling & Edge Cases (Consolidated)

### 13.1 Error strings and UI surfaces (VERIFIED literals)

| Domain | Key strings |
|---|---|
| Network | "Snaptube can't connect, check your network" (`0x7f110543`), "No network connection" (`0x7f11050c`), "No network connection, connect and try again.", "No network connection!", "You are offline", "Network error", "Please check your network connection and tap to retry", "Please check your connection and retry.", "Please check your network connection and try again", "No network, check your network settings.", "Waiting for network", "load more failed", "Failed to load video.", "Failed to load the selected audio language.", "Failed to load the selected subtitles.", "The WebView component of your device is installed abnormally and the page can't be loaded properly." |
| Storage | See §11.4 and §5.2; "Not enough storage space"/"Not Enough Storage Space" (`0x7f11050e`), "Memory has exceeded %s" (boost), "Storage" (`0x7f110716`), "Internal storage"/"SD card". |
| Permissions | "Access required", "Allow access", "You denied access to your photos", "Usage access required", "Allow notification", "Failed to grant permission". |
| File operations | "File not found, failed to open", "The file does not exist.", "Delete failed. Try again later.", "Delete successful.", "Failed to create folder", "File name exceeds limit.", "Operation failed, please try again", "Invalid input", "Unsupported file type", "The format is not supported.", "This item is unavailable", "This item can't be accessed, please slide this page or try others", "Unable to access, please try other files", "The file you selected exceeds the size limit", "This item is unavailable". |
| Extraction/download | "No video resource found" / "No Video Resource Found", "Live video download is currently not supported.", "Failed (live video)", "Download failed", "Task failed", "Download is not available in your country or region", "This video may be private or inappropriate. Sign in to YouTube to continue downloading.", "Login required"/"Log in to download", "Missing download link", "Unable to open download link", "Failed to add download tasks.", "Download failed, click to retry", "Retry", "Please install BT plugin…" (torrent). |
| Vault | "Lock failed", "Unlock failed", "The original path is unavailable. Do you want to unlock the file(s) to the backup folder?", "Invalid input", "Wrong password"? (not observed → `UNKNOWN`), password retry/cooldown `UNKNOWN`. |
| Whatsapp/cleaner | "Unable to access, please try other files", "This item is unavailable", "No access to lock system files", "Failed to remove from Watch History" / "Removed from Watch History", "No cleanup history yet". |
| App update/install | "Installation failed. Try again later.", "Package download failed, please retry.", "Not enough space to install the app", "Update download failed. Please try again.", "Operation failed, please try again". |
| General | "Error", "Failed", "OK"/"Confirm"/"Cancel", "Thank you for your feedback.", "Your feedback was sent too frequently, please try again later". |

### 13.2 Edge-case catalogue (design requirements)

1. **Storage unavailable/removed mid-download**: detect mount loss, notify, optionally fall back to internal storage ("The SD card is pulled out and the downloaded file will be stored in the Internal Storage"), pause tasks on removed path, resume when mount returns (`MediaMountReceiver`).
2. **Permission revoked between sessions**: re-check before every storage operation; show contextual permission screen instead of failing silently; re-request or deep-link to settings.
3. **Process death during download**: tasks persisted in `taskinfo`; on restart restore queue, mark RUNNING tasks PAUSED/ERROR for resume; restart FGS if tasks remain. [INFERRED from DB persistence + DownloadService logic]
4. **Duplicate enqueue identity**: deduplicate by `identity`/request URL; offer "Download again" / "Do you wanna download again?".
5. **Mobile data policy**: when cellular and "Download via mobile data" off (or Wi-Fi-only), hold tasks in "Waiting for network" until Wi-Fi or policy change; show "You are using mobile network, it will consume your mobile data." for streaming.
6. **Policy-limited content**: private/age-restricted/region-blocked → sign-in prompts or "Download is not available in your country or region".
7. **Concurrent task cap**: respect max parallel tasks; rest queued PENDING.
8. **Disk space during conversion**: pre-check conversion output size; "Not enough space to convert".
9. **URL edge cases**: redirects, referer-protected CDNs (store `referer`), expiring signed URLs (re-extract via plugin), chunked/no Content-Length (progress indeterminate).
10. **Task URL expiry/403**: map to fail reason `DOWNLOAD_403`; UI "Failed, click to retry" triggers re-extraction if available.
11. **YouTube live**: hide download or show "Live video download is currently not supported."
12. **Vault**: download-to-vault requires password; if origin path unavailable on unlock, restore to backup folder; deleted files in trash 30 days then purge.
13. **WhatsApp statuses**: handle absent WhatsApp folders (no permission/not installed) → "No WhatsApp files take up phone storage"; external storage paths differ by Android version/WhatsApp Business.
14. **Cleaner**: scan interruption/rotation, usage-access missing, protected system apps, uninstall via `ACTION_DELETE` prompts.
15. **WebView**: missing/updating WebView → `NoWebViewAlertView`; oversized pages/back-forward; download links (`blob:`/`data:`) require JS/blob interception (`PARTIALLY VERIFIED` in hybrid code).
16. **Back navigation**: incognito tabs closed first; player task-root back via NavigationManager; vault from home finishes ExploreActivity; dialog wrappers finish on outside touch.
17. **Low memory / largeHeap**: media playback and image grids must recycle; largeHeap is requested.
18. **Locale/theme change mid-session**: activities declare `configChanges` for locale/uiMode; manual recreation/restart prompts where needed.
19. **Notification permission denied**: continue downloads without notifications; show in-app explanation.
20. **Clipboard**: only suggest download for valid URLs; respect Android 10+ clipboard access restrictions (app in foreground).
21. **Time/locale formatting**: relative times "Just now", "Last cleaned: %s", size formatting `%1$.1fMB/S`, `%1$dKB/S`, speed `%1$dB/S`; date patterns `'Last Update' M-d HH:mm`.

---

## 14. Notifications & Background Execution

- **Channels (VERIFIED IDs)**: `A_Channel_Id_Download_Progress`, `B_Channel_Id_Download_Completed`, `Channel_Id_Push`, `Channel_Id_Cleaner`, `Channel_Id_Tools_Bar`; Firebase fallback `fcm_fallback_notification_channel`; GMS availability channel; ad SDK channels.
- **Download FGS notif**: grouped under `group_key_downloading`; ongoing progress summary + per-task progress/completion; action buttons deep-link to task list/open/hide; tapping opens files tab/download list; `TaskReceiver` exported=false handles `phoenix.intent.action.DOWNLOAD_OPEN/DOWNLOAD_LIST/DOWNLOAD_HIDE/DOWNLOAD_LIST_HIDE/DOWNLOAD_OPEN_SELF_UPGRADE_APK`. [VERIFIED]
- **Player notification / media controls**: `PlayerService` FGS mediaPlayback + MediaSession; MediaStyle notification with play/pause/prev/next/seek, lock-screen music toggle (`setting_experiments_music_locker` default true); headset/Bluetooth controls. [PARTIALLY VERIFIED; setup strings "Media Player Notification Bar" `0x7f110499`, "Turn on Snaptube notification so you can check audio play controller at the top notification bar" `0x7f11052d`, "Play music on lockscreen"].
- **Floating window service**: `WindowPlaybackService` starts a small always-on-top player (via overlay window managed by `Oo2`) plus a fallback/optimised RemoteViews notification (layout `0x7f0c04a0`: app icon, "Snaptube" 11sp, `stop_play`, `thumbnail`, `video_title` 14sp, `stop_service` action, notification id 101); close action broadcast `com.snaptube.premium.WINDOW_CLOSE`; handles config changes; if FGS start fails logs `window_startForeground_failed`. [VERIFIED]
- **Toolbar (tools bar)**: `ToolbarService` (specialUse FGS) presents a custom notification bar ("Toolbar", `setting_show_music_tools_bar` default true) with shortcuts to cleaner tools; toggle guarded by `setting_toolsbar_on` + confirmation dialog; `NotificationToolBarReceiver` handles `phoenix.intent.action.CLOSE_TOOLBAR`; `ToolbarSelfUpdateReceiver` refreshes after package replace; `ToolbarSlotDeliverActivity`/`BroadcastDeliverActivity`/`ServiceDeliverActivity` deliver ad/tool slots. [VERIFIED components/strings; visual layout UNKNOWN]
- **Push**: `FcmService` (exported) → `PushEntityParseService` (specialUse) → `push.fcm.FcmPushIntent`/`PushIntent` prefs (`sp_fcm_push_intent`, `sp_fcm_push_intent_record`) → notification or deep link into `ExploreActivity`/browser/promo; push categories from prefs: Recommended content, Snaptube updates, Tool notifications; in-app message centre (`MessageCenter`, strings "New notification", "Remove %1$s", "More than %1$d new notifications", "View status in %s to update"). [PARTIALLY VERIFIED]
- **Cleaner notifications**: channel `Channel_Id_Cleaner`, toggle `setting_setting_channel_cleaner`; `CleanForegroundWatcher`, `CleanReceiver`, `NotificationClickReceiver`, `CleanForegroundWatcher` trigger periodic clean reminders ("Cleaner Notification", "Quick clean to release phone space", "Clean %s junk files"); cleaned via notification click → `CleanActivity` with `clean_from=clean_notification_entrance`. [VERIFIED classes/strings]
- **Online config/self-upgrade jobs**: `SnapTubeOnlineConfigScheduleReceiver` (`CHECK_ONLINE_CONFIG`), `CheckSelfUpgradeReceiver` (`CHECK_SELF_UPGRADE`), WorkManager, `RebirthJobService`; periodic config fetch and version check. [VERIFIED components; schedule intervals UNKNOWN]
- **Clipboard**: `ClipMonitorService` (specialUse) monitors clipboard for URLs and shows "Download from the link you copied?" with "Open now"/dismiss; `ClipMonitorDownloadActivity`. [VERIFIED components/strings]
- **Alarm**: `AlarmService` (specialUse) for scheduled internal tasks. [VERIFIED component; role PARTIALLY VERIFIED]
- **Firebase/SensorsData**: analytics sessions, campaign attribution (`utm_source`), install referrer (`BIND_GET_INSTALL_REFERRER_SERVICE`), push topics. [VERIFIED permissions/sdks]

---

## 15. Data & Storage Layer

### 15.1 Databases

| Store | Engine / version | Tables / notes | Evidence |
|---|---|---|---|
| `snaptube.db` | `SQLiteOpenHelper` `TO1`, version 21 | `taskinfo` (download tasks; see §11.3); exposed via `SnaptubeContentProvider`; migration framework `SR`/`TR` | VERIFIED |
| App generic Room DB (`AppGenericDatabase`) | Room, version 5 | `history` (`id` TEXT PK, `title`, `fileSize` INTEGER, `mediaType` INTEGER, `downloadTime` INTEGER, `downloadUrl`, `path`, `referrer`, `format`, `cover`, `extra`), `user_sync` (`history_id`, `user_id`, `sync_time`, PK(history_id,user_id)), `offline_video` (`video_id` PK, `cache_time`, `video_info` BLOB, `url`, `consume`, `dispatch`, `state`), `BannerExposureRecord` (`id` AUTOINCREMENT PK, `banner_id`, `expose_time`); migrations `0x7f100001`-side helpers `C2893Vd`, `C2971Wd`, `C3049Xd`, `C3127Yd`, `C3205Zd`; DAOs via `InterfaceC4990hn` | VERIFIED |
| `ad_guardian.db` | SQLite | ad guardian anti-fraud tracking; deletion/recreation logic observed in `GuardianManager` | VERIFIED name |
| `ad_resource.db` | Room (`AdResourceDatabase`) | preloaded ad resources | VERIFIED |
| `snaptube_hybrid`/hybrid DB, sensors/analytics DBs, WorkManager DB, Intercom/Zendesk DBs | SDK | third-party | VERIFIED names partially |

### 15.2 SharedPreferences files (VERIFIED names)

`com.snaptube.premium` (default app prefs), `pref.switches`, `pref.game_guide_manager`, `pref.ad.preferrer`, `pref.content_config`, `pref.ad_notification_manager`, `pref.activate_app`, `com.snaptube.licensing`, `user_youtube_account.pref`, `user_info.pref`, `opendevice`, `d_permit`, `pp_opendevice`, `aegis`, `zendesk.record`, `ytb_api_config`, `sp_tab_page`, `sp_fcm_push_intent`, `sp_fcm_push_intent_record`, `slog_record`, `search_http_profile`, `safe_box_content_sp`, `pref_id_*`, `hybrid_configuration`, `filtered_card_hash_code`, `cookieStore`, `consent_confirm_sp`, `com.snaptube.ads.tracking.SnaptubeTrackingManager`, `com.snaptube.premium.sensor`, `pref.sites_replace_rules`, `com.snaptube.premium.leakcanary`? (not observed). Config helper `com.snaptube.premium.configs.a`: static SharedPreferences `b`, `c`; keys include `key_bucket_id`, `key.has_fetched_plugin_info_successfully_vc` (version check `== 77069310`), `key.is_download_aia_chain_completion_enabled` (default true).

Key preference keys:
- Download: `setting_download_path`, `setting_max_download_task`, `setting_speed_limit`, `setting_enable_download_via_mobile_data` (true), `setting_enable_wifi_only`, `download_threads_per_task`, `wifi_download_thread`, `data_download_thread`.
- Notifications: `setting_setting_channel_download`, `setting_setting_channel_download_complete`, `setting_setting_channel_push`, `setting_setting_channel_upgrade`, `setting_setting_channel_cleaner`, `setting_show_music_tools_bar` (true), `setting_toolsbar_on`.
- Playback: `setting_enable_window_play` (false), `setting_experiments_music_locker` (true), `setting_wifi_autoplay` (false), restricted mode toggle.
- Theme: `setting_night_mode`, `setting_home_decoration`.
- Misc: `KEY_LAUNCH_COUNT`, `key_skip_start_download_ad`, `vault_from`, `clean_from`.

### 15.3 Filesystem conventions (VERIFIED/PARTIAL)

- Download destination default: user-selected folder via SAF picker (`ChooseDownloadPathActivity`/`SwitchStorageActivity`), with Internal Storage vs SD card options; the app previously used `Environment.getExternalStorageDirectory()`-relative paths (`/snaptube/.config/.availability` observed in `o/C6271nc0`), and `getExternalFilesDir(...)` (e.g. `DIRECTORY_MUSIC`) in `o/C6053md`/`o/C1344Bg0`.
- Scoped-storage warning indicates writes to app-private external dirs on Android 11+ are lost on uninstall; user is informed when picking such folder.
- `GenericFileProvider` exposes files/external-files/root paths for sharing via `content://com.snaptube.premium.fileprovider/...`.
- Language pack `lang.pack` stored/extracted under app files; site list `full_sites.json` in assets; sites-page online at `https://www.snaptube.in/_sites-page/index.html`.
- App data/cache: SQLite DBs under `databases/`, SharedPreferences in `shared_prefs/`, MMKV under app files (default MMKV dir; `INFERRED`).
- Thumbnails/covers via Glide disk/memory cache; download thumbnails displayed from `thumbnailUrl` and local media.

### 15.4 Backup & migration

- `allowBackup=false`: no ADB/cloud backup; user data survives only locally (and `preserveLegacyExternalStorage=true` preserves legacy paths on upgrade). DB downgrade recreates `taskinfo`. No cross-device sync except optional YouTube account library sync (`user_sync` table). [VERIFIED]

---

## 16. Network Architecture & Endpoints

### 16.1 Endpoints observed in own code/assets (VERIFIED literals)

| Endpoint | Purpose (inferred from name/code) |
|---|---|
| `https://api.thejeu.com` | Primary app API / online config service |
| `https://dl-master.snaptube.app` | Download/update master host |
| `https://www.snaptube.in`, `https://www.snaptube.in/_sites-page/index.html` | Sites page / web content (`configs.a.h`) |
| `https://static.snaptube.in` | Static resources |
| `https://snaptubeapp.com`, `https://www.snaptubeapp.com` | Deep-link landing / official site |
| `https://api-event.falconnet.app` | Event/analytics ingest |
| `https://img-click.thejeu.com` | Image/CDN host (default speed-dial icon, banners) |
| `http://staging.api.snaptube.app`, `http://staging.api.thejeu.com` | Staging endpoints (cleartext) |
| `https://www.youtube.com`, `https://m.youtube.com`, `https://music.youtube.com` | YouTube web/InnerTube |
| `https://charts.youtube.com/youtubei/v1/browse?alt=json` | YouTube charts InnerTube browse |
| InnerTube `Endpoints`, `UserAgents` (DESKTOP/iPhone/MAC UA), `ClientSettings` | YouTube API client configuration |
| `share.getsnap.link`, `getsnap.link` | Share/deep-link domains |
| `https://www.thedylink.com` | Deep-link domain |

Third-party SDK endpoints (Firebase, Facebook Graph, Google ads, Pangle/ByteDance, Huawei PPS, InMobi, Vungle, MBridge, SensorsData, Intercom, Zendesk, Huawei privacy links `privacy.consumer.huawei.com`) are embedded in SDK code. Embedded vendor IDs/keys (e.g., Facebook app id strings, Huawei ad agreement constants) were observed in resources; they are **not** reproduced here as requirements and must not be reused.

### 16.2 Protocol/behaviour observations

- Plain HTTP allowed globally (`usesCleartextTraffic=true`; base-config `cleartextTrafficPermitted=true`; no certificate pinning in release config) — **security finding**.
- YouTube InnerTube requests constructed with client settings/user agents; playback resolution via extractor plugins; YouTube web login handled in WebView with cookie capture (`user_youtube_account.pref`, `YouTubeCookieJar`, `YTWebViewSignInPluginImpl`). [PARTIALLY VERIFIED]
- Site list from `assets/full_sites.json` (48 entries: title, url, largeIconUrl, smallIconUrl) plus remote `sites-page` and content config (`pref.content_config`, `pref.sites_replace_rules`) driving home tabs, homepage decoration, banners, speed-dial title/icon, online config and self-upgrade. [VERIFIED assets/config keys; schemas UNKNOWN]
- HTTP engine for downloads supports Range requests, Referer/custom headers, redirects, content-length, timeouts; 200ms progress polling to update notifications/DB. [PARTIALLY VERIFIED]
- Error codes: task fail reasons include HTTP 403/491/492/498/501 and conversion failures. [VERIFIED enum]
- User-Agent / Referer spoofing for extraction is implied by `UserAgents` and `referer` columns (`PARTIALLY VERIFIED`).

### 16.3 Privacy/consent and Ad-ID endpoints

- Ad-ID/OAID settings screen explains personalised ads, reset Ad-ID, opt-out of Ad-ID collection; links to "Statement About Ads and Privacy", "Statement About Ad-IDs and Privacy", Huawei Petal Ads platform statement, "federated learning technology" notice. [VERIFIED strings]
- Consent storage prefs (`consent_confirm_sp`, `pref.ad.preferrer`) and "Do not ask again"/"Remember preferences" strings. [VERIFIED]
- `pref_id_*` prefs, `opendevice`/`pp_opendevice` (Huawei Open Device/OAID), `aegis` (device risk/fingerprinting helper) — device identifiers used; specifics `PARTIALLY VERIFIED`.

---

## 17. Security, Privacy & Compliance Analysis

### 17.1 Findings (static)

| # | Finding | Severity (for rebuild) | Evidence |
|---|---|---|---|
| S1 | Cleartext HTTP globally permitted; release network config trusts only system CAs and allows cleartext to all hosts; staging HTTP endpoints exist in code | High | `usesCleartextTraffic=true`, `network_security_config_release.xml`, staging URLs |
| S2 | Legacy 1024-bit RSA signing certificate (SHA1withRSA) | High | keytool output |
| S3 | Exported components without permission: `SnaptubeExportedProvider`, `UDIDProvider`, `PPSECProvider`, `DeepLinkActivity`/`LinkHandleActivity`, `SpeedDialActivity`, `LandingActivity`, `CreditsActivity`, `ActionSendDispatchActivity`, `LockFromSendActivity`, `SingleVaultActivity`, `ImagePreviewActivity`, `LocalMediaPreviewActivity`, `OuterScanActivity`, `CleanDetailActivity`, `PhotoCleanDetailActivity`, receivers (`MediaMountReceiver`, `MediaScannerReceiver`, `AppFirstStartReceiver`, `NotificationTimeoutReceiver`, `InstallResultReceiver`, `StaticAppInstalledReceiver`, `ReceiverDelegate`, `CarrierReceiver`), services (`FcmService`, `AdRedirectService`) | High/Medium | manifest |
| S4 | FileProvider declares `root-path .` in addition to files/external-files paths, widening sharable URI surface | Medium | provider paths XML `0x7f150002` |
| S5 | `allowBackup=false` is good, but sensitive media in Vault and download history rely on app-private storage; encryption at rest not verified | Medium | manifest; `UNKNOWN` crypto |
| S6 | Broad package visibility (`QUERY_ALL_PACKAGES`, 26 package queries) and device-identifier usage (UDIDProvider, OAID, Ad-ID) — privacy-sensitive; Play policy requires declarations | Medium | manifest |
| S7 | Ad SDKs and analytics (Pangle, Huawei Ads, Meta, InMobi, Vungle, MBridge, SensorsData, Facebook, Firebase, Crashlytics) collect device/usage data; consent screens exist but runtime consent gating not verified | Medium | libs/strings |
| S8 | Process-keeper components (`:keeper`, `StubService`, `KeeperService`, `RebirthJobService`) and `persistent=true` attempt to resist process death | Low/Medium (policy risk) | manifest |
| S9 | Obfuscated debug/activation key literal in `configs.a` and `PhoenixApplication` ("back#door…"); debug-mode guard message | Info | strings |
| S10 | WebView JS enabled with JS interface `_VideoEnabledWebView`; hybrid bridge (`AccountHandler`); must be origin-restricted in any rebuild | Medium | `VideoEnabledWebView`, hybrid classes |
| S11 | `usesCleartextTraffic` + external HTTP links loaded in WebView (MITM risk) | High | as S1 |
| S12 | Exported `FcmService` / `AdRedirectService` with no permission could be invoked by other apps | Medium | manifest |
| S13 | Download path can be arbitrary external storage; files may be world-readable depending on folder | Low | settings/SAF |
| S14 | No certificate pinning observed | Medium | network config |

### 17.2 Security requirements for a rebuild (recommended, not present in original)

- HTTPS-only network config; cleartext only for explicit debug builds.
- Modern signing key; Play App Signing; no embedded secrets in resources; secrets server-side.
- Exported components: default `exported=false`; exported entry points validate input, use explicit permissions and parameterised queries; FileProvider scoped to required directories only.
- Vault: encrypt files at rest with AES-GCM using a key derived from the user password (PBKDF2/Argon2) and hardware-backed keystore; auto-lock; no plaintext thumbnails; secure deletion from trash after 30 days; rate-limit password attempts.
- WebView: disable file access (`setAllowFileAccess(false)`), restrict JS bridge to first-party origins, validate deep links, use `https` only, enable Safe Browsing; do not enable mixed content.
- Consent: gate ad/analytics SDK init on consent; expose Ad-ID reset/opt-out; honour "Do not track"/limit ad tracking.
- Permissions: use MediaStore/SAF where possible instead of `MANAGE_EXTERNAL_STORAGE`; request contextually; rationale screens.
- Content compliance: respect platform terms and copyright; use official APIs where available; do not bundle or reproduce third-party bypass logic; implement DMCA/takedown and content policy hooks.
- Do not include `QUERY_ALL_PACKAGES` unless required for declared core functionality; otherwise use `<queries>` for specific packages.
- Avoid process keepers and `persistent=true`.

### 17.3 Data safety (for store disclosure in a rebuild)

Likely collected categories (based on SDKs/permissions): device or other IDs (Ad-ID/OAID/UDID), app usage/analytics, crash logs, diagnostics, approximate network state, installed app list (for App Manager/cleaner), files/media selected for download/vault (stored locally), purchase info? (none observed), location (only via ad SDK templates; app declares no location permission). Sharing with third-party ad/analytics SDKs. Original app's actual Data Safety form is not in the APK (`UNKNOWN`).

---

## 18. Performance & Reliability

### 18.1 Observed design choices with performance impact

- `largeHeap=true`, `persistent=true` (legacy), heavy `Application.onCreate` with many SDK initialisations and `Handler` work. [VERIFIED]
- Download progress polling every 200 ms while active; DB updates via ContentProvider notifyChange → observers; foreground service keeps process alive. [VERIFIED]
- Segmented downloads (default 4 threads, up to 10) with Wi-Fi/cellular differentiation; speed limit option. [VERIFIED]
- Home feed with images/Lottie; Glide caching; offscreenPageLimit 3 for main tabs keeps all three tab graphs alive. [VERIFIED]
- ExoPlayer2-based playback with separate FGS, PIP and overlay window; MediaSession for external controls. [VERIFIED]
- Image hash native library for duplicate detection; cleaner scans run in background/repository with Flow updates (`SnapTubeCleanHomeDataRepository`, scanning state). [PARTIALLY VERIFIED]
- WebView per tab with custom crash guard (`NoCrashWebView`), Cronet provider for networking. [PARTIALLY VERIFIED]
- Native libs for ARM only (17 arm64, 19 v7a); v7a includes hook libs not present in arm64 list. [VERIFIED]

### 18.2 Performance requirements for rebuild

- Keep cold start < 2 s on mid-range devices: lazy-init analytics/ads SDKs, use App Startup, baseline profiles, no blocking I/O in `Application.onCreate`.
- Download throughput: honour concurrency cap, use OkHttp connection pooling, backoff on retry, avoid polling faster than 500 ms–1 s (replace 200 ms poll with Flow/callbacks), batch DB writes, use WorkManager for resumable jobs with foreground info.
- Media: ExoPlayer with caching, preload next item, release players on background, limit decoded bitmap sizes, thumbnails via Glide.
- Memory: large media lists with Paging/RecyclerView pooling; avoid keeping all WebViews alive (max tab cap).
- Battery: FGS only while active, exact alarm avoidance, WorkManager for periodic checks, respect Doze (no `setExactAndAllowWhileIdle` unless needed).
- Network: gzip, HTTP/2, image resizing CDN params, cache online config with ETag/TTL, offline-first for lists.
- ANR/crash: strict mode in debug, no DB on main thread, global uncaught-exception logging (Crashlytics or equivalent), WebView render-process crash recovery (`onRenderProcessGone`).

---

## 19. Android Compatibility Matrix

| Area | Android 5–6 (API 21–23) | Android 7–9 (API 24–28) | Android 10 (29) | Android 11–12 (30–32) | Android 13–15 (33–35) | Android 16 (36) |
|---|---|---|---|---|---|---|
| Storage | Runtime `READ/WRITE_EXTERNAL_STORAGE`; legacy paths | Same; FileProvider required for sharing (`content://`) | Scoped storage default off? `requestLegacyExternalStorage=true` honoured | `MANAGE_EXTERNAL_STORAGE` needed for broad file access; legacy flags ignored on 30+ unless preserve; SAF for folders | Same + granular media permissions (original declares only legacy + MANAGE) | Same; targetSdk 36 requires review of edge-to-edge/insets |
| Notifications | Notification channels N/A | Channels required (API 26+) | Channels | Channels | Runtime `POST_NOTIFICATIONS` permission | Same |
| FGS | startForeground simple | Same | `FOREGROUND_SERVICE` + types declared (types enforced 29+/34+) | `FOREGROUND_SERVICE_*` required | `dataSync` has time limits (6h/24h) → use `mediaPlayback`/`specialUse` or WorkManager; `specialUse` needs property declaration in manifest (verify) | Same |
| PIP | API 24+ (Nougat) only | Supported with `supportsPictureInPicture` | Same | Same; `setAutoEnterEnabled` 31+ | Same | Same |
| Overlay | `SYSTEM_ALERT_WINDOW` via `ACTION_MANAGE_OVERLAY_PERMISSION` | Same | Same | Same | Same | Same |
| Package visibility | `QUERY_ALL_PACKAGES` not needed | Same | Same | `<queries>` or `QUERY_ALL_PACKAGES` required | Same | Same |
| Install APK | `ACTION_VIEW`/`ACTION_INSTALL_PACKAGE` | `REQUEST_INSTALL_PACKAGES` + per-app unknown-sources | Same | Same | Same | Same |
| Exact background | AlarmManager | Doze restrictions | Same | Same | Same | Same |
| Splash | Legacy theme | Legacy theme | Legacy theme | Splash screen API via theme (v31 styles observed) | Same | Edge-to-edge enforced at target 35+ (insets handling required) |
| 16 KB page size | N/A | N/A | N/A | N/A | Android 15+ devices may require 16 KB-aligned native libs | Target 36 + 16 KB compatibility for any new native code |
| ABI | arm64-v8a, armeabi-v7a only (no x86) | Same | Same | Same | Same | Same |

Compatibility observations:
- `targetSdk 36`, `minSdk 21`: a rebuild targeting 36 must handle edge-to-edge insets, predictive back (opt-out/opt-in), FGS types, notification permission, granular media permissions, and 16 KB page alignment for native libs. [VERIFIED SDK values; requirements INFERRED from platform rules]
- On Android 11+ (API 30+), `WRITE_EXTERNAL_STORAGE` is ineffective; the app relies on `MANAGE_EXTERNAL_STORAGE` and SAF for downloads. A rebuild should prefer MediaStore/SAF.
- On Android 14+ (API 34+), `dataSync` FGS is limited to 6 hours per 24h in background; long downloads should use `mediaPlayback`? (not appropriate) — use user-initiated data transfer job (`JobInfo.Builder.setUserInitiated(true)` / `setRequiredNetwork`) or WorkManager expedited; declare `FOREGROUND_SERVICE_DATA_SYNC` and handle timeout callback. [Platform rule]
- `WindowPlaybackService` `specialUse` FGS on API 34+ requires a manifest `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" ...>` declaration; presence in original manifest not verified (`UNKNOWN`); a rebuild must declare it for store review.

---

## 20. Missing Information & Additional Verification Plan

### 20.1 Not determinable statically (`UNKNOWN`)

1. Rendered UI screenshots, exact pixel metrics after font scaling, dark-theme colors, status/nav bar appearance on each OEM, animation durations (except MotionScene 600 ms), Lottie files' content.
2. Live server contracts: online config schema, home feed APIs, search API, self-upgrade manifest, push payload schema, ad mediation/waterfall config, site extractor plugin JS/protocol and updates.
3. Exact YouTube InnerTube request/response handling and plugin extraction logic (obfuscated classes/plugin package).
4. Whether Vault encrypts files or only relocates them; password hashing/storage method; auto-lock policy; wrong-password throttling.
5. Exact database schemas for media DB (`Ke2`), browser history/bookmarks storage (possibly SharedPreferences or another DB), cleaner history, ad DBs beyond names.
6. Exact WhatsApp status source directories per Android version and WhatsApp variant (WhatsApp Business, GBWhatsApp etc. if supported).
7. Channel importance settings, notification grouping details, exact RemoteViews layout of toolbar service.
8. Actual permission dialog sequencing and behaviour when permanently denied, on OEM skins.
9. Deep-link/App Links verification (assetlinks.json hosting) and `autoVerify` status.
10. Ad SDK initialization/consent flow, presence of CCPA/GDPR/UMP consent forms, mediation test menu reachability.
11. Behaviour of `SnaptubeExportedProvider`, `UDIDProvider`, `AdRedirectService`, `SnaptubeExportedProvider` and `ipc` providers (callers/protocol).
12. Performance metrics (cold start, memory, download throughput, battery) and crash statistics.
13. Exact share-to-app handling for each social app (Facebook/TikTok/Instagram/YouTube deep link variants) and file-sharing targets.
14. Whether the app uses DownloadManager system service vs its own engine for certain task types (task column `current_download_id` suggests optional use).
15. Encryption of network traffic beyond TLS defaults; certificate pinning absence is verified only for the declared network-security-config.

### 20.2 Verification plan (mapped to `TESTING_CHECKLIST.md`)

- Execute all checklist tests on physical devices (API 21/23/26/29/30/31/33/34/35/36 if possible) with network capture (mitmproxy) on a test build, logcat, and UI Automator/manual capture; record screenshots for each screen in §9.
- Diff observed server calls against §16 endpoint list; document schemas.
- Confirm Vault at-rest behaviour via adb root/backup extraction on a test device.
- Verify notification channels, FGS types, and background limits via `dumpsys notification`, `dumpsys activity services`.
- Fuzz deep links, exported components, and FileProvider URIs for access control.
- Validate accessibility (TalkBack labels, font scale 200%, RTL in Arabic/Bengali locale).
- Measure performance baselines and large-file downloads (4K/1GB, HLS, playlist of 50 items).

---

## 21. Rebuild Guidance (Google AI Studio / clean-room)

### 21.1 Recommended architecture

- **UI**: Kotlin + Jetpack Compose (or Views if matching legacy XML style) with Material 3; bottom navigation with 3 destinations (Download, Files, Tools); nested navigation graphs mirroring §7.2; dynamic home tabs driven by remote config with safe defaults.
- **Layers**: `ui` → `domain` (use cases) → `data` (repositories: DownloadRepository, MediaRepository, SearchRepository, VaultRepository, CleanerRepository, SettingsRepository) → local (Room DBs: tasks, download_history, browser_history, bookmarks, vault_index, offline_cache) + remote (Retrofit/OkHttp + Kotlinx Serialization; WebView for web content).
- **Download engine**: WorkManager + Foreground Service (dataSync/mediaPlayback per use case) + OkHttp with Range resume, per-task segment worker pool, HLS via ExoPlayer `DownloadManager`/`DownloadService` (media3) or custom M3U8 parser; Media3 Transformer for MP3/M4A conversion (replaces bundled Ffmpeg); unique work per task; Room as single source of truth with Flow.
- **Player**: Media3 ExoPlayer + MediaSessionService; PiP via `PictureInPictureParams`; overlay mini-player via `SYSTEM_ALERT_WINDOW` only when granted; mini-player bar via shared player state.
- **Browser**: AndroidX WebKit/WebView (or Custom Tabs for external links) with tabs + incognito (separate WebView data directory suffix/ CookieManager isolation); safe browsing; JS bridge restricted to first-party origins; network request interception only on owned/authorised flows.
- **Content**: use licensed/official content APIs and embeddable players; do not implement bypass of DRM or platform terms; site catalogue from remote config with curated, legal sources.
- **Vault**: EncryptedFile/AES-GCM per file with key in Android Keystore wrapped by user passcode; biometric optional; media excluded from MediaStore via `.nomedia` in app-private storage; recycle bin with 30-day purge Worker; security email is a rebuild-specific account recovery flow (requires backend or avoid claiming it).
- **Cleaner**: use `StorageStatsManager`/`PackageManager` for app sizes (with usage-access for rarely used apps), MediaStore for media/duplicates (perceptual hash via pHash), `UsageStatsManager` only with permission, SAF for junk/large files; no `KILL_BACKGROUND_PROCESSES` dependence; show transparent what will be deleted and require confirmation.
- **WhatsApp saver**: use MediaStore/SAF to read status folders when accessible, or guide user via directory picker; respect scoped storage; request granular media permission on 33+.
- **Notifications**: channels per §14; POST_NOTIFICATIONS request with rationale; FGS notification actions via PendingIntent (immutable); group summary; respect user toggles.
- **Settings**: DataStore/SharedPreferences with typed keys mirroring §15.2; theme (system/light/dark) via AppCompatDelegate or Compose dynamic; locale via AppCompat per-app language (API 33+) or restart prompt; homepage decoration toggle.
- **Self-upgrade**: in-app update via Play Core In-App Updates (preferred) or signed update APK over HTTPS with signature verification; never trust unsigned downloads; no silent install.
- **Deep links**: Android App Links with `autoVerify` + Digital Asset Links; validate all extras; handle `VIEW`, `SEND`, custom scheme with allow-lists.
- **Privacy**: consent gate before ads/analytics; UMP/TCF if ads; data-safety aligned; Ad-ID reset via `AdvertisingIdClient`; no device fingerprinting beyond what is required.

### 21.2 Do-not-copy list

- Snaptube name/logo/icons/drawables/Lottie/audio/branding; obfuscated code or decompiled sources; third-party SDK keys/app IDs/agreement constants; private endpoints (`api.thejeu.com`, `dl-master.snaptube.app`, `falconnet.app`, etc.) and `lang.pack`/`full_sites.json` content; plugin extraction logic and site-specific bypass code; certificate/package identity.

### 21.3 Minimum viable rebuild scope (P0 → P2)

- **P0**: Shell (3 tabs), Download tab with search + curated video sites + playback, download engine (direct + HLS, pause/resume, notifications, file tab, settings path/concurrency/mobile data), basic cleaner? (optional), settings, permissions/error handling.
- **P1**: Vault (password + encryption + trash), WhatsApp status saver, cleaner home + junk/WhatsApp cache/large files/photo duplicates, app manager/boost, bookmarks/speed dial/history/incognito, background audio + PiP + floating window, theme/locale, notification settings.
- **P2**: Playlist/batch, YouTube account features (only via official APIs), ads/consent, self-upgrade, push, analytics, feedback, cross-promotions (drop unless business requires), toolbar service, clipboard monitor.

---

## 22. Traceability Matrix (Feature → Spec → Tests)

| Feature | Master spec | Functional spec | Test group |
|---|---|---|---|
| App launch, first-run language, permissions | §4, §5, §6 | F1, F20 | T-01xx, T-15xx |
| Shell & 3 bottom tabs, deep-link tab routing | §7.1, §6.5 | F2, F19 | T-02xx, T-14xx |
| Download tab home, feed, pull-to-refresh, FAB batch | §9 S-02, S-03 | F3 | T-03xx |
| Search (online/hot/recent/local/voice) | §9 S-03 | F4 | T-03xx, T-06xx |
| Browser tabs, incognito, menu, WebView safety | §10 | F5 | T-04xx |
| Video sites / speed dial / bookmarks / history | §9 S-11, S-12, S-13 | F6 | T-05xx |
| Video playback, options, gestures, PIP, floating, background | §9 S-04 | F7, F8 | T-07xx, T-08xx |
| Format/quality selection, download confirmation | §9 S-05, §11.6 | F9 | T-09xx |
| Download queue lifecycle, pause/resume, retry, storage policy | §11 | F10 | T-10xx, T-11xx |
| Notifications, toolbar, FGS, push, clipboard, cleaner notifications | §14 | F11 | T-12xx |
| File manager, music bar, local preview, filters, sort | §12, §9 S-06/S-07 | F12 | T-06xx |
| Vault lock/unlock, password, security email, trash | §9 S-14 | F13 | T-13xx |
| WhatsApp Status Saver | §9 S-15/S-16 | F14 | T-14xx |
| Cleaner, boost, app manager, photo clean | §9 S-17 | F15 | T-15xx |
| Tools tab & settings | §9 S-08, S-09, S-18 | F16 | T-16xx |
| YouTube account | §9 S-18 | F17 | T-17xx |
| Online config, self-upgrade, ads/privacy, push | §14, §16, §17 | F18 | T-18xx |
| Errors/edge cases | §13 | F20 | T-19xx |
| Security/privacy | §17 | F20 | T-20xx |
| Performance/compat/accessibility | §18, §19 | all | T-21xx, T-22xx |

---

## 23. Analysis Baseline & Limitations (final)

- APK verified present, readable, and unchanged: size 32,192,970 bytes, SHA-256 `00036bca…e29610`, mtime 2026-12-25 12:25.
- Static artefacts used: full Apktool decode (manifest, resources, assets, smali for 5 dex), JADX partial full decompilation (22k+ Java files) plus targeted single-class decompilation of 25+ core classes (`ExploreActivity`, `HomePageFragment`, `PhoenixApplication`, `WebTabsActivity`, `VideoWebViewActivity`, `VideoPlaybackActivity`, `VideoPlaybackFragment`, `BaseVideoPlaybackActivity`, `DownloadService`, `CleanActivity`, `SpeedDialActivity`, `SpeedDialFragment`, `BottomTabConfig`, `SearchTabNavigationFragment`, `FilesTabNavigationFragment`, `SettingTabNavigationFragment`, `SearchHomeFragment`, `SettingsHomeFragment`, `FilesFragment`, `MoreFragment`, `DownloadDialogWrapperActivity`, `WhatsAppStatusFragment`, `WindowPlaybackService`, `VaultActivity`, `BaseVideoPlaybackActivity`).
- Not completed: full JADX decompilation reached 63% (11,500/18,229 classes) when the analysis was concluded; classes outside decompiled set were inspected via smali/resources where needed.
- No runtime execution, no device, no screenshots, no network traffic, no server access. All runtime claims are `INFERRED`/`UNKNOWN` as marked and covered by `TESTING_CHECKLIST.md` (all tests `NOT TESTED`).
- This blueprint is sufficient to implement an equivalent product for the documented behaviours, but must be validated through the testing checklist before claiming parity.

*End of MASTER_SPEC.md*
