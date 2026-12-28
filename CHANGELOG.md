# Changelog

All notable changes to the **BipSave** personal build (Track B) are documented in this file.
Versioning follows `MAJOR.MINOR.PATCH` with strictly increasing `versionCode` (see `AI_STUDIO_BUILD_GUIDE.md` §0.5 and Appendix P §P.2).

## [1.3.0] - 2026-12-26 (versionCode 11) — Personal build (Track B) — Status Saver

**Phase:** Optional Phase 10 — WhatsApp Status Saver (P1, privacy & scoped-storage aware)  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL, permanently ad-free)  
**Artifact target:** `BipSave-v1.3.0-personal-debug.apk` (universal, debug-signed; not release-key signed)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- **Status Saver (`StatusPolicy`, `StatusImportValidator`, `StatusSaverRepository`, `StatusSaverViewModel`, `StatusSaverScreen`, `ROUTE_STATUS_SAVER`):** Permission-honest, scoped-storage-compliant media saver reusing existing `READ_MEDIA_IMAGES` (API 33+) and `READ_EXTERNAL_STORAGE` (`android:maxSdkVersion="32"`). Zero new permissions added (`READ_MEDIA_VIDEO` intentionally omitted; users access both images and videos on API 33+ via persisted SAF `ACTION_OPEN_DOCUMENT_TREE` or `ACTION_SEND` Share/Import).
- **Direct Save & Duplicate Policy:** Zero ad gate (`T-1407` `NOT APPLICABLE`). Copies bytes safely on API 29+ via `MediaStore` (`RELATIVE_PATH` `Pictures/BipSave/` or `Movies/BipSave/`, `IS_PENDING` 1→0, pending row deleted on failure); on API 26–28 saves to app-specific external Pictures/Movies folder without `WRITE_EXTERNAL_STORAGE`. Sanitizes Unicode/emoji/traversal filenames, enforces MIME/extension allowlist (rejects SVG), blocks zero-byte/unreadable sources and concurrent double-taps, supports cancellable Save All with per-item summary, and never modifies originals.
- **Share/Import (`ACTION_SEND` on existing `MainActivity`):** Validates `content://` scheme, rejects self-FileProvider URIs, enforces image/video MIME allowlist; zero new exported components.
- **Full-screen Viewer (`StatusViewerOverlay`) & Help (`StatusHelpScreen`, `ROUTE_STATUS_HELP`):** Swipeable image/video pager preserving grid scroll position, pinch-to-zoom image preview, local ExoPlayer pausing the main app player first and releasing on swipe/background/exit, lifecycle-scoped `ContentObserver` (`ON_START..ON_STOP`) with `"%d status updated"` banner, localized How-to guide, and narrow `<queries>` (`com.whatsapp`, `com.whatsapp.w4b`) for `"Open WhatsApp"`.
- **Tools Hub & DataStore:** Promoted `Status Saver` to functional `tools_open_status_saver_card` and removed the empty debug `Coming later` section. Added `statusSafTreeUri`/`statusSafTreeLabel` in DataStore (Room stays at **v4**, zero schema change). Updated EN/BN strings and `info_privacy_note`.
- **Automated tests:** Added `StatusSaverUnitTest` and `BipSavePhase10RobolectricTest`; updated `BipSaveRoutesTest` (`1.3.0` / `11` + `<queries>` / `ACTION_SEND` invariants) and `BipSavePhase6RobolectricTest`.

### Verification Status
- Acceptance checklist tests (`T-1401`–`T-1416`): `T-1407` is `NOT APPLICABLE`; remaining rows stay `NOT TESTED` on physical device (see Phase 10 report; `TESTING_CHECKLIST.md` untouched).

---

## [1.2.0] - 2026-12-26 (versionCode 10) — Personal build (Track B) — Cleaner & Photo Clean

**Phase:** Optional Phase 9 — Cleaner, App Manager & Photo Clean (platform-honest subset)  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL, permanently ad-free)  
**Artifact target:** `BipSave-v1.2.0-personal-debug.apk` (universal, debug-signed; not release-key signed)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- **Cleaner (`CleanerRepository`, `CleanerScreen`, `ROUTE_CLEANER`):** Scans strictly BipSave's own internal cache (`cacheDir`), external cache (`externalCacheDir`), stale unreferenced `.part` files (strictly protecting all `.part` files referenced by `PENDING`/`PAUSED`/`RUNNING` download tasks and never touching `files/vault/`), and an optional user-selected SAF tree (`ACTION_OPEN_DOCUMENT_TREE`). Explicit confirmation dialog listing categories & real sizes; honest measured freed bytes; per-item error/revoked-SAF resilience; `lastCleanedAtMillis` and `lastCleanedFreedBytes` persisted in DataStore (Room stays at **v4**, zero schema change).
- **Photo Clean (`PhotoCleanRepository`, `PhotoCleanScreen`, `ROUTE_PHOTO_CLEAN`):** Contextual runtime permission rationale requesting ONLY `READ_MEDIA_IMAGES` (API 33+) and `READ_EXTERNAL_STORAGE` (`android:maxSdkVersion="32"`) strictly when the user taps Grant & Scan — plus zero-permission Android Photo Picker fallback (`PickMultipleVisualMedia(ImageOnly)`). Uses size pre-grouping + bounded-memory streaming SHA-256 (64 KiB buffer) for exact duplicates, screenshot detection, large-photo (`>= 5 MB`) detection, pagination (20/page), in-memory compact thumbnails, a duplicate guard preventing deletion of every copy in any group, and `MediaStore.createDeleteRequest` on API 30+ (system confirmation) / `ContentResolver.delete` on API 26–29.
- **App Storage (`AppStorageInspector`, `AppStorageScreen`, `ROUTE_APP_STORAGE`):** Platform-honest overview measuring only BipSave's own real storage breakdown (internal cache, external cache, downloads, aggregate encrypted Vault byte size with zero filenames/titles, and Room database) plus links to Android App Info (`ACTION_APPLICATION_DETAILS_SETTINGS`) and device Storage settings (`ACTION_INTERNAL_STORAGE_SETTINGS`).
- **Tools Hub & localization:** Functional cards (`tools_open_cleaner_card`, `tools_open_photo_clean_card`, `tools_open_app_storage_card`) with honest labels; `Status Saver` remains a disabled debug-only card. Added complete English (`values`) and Bengali (`values-bn`) strings and updated `info_privacy_note` accurately.
- **Automated tests:** `CleanerAndPhotoCleanUnitTest` and `BipSavePhase9RobolectricTest`; updated `BipSaveRoutesTest` (`1.2.0` / `10`), `Phase12CAdFreeAuditTest`, and `BipSavePhase6RobolectricTest`.

### Deliberately Omitted (Platform Honesty & Policy Compliance)
- No "Phone Boost" / RAM cleaner, no killing background processes, no clearing other apps' private cache/data, no WhatsApp-specific cache cleaner, no fake junk sizes or prefilled GBs.
- No all-apps list (`QUERY_ALL_PACKAGES` omitted), no `PACKAGE_USAGE_STATS`, no `MANAGE_EXTERNAL_STORAGE`, no `WRITE_EXTERNAL_STORAGE`, no `READ_MEDIA_VIDEO`, no `READ_MEDIA_VISUAL_USER_SELECTED`, and no WorkManager (`RECEIVE_BOOT_COMPLETED` avoided).

### Verification Status
- Acceptance checklist tests (`T-1501`–`T-1520`): `NOT TESTED` on physical device (or `NOT APPLICABLE` for platform-restricted items — see Phase 9 report; `TESTING_CHECKLIST.md` untouched).

---

## [1.1.0] - 2026-12-26 (versionCode 9) — Personal build (Track B) — Vault

**Phase:** Optional Phase 8 — Encrypted Private Vault (P1, encryption-critical)  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL, permanently ad-free)  
**Artifact target:** `BipSave-v1.1.0-personal-debug.apk` (universal, debug-signed; not release-key signed)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- **Vetted cryptography (`com.google.crypto.tink:tink-android:1.15.0`, Apache 2.0):** Double-wrapped key hierarchy — random 256-bit metadata & file DEK bundle wrapped with `PBKDF2WithHmacSHA256` (`210,000` iterations, 32-byte salt, `AesGcmJce`), then wrapped with device-bound Android Keystore `AES/GCM/NoPadding` 256-bit KEK (StrongBox on API 28+ with TEE fallback). Files are encrypted in 1 MiB authenticated `AesGcmHkdfStreaming` segments with opaque `.enc` filenames and AAD bound to item ID; zero custom crypto.
- **Room migration `v3 → v4` (`MIGRATION_3_4`):** Non-destructive migration adding `vault_config` (key envelope, persistent failed-attempt counter & lockout timestamp, auto-lock timeout) and opaque `vault_items` (zero plaintext title, original filename, or MIME type at rest).
- **Zero-temp-file Vault storage (`VaultRepository`):** Streaming import via Photo Picker (`PickMultipleVisualMedia`) and SAF (`OpenMultipleDocuments`), explicit post-verify delete-original prompt (never automatic), streaming restore via `CreateDocument` + optional delete-from-vault prompt, canonical path confinement inside `filesDir/vault/`, and synchronous RAM zeroization on lock.
- **`FLAG_SECURE` Private Vault UI (`VaultScreen`, `VaultPreviewScreen`):** Covers setup (strength meter, no-recovery warning, `"Exit anyway"`), unlock (persistent rate-limit lockout after 3 free attempts: 5s/15s/30s/60s/300s), unlocked item list with decrypted-only in-memory search & category chips, Trash tab with 30-day in-process auto-purge (zero WorkManager / zero new permissions), Change Password (re-wrap DEK), and auto-lock inactivity timeout (`30/60/180/300s`, default `60s`).
- **Private isolated playback (`VaultStreamingDataSource`):** In-memory downsampled image preview (`<=2048px`, `zeroize()` + `bitmap.recycle()`) and isolated private `ExoPlayer` streaming encrypted `.enc` files directly in memory; never uses `BipSaveMediaService` so zero private titles/thumbnails leak to Android media notifications or lockscreen controls.
- **Auto-lock lifecycle:** `MainActivity.onStop()` calls `vaultRepository.lockNow()` immediately on backgrounding/leaving the app; independent Vault password never bypassed by the local profile.
- **Navigation & localization:** Promoted `Private Vault` from disabled debug card in `ToolsScreen` to functional `tools_open_vault_card` navigating to fullscreen `ROUTE_VAULT`; added complete English (`values`) and Bengali (`values-bn`) strings and listed Google Tink (Apache License 2.0) in open-source licenses.
- **Automated tests:** Pure-JVM `VaultCryptoUnitTest` and Robolectric `BipSavePhase8RobolectricTest`; updated `BipSaveRoutesTest` (`1.1.0` / `9`) and `BipSavePhase6RobolectricTest`.

### Security & Threat Model Notes
- Zero new Android permissions added (manifest permission set unchanged from `1.0.0`).
- **Known limits:** Uses `PBKDF2WithHmacSHA256` (`210,000` iters) rather than Argon2id to avoid extra native binaries; forgotten Vault passwords are permanently unrecoverable by design; rooted devices or live RAM inspection while unlocked remain outside software-only protection.

### Verification Status
- Acceptance checklist tests (`T-1301`–`T-1318`): `NOT TESTED` on physical device (`TESTING_CHECKLIST.md` untouched).

---

## [1.0.0] - 2026-12-26 (versionCode 8) — Personal build (Track B)

**Phase:** Phase 7 — MVP Hardening & Release-Candidate Preparation + Phase 12C — Ad-Free Verification Audit  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL, permanently ad-free)  
**Artifact target:** `BipSave-v1.0.0-personal-debug.apk` (universal, debug-signed; not release-key signed)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Changed (Phase 7 Hardening)
- **Reliability & memory (`LocalPreviewScreen`):** Moved `DownloadStorage.exists(...)` off the main thread onto `Dispatchers.IO`, added two-pass `inSampleSize` bitmap downsampling (`2048px` max edge) to prevent OOM on large local images, and added explicit `BackHandler`.
- **Path-traversal defense (`DownloadStorage`, `DownloadFileUtils`):** Added canonical path confinement checks (`canonicalPath.startsWith(parent.canonicalPath + File.separator)`) in `renameFile` and `finalizePartFile`, rejecting any separator/escape attempt.
- **Debug `StrictMode` (`BipSaveApplication`):** Enabled debug-only `StrictMode` (`penaltyLog()` only; zero release overhead) detecting main-thread network calls and leaked closables / SQLite objects.
- **Accessibility & RTL (`FilesLibraryComponents`, `LocalPreviewScreen`):** Replaced deprecated `Icons.Outlined.InsertDriveFile` with `Icons.AutoMirrored.Outlined.InsertDriveFile` (clears deprecation warnings).
- **Privacy & policy accuracy (`values/strings.xml`, `values-bn/strings.xml`):** Updated `info_privacy_note` (EN/BN) to clearly state local-only storage, actual permissions used, zero backend/account, and the permanently ad-free / no-ad-SDK / no-ad-ID / no-analytics policy.

### Verified (Phase 12C Ad-Free Audit)
- Zero ad/mediation/UMP/attribution/analytics/extraction SDKs in Gradle files or `gradle/libs.versions.toml`.
- Zero `AD_ID`, `ACCESS_ADSERVICES_*`, overlay, or storage permissions in `AndroidManifest.xml`; `allowBackup="false"`, `usesCleartextTraffic="false"`, scoped non-exported `FileProvider` (`Download/` and `downloads/` only — no `<root-path>`, no `<external-path>`, no `path="."`), and all `PendingIntent`s explicit + `FLAG_IMMUTABLE`.
- Zero `ca-app-pub-` IDs, `AdView`, interstitial/rewarded/ad-consent UI, or ad-gated flows across `src/main`.
- Added automated CI guard test suite `Phase12CAdFreeAuditTest` and bumped `BipSaveRoutesTest` expectations to `1.0.0` / `8`.
- **Checklist note:** Do not edit `TESTING_CHECKLIST.md`; user should mark `T-0906`, `T-1407`, `T-1808`, `T-1809`, `T-1810` as `NOT APPLICABLE` (`BipSave permanently ad-free (product decision, Phase 12C audit)`).

### Verification Status
- Acceptance checklist tests (`T-1901`–`T-1914`, `T-2001`–`T-2016`, `T-2101`–`T-2111`, `T-2201`–`T-2218`): `NOT TESTED` on physical device.

---

## [0.7.0] - 2026-12-26 (versionCode 7) — Personal build (Track B)

**Phase:** Phase 6 — Files Tab, Local Preview, Mini Player, and Core Settings  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.7.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- Scoped non-exported `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`, `grantUriPermissions="true"`) with `res/xml/file_paths.xml` strictly limited to BipSave's downloads directories (no `root-path "."`, zero new permissions).
- SAF custom download folder selection (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`) with unified storage abstraction (`DownloadStorage`) handling both app-private files and SAF `DocumentsContract` documents for write, finalize, rename, delete, existence verification, and sharing, plus honest `Download Path Error` handling when permission is revoked.
- Files tab (`S-06`) upgrade: live collapsible `Downloading` section, verified completed library (missing-file reconciliation without crashes), filter chips (`All` + implemented types), sort options (newest/oldest/size/name), local search with clear/empty states, Rename validation + collision handling, Delete confirmation (stopping active playback first), Share via scoped `FileProvider` / SAF URI, "Download again" routing to Phase 4 format selection when available, and multi-select mode (count, Select all/Clear, Delete selected, Share selected, Back exits selection).
- Local preview (`S-07`): in-app zoom/pan image viewer with Share action; video/audio opens the single existing Phase 3 `BipSaveMediaService` / `ExoPlayer` session with local `file://` and `content://` support.
- Bottom mini player bar (`F8.4`): sits above bottom navigation only while a player session is active, showing title, type thumbnail placeholder, play/pause, close (stop + clear session), and tap-to-expand player; hidden on the player screen and when stopped.
- Tools hub (`S-08`): functional Settings, About, Share app entries, and debug-only disabled placeholders for unbuilt modules (zero dead cards).
- Core Settings (`S-09` / `S-18`) backed by DataStore: Download folder picker (SAF / reset to default), max concurrent downloads (`1–3`), mobile data toggle, implemented notification toggles with OS permission note, Playback controls (`PiP` default `false` per F16.4, lock-screen background audio default `true`), Appearance (`System`/`Light`/`Dark`, English + Bengali `bn`, static/animated decoration toggle), About (`versionName` + `versionCode`, honest ad-free privacy statement, open-source licenses dialog), and persistent local profile status.
- Complete English (`values`) and Bengali (`values-bn`) string resources for all Phase 6 UI, errors, and dialogs.
- Unit tests (`LocalLibraryAndSettingsUnitTest`, updated `BipSaveRoutesTest`) and Robolectric tests (`BipSavePhase6RobolectricTest`).

### Explicitly Excluded in This Phase
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL code, extraction, conversion, ads, analytics, or new permissions (no storage permissions, no `MANAGE_EXTERNAL_STORAGE`).
- No fake toggles for push/cleaner/toolbar/ads, no unbuilt account/sign-in UI, no `Check for updates` (Phase 12), and no fake next/prev mini-bar buttons without a real queue.

### Verification Status
- Acceptance checklist tests (`T-0601`–`T-0618`, `T-0801`–`T-0813`, `T-1201`–`T-1212`, `T-1601`–`T-1616`): `NOT TESTED` on physical device.

---

## [0.6.0] - 2026-12-26 (versionCode 6) — Personal build (Track B)

**Phase:** Phase 5 — Download Engine, Queue, Pause/Resume, Notifications, and Completion  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.6.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- `FOREGROUND_SERVICE_DATA_SYNC` permission and non-exported `DownloadForegroundService` (`foregroundServiceType="dataSync"`), started strictly from explicit foreground user actions with graceful handling of `ForegroundServiceStartNotAllowedException`/`SecurityException` and automatic `stopSelf()` when idle.
- OkHttp-based direct HTTP(S) download engine (`com.bipsave.app.download`): HTTPS-only in release (debug-only loopback HTTP exception for `localhost`/`127.0.0.1`/`10.0.2.2`), connect/read timeouts, manual safe redirect validation (http/https only, max 5 hops), app `User-Agent`, zero full-URL logging in release.
- Atomic `.part` writing with `StatFs` free-space checks (`ENOSPC`), unique filename collision handling (`name (1).ext`), HTTP Range resume (`206` append, `200` safe restart/truncate, `416` finalize-or-error, `ETag`/`Last-Modified` change restart), bounded auto-retries with exponential backoff (max 3 attempts), and typed user-safe error mapping.
- Room database migration `v2 → v3` (`MIGRATION_2_3`) extending `download_tasks` with `destinationPath`, `targetFileName`, `etag`, `lastModified`, `errorMessage`, `speedBytesPerSec`, `isWaitingForNetwork`, `isUnread`, and `finishedAt` (non-destructive).
- Queue scheduling honoring `maxConcurrentDownloads` (default `2`, range `1..3`) and `allowMobileDataDownloads` (default `true`, per `FUNCTIONAL_SPEC.md` F16.3) using `ConnectivityManager.NetworkCallback`, throttled progress emissions (~2 updates/sec per active task), and process-death recovery marking stale `RUNNING` tasks as `PAUSED (INTERRUPTED)` without auto-starting a foreground service.
- Own notification channels: `bipsave_download_progress` (low importance, ongoing grouped summary) and `bipsave_download_completed` (default importance), contextual `POST_NOTIFICATIONS` request on API 33+ with graceful denied behavior.
- Functional `Files` queue controls: determinate/indeterminate progress bars, speed readout, Pause/Resume/Retry/Cancel/Delete, Pause All / Continue All, unread badge, delete task+file vs record-only confirmation, and compact queue policy controls (max concurrent `1–3` & mobile data toggle).
- Complete English (`values`) and Bengali (`values-bn`) string resources for all Phase 5 states, controls, errors, and notifications.
- Unit tests (`DownloadEngineUnitTest` with `MockWebServer`, updated `DownloadQueueUnitTest` and `BipSaveRoutesTest`) and Robolectric tests (`BipSavePhase5RobolectricTest`, updated `BipSavePhase4RobolectricTest`).

### Explicitly Excluded in This Phase
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL code, third-party extraction, audio/video conversion, MP3 extraction, or HLS segment download/merging (HLS remains playback-only in ExoPlayer).
- No ads, analytics, or storage permissions.

### Verification Status
- Acceptance checklist tests (`T-1001`–`T-1020`, `T-1101`, `T-1108`–`T-1115`, `T-1201`–`T-1207`, `T-1212`–`T-1214`): `NOT TESTED` on physical device (see final report for device verification steps).

---

## [0.5.0] - 2026-12-25 (versionCode 5) — Personal build (Track B)

**Phase:** Phase 4 — Format Selection, Confirmation, and Download Queue Skeleton  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.5.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- Phase 4 domain models: `FormatCategory`, `FormatOption`, `FormatGroup`, `MediaRef`, `ResolveError`, `FormatResolveResult`, `DownloadTaskStatus`, `DownloadTask`, `DownloadPreconditionError`, `EnqueueRequest`, and `EnqueueResult`.
- `FormatResolver` interface and `AuthorisedSampleFormatResolver`, resolving strictly owned/authorised manifest samples backed by non-secret `BuildConfig` HTTPS URLs (honest single-option exposure with no fake qualities/conversions). Arbitrary third-party URLs, live streams, torrents, and offline resolution return typed non-crashing errors.
- `DownloadPreconditionsValidator` enforcing resolved format, HTTPS URL (or explicit debug-only local test HTTP `localhost`/`127.0.0.1`/`10.0.2.2`), writable app-specific external files dir (zero storage permissions), and `StatFs` free-space checks when `estimatedBytes` is known.
- Room database migration `v1 → v2` (`MIGRATION_1_2`) adding the `download_tasks` table (indexed by `identityKey` and `createdAt`), `DownloadTaskEntity`, `DownloadTaskDao`, `DownloadTaskRepository`, and `Mutex`-guarded `RoomDownloadTaskRepository` with duplicate-identity checking and reactive `StateFlow<List<DownloadTask>>`.
- Format Selection screen (`S-05`): loading/error/retry states, metadata header, Video/Audio segmented selector, highlighted selected row, expandable `"More formats"` list (when secondary options exist), honest single-format notice, precondition inline banner, and bottom CTA displaying the selected format summary.
- Permanently ad-free Download Confirmation sheet (`S-19`): title, format label, destination summary, estimated size, `"Start Download"` double-tap guard, outside-tap/Back cancel without side effects, and `"Already in queue"` duplicate prompt (`"Cancel"` / `"Add again"`).
- Live `PENDING` download queue skeleton on the `Files` tab showing real Room entries with zero fake progress, debug notice (`"Queued — download engine is added in the next phase"`), and remove-with-confirmation action.
- Sample download entry points from Home sample cards, `MediaPlaceholderDetailSheet`, matched `PasteLinkResultSheet` samples, and `PlayerScreen`.
- Complete English (`values`) and Bengali (`values-bn`) string resources for all Phase 4 UI.
- Unit and Robolectric tests (`DownloadQueueUnitTest`, `BipSavePhase4RobolectricTest`, updated `BipSaveRoutesTest`).

### Explicitly Excluded in This Phase
- No ad gate, reward button, countdown, or placeholder ad space (`T-0906` is `NOT APPLICABLE`).
- No real download transfers, background worker/service engine, progress simulation, or file conversion (arrives in Phase 5).
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL extraction, analytics, or storage permissions.

### Verification Status
- Acceptance checklist tests (`T-0901`–`T-0905`, `T-0907`–`T-0914`): `NOT TESTED` on physical device (`T-0906` is `NOT APPLICABLE` — BipSave is permanently ad-free). Automated JVM/Robolectric verification covers resolver rules, preconditions, duplicate checks, exactly-once enqueue, Room `v1 → v2` migration, and UI cancel/double-tap smoke flows.

---

## [0.4.0] - 2026-12-25 (versionCode 4) — Personal build (Track B)

**Phase:** Phase 3 — Playback, PiP, Background Audio, and Media Controls  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.4.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- Jetpack Media3 (`1.11.1`) modules: `media3-exoplayer`, `media3-exoplayer-hls`, `media3-session`, `media3-ui`, and `media3-common`.
- `OwnMediaRepository` backed strictly by non-secret `BuildConfig` authorised HTTPS sample URLs (MP4, MP3, and adaptive HLS).
- Single app-wide `BipSaveMediaService` (`MediaSessionService`, `foregroundServiceType="mediaPlayback"`) owning the sole `ExoPlayer` instance, with `AudioAttributes` (`USAGE_MEDIA` / `handleAudioFocus = true`), `setHandleAudioBecomingNoisy(true)`, notification channel `bipsave_media_playback`, monochrome notification icon, metadata propagation, and clean release in `onDestroy()`.
- Single source of truth `PlayerSessionManager` connecting via `MediaController` (no duplicate players or services), smooth 500 ms position updates while playing, in-session position retention across rotation, and real track inspection for quality/captions/audio tracks.
- Adaptive `PlayerScreen` (`S-04`): 16:9 portrait and edge-to-edge landscape with cutout/insets handling, loading/buffering/error/retry states, play/pause, seek bar with live scrub preview time, 3s auto-hide controls, tap toggle, double-tap `-10s/+10s` with clamping and visual feedback (ignored when locked or tapping controls), lock/unlock control, overflow options sheet (`0.5x–2.0x` speed, `FIT`/`FILL`/`ZOOM`, loop toggle, track selectors only when exposed by stream), and predictive back exit.
- Contextual runtime `POST_NOTIFICATIONS` request (API 33+) with short rationale; denial never loops prompts, continues background audio where allowed, and explains that lock-screen/notification controls are unavailable.
- Picture-in-Picture (`PipController`) for API 26+ devices reporting `FEATURE_PICTURE_IN_PICTURE`: dynamic clamped aspect ratio, Play/Pause & Close `RemoteAction`s, chrome hidden in PiP, auto-enter on leaving the app while video is playing, and graceful fallback on unsupported devices.
- Pure-Kotlin unit tests (`PlaybackMathTest`), Robolectric smoke tests (`BipSavePhase3RobolectricTest`), and updated hygiene checks in `BipSaveRoutesTest`.
- Complete English (`values`) and Bengali (`values-bn`) string resources for all Phase 3 UI.

### Explicitly Excluded in This Phase
- No `SYSTEM_ALERT_WINDOW` / floating-window overlay (`T-0805`/`T-0806` and overlay cases in `T-0807` deferred).
- No related videos, comments, playlists, or Shorts (single sample item only).
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL extraction, download engine, ads, analytics, or storage permissions.

### Verification Status
- Acceptance checklist tests (`T-0701`–`T-0717`, `T-0801`–`T-0813`): `NOT TESTED` on physical device (automated JVM/Robolectric verification only; audio focus, headphone unplug, PiP, and media notification controls require real-device verification).

---

## [0.3.0] - 2026-12-25 (versionCode 3) — Personal build (Track B)

**Phase:** Phase 2 — Browser, Speed Dial, Bookmarks, and Web History  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.3.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- Activated Room database (`bipsave.db`, version `1`, `exportSchema = false`) with parameterized DAOs and reactive `Flow` repositories for normal browser tabs, Speed Dial, Bookmarks, and Web History.
- In-app WebView Browser (`S-10`) with back/forward, reload/stop, home, tab-count button, overflow menu, address/search bar, progress indicator, inline error/retry for main-frame failures, WebView-missing fallback, and renderer-crash recovery.
- Reusable single WebView instance per tab with clean stop/detach/destroy lifecycle, normal-tab persistence across relaunches, and documented **20-tab cap** with duplicate-tap protection.
- WebView security hardening: `http`/`https` only, `allowFileAccess=false`, `allowContentAccess=false`, `allowFileAccessFromFileURLs=false`, `allowUniversalAccessFromFileURLs=false`, `MIXED_CONTENT_NEVER_ALLOW`, Safe Browsing enabled, no `@JavascriptInterface`, release WebView debugging disabled, SSL errors cancelled (never bypassed), confirmation prompt before external `mailto:`/`tel:` handoff, and sanitized host-only logging.
- Incognito tab group with distinct visual styling, separate WebView instances (`LOAD_NO_CACHE`, `domStorageEnabled=false`), zero history/bookmark/recent-search/tab persistence, and close-all confirmation that clears session cookies, cache, history, and form data.
- Speed Dial (`S-11`) with authorised HTTPS sample defaults (one-time seeded via DataStore flag), generated monogram icons, add/edit/delete (with confirmation), duplicate canonical URL check ("Site already exists."), long-press drag reorder, and accessible move up/down buttons.
- Bookmarks (`S-12`) with Room persistence, add/edit/delete, validation, duplicate check, "Add to speed dial", and empty state.
- Web History (`S-13`) with Room persistence, normal-tab successful visits only (zero incognito entries), date grouping, open in current or new tab, single delete, and clear-all confirmation dialog.
- Quick-access shortcuts (Browser, Sites, Bookmarks, History) on Download/Home while preserving the locked 3-tab bottom bar (`Download`, `Files`, `Tools`).
- Complete English (`values`) and Bengali (`values-bn`) string resources for all Phase 2 UI.
- Unit and Robolectric tests (`BrowserUrlPolicyTest`, `BrowserFeaturesUnitTest`, `BipSavePhase2RobolectricTest`, updated `BipSaveRoutesTest`).

### Explicitly Excluded in This Phase
- No download sniffing, media extraction, or downloading (and no fake Download overflow item).
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL code, dependencies, or UI.
- No ads, analytics, extra permissions, or arbitrary `@JavascriptInterface` bridge.

### Verification Status
- Acceptance checklist tests (`T-0401`–`T-0418`, `T-0501`–`T-0511`): `NOT TESTED` on physical device (automated JVM/Robolectric verification only; WebView rendering/security/incognito require real-device verification).

---

## [0.2.0] - 2026-12-25 (versionCode 2) — Personal build (Track B)

**Phase:** Phase 0 Cleanups + Phase 1 — Onboarding, Shell, Download/Home Tab & Search (local/mock only)  
**Track:** Personal build (Track B; clean core phases only — no YouTube/yt-dlp/FFmpeg/GPL)  
**Artifact target:** `BipSave-v0.2.0-personal-debug.apk` (universal)  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Changed (Phase 0 Cleanups)
- Replaced JPG adaptive icon foreground with a transparent original BipSave vector drawable (`ic_launcher_foreground.xml`), aligned background to locked Primary `#0F3D3A` (`ic_launcher_background.xml`, `bipsave_icon_bg`), and regenerated all 5 density PNGs (`ic_launcher.png` and circular RGBA `ic_launcher_round.png`).
- Removed unused template Gradle plugins (`google-services`, `secrets`) and all commented-out unused dependencies (Firebase, Retrofit, Moshi, OkHttp, Camera, Location, Coil) from root/app Gradle files and `gradle/libs.versions.toml`.
- Cleaned `.env.example` to contain no unused API key placeholders.
- Confirmed zero `google-services.json`, release keystores, passwords, API keys, cookies, or tokens exist in the workspace (`debug.keystore.base64` remains AI Studio's debug-signing helper only).

### Added (Phase 1)
- First-run language selection onboarding screen (English and Bengali `bn`) persisted in DataStore, applied immediately without restarting, never shown again after completion or Back dismissal. No notification or storage prompts.
- Finalized three-tab shell (`Download`, `Files`, `Tools`) with per-tab nested back stacks, reselect-to-root behavior, predictive back (`enableOnBackInvokedCallback="true"`), modal-first back handling, and configuration-change persistence.
- Download/Home tab (`S-01`/`S-02`): branded header, search bar (keyboard Search action, blank/whitespace ignored), explicit foreground-only "Paste link" button reading clipboard strictly on tap (zero clipboard logging), URL validation (`http`/`https` only), local sample-link manifest matching with an explicit Phase 4 Continue notice, and honest unsupported-link sheet.
- Mock Home feed from `FakeHomeRepository` (via `HomeRepository` interface) with pull-to-refresh, loading, empty, and error/retry states; placeholder geometric media artwork; zero real network calls.
- Recent searches (max 10, newest-first, trimmed and case-insensitively deduplicated, persisted in DataStore JSON array) with individual delete, clear-all confirmation dialog (cancel preserves data), and empty state.
- Hot searches list from `FakeHomeRepository`; tapping runs search immediately.
- Dedicated Search route (`S-03`) backed by `FakeSearchRepository` (via `SearchRepository` interface) with pagination/load-more, loading, no-result ("Try another search"), and error/retry states. Tapping any feed or search item opens an honest detail sheet stating "Playback is added in Phase 3".
- Full English (`values`) and Bengali (`values-bn`) strings, accessible 48dp+ touch targets, content descriptions, live region announcements, and scalable text layouts for 200% font size.
- Unit tests (`UrlValidatorTest`, `RecentSearchPolicyTest`, `FakeRepositoriesTest`, updated `BipSaveRoutesTest`) and Robolectric Compose UI tests (`BipSavePhase1RobolectricTest`).

### Explicitly Excluded in This Phase
- No YouTube/yt-dlp/youtubedl-android/FFmpeg/GPL dependencies, code, or UI.
- No ad SDKs, advertising-ID permissions, ad units, consent UI, or ad placeholders.
- No WebView, ExoPlayer, download engine, real HTTP calls, analytics, or extra permissions.

### Verification Status
- Acceptance checklist tests (`T-0101`–`T-0104`, `T-0111`–`T-0113`, `T-0201`–`T-0208`, `T-0211`–`T-0212`, `T-0301`–`T-0315`): `NOT TESTED` on physical device (automated JVM/Robolectric verification only).

---

## [0.1.0] - 2026-12-25 (versionCode 1) — Personal build (Track B)

**Phase:** Phase 0 — Product Brief and Clean Scaffold  
**Track:** Personal build (Track B; sideload-only, universal APK for emulator verification)  
**Artifact target:** `BipSave-v0.1.0-personal-debug.apk`  
**Identity:** `BipSave` / `com.bipsave.app` / `minSdk 26` / `targetSdk 36` / `compileSdk 36`

### Added
- Clean-room Kotlin + Jetpack Compose + Material 3 single-activity, single-module scaffold under `com.bipsave.app`.
- Package layout: `core/`, `data/`, `domain/`, `ui/` (`shell`, `home`, `files`, `tools`, `theme`, `components`), `download/`, `player/`, `browser/`.
- BipSave accessible Material 3 theme (`Primary #0F3D3A`, `Secondary #F4B13B`, `Accent #E0745E`, `Background #F2E6D6`) supporting light, dark, and system modes with edge-to-edge layout and WCAG AA contrast tokens.
- Three-tab bottom navigation shell in order: **Download**, **Files**, and **Tools**, using Compose Navigation with nested per-tab back-stack graphs and rotation-safe selected tab state.
- Custom adaptive launcher icon and multi-density PNG fallbacks.
- Full English (`values`) and Bengali (`values-bn`) string resources for all visible UI copy.
- DataStore preference store (`themeMode`, `languageTag`, `isLocalProfileSignedIn` defaulting to `true`).
- Empty Room database skeleton (`bipsave.db`, version `1`, `exportSchema = false`; no tables yet).
- Minimal manifest permissions (`INTERNET`, `ACCESS_NETWORK_STATE`), `allowBackup="false"`, HTTPS-only network security config, and launcher-only exported activity.
- Gradle root APK copy task (`copyDebugApkToRoot`) configured for `BipSave-v0.1.0-personal-debug.apk`.
- Unit and Robolectric tests covering tab route definitions, locked policies, ad-free checks, Bengali localization, and shell navigation.

### Explicitly Excluded in This Phase
- No ad SDKs, advertising-ID permissions, ad units, consent UI, or ad placeholders (BipSave is permanently ad-free).
- No `yt-dlp`, `youtubedl-android`, FFmpeg, GPL dependencies, ABI filters, or Appendix P downloader code.
- No Phase 1+ feature logic, fake data feeds, WebView, ExoPlayer, download engine, Vault, cleaner, or online account.

### Verification Status
- Acceptance checklist tests (`T-0101`, `T-0102`, `T-0201`, `T-0202`): `NOT TESTED` on physical device (automated JVM/Robolectric smoke checks only).
