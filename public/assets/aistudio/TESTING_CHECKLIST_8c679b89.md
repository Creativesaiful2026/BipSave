# TESTING_CHECKLIST.md — Snaptube Behaviour & Acceptance Test Plan

**Target analysed:** `/storage/emulated/0/REA/Snaptube.apk` — `com.snaptube.premium`, versionName `7.70.0.77069310`, versionCode `77069310`, size 32,192,970 bytes, SHA-256 `00036bca3670302fa298d7761249a1b9d1807a5f18f35cfaf3c88a9214e29610`.
**Companions:** `MASTER_SPEC.md` (architecture/screens/security) · `FUNCTIONAL_SPEC.md` (interaction IDs `F0`–`F20`).
**Baseline analysis mode:** static only — no Android device was attached, the app was never installed or executed, and no network traffic/screenshots/runtime logs exist.

> **Important:** Every dynamic test below currently has status `NOT TESTED`. A static evidence label in `MASTER_SPEC.md` is **not** an executed test result. Run this checklist against a test build on real devices/emulators and replace the status only after recording evidence (video/screenshot, logcat, network capture, `dumpsys`).

## Status Values (use exactly one; no other status text)

| Status | Meaning / when to use |
|---|---|
| `NOT TESTED` | Not executed yet; baseline for all items in this document. |
| `PASS` | Executed on the stated device/build; actual result matches Expected result; evidence recorded. |
| `FAIL` | Executed; actual result differs from Expected result; defect ID recorded. |
| `BLOCKED` | Cannot execute due to environment/access blocker (record blocker, e.g., no device, no account, no test server). |
| `NOT APPLICABLE` | Platform/build does not have the tested capability (e.g., runtime notifications on API 21); record why. |

**Rules:** Do not mark `PASS` without attaching evidence reference. Never use `N/A`, `TBD`, `OK`, or blank status; use `NOT APPLICABLE` with a reason. For runtime-limited tests on the original APK, `BLOCKED` may be recorded only when a required device/account/network is unavailable; otherwise execute on a suitable environment. A test that is not run stays `NOT TESTED`.

---

## 1. Scope, Test Data & Environments

### 1.1 In scope
- Android UI/navigation for the shell, Download/Search, Browser, Video Sites/Bookmarks/History, Video Playback/PiP/Background, Choose Format/Download Confirmation, Download Queue/Pause/Resume/Retry/Convert/Storage, Notifications/Push/Clipboard, File Manager/Preview, Vault, WhatsApp Status Saver, Cleaner/Boost/App Manager/Photo Clean, Tools/Settings, YouTube account, Online Config/Self-upgrade/Ads/Privacy/Feedback, Deep links/Share/Exported components.
- Permissions, network-failure/error/empty states, persistence, process death, battery/performance, security/privacy, accessibility/i18n, Android API compatibility (API 33+ flows can be tested on higher devices).

### 1.2 Environment/compatibility matrix (record actual device + build in execution record)

| Env ID | Device class | OS/API | Purpose |
|---|---|---|---|
| E1 | Physical ARM64 phone | Android 5/5.1 (API 21/22) | minSdk baseline, legacy storage, no notification permission |
| E2 | Physical ARM64/ARMv7 | Android 7–8 (API 24–27) | PiP baseline, runtime storage, FGS |
| E3 | Physical ARM64 | Android 10 (API 29) | legacy storage flag, scoped storage transition, PiP |
| E4 | Physical ARM64 | Android 11–12 (API 30–32) | all-files access, FGS types, PiP auto-enter, SD card |
| E5 | Physical ARM64 | Android 13 (API 33) | `POST_NOTIFICATIONS`, granular media permissions |
| E6 | Physical ARM64 | Android 14 (API 34) | FGS type enforcement, partial media access |
| E7 | Physical ARM64 | Android 15/16 (API 35/36) | edge-to-edge/insets, targetSdk 36 behavior, 16KB page-size device if available |
| E8 | ARM64 emulator/device with x86_64 only | any | Record install/run limitation (original native libs are ARM only); any rebuild native-lib handling |
| E9 | Foldable/tablet, OEM skin (Huawei/Honor, Xiaomi, Samsung, Oppo/Vivo, Pixel) | varied | OEM FGS/battery/storage/install quirks, RTL, large screen |
| E10 | Network lab | — | Wi-Fi, throttled/offline, captive/HTTP proxy for observation; only on test build/authorised build; HTTPS interception with test certs |

### 1.3 Test data and accounts (create fresh, non-production)
- Fresh install + upgrade-over-existing-install scenarios; account-free baseline; optional test Google/YouTube account (official OAuth flow only in rebuild); test support email/account if feedback implemented.
- Sample media: small MP3/M4A, 720p/1080p MP4/WebM, HLS stream (owned/authorised test source), long video (≥30 min), image set with duplicates/screenshots/large images, large file (≥1 GB synthetic), filenames with spaces/Unicode/emoji/very long names, corrupt file, unsupported format (.xyz), zero-byte file, archive/APK, SD-card content.
- Authorised video site pages/deep links for Download-tab and extraction tests; do **not** test against content you are not allowed to download.
- Fake/mock online config/update server or test modes for remote config, push, self-upgrade, ads consent, and support; never point tests at Snaptube production endpoints.
- Test ad SDK test mode; hard-coded vendor IDs/keys from the original APK are not reproduced and must not be used.

### 1.4 Static baseline already confirmed (analysis evidence, not dynamic test results)
| Check | Observed baseline | Dynamic test coverage |
|---|---|---|
| APK identity/integrity | Present, readable, 32,192,970 bytes, SHA-256 above, unchanged | Re-verify before/after test installs (`T-20xx`) |
| Locale/resource coverage | 89 locales incl. `values-bn`; `supportsRtl=true`; 1,051 layouts | `T-22xx` |
| Native ABIs | `arm64-v8a` (17 `.so`), `armeabi-v7a` (19 `.so`); no x86/x86_64 | `T-22xx` install/launch |
| Permissions/components | Manifest inventory as in `MASTER_SPEC.md` §§4–5 | `T-01xx`, `T-20xx` |
| Runtime visuals/screens | Not captured; visual values are from XML/resources | `T-01xx`–`T-19xx` |

### 1.5 Execution Record template (fill per run; do not delete status column)

| Cycle | Build/version | Test ID(s) | Device/OEM | API | Network/profile | Result summary | Evidence link | Defect IDs | Executor/date |
|---|---|---|---|---|---|---|---|---|---|
| — | — | — | — | — | — | — | — | — | — |

**Defect log template:** `Defect ID | Test ID | Device/API | Preconditions | Actual vs Expected | Severity | Logcat/network/video | Status (Open/Fixed/Retest)` — no defects recorded yet because no tests executed.

---

## 2. Launch, Onboarding & Permissions (T-01xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0101 | Clean install; launch from launcher icon. | App opens to shell (Explore/HomePage) with Download, File, Tools bottom tabs; no crash/ANR; launcher name/icon correct for your build. | NOT TESTED |
| T-0102 | Launch with network disabled and enabled. | Both reach the shell; offline shows cached/static content and non-blocking error/empty states; no crash. | NOT TESTED |
| T-0103 | First launch: observe language selection screen and choose each of English/Bengali/Hindi (or your supported set); confirm. | Language picker appears once as designed; selected language applies to UI; restart prompt occurs only if required; shell opens in chosen locale. | NOT TESTED |
| T-0104 | On first-run language screen, press Back/cancel (if offered). | Default/system language remains; shell opens; choice not repeatedly forced on every launch. | NOT TESTED |
| T-0105 | API 33+: trigger first contextual notification rationale prompt; tap Allow and accept system dialog. | Rationale clearly explains notifications; system prompt shown; permission granted; notifications can now appear (verify with T-12xx). | NOT TESTED |
| T-0106 | Deny notification permission during onboarding/first download. | App continues to shell and downloads work; progress appears in-app; no crash/blocked UI; no system notification shown. | NOT TESTED |
| T-0107 | Trigger first storage-dependent action (Files/Download save/Cleaner/WhatsApp/Vault) without access; tap Allow and grant. | Feature-specific rationale shown; platform permission/Settings flow shown; after grant feature reloads/scans and pending action can proceed. | NOT TESTED |
| T-0108 | Deny storage/all-files access at the prompt. | Inline permission/empty state with explanation and Allow action; no crash; Back/Tools/Settings still usable; no data shown. | NOT TESTED |
| T-0109 | Deny storage permanently, then grant manually from app Settings; return to app. | App detects access on resume; feature reloads automatically or via Retry; guidance to Settings works on API 30+ (`MANAGE_EXTERNAL_STORAGE` screen). | NOT TESTED |
| T-0110 | Revoke storage or notification permission in system Settings while feature/app is open or backgrounded; return. | App re-checks access before next I/O; shows permission/error state, no crash or silent data loss; download in progress pauses safely. | NOT TESTED |
| T-0111 | Fresh install; wait for initial media scan/loading; add a test media file and relaunch. | Empty/loading state resolves; scanned items appear once (no duplicates); relaunch does not repeat first-launch-only prompts/scan loop. | NOT TESTED |
| T-0112 | Start launch, rotate/background/force-stop during startup, then relaunch. | No duplicate fragments or crash; shell restores cleanly; one-time prompts do not repeat unexpectedly. | NOT TESTED |
| T-0113 | On a clean install, inspect all initial prompts (language, notifications, storage, consent where applicable). | No prompt appears before its rationale/context; denying any optional prompt never soft-locks the app; prompts are not stacked illegibly. | NOT TESTED |
| T-0114 | Grant notification permission after previously denying it via Settings. | Channels/toggles become effective; newly triggered events notify; no stale "denied" UI. | NOT TESTED |

---

## 3. App Shell, Bottom Navigation & Intents (T-02xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0201 | Launch and inspect bottom bar and content. | Three tabs visible in order Download, File, Tools with labels/icons/default or configured titles; white tab container/indicator styling matches spec; no overlap/cut-off at default font scale. | NOT TESTED |
| T-0202 | Tap each bottom tab in turn. | Download opens Download-tab home; File opens Files home; Tools opens Tools home; selected style updates; no duplicate fragments or double loading. | NOT TESTED |
| T-0203 | On Download tab, navigate into a child page, then tap Download tab again (re-select). | Tab performs its documented reselect behavior (returns to root/back action, e.g., `B1()`), not a crash or duplicate stack. | NOT TESTED |
| T-0204 | Navigate Download → Search/Other destination; press Back repeatedly. | Back pops child destinations in correct order before leaving tab root; state of prior page preserved; no blank screen. | NOT TESTED |
| T-0205 | From each tab root press system Back. | Behavior follows chosen documented design (recommended: background app like standard launcher); app does not crash, show blank, or exit while a modal is open; modal closes first. | NOT TESTED |
| T-0206 | Rapidly switch among all three tabs 20+ times and rotate during switching. | No overlapping/duplicated content, no lost fragment state crash, no ANR; selected tab preserved after rotation where configured. | NOT TESTED |
| T-0207 | Supply remote BottomTabConfig changing titles/icons/aliases (home/myfiles/me) via mock config; reload; then remove network and relaunch. | Titles/icons update from validated config; aliases map to correct tabs; offline/cached config or defaults used; invalid config falls back without crash. | NOT TESTED |
| T-0208 | From launcher/adb, launch `ExploreActivity` with `EXPLORE_NAVIGATE` + `arg_init_tab` for each tab; also `MY_THINGS_NAVIGATE`, `ME_NAVIGATE`, `SEARCH_TAB_NAVIGATE`. | Correct target tab/route opens after shell creation; app does not crash; existing singleTop instance handles via onNewIntent. | NOT TESTED |
| T-0209 | Tap a download notification (in-progress and completed) while app is killed and while running. | App opens File tab; active task opens downloading view (`/files_downloading`), otherwise downloaded view (`/play_home`); back stack sensible. | NOT TESTED |
| T-0210 | Trigger multi-select/delete action mode from a list if available (bottom bar container hidden normally). | Bottom action container appears only in selection mode with Delete and count/action; hidden otherwise; Delete performs confirmed action and exits mode. | NOT TESTED |
| T-0211 | With a deep link/intent targeting a child screen, rotate device and background/restore app. | Target screen remains valid/restored, no duplicate navigation; back follows hierarchy to tab root. | NOT TESTED |
| T-0212 | Send intent with missing/unknown extras and invalid tab name. | Falls back to default shell/tab; no crash; logs sanitised warning. | NOT TESTED |

---

## 4. Download Tab, Home & Search (T-03xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0301 | Open Download tab on fresh install, offline and online. | `SearchTabNavigationFragment` graph loads; no crash; cached/default content or loading/error with retry shown; FAB hidden unless applicable. | NOT TESTED |
| T-0302 | Inspect SearchHomeFragment entry. | Exactly one of static (`iv_bg`/`iv_logo`) or animated (`lottie_bg`/`lottie_logo`) pair is visible; search box centered with 24dp side spacing and style; social list is below (not overlapping) after load. | NOT TESTED |
| T-0303 | Enable system "Remove animations"/reduce motion or use low-end device; open search home. | Static assets used or animation reduced; no blank search field/branding; no crash. | NOT TESTED |
| T-0304 | Enter a valid text query in search field and submit. | Search request uses query + SearchType VIDEO default + `manual` trigger; results/mixed results/search web route opens with loading then results/empty/error. | NOT TESTED |
| T-0305 | Submit empty/whitespace-only query. | No network/search; field remains; no error spam. | NOT TESTED |
| T-0306 | Perform 2 searches, reopen search home, view Recent searches; clear recent searches and confirm; cancel confirmation once. | Recent items shown newest-first; cancel preserves; confirm clears list and stored history; empty state shown; success feedback. | NOT TESTED |
| T-0307 | Open Hot searches (from search home or `/search_hot_query`). | Hot query list loads or cached/empty state; tapping item searches with VIDEO type/hot-query switch; back returns to search home preserving input. | NOT TESTED |
| T-0308 | Tap "Paste link to download" with (a) valid copied URL, (b) empty clipboard, (c) non-URL text, (d) unsupported scheme. | (a) opens resolver/format flow for valid supported link (foreground clipboard only); (b) shows copy/open guidance, no crash; (c) explains/rejects; (d) rejects without loading unsafe scheme. | NOT TESTED |
| T-0309 | Tap each social shortcut/icon shown when available. | Opens corresponding help/search/download flow or platform launch guide; missing app handled gracefully; no hidden auto-download without user action. | NOT TESTED |
| T-0310 | Pull down feed/refresh while online, then offline. | Online: indicator then refreshed content or updated list; offline: cached content remains, refresh ends with error/retry; no infinite spinner. | NOT TESTED |
| T-0311 | Verify batch FAB visibility on ordinary search/tabs and in a playlist/batch-capable context; tap in batch context. | Hidden when no selection/batch applicable; in eligible context visible and opens playlist/multi-select or batch format flow; enqueues multiple items or shows explanation. | NOT TESTED |
| T-0312 | Tap feed/card items (video, site, playlist). | Video card opens playback with metadata; site card opens browser/speed-dial target; playlist/batch opens selection; broken card shows error/no crash. | NOT TESTED |
| T-0313 | Load Download-tab top category tabs (e.g., YouTube/Sub/config-driven) with mock config; then offline. | Tabs and selected content correct; unknown config falls back; offline cache/defaults prevent crash; tab state restored on rotation. | NOT TESTED |
| T-0314 | Use search/web fallback from no-result state. | "Search %s online" opens web search/browser with query prefilled; back returns to no-result state. | NOT TESTED |
| T-0315 | Trigger feed requests while offline/HTTP 500; retry. | Error state with retry appears; retry recovers when network returns; no crash or raw stack trace shown. | NOT TESTED |

---

## 5. Browser & WebView (T-04xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0401 | Open an HTTPS test page in browser. | Tab created (Normal group); title/progress/URL state updates; toolbar home-as-up works; page renders; tab strip styling readable. | NOT TESTED |
| T-0402 | On a test page with 2+ navigations, use Back/Forward and page reload/home. | Back/Forward traverse page history correctly; at first page Back exits/closes per design; reload updates; no duplicated tabs. | NOT TESTED |
| T-0403 | Tap "+" / "New tab" twice and switch tabs via strip. | New tabs created and selectable; tab titles/icons update; switching preserves each tab's page/scroll/back state. | NOT TESTED |
| T-0404 | Keep creating tabs to exceed limit. | At documented cap, message "Only %d tabs can be created" appears and no extra tab is created; existing tabs still work. | NOT TESTED |
| T-0405 | Open "New incognito tab"; open normal and incognito tabs; reopen browser with existing tabs. | Incognito group visually distinct and selected when present; normal tabs unaffected; group separation maintained. | NOT TESTED |
| T-0406 | In incognito tab with history, press Back / choose Close incognito tabs. | Back closes incognito tab first (confirmation where specified); normal tabs remain; closing all incognito returns to normal/home. | NOT TESTED |
| T-0407 | Browse and search in incognito tabs, close them, then inspect Web history/bookmarks/recent search and relaunch app. | Incognito URLs/queries not persisted in history/bookmarks; new process has no incognito tabs; normal history unaffected. | NOT TESTED |
| T-0408 | Open More menu on a loaded page; use Add to bookmark, Add to speed dial, History, Refresh, Share, Homepage, Downloads, Incognito. | Each menu item opens correct flow/target; unavailable actions disabled; share chooser opens; home navigates to configured homepage; no crash. | NOT TESTED |
| T-0409 | Load an authorised test page containing downloadable video; trigger sniff detection (per implemented mechanism) and tap download prompt/result. | Supported media detected through approved flow; selecting opens format/download flow with correct title/URL; no detection on unsupported/unloaded page; no download starts without user confirmation. | NOT TESTED |
| T-0410 | Security: navigate to test page that attempts to call injected JS bridge, open `file://`, `javascript:`, `intent:` or cross-origin bridge methods. | Bridge not callable from untrusted origin or exposes only allow-listed safe methods; file/javascript/intent navigation blocked; no local file/account access. | NOT TESTED |
| T-0411 | Enter malformed URL, `ftp://`/`file://`/`intent://` and unsupported host in address/URL entry. | Rejected with feedback or routed to safe search/external handler; no arbitrary local file load or crash. | NOT TESTED |
| T-0412 | Simulate WebView unavailable/abnormal provider or renderer crash (`chrome://crash`/test hook). | `NoWebViewAlertView`-equivalent alert shown with explanation and recovery/close action; without provider app shows guidance; app does not crash loop. | NOT TESTED |
| T-0413 | Choose external-browser action when no browser installed (test device with browser disabled). | Message "No browser installed on your phone." / install guidance appears; app continues; with browser installed external page opens. | NOT TESTED |
| T-0414 | Load page while offline, then restore network and retry/reload. | Offline error state with retry; after network returns page loads; no endless blank spinner. | NOT TESTED |
| T-0415 | Browser: bookmark a page then open bookmarks list / empty state. | Bookmark saved title/URL/icon; empty hint "Bookmarks you bookmarked will show up here" when none; duplicates handled per spec. | NOT TESTED |
| T-0416 | Browser: visit several pages over different days, open History, then clear with confirm; cancel once. | Entries grouped by date correctly; open/delete works; cancel retains; confirm clears and shows "Search history cleared"/equivalent empty state. | NOT TESTED |
| T-0417 | Open `VideoWebViewActivity`/hybrid/common web with toolbar/address/swipe-back extras on and off. | Chrome visibility matches validated extras; back behavior follows finish-on-back flag; hybrid page loads and bridge restricted; malformed extras don't crash. | NOT TESTED |
| T-0418 | Test back/forward and tab strip at large font/RTL. | No overlap of tab strip and toolbar; readable tabs; 48dp-ish targets; back works. | NOT TESTED |

---

## 6. Video Sites, Bookmarks & History (T-05xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0501 | Open Video Sites (`SpeedDialActivity`/`app://speeddial`) and Tools shortcut; inspect list and empty state. | Toolbar title "Sites"/"Video Sites"; items show icon+title; configured default sites seeded; icon fallback when image fails; reorder handle/action available; empty state if no items. | NOT TESTED |
| T-0502 | Tap a site item; press Back; switch apps and return. | Site opens in browser tab/WebView; Back returns to Sites list preserving scroll; no duplicate tabs on return for simple tap. | NOT TESTED |
| T-0503 | Add a new site: (a) valid title+URL; (b) empty title; (c) invalid URL; (d) duplicate URL. | (a) added with confirmation and visible immediately; (b) error "Please enter a title"; (c) error "Please enter a valid web address"; (d) "Site already exists."; no duplicate rows; persisted after relaunch. | NOT TESTED |
| T-0504 | From browser/bookmark list use "Add to speed dial" (single and bulk if offered). | Site added; duplicate skipped; bulk reports added count ("%1$s bookmark(s) added to speed dial") or "No bookmark added to speed dial"; speed-dial list refreshes. | NOT TESTED |
| T-0505 | Delete a saved site: trigger action-mode/multi-select, confirm once, cancel once. | Confirmation appears; cancel keeps rows; confirm removes selected rows, exits action mode, shows result feedback; persisted after relaunch; empty state if last removed. | NOT TESTED |
| T-0506 | Drag several rows to new positions; kill/relaunch app and reopen Sites. | New order persists after restart; dragging auto-scrolls where applicable; no accidental click opens site during drag. | NOT TESTED |
| T-0507 | Corrupt/delete saved speed-dial preference/DB (test build), reopen Sites offline. | Falls back to configured defaults/bundled list; no crash; missing remote icons show placeholders; title/icon config used when available. | NOT TESTED |
| T-0508 | Open Bookmarks screen; add/edit/delete bookmark; cancel deletion. | New/edited bookmark appears; invalid title/URL rejected; cancel deletion keeps item; delete confirmation and feedback work; empty state copy visible when empty. | NOT TESTED |
| T-0509 | Open History from browser menu and from nav; verify day grouping and entry open; trigger clear all + cancel + confirm. | History grouped sensibly by date; tap opens page; cancel preserves; confirm clears history and shows empty state; no incognito entries. | NOT TESTED |
| T-0510 | Bookmarks/History when signed out, offline, or with storage/database failure (inject). | Screen shows empty/cached/error with retry, not crash; local bookmarks/history usable offline; errors don't corrupt existing rows. | NOT TESTED |
| T-0511 | Open `app://speeddial` deep link from external app, then Back. | SpeedDial screen opens directly; back returns to calling app/app shell per design; invalid path does not crash. | NOT TESTED |

---

## 7. File Tab, Downloaded Files & Local Media (T-06xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0601 | Fresh install, no downloads, open File tab. | No-files empty state shown with title/guidance/CTA ("No files yet… Try the ways below to download"); no stray header/empty overlap; loading spinner hidden after load. | NOT TESTED |
| T-0602 | Revoke storage access; open File tab. | White header/empty permission state ("Allow storage access to show downloaded files", "Allow files access to save downloaded files") with Allow; no app crash; after Allow/grant and returning, real file list loads. | NOT TESTED |
| T-0603 | After test downloads (audio, video, image, APK) complete, open File tab. | Each item shown once with title, size, thumbnail/type, duration/date as applicable; completed item moves from downloading section; ad row (if present) is labelled and doesn't break indices. | NOT TESTED |
| T-0604 | Apply each filter (All, Music only, Picture etc., Video only, Cancel filter) and sort options (date, size, title etc. as implemented). | List shows only matching type; filter chip state visible; sorting order correct; empty filtered state shown; filter/sort persists per design or resets clearly. | NOT TESTED |
| T-0605 | Open local search; type matching term, non-matching term, clear. | Matching results filter; no-result state offers online search with `%s` query; online search opens browser/search with query; back returns; empty query deterministic. | NOT TESTED |
| T-0606 | Tap local audio/video/image items. | Supported media opens correct local preview/player at correct item; audio/video controls work; missing file shows "The file does not exist."/"File not found, failed to open"; unsupported format shows "The format is not supported."; no crash. | NOT TESTED |
| T-0607 | Rename file: valid new name, empty name, too-long name, name colliding with existing file, illegal path separators. | Valid rename succeeds and persists/visible after relaunch; invalid/too-long shows length/validation message; collision resolves by error or unique suffix (documented); path traversal rejected. | NOT TESTED |
| T-0608 | Delete a file/list item via action sheet: cancel, confirm file delete, delete record only (if offered). | Cancel leaves item/file intact; confirm removes file and row/refreshes, or record only leaves file; playing item stops if needed; failures show "Delete failed. Try again later." and keep row. | NOT TESTED |
| T-0609 | Share a downloaded file from list and preview to another app; try opening from receiving app. | System chooser opens; content URI points to scoped provider path; receiving app reads/renders file; non-shareable paths rejected; cancel leaves no side effects. | NOT TESTED |
| T-0610 | Enter multi-select via long-press/selection; select all/deselect/batch delete/share; exit selection. | Selection UI shows count/actions; batch action applies only to selected items; back exits selection first; controls don't overlap mini bar; state consistent after refresh. | NOT TESTED |
| T-0611 | While tasks are active, open File tab and expand/collapse downloading header; use pause/resume from list if provided; let all complete. | Header shows active task rows with title/progress/speed/status; collapse/expand works; no tasks → "No downloading task yet"/header hidden; completed items move to downloaded list and disappear from downloading list. | NOT TESTED |
| T-0612 | Play local audio, navigate to File tab/home; inspect bottom mini bar; use prev/pause/next/close; stop playback. | Mini bar appears only while session active, reflects current track/state, controls control same PlayerService instance; close stops playback and removes bar; no duplicate playback. | NOT TESTED |
| T-0613 | Background/rotate/process-kill during File tab load or playback; relaunch. | Tab restores cleanly; no duplicate fragments/list duplicates; scan state completes; playback/mini bar restore per documented policy or stop cleanly; no crash. | NOT TESTED |
| T-0614 | Add/delete a media file outside app (file manager/MediaStore), return to File tab or trigger media mount/scan. | List updates to include new item or remove missing item; tombstoned/missing files don't open; no duplicated entries after repeated scans. | NOT TESTED |
| T-0615 | Open exported `LocalMediaPreviewActivity`/`ImagePreviewActivity` with a granted `content://` media URI; then with an ungranted/revoked URI and unsupported MIME. | Valid grant opens preview/playback; revoked/unreadable shows access error no crash; unsupported type shows clear message; no path traversal beyond granted URI. | NOT TESTED |
| T-0616 | Start audio/video from File list, background app, then return; use system media controls where applicable. | Documented playback mode (foreground audio service/background audio) continues without interruption if allowed; returning reflects position/state; stop via mini bar/notification ends playback/service notification. | NOT TESTED |
| T-0617 | Fill storage so low-space warning applies during local preview/rename/delete/share? (preview: storage low warning). | App reports low storage clearly where operation needs space and does not corrupt/delete source; unrelated read actions still work. | NOT TESTED |
| T-0618 | From no-files empty state, tap its CTA (e.g., How to download/Tools/Allow) and return. | CTA opens intended guidance/feature; after creating a file, returning refreshes list out of empty state. | NOT TESTED |

---

## 8. Video Playback (T-07xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0701 | From Download tab/search result or a test link, open a public test video in `VideoPlaybackActivity`. | Cover/loading shown, then video prepares and plays; title/author/details/related content shown; no crash on malformed/missing metadata (finishes gracefully). | NOT TESTED |
| T-0702 | Play/pause, drag seek bar, tap controls to hide/show, rotate device. | Play/pause and seeking respond accurately; time/duration update; controls auto-hide while playing and reveal on tap; landscape/portrait layout switches without losing position. | NOT TESTED |
| T-0703 | Double-tap left and right zones near start/middle/end; test while controls hidden. | Each double-tap skips ≈10 s back/forward and shows feedback; clamps at 0/end; does not trigger when tapping UI controls; no accidental seek on single tap. | NOT TESTED |
| T-0704 | Lock player controls; tap video/controls; unlock. | Lock prevents accidental play/pause/seek while locked; clear affordance to unlock; state unaffected by rotation; unlock restores controls. | NOT TESTED |
| T-0705 | Open playback speed dialog; select each speed 0.5X–2.0X; return to normal. | Selected speed applies immediately, audio pitch acceptable per player, indicator reflects value if shown; speed choice persists per design; app remembers or resets clearly. | NOT TESTED |
| T-0706 | Open quality selector; switch qualities while video plays; select unavailable quality (simulate failure). | Available qualities listed with current selected; switching attempts seamless reload at same position; failure keeps old quality or shows "Failed to load video." with retry, no crash. | NOT TESTED |
| T-0707 | Toggle captions/CC on/off; open captions language dialog; test video with no captions. | Captions overlay displays matching language/default; turning off removes overlay; language selection applies; no captions available shows "No captions available…"/"No available subtitles/cc". | NOT TESTED |
| T-0708 | Open audio language/track selector on multi-audio test video; test video with single/no audio tracks. | Audio track/language switch reloads with same position when supported; single track shows one option; no tracks shows appropriate message; selected track ID recorded for download if chosen. | NOT TESTED |
| T-0709 | Cycle fit modes (Auto fit / Fit to height / Fit to width / Original); enable Loop video; rotate. | Video aspect/fit changes correctly with no distortion/cropping beyond selected mode; loop restarts at end; setting state visible; player surface stays within bounds. | NOT TESTED |
| T-0710 | Scroll below player through detail/related/playlist tabs; open comments; like/add to Watch Later/subscribe/share where available (signed in and signed out). | Player collapses/expands smoothly; tabs/paging load or show inline errors; comments open/close and back dismisses correctly; signed-out actions show sign-in flow; share chooser works. | NOT TESTED |
| T-0711 | Open Shorts destination and playlist playback; swipe/next/previous; change repeat/shuffle modes. | Shorts swipe plays correct next/previous item with a single active player; playlist order/next/prev accurate; repeat none/one/all and shuffle behave as labelled; end of list stops or repeats per setting. | NOT TESTED |
| T-0712 | Open a live video; attempt play then attempt download. | Live playback works where supported with LIVE indicator; download action is blocked with "Live video download is currently not supported." and no task created. | NOT TESTED |
| T-0713 | Open private/age-restricted/region-blocked/removed video and offline video. | Unavailable state explains sign-in/region/retry as applicable; no infinite spinner/crash; sign-in returns and retries when possible. | NOT TESTED |
| T-0714 | While player open, deliver new `onNewIntent` with another video; press Back at task-root/with mini-player setting on/off; recreate activity. | New video loads in fragment without stacking duplicate player; Back follows documented exit/mini-player behavior; position/state saved/restored on recreation. | NOT TESTED |
| T-0715 | During playback toggle airplane mode, then restore; background/foreground. | Buffering/error state shown when network lost; on restore retry/reconnect resumes near last position; no crash; playback state reflects paused/error accurately. | NOT TESTED |
| T-0716 | Tap player FAB batch download on eligible playlist/video; open options overflow; test action labels. | FAB opens batch/playlist selection or download flow only when applicable; options show available choices with correct state; cancel returns to player without playback interruption. | NOT TESTED |
| T-0717 | Rotate/change dark mode/font scale during active playback. | Playback continues/recovers position; layout adapts; controls remain reachable; no duplicate audio or surface leak. | NOT TESTED |

---

## 9. Playback Modes, PiP, Floating Window & Media Controls (T-08xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0801 | Play video/audio, press Home; open notification shade controls; return to app. | Playback continues according to mode (PiP enabled/eligible, floating window, or background audio); media notification controls act on same playback; returning shows current state/position; no duplicate audio. | NOT TESTED |
| T-0802 | While local/online audio plays, lock screen; use play/pause/next/prev/seek controls; toggle "Play music on lockscreen" off/on (default on) and retest. | Media controls available on lockscreen when allowed; all controls work/update metadata; disabling setting changes lockscreen/notification behavior as documented; audio keeps playing; no crash. | NOT TESTED |
| T-0803 | On API 24+ play video, press Home or PiP button; interact with PiP window (play/pause/expand/close). | Video continues in PiP window; cover/full-screen chrome hidden; PiP actions control playback; closing stops/exits PiP; tapping restores full player; API <24 falls back gracefully with no PiP attempt crash. | NOT TESTED |
| T-0804 | Toggle Playback settings → "Picture in Picture Mode" (floating window toggle, default off) on and off; play then leave app. | Default state off; when off no floating window/overlay attempt; when on behavior matches documented PiP/floating flow and permission requirements; setting persists after relaunch. | NOT TESTED |
| T-0805 | With overlay setting/permission required, first deny/absence of "Display over other apps"; trigger floating window; then grant in Settings and retry. | Denied: explanatory permission guidance, no crash or looping prompts; granted: small player appears over other apps with app icon/title/thumbnail/stop/play-pause/progress; controls work; close closes both window and playback. | NOT TESTED |
| T-0806 | While floating window active, press its stop/close action (`WINDOW_CLOSE`); inspect notifications and running services after a few seconds. | Window removed, playback stopped, FGS notification removed, service stops when idle; no lingering overlay view, wake lock, or stale notification; app remains responsive. | NOT TESTED |
| T-0807 | With floating window/PiP/background audio active, rotate device, switch Wi-Fi↔cellular, receive call/audio-focus interruption. | Window repositions/retains controls; only one playback surface/audio stream; focus loss pauses/ducks and resumes per platform policy; no crash/ANR. | NOT TESTED |
| T-0808 | Enable/disable "Autoplay on Wi-Fi only" (default off) and play playlist under Wi-Fi vs cellular. | With Wi-Fi-only on, next item autoplays on Wi-Fi and waits/does not autoplay on cellular; with off, behavior matches design; status remains clear to user. | NOT TESTED |
| T-0809 | With headphones connected, unplug during playback; press Bluetooth/headset play/pause/next; lose audio focus to another app. | Playback pauses on output disconnect (recommended) and controls map correctly; audio focus loss handled gracefully; no overlapping audio after resume. | NOT TESTED |
| T-0810 | Press Back from player with mini-player preference enabled; interact with File-tab mini bar; reopen player. | Player minimizes to mini bar/background continuation per setting; mini bar controls and metadata match session; reopening restores full player at current position; no duplicate audio. | NOT TESTED |
| T-0811 | Deny notification permission on API 33+, start background audio; then grant later. | With denial, audio plays (if background mode allowed) but no media notification; app doesn't crash/loop permission; after grant, media controls appear on next playback. | NOT TESTED |
| T-0812 | Start audio via PlayerService, force-stop app or swipe task away; relaunch and inspect notification/service. | FGS/notification cleaned up or restored per documented policy; no phantom playback/service; if playback intended to continue on task swipe, it is controllable and stops via notification; state is consistent. | NOT TESTED |
| T-0813 | Trigger playback options dialogs (Play as audio, PiP mode, lockscreen music, autoplay) from player settings entry where offered. | Each dialog opens with accurate toggle state; changes persist where specified; cancel leaves unchanged; no dead-end/upsell screen blocks playback. | NOT TESTED |

---

## 10. Format Selection & Download Confirmation (T-09xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-0901 | From a public test video/player or supported link, tap Download; observe format screen while loading, successful, and extraction-failing. | Loading/preparing state shown; success shows metadata (thumbnail/title/duration/source) and format groups; failure shows clear error/retry; no blank screen or internal exception text. | NOT TESTED |
| T-0902 | Cycle all video quality/format rows, open "More formats", select high/low quality; test back/cancel. | Selected row highlighted; "More formats" lists remaining formats; changing selection updates selected state; Start Download reflects choice; back/cancel returns without enqueue; unavailable options not shown. | NOT TESTED |
| T-0903 | Select each audio-only path: MP3 quality, M4A, "Convert to audio"/extract audio (where offered). | UI labels match available output options ("MP3 (160K)…", "M4A (128K)…", high quality etc.); selected format creates correct task type (MP3/M4A/extract) shown in confirmation/download list; unsupported option absent. | NOT TESTED |
| T-0904 | Open subtitles selector; choose language/off; open audio language/track selector. | Subtitles choices correspond to extracted tracks with language labels; off is possible; audio language/track choice updates request and persists to queued task; selecting unavailable triggers proper error not crash. | NOT TESTED |
| T-0905 | Tap Start Download once; observe confirmation/wrapper; then repeat double-tap test; tap outside dialog to cancel once. | Start opens confirmation/ad wrapper correctly; outside tap cancels without enqueuing; double tap creates exactly one task; success shows "Start downloading…"/"Download started!" and task appears once in File tab. | NOT TESTED |
| T-0906 | Test pre-download ad flow with mock ad: complete reward, close early/cancel, ad network failure; verify `key_skip_start_download_ad` test bypass. | When gating is active, task enqueues only after completed ad; early close does not enqueue and leaves a clear retry path; ad load failure follows documented fallback and never soft-locks; internal skip flag bypasses ad as designed. | NOT TESTED |
| T-0907 | Attempt download of a live video; and a torrent/BT-required item. | Live: blocked with "Live video download is currently not supported.", no task; torrent: explains BT plugin requirement/permission and does not create a broken download silently. | NOT TESTED |
| T-0908 | Attempt download from private/age/region-restricted video, expired link, or unsupported site. | User sees specific actionable error (sign in, unavailable, region, retry); no task stuck in RUNNING; retry works after fix; no crash. | NOT TESTED |
| T-0909 | Enable Vault lock mode after setting Vault password; start a download; inspect File tab and Vault after completion. | Confirmation indicates private/lock mode; completed file is not listed in File tab and appears in Vault; without Vault password, flow prompts to set password before starting; cancel leaves no task. | NOT TESTED |
| T-0910 | Remove download path/permission before start; tap Start; handle prompt by picking a path/granting. | Prompt/path picker opens with explanation; selecting valid path returns to flow and enqueues; cancelling picker cancels cleanly without orphan task/temp files. | NOT TESTED |
| T-0911 | Fill storage so estimated download/conversion won't fit; attempt start. | Pre-check warns/fails with not-enough-space message; no task left in RUNNING; user can choose another path/clean space; no partial corrupt file in public list. | NOT TESTED |
| T-0912 | From playlist/batch context, select multiple items and confirm download. | One task per selected item queued (within limits); batch summary/count shown; failures per item reported; no duplicate entries; downloads respect max concurrent tasks. | NOT TESTED |
| T-0913 | Start the same video/format again while an identical task exists/completed; observe prompt. | Consistent dedupe/prompt per spec ("Download again" or duplicate warning); cancel doesn't add task; confirming intentionally adds/restarts exactly one task; identity not corrupted. | NOT TESTED |
| T-0914 | On format screen or download wrapper, rotate device, background app briefly, or press Back/cancel. | State preserved or flow restarts safely without duplicate tasks; wrapper closes on outside touch/back; no crash or stuck transparent activity; memory freed. | NOT TESTED |

---

## 11. Download Queue, Execution & Storage Policies (T-10xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1001 | Start a direct HTTP(S) test-file download; observe File downloading list and notification during start/middle/end. | Task row starts PENDING/RUNNING, shows title/progress/speed and transitions to FINISH; FGS notification appears while active; no duplicate task rows. | NOT TESTED |
| T-1002 | Download from a Range-capable test server with multiple segments/connections; verify final file size/hash. | Segments resume correctly, server logs show valid Range requests, final file matches source hash/size, no overlapping corruption. | NOT TESTED |
| T-1003 | Download from test server that omits Content-Length/chunked or uses unknown size. | Progress UI remains usable/indeterminate; task completes with correct file; no divide-by-zero or stuck "confirming size" state. | NOT TESTED |
| T-1004 | Test redirects (301/302), required Referer/header, and an expiring URL. | Redirect chain followed with limits; required referer/headers sent; expiring URL either resolves via re-extraction or fails with clear retry path; no open redirect to disallowed scheme. | NOT TESTED |
| T-1005 | Download HLS/m3u8 test stream (multi-segment, optionally encrypted test AES-128); play resulting file; simulate missing segment. | Segments download/merge into playable output with correct duration; missing segment retries then reports error without corrupt "complete" file. | NOT TESTED |
| T-1006 | While downloading over Wi-Fi, switch to cellular with "Download via mobile data" ON, then OFF; restore Wi-Fi. | ON: task continues/pauses briefly and resumes over cellular; OFF: task waits ("Waiting for network") with no cellular bytes (proxy/network stats verify), resumes on Wi-Fi. | NOT TESTED |
| T-1007 | Set max download tasks to 1/2/3; enqueue more tasks. Change speed limit (e.g., low value) and thread setting on test build. | At most configured tasks RUNNING, rest PENDING; queued tasks promote as slots free; throttle measurably limits aggregate speed; thread setting changes within 1–10; values persist and labels match. | NOT TESTED |
| T-1008 | Pause an active segmented download mid-way; wait; resume; verify final hash. | Pause stops network within reasonable time, partial data retained, status PAUSED; resume continues from saved position (server Range validation), final file intact. | NOT TESTED |
| T-1009 | With multiple active tasks use Pause all then Continue all. | All running tasks pause and persist; Continue all resumes eligible tasks respecting concurrency cap; UI toggles/states consistent. | NOT TESTED |
| T-1010 | Cancel/delete a RUNNING task, then a PENDING task, then a FINISHED record. | Running task stops, temp/partial file removed, no FINISH artifact; pending row removed never starts; finished record/file deletion follows chosen option; notification updates/removes. | NOT TESTED |
| T-1011 | Force-stop app or kill process mid-download; relaunch after short delay. | Task row restored; persisted task resumes or is set PAUSED with explicit resume option; no corruption/duplicate; FGS/notification returns when active. | NOT TESTED |
| T-1012 | Disable network during active download; keep offline for a while; restore. | Task shows waiting/error state and retries with backoff (no battery-draining tight loop); automatically or manually resumes and completes. | NOT TESTED |
| T-1013 | Serve HTTP 403/410/500 or invalid/expired media URL. | Task ends in ERROR with mapped reason and user-readable "Download failed"/retry; retry action works; if re-extraction is supported, refreshed URL resolves; no infinite automatic retry. | NOT TESTED |
| T-1014 | Fill destination volume during active download so write fails; free space and retry. | Task errors clearly with not-enough-space reason; partial file not listed as completed; freeing space and retrying succeeds; no crash/data corruption. | NOT TESTED |
| T-1015 | Start download to SD card, then unmount/eject SD card mid-task. | Task pauses/errors with SD-removed guidance ("SD card removed"/fallback or retry path); no crash; after remount user can resume/fallback to internal storage as documented. | NOT TESTED |
| T-1016 | Delete/move the selected download path folder without unmount (or revoke SAF URI grant); start/resume task. | Path error detected with "Download Path Error"/equivalent; prompts to pick another path; no repeated failing writes; choosing new path allows retry. | NOT TESTED |
| T-1017 | Lock screen / background app / start another foreground app during a large download. | FGS keeps download progressing within platform background limits; progress notification accurate; process surviving Doze/background restrictions per test OS; no user-visible stall when allowed. | NOT TESTED |
| T-1018 | Download a ≥1 GB test file with pause/resume and app restart; record throughput/storage use. | Completes with matching checksum; no memory growth/ANR; pause/resume doesn't restart from zero; temp/storage use bounded and cleaned after completion. | NOT TESTED |
| T-1019 | Enqueue 10–20 tasks and observe DB/UI updates under 4 parallel downloads; open File tab while running. | No UI jank/ANR or duplicate list entries; progress updates throttled and coherent; DB rows consistent; battery/network usage reasonable. | NOT TESTED |
| T-1020 | Start task with missing/invalid URL, empty file path or invalid format request directly via test harness/rebuild validation. | Validation rejects before creating corrupt task; user-visible error; no RUNNING ghost or crash from null fields. | NOT TESTED |

---

## 12. Completion, Conversion & Post-processing (T-11xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1101 | Complete a standard MP4 download; open detail from File tab, notification, and external gallery. | Task becomes FINISH; file exists at chosen path with correct size/type; File tab shows it; MediaStore/scanner exposes it; notification action opens correct item; no leftover `.part`/temp in final location. | NOT TESTED |
| T-1102 | Download a video as MP3 (160K where offered); inspect status text, final file, duration/size, and play in music apps. | Converting status/progress shown instead of stuck download; final `.mp3` plays with matching audio duration, reasonable bitrate/tags; task records MP3 type/final format; raw temp removed. | NOT TESTED |
| T-1103 | Download video as M4A (128K); verify final file/type/tags and playback. | M4A produced/plays correctly with audio only; metadata/title shown where available; conversion progress/completion notification accurate; source video temp cleaned. | NOT TESTED |
| T-1104 | Download WebM and WebM→MP3 variants (where offered by extractor). | Correct container/audio is produced; resulting file plays in supporting player; if conversion unavailable, task shows clear unsupported/error state not false success. | NOT TESTED |
| T-1105 | Choose a subtitle track and download; inspect output/subtitle behavior. | Subtitle file/track associated with media as specified; selected language matches; absent subtitles produce no bogus file; task status/final path accurate. | NOT TESTED |
| T-1106 | Force conversion failure: corrupt/unsupported input, kill during conversion, codec error test hook. | Task enters ERROR with conversion-failure reason and retry; no half-converted file marked FINISH; temp/cache cleanup; UI shows actionable message. | NOT TESTED |
| T-1107 | Make free space sufficient for raw download but insufficient for conversion output. | Pre-check/conversion failure reports not enough space before corrupting state; user can free space/change path; retry succeeds; temp cleanup leaves no large orphan. | NOT TESTED |
| T-1108 | Trigger transient failure (server drops responses) several times; observe auto-retry counter and backoff; then exhaust retries and use manual Retry. | Auto-retries are bounded with increasing delay; `task_fail_times`/retry flags consistent; after exhaustion manual retry available; no tight retry loop or duplicate tasks. | NOT TESTED |
| T-1109 | Delete a completed item from File tab with file vs record-only option; verify disk/gallery; use "Download again" on history/record. | File delete removes public file/gallery entry (or record-only keeps file, per label); list consistent; Download again creates a fresh valid task or restores item. | NOT TESTED |
| T-1110 | Download two different videos with identical title to same folder; inspect filenames. | Unique filenames generated (e.g., suffix) without overwriting first; both files exist/play; DB paths distinct; no corruption. | NOT TESTED |
| T-1111 | Complete several downloads; inspect history/list metadata (title, size, media type, time, URL, path); open Download history screen. | History rows stored accurately in Room `history` (or rebuild DB), show correct metadata/order; "View download history" opens it; deleting record updates history as designed. | NOT TESTED |
| T-1112 | Deny notification permission (API 33+), complete a download and conversion. | File saved and listed; no crash from notification post denial; in-app completed state updated; no infinite retry of notification. | NOT TESTED |
| T-1113 | Complete multiple downloads near-simultaneously (or batch playlist). | Group notification summary shows count ("%d download tasks finished!" or equivalent), individual actions remain correct, no notification flood; completed list updates once per item. | NOT TESTED |
| T-1114 | During a long conversion, background/foreground app and rotate; observe runningDescription/progress and kill/relaunch. | Conversion progress/status remains coherent; rotation doesn't duplicate worker; kill/relaunch either resumes/re-runs safely or marks paused/error, never FINISH with missing file. | NOT TESTED |
| T-1115 | Check permissions/ownership and temp cleanup of completed and converted files in scoped-storage test environment. | Files stored only in permitted destination/private cache; no plaintext in unexpected shared dirs (Vault mode: public dirs untouched); temp and raw files cleaned; file modes not unnecessarily world-readable. | NOT TESTED |

---

## 13. Notifications, Background Services, Push & Clipboard (T-12xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1201 | After clean launch and enabling notifications, run `adb shell dumpsys notification --noredact` on a test device. | Download progress/completed, push, cleaner, toolbar channels exist with intended IDs/names/importance; created after first use/init; no crash on API <26 where channels unsupported. | NOT TESTED |
| T-1202 | Start multi-file downloads; observe notification updates and group; expand/collapse actions. | Ongoing notification shows progress/summary, updates at throttled rate, group `group_key_downloading` behaves; actions reach task list/open; no per-percent notification flood. | NOT TESTED |
| T-1203 | Tap completed notification/action while app killed, backgrounded, and foreground. | Correct file/player or File tab opens; in-progress "view list" opens downloading tasks; no duplicate activity stack; back returns sensibly. | NOT TESTED |
| T-1204 | In Settings toggle off/on Download progress, Download completed, Push categories, Cleaner, Toolbar; trigger each event. | Disabled category produces no notification (channel/post suppressed); enabled produces notification; settings states persist after relaunch/system channel state reflected. | NOT TESTED |
| T-1205 | On API 33+ deny then later grant notification permission; trigger downloads/push. | Denied: no crash/blocked feature, notifications absent; after grant in Settings, future events notify without reinstall. | NOT TESTED |
| T-1206 | Use notification actions (pause/retry/open/list/hide/open self-upgrade APK as applicable) from shade. | Each action performs intended task/navigation or dismisses notification without cancelling download; PendingIntents resolve even after reboot/process kill; no stale task opens wrong file. | NOT TESTED |
| T-1207 | Send mock FCM data/notification pushes for each category (recommended content, update, tool, deep link, malformed); tap each. | Valid supported category obeying toggle shows notification/in-app message; tap opens correct tab/URL/player via notification_push extras; malformed/unknown payload ignored safely; no crash on `:message` process. | NOT TESTED |
| T-1208 | Enable toolbar notification; tap close/action; disable via setting (confirm dialog "Turn off" and "Keep it on"). | Toolbar notification appears/refreshes; close action works; disabling shows confirmation; Turn off removes it and persists off across reboot; Keep on leaves on; no re-enable without consent. | NOT TESTED |
| T-1209 | Copy a supported URL while app foreground; dismiss app/background for 30s; copy non-URL and duplicate URL; tap "Open now". | Foreground copy triggers one prompt "Download from the link you copied?" (no full clipboard logging); Open now routes link; dismiss suppresses for that copy; duplicate doesn't re-prompt immediately; non-URL no prompt; background no clipboard access/prompt. | NOT TESTED |
| T-1210 | Trigger scheduled checks (online config/self-upgrade/cleaner reminders) via test hooks/WorkManager; reboot device. | Jobs run under constraints with backoff; results update cache/notification; work rescheduled after reboot; no duplicate work or exact-alarm storm. | NOT TESTED |
| T-1211 | Cleaner reminder notification enabled: trigger/wait; tap it with app killed. | Cleaner notification appears on channel; tap launches cleaner in scan/notification entry mode; disabled setting suppresses it; no stale notification after disabled. | NOT TESTED |
| T-1212 | After all downloads finish and playback stops, wait then inspect running services (`dumpsys activity services`) and notifications. | Download/playback FGS stop; ongoing notification removed; no lingering toolbar/keeper/ad/cleanup service unless its own enabled feature requires it; no wake-lock leak. | NOT TESTED |
| T-1213 | Start, background, then force-stop app during download/playback/cleaner scan; relaunch. | Services recover per documented policy; no crash/duplicate service; user-initiated foreground tasks respect Android 14+ FGS-type timeouts and stop/continue legally. | NOT TESTED |
| T-1214 | Start clipboard/online-config/cleaner/toolbar FGS on Android 14+ (API 34) and inspect `dumpsys`; trigger background start restriction. | FGS starts promptly with correct declared type/property; background-start restriction failure is handled gracefully (no crash, retry via allowed path); specialUse use is justified/declared for store review). | NOT TESTED |
| T-1215 | Push notification tap with app killed: verify cold-start routing to Explore/Download/File/Playback as specified. | Cold start picks up extras once after shell creation; target tab/route/URL opens; back stack returns home; no lost intent on recreation. | NOT TESTED |

---

## 14. Vault / Private Locker (T-13xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1301 | Clean install; open Vault from Tools; enter first-time setup; try empty, weak (if policy), mismatched confirm; complete valid set; choose Exit anyway in a separate run. | First entry shows password setup rationale ("Protect private files", "Set password"); invalid/mismatch rejected with visible validation; valid password opens/unlocks Vault setup; Exit anyway returns to Tools without creating access; no plaintext files exposed. | NOT TESTED |
| T-1302 | Lock Vault; reopen; try wrong password several times; correct password; toggle Show password. | Wrong attempts rejected with message; rate limit/lockout engages after configured threshold (rebuild requirement); correct password unlocks; show password reveals only on request; no crash. | NOT TESTED |
| T-1303 | Lock a photo/video/file into Vault via in-app picker; cancel once; then lock multiple files incl. one unsupported/failing item. | Cancel makes no changes; successful items removed from public File/Play/gallery view and listed in Vault; unsupported item reported without losing/locking others incorrectly; counts/messages match. | NOT TESTED |
| T-1304 | On a rooted test build or via app inspection, verify vault storage at rest; inspect recent-apps thumbnail/screenshots. | Vault files are encrypted (no plaintext/JPEG/MP4 headers in app-private vault dir), key protected in Keystore/derived key; vault content hidden from MediaStore/FileProvider; recents thumbnail does not show vault media (FLAG_SECURE or blank). | NOT TESTED |
| T-1305 | Browse all Vault media tabs, scroll, local-search a vault item, preview image/video/audio. | Tabs/pager show only vault items; search filters vault only; image/video preview works and audio plays; Lock tip "Slide down into Vault" appears as designed; no non-vault media leaks into list. | NOT TESTED |
| T-1306 | Select vault items → Unlock from Vault with original folder available; check original folder, File tab, gallery, Vault list. | Prompt/confirmation shown; decrypted files restored to original path, public listing/MediaStore refreshed; items removed from Vault; encrypted vault copies deleted only after verified restore; no duplicate remains. | NOT TESTED |
| T-1307 | Unlock an item whose original folder/media was removed (SD unmounted/missing); observe prompt and result. | Prompt asks to unlock to backup folder (or documented choice); restored file appears in backup folder and success message shows destination; cancel leaves item safely in Vault. | NOT TESTED |
| T-1308 | Delete Vault item → Trash; inspect Trash empty/deleted states; restore; delete permanently with confirm. | Deleted item moves to Trash ("Recently deleted"), not gone immediately; empty state strings correct; Restore returns to Vault; permanent delete asks confirmation and removes bytes, unrecoverable via app. | NOT TESTED |
| T-1309 | With test clock/manual purge Worker, place items in Trash at 29 days and 31 days old; run purge; inspect. | Item <30 days remains recoverable; item older than 30 days is permanently deleted; cleanup runs after app launch/periodic work without blocking UI. | NOT TESTED |
| T-1310 | Change password (wrong old, correct old, mismatch confirmation); verify vault content still decrypts; background app past auto-lock delay and return; force-stop/relaunch. | Wrong old password rejected; valid change re-wraps key without data loss; after timeout/relaunch Vault requires unlock again; no plaintext temp survives background/kill; old password no longer works. | NOT TESTED |
| T-1311 | Set security email; trigger Forgot password; test correct code/link, wrong code, expired/resend; reset password and unlock data. | Email saved/masked appropriately; verification only succeeds with valid code; wrong/expired codes denied with retry/resend; after reset old password fails, new unlocks existing vault data; messages match verified strings. | NOT TESTED |
| T-1312 | With no email set or offline, trigger Forgot password / Change password / Set email. | Clear explanation that email/network is needed or offline retry; no fake "verified/success" state; existing password/data unaffected. | NOT TESTED |
| T-1313 | Externally invoke exported vault entry points (`SingleVaultActivity`, `LockFromSendActivity` with content URI, `app://credits` not vault, VAULT_SHORTCUT) while Vault locked/uninitialised. | Must reach password/setup gate before showing any private item or writing; cancel/back leaves no public copy; malformed/missing URI handled safely; no bypass via intent extras. | NOT TESTED |
| T-1314 | Enable lock mode; download a video to Vault; verify public download folder/File tab, Vault list, and uninstall/restore behavior. | Download progresses privately; no plaintext final file in public folders/MediaStore; item appears in Vault; wrong/missing password blocks mode; unlock later restores per T-1306/T-1307. | NOT TESTED |
| T-1315 | Corrupt one vault file/encrypted blob (test build); open preview/unlock; test remaining items. | Corrupt item shows access/decrypt error and is skipped; other vault items remain usable; no app crash or master-key loss; user can delete corrupted entry. | NOT TESTED |
| T-1316 | Rotate, background with vault open, receive notification while viewing private media, low-memory kill. | No private media in recents/screenshots; auto-lock or re-auth on return per policy; viewer closes safely; memory/temp cleared; no ANR. | NOT TESTED |
| T-1317 | Attempt to lock system/protected files/no-permission URIs; open Vault with zero items. | Blocked items show "No access to lock system files" or access error; no crash; empty Vault state shows clear prompt to lock/add files. | NOT TESTED |
| T-1318 | Backup/uninstall test: verify `allowBackup=false` behavior and reinstall app; attempt backup extraction. | No vault data/keys included in cloud/ADB backup; uninstall/reinstall leaves empty vault (data intentionally lost, warning surfaced); restored backup cannot leak vault plaintext. | NOT TESTED |

---

## 15. WhatsApp Status Saver (T-14xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1401 | Fresh install without storage/media permission; open Status Saver; deny first, then Allow/grant via prompt. | No-permission state explains access needed to save WhatsApp status; Allow opens system permission/Settings; after grant screen rescans and shows statuses or empty state; no crash. | NOT TESTED |
| T-1402 | With prepared WhatsApp/WhatsApp Business status test files (images/videos) and granted access, open Status Saver; also test with zero statuses. | Status thumbnails/list populate from supported status directories without duplicates; images/videos identified correctly; empty case shows explanatory helpers, not a blank broken grid. | NOT TESTED |
| T-1403 | Tap an image status; swipe/next-previous; zoom if supported; back. | Full-screen `GalleryActivity` opens correct image index; swiping changes items; back returns to previous list/scroll position; no crash/orientation loss. | NOT TESTED |
| T-1404 | Tap a video status; play/pause/seek; rotate; back during playback. | Video plays with functional seekbar and play/pause; only one audio stream; rotation preserves/reopens cleanly; back stops playback and returns to list. | NOT TESTED |
| T-1405 | Save one image and one video status to device; inspect gallery/MediaStore and original status file. | New copies appear in gallery/downloads with correct MIME/extension and playable content; original WhatsApp status remains untouched; success feedback/banner shown; MediaStore scan triggered. | NOT TESTED |
| T-1406 | If "save all"/multi-save is offered, select/save several statuses; repeat same save. | All selected items saved unless one fails (reported separately); duplicates resolved per documented policy (skip or unique suffix); no partial corrupt files; progress/success state accurate. | NOT TESTED |
| T-1407 | Trigger save with ad gate active using mock ad: complete reward, cancel early, ad load failure. | On completed reward save proceeds; cancel leaves original untouched and allows retry; ad failure follows fallback without losing item/soft-locking; no fake success if save isn't completed. | NOT TESTED |
| T-1408 | Open "How to download" / help icon; verify steps and Open WhatsApp button; switch locale. | Help shows localized step-by-step instructions; "Open WhatsApp" launches installed app or handles absence; back returns; layout scrolls at large font size. | NOT TESTED |
| T-1409 | On device without WhatsApp/Business, or with WhatsApp installed but no status folder/files, open Status Saver. | Clear empty/absent state with help/message; no crash or permission loop; if folder inaccessible, explains limitation instead of failing silently. | NOT TESTED |
| T-1410 | While Status Saver is open/backgrounded, add a new status file via test WhatsApp data; return/trigger monitor. | Lists refresh or "%s status updated" banner appears once; new status visible/playable; no duplicate entries or crash. | NOT TESTED |
| T-1411 | Revoke storage permission/unmount storage mid-viewing or during save; delete a status file while previewing it. | App shows access/unavailable error and returns to permission/empty state; save fails cleanly with original untouched; no crash or stale entry pretending to exist. | NOT TESTED |
| T-1412 | On API 30+/33+ with scoped storage/no all-files access, verify status-folder access behavior. | Either allowed directories are read via supported APIs/SAF with explanation, or screen clearly states access limitation; no false success/security bypass; save still works to permitted destination where possible. | NOT TESTED |
| T-1413 | Status files with spaces/Unicode/emoji names, unknown extension, zero-byte/corrupt file; save them. | Valid media saves with safe sanitized filenames and unique suffix; corrupt/zero-byte/unsupported shows error/skipped; no path traversal from filename. | NOT TESTED |
| T-1414 | Rotate/background/kill app during status gallery playback or save. | Save completes or is reported failed without duplicate gallery copies/partial file; playback/gallery restores or exits cleanly; no ANR. | NOT TESTED |
| T-1415 | Low storage or read-only destination during save; also save same item twice concurrently (rapid taps). | Clear failure/space message, original untouched, no zero-byte gallery entry; rapid taps create single save or unique copies without duplicate enqueue; UI recovers. | NOT TESTED |
| T-1416 | Go to Tools tab: tap "WhatsApp clean" cache and more cards, and Status Saver card. | Each card opens intended cleaner/status feature; no dead card or wrong screen; back returns to Tools preserving scroll. | NOT TESTED |

---

## 16. Cleaner, Boost, App Manager & Photo Clean (T-15xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1501 | Open Cleaner from Tools card, Cleaner shortcut (`OuterScanActivity`), and notification with `clean_from=clean_notification_entrance`; allow scan to finish. | Correct entry opens; scan shows progress ("Scanning files"/"Calculating…") then calculated categories/totals; totals come from real scans (not fabricated); last-cleaned info accurate; cancel/back works. | NOT TESTED |
| T-1502 | Select standard junk categories/app cache; tap Clean up; confirm; compare reported freed bytes with actual storage change. | Confirmation precedes deletion; only listed safe cache/junk/temp files removed; reported reclaimed size roughly matches actual freed bytes; protected/user media retained; result "Cleaned: %s" accurate. | NOT TESTED |
| T-1503 | Trigger "App Data"/riskier clean category; confirm and cancel separately. | Strong explicit warning names affected apps/categories; cancel changes nothing; confirm attempts deletion only where OS permits and reports per-app success/failure honestly (no fake clean). | NOT TESTED |
| T-1504 | Open Large files/Residual APKs/Empty folders/Compressed files lists (where present); sort/filter; delete selected items with confirm/cancel. | Lists show real files with sizes, sorted correctly; cancel preserves; confirm deletes only selections, updates freed total; read-only/system/active files reported skipped; no outside-scope deletion. | NOT TESTED |
| T-1505 | Use Quick clean or category "Clean up" with WhatsApp cache selected; check files remain/resurface after opening WhatsApp. | Cleans only safe WhatsApp temp/cache (not databases/account media); explains cache may return when WhatsApp used; no WhatsApp chat/account loss; cleanup history recorded. | NOT TESTED |
| T-1506 | Run scan on already-clean or full-zero test storage; rescan and cancel scan midway. | Shows "No junk found"/healthy empty state without fake junk; cancel returns to idle/partial state; no stuck spinner or duplicate scan workers. | NOT TESTED |
| T-1507 | Open Cleaner WhatsApp clean screen/cards; scan; clean selected WhatsApp junk/categories; cancel. | Shows real sizes/counts per WhatsApp media category; empty message when none ("No WhatsApp files take up phone storage"); cancel safe; clean removes only selected categories and never msgstore.db/keys. | NOT TESTED |
| T-1508 | Open Photos clean; scan test library containing exact duplicates, similar photos, screenshots, and large images. | Groups/counts make sense for test set; result screen lists photos with selection; scan progress/completion works; no fabricated duplicates; large library scrolls/paginates. | NOT TESTED |
| T-1509 | In photo preview toggle Keep/Select on items (0x7f0c01e0 layout behavior); test "Select"/bottom checkbox, limits (size > MB, photo+video, count exceed); delete selected with final confirmation. | Keep-marked items are excluded from deletion; limits show exact messages and block invalid selection; delete asks "Delete %d photos?" with irreversibility warning; only selected non-kept photos removed from MediaStore; cancel changes nothing. | NOT TESTED |
| T-1510 | Revoke photo/storage permission during scan; delete a scanned photo externally; open Keep list. | Permission loss shows rationale/guide, scan stops; externally deleted item skipped/removed with no crash; Keep list contains expected items and survives rotation. | NOT TESTED |
| T-1511 | Use Transfer photo/keep/duplicate flows offered by the photo cleaner; test cancel and destination. | Available flow opens, validates destination/permission, copies/moves only chosen photos with progress/result; unavailable subsystem shows explanation; no silent data loss if destination fails. | NOT TESTED |
| T-1512 | Open Phone Boost; note memory stats/listed apps; tap Boost/Freeze recommended apps; recheck memory and app state. | Memory before/after measured honestly; only permitted background processes stopped or Settings guidance given for protected apps; own active playback not killed; battery-low/charge alerts shown only when true; repeated boost doesn't fake gains. | NOT TESTED |
| T-1513 | Open App Manager first time; deny usage access; then grant via Settings and return. | Denied: basic app list/sizes still usable if permitted, with "Usage access required" guidance (no crash); granted: last-used/"seldom used"/never used flags populate; state refreshes on return. | NOT TESTED |
| T-1514 | In App Manager sort by size/name/last used; inspect sizes and tags; revoke usage access again. | Sorting works; sizes from PackageManager/StorageStats are accurate or shown as unavailable; flags update based on test data; permission loss degrades gracefully without stale fake data. | NOT TESTED |
| T-1515 | In App Manager multi-select a disposable test app and uninstall; cancel system dialog once, confirm once. | System uninstall confirmation appears via platform installer; cancel removes nothing; confirm uninstalls test app and it disappears after package-removed broadcast/refresh; app's own package and launchers cannot be accidentally selected/uninstalled. | NOT TESTED |
| T-1516 | Open cleaner Trash/History; verify "No cleanup history yet"/last cleaned, restore a trashed item, permanently delete another, purge expired. | History reflects real sessions with size/time; trash restore/permanent delete confirmation works; expired cleanup trash purged according to retention; nonexpired retained; empty states match. | NOT TESTED |
| T-1517 | Toggle Cleaner Notification in cleaner settings and in app notification settings; trigger/remind; tap notification. | Toggle syncs/persists; enabled reminder schedule works and opens Cleaner in notification-entry state; disabled suppresses both channel and scheduling; no notification on API <26 channels issue. | NOT TESTED |
| T-1518 | Open cleaner settings guide/permission guide; revoke permissions then tap scan; trigger upgrade/ad redirect entry where present. | Guides open relevant system settings; missing permission shows rationale; any ad/upsell is clearly labelled, consented and dismissible, respects back; no forced purchase or redirect loop; if no paid feature implemented, upgrade CTA is absent/NA. | NOT TESTED |
| T-1519 | Rotate, background, kill app, and low-memory during a large cleaner/photo scan. | Progress persists or scan restarts safely once; no duplicate workers/DB corruption; UI shows idle/scanning correctly; memory stays bounded; no ANR. | NOT TESTED |
| T-1520 | During cleaning, make files read-only or remove SD card/storage; observe partial failures. | Failed deletions are reported with accurate freed totals; no crash; remaining items/retry available; storage unmounted handling prevents writes to stale path. | NOT TESTED |

---

## 17. Tools Tab & Settings (T-16xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1601 | Open Tools tab in light/dark and small/large font; inspect all sections and scroll to bottom. | Sections "WhatsApp clean", "System clean", "Tools" and grid cards display completely without clipping/overlap; starts with 16dp margins and 6–12dp gaps; all card labels/icons visible; bottom padding allows last row fully scrollable. | NOT TESTED |
| T-1602 | Tap every Tools card/button once: WhatsApp cache/more, system junk/more, Vault, Status Saver, Recover deleted files, YouTube account, Language, Settings, Share Snaptube, Feedback. | Each opens its intended screen/dialog/share sheet (or sign-in prompt for account while signed out); no dead/misrouted card; Back returns with Tools scroll preserved. | NOT TESTED |
| T-1603 | Open Settings; verify row groups, current values/defaults and summaries; open each sub-screen (download, notification, playback, theme, language, about/policies) through target paths and back. | Main settings rows correspond to keys in spec; displayed summaries match stored values; deep-path opens correct sub-screen; Back returns to correct parent; no missing/blank settings screen. | NOT TESTED |
| T-1604 | Change Download path via folder picker to a valid test folder/tree; confirm; restart app; download a file. | Picker opens; confirmation/retention persists new destination; subsequent task saves to new path; UI summary shows chosen path; old path unaffected. | NOT TESTED |
| T-1605 | Try selecting invalid/unwritable/removed SD folder; revoke URI permission/delete chosen folder after saving; attempt download. | Invalid choice rejected with clear path error and stays on picker; removed/unwritable saved path triggers "Download Path Error"/guidance to pick another path before task starts; no crash or writing elsewhere silently. | NOT TESTED |
| T-1606 | In Download settings change max concurrent tasks through available options and speed limit (Unlimited → limited value); observe summary and task behavior. | Option dialog accepts valid values only; summary updates/persists; max concurrency visibly enforced in File/Download; speed limit actually throttles and Unlimited removes throttle; cancel preserves old value. | NOT TESTED |
| T-1607 | Toggle "Download via mobile data" (default ON) OFF and back ON; with cellular only start downloads/streaming; restart app. | Default ON; OFF persists and blocks cellular downloads with waiting/error guidance while Wi-Fi downloads continue; streaming shows mobile-data warning; ON resumes allowed tasks; setting label/summary accurate. | NOT TESTED |
| T-1608 | Open advanced speed/thread dialog (if exposed): drag both SeekBars to min/max; attempt values outside bounds; read notice; save/cancel. | Slider limits clamp to documented range (Wi-Fi/cellular max 9 in UI; effective threads within 1–10); labels/values update; notice about high thread count visible; saved values applied/persist; cancel no change. | NOT TESTED |
| T-1609 | Toggle each Notification setting (download progress/completed, push, Snaptube updates, tool notifications, toolbar); verify channel/post behavior; disable toolbar and choose Keep on/Turn off. | Toggles change corresponding channel/post gate and persist; toolbar OFF prompt appears with exact options; Turn off removes toolbar and persists, Keep on leaves unchanged; after restart states correct. | NOT TESTED |
| T-1610 | Toggle Playback settings defaults: PiP/floating window off, Play music on lockscreen on, Autoplay on Wi-Fi only off; test each effect; restart. | Defaults match; switching PiP affects playback leaving app per T-08; lockscreen media controls governed by setting; Wi-Fi autoplay obeys network; all persist after restart. | NOT TESTED |
| T-1611 | Select each theme: Use system setting/Light/Dark; toggle Homepage decoration on/off; test while backgrounded/active downloads; restart. | Theme applies to all main screens (including dialogs/player chrome) and persists; system mode follows OS toggle; decoration toggle changes home visuals without breaking layout; download/playback not killed by theme switch; no restart loop. | NOT TESTED |
| T-1612 | Open Language list; verify all/suggested lists, search if present; select another language then confirm/restart; cancel once. | Language list populated (including Bengali in bundled set); search filters; confirmation applies locale/restart prompt; cancel keeps current; all main screens update strings/direction (RTL for Arabic/Hebrew); corrupt/missing language pack falls back safely. | NOT TESTED |
| T-1613 | Open About; compare version to installed build; tap Check for updates; open Open Source Licenses, Privacy Policy, Community Policies, Ads and privacy; Back each. | Version matches installed build; policy/license/ads screens open (online/bundled) with readable content and no 404; update check gives latest/available/error state; Back returns; offline pages show graceful error/cache. | NOT TESTED |
| T-1614 | Change several settings, force-stop, relaunch; rotate during settings navigation; tap unknown `target_path` from external intent. | Values persist exactly; navigation state restores without duplicate fragments; unknown path lands safely on Settings root (no crash). | NOT TESTED |
| T-1615 | From Tools tap Share Snaptube; and from About/Feedback open feedback flow briefly then discard. | Share chooser shows app share text/link; cancel no effect; feedback screen opens and Discard confirmation works with no unintended ticket sent. | NOT TESTED |
| T-1616 | At 200% font scale and in RTL locale, open Settings and the Tools tab; scroll all rows. | Labels wrap/ellipsize without overlapping switches/summaries; cards/rows remain tappable at ≥48dp; RTL order/spacing correct; no clipped critical value. | NOT TESTED |

---

## 18. YouTube Account & Library (T-17xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1701 | Signed out; tap YouTube account card / library sign-in CTA; cancel sign-in once; then sign in with a test account using the rebuild's official flow (or original WebView flow for research-only build). | Sign-in UI opens; cancel returns cleanly with no account state; successful sign-in shows account/library with correct profile and benefits; session/token stored securely (no plaintext tokens in logs/prefs); account card updates. | NOT TESTED |
| T-1702 | Open library tabs: History, Watch Later, subscriptions, liked videos, playlists/mixes (those implemented); scroll/paginate; select items. | Each list loads/caches from authenticated source; paging works; item selection plays correct video/playlist (unless removed/private); empty/zero-item lists show empty state; sign-out state prompts login. | NOT TESTED |
| T-1703 | As signed-in user toggle Like on a test video, add/remove Watch Later, subscribe/unsubscribe a test channel; also repeat offline. | Signed-in online actions update UI/state after success and persist after refresh; offline/failure reverts optimistic UI and shows error (no fake success); duplicate rapid taps produce one request. | NOT TESTED |
| T-1704 | On a video with comments enabled post a comment/reply; test empty/too-long comment; open a video with comments disabled. | Valid comment sends and appears/pending state resolves with feedback; empty/overlong rejected with inline limit; disabled comments shows explanation and no composer; abusive content handling follows policy/law. | NOT TESTED |
| T-1705 | Toggle Restricted mode ON, confirm warning/restart prompt; relaunch; search/browse; toggle OFF. | Setting persists and applies after restart; restricted-mode explanation "No filter is 100% accurate" shown; mature content hidden/filtered as far as source allows; disabling restores; no crash if source ignores filter. | NOT TESTED |
| T-1706 | Sign out while library open/downloads exist; revoke token server-side and restore online. | Sign-out clears account tokens/personal cached lists (not local downloaded files/tasks); UI returns to sign-in CTA; revoked/expired token triggers re-auth prompt, no crash, no data corruption. | NOT TESTED |
| T-1707 | While offline or with auth token expired, open library and attempt like/subscribe/watch later. | Clear sign-in/offline/error message with retry; no crash/blank; actions are not falsely queued as success; local playback/download features remain reachable. | NOT TESTED |
| T-1708 | Use entire app signed out (shell, search, playback, download, Files, Vault, cleaner, WhatsApp, settings). | All account-independent features work without Google login; only account-scoped screens/actions show sign-in prompt; no mandatory login wall. | NOT TESTED |
| T-1709 | Security check on login flow: verify no JS bridge/cookie scraping of Google login in rebuild; redirect URI/state validated; tokens in Keystore/encrypted storage; sign-out revokes. | Rebuild uses official OAuth/Custom Tabs/API; no `_VideoEnabledWebView`-style interface injected into accounts.google.com/YouTube login; callback state mismatch rejected; tokens absent from screenshots/logs/plain prefs; revocation works. | NOT TESTED |
| T-1710 | Account/action data under interview: clear app data/sign-out, inspect caches for personal library leftovers. | Personal library caches/history tokens cleared appropriately; local device downloads/history remain per delete policy; no leftover auth cookies. | NOT TESTED |

---

## 19. Online Config, Self-Upgrade, Ads/Privacy & Feedback (T-18xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1801 | Against mock config server serve valid, partial, malformed JSON, oversized payload, then no network; launch/refresh app. | Valid config applies title/tab/site/flag changes; partial/unknown fields fall back per-field; malformed/oversized rejected without crash; offline uses last valid cache/bundled defaults; no remote code execution. | NOT TESTED |
| T-1802 | On test build trigger `CHECK_ONLINE_CONFIG`/self-upgrade schedule, observe WorkManager/JobScheduler and reboot device. | Periodic work runs with constraints/backoff; no duplicate concurrent fetches; work reschedules after reboot; failure retry doesn't drain battery; config timestamp/ETag/cache consistent. | NOT TESTED |
| T-1803 | Trigger Check for updates with mock server: latest version, optional update, mandatory update, server error/offline. | Latest → "newest version" feedback; optional → NormalUpdateActivity/dialog with version copy; mandatory → ForceUpdateActivity blocking non-dismissible; error/offline → clear retry/error, no crash. | NOT TESTED |
| T-1804 | Proceed with optional update download; test progress/background/rotation/network loss; verify storage error with low space and missing link. | Progress updates; download survives background/rotation per task policy; network/storage/link errors show clear messages with retry; success shows "Update download succeeded." state then install prompt; no corrupted file install. | NOT TESTED |
| T-1805 | Force-update scenario: set min supported version; try Back/dismiss/relaunch/offline; complete update to new version. | Old version blocked with no bypass to normal app (Back exits app or stays on force screen); offline offers retry/exit, not infinite crash loop; after installing supported version, normal shell opens. | NOT TESTED |
| T-1806 | Serve tampered update APK (wrong signature), wrong package, downgraded versionCode, corrupted hash; then valid signed-on-your-key test APK. | Tampered/wrong package/downgrade/corrupt rejected with visible error and no installer launch (rebuild security requirement); valid APK prompts system installer; no silent install; installed version updates appropriately. | NOT TESTED |
| T-1807 | Revoke "Install unknown apps" permission for app; trigger update install; then grant and retry. | Denied shows guidance to allow unknown sources for this app; no crash; after grant, package-installer prompt appears; canceling installer leaves current app/data intact and update state resumable. | NOT TESTED |
| T-1808 | Ads/privacy: fresh install with mock ad SDK/consent UI; reject consent, accept consent, later withdraw; inspect SDK init/storage requests and privacy settings. | Ads/analytics/tracking SDK init gated per policy/consent; rejected → non-personalized/no tracking; Ad-ID reset and collection disable actions work and persist; consent stored with timestamp/version; no vendor IDs from original APK reused. | NOT TESTED |
| T-1809 | Simulate ad-enabled placements: rewarded pre-download/status gate (complete/cancel/fail), interstitial/splash, native ad row, cleaner upsell/ad redirect. | Ads labelled and dismissible when non-rewarded; rewarded flow grants only on SDK completion; cancel/fail does not soft-lock and follows fallback; outside-tap closes wrapper; no unexpected background redirect/permission prompt; app works offline/no-fill. | NOT TESTED |
| T-1810 | Force ad SDK no-fill/init failure/crash isolation; run downloads/player/cleaner/status saver. | All core features still work; no crash loop/ANR; ad containers collapse cleanly; no stuck wrapper/spinner; logs contain no secrets. | NOT TESTED |
| T-1811 | Feedback form: submit empty, too-long input, add and remove an image, send valid ticket offline and online, double-tap send, trigger server rate-limit. | Empty/over-limit blocked with char counter/errors; attachment added/removed and uploads correctly; send disables while pending; offline preserves draft with retry (or clearly retains text); success confirmation; rate-limit message "sent too frequently" appears; no duplicate tickets. | NOT TESTED |
| T-1812 | Receive/simulate support reply in message center/push; open conversation; discard a draft. | Reply appears/unread count updates; tapping opens ticket with back to app; "Discard feedback?" confirms before losing draft; no cross-user ticket leakage. | NOT TESTED |
| T-1813 | Attach a large/unsupported file and inspect shared support data/permissions before send. | Unsupported/oversized attachments rejected clearly; only intentionally attached files shared; no clipboard/logcat/PII auto-attached without consent; draft text visible/editable. | NOT TESTED |
| T-1814 | Toggle every remote-driven feature after clearing config cache (fallback mode), then load config remotely. | App remains fully functional on defaults; once valid config loads, supported UI changes apply without crash; unsupported/experimental flags off by default. | NOT TESTED |

---

## 20. Deep Links, Shares, Exported Entry Points & Edge Errors (T-19xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-1901 | From another app/adb launch deep links: `app://speeddial`, `app://credits`, `snaptube://deeplink?...`, test HTTPS app-link hosts (your verified domains), and `WEB_SEARCH`/VIEW http(s) link; test cold and warm app. | Correct target opens (Sites/Credits/landing/browser/download); URL params handled safely; back returns sensibly; if app already running, existing instance routes via onNewIntent without duplicate shell. | NOT TESTED |
| T-1902 | Send malformed/deeply nested/oversized URI, missing `url` param, `javascript:`, `file://`, `intent://`, unknown scheme and unknown host. | Rejected safely or routed to browser/home without executing privileged intent/local file access; no crash/ANR; fallback is usable; logs sanitised. | NOT TESTED |
| T-1903 | Share text containing one URL, multiple URLs, no URL, and non-ASCII text from a test app to `ActionSendDispatchActivity` (cold/warm). | URL extracted/validated (first valid or documented choice), then download/search flow displayed for confirmation; no URL → explanatory screen/message; no auto-download without user consent; no crash. | NOT TESTED |
| T-1904 | Share one and multiple image/video `content://` URIs to `LockFromSendActivity`; locked vault, no password, cancel, partial invalid URI. | Password gate appears; cancel/back preserves source files; valid items copied into encrypted vault and source handling follows documented move/copy semantics; invalid items reported; no leaked plaintext/temp outside vault. | NOT TESTED |
| T-1905 | Invoke exported `LocalMediaPreviewActivity`/`ImagePreviewActivity` with granted, ungranted, revoked and unsupported content URIs. | Granted compatible URI previews/plays; ungranted/revoked → access error, no crash; unsupported MIME → clear message; arbitrary filesystem paths rejected. | NOT TESTED |
| T-1906 | From a separate test app/adb, send protected/internal actions to `TaskReceiver` and exported receivers (`MediaMountReceiver`, `MediaScannerReceiver`, `AppFirstStartReceiver`, `NotificationTimeoutReceiver`, `InstallResultReceiver`, `StaticAppInstalledReceiver`, `ReceiverDelegate`, `CarrierReceiver`). | Internal task/action receivers cannot be triggered externally; exported system-event receivers validate action/extras and don't perform destructive actions (install/delete/fake cleaner/update) from forged broadcasts; no crash. | NOT TESTED |
| T-1907 | From a separate test app query exported providers `SnaptubeExportedProvider`, `UDIDProvider`, `PPSECProvider` (and own `GenericFileProvider` with traversal paths). | Rebuild: sensitive providers unexported or protected by signature permission, return no device IDs/tasks to arbitrary callers; FileProvider serves only intended dirs and blocks `../` traversal; original exposure is a known finding. | NOT TESTED |
| T-1908 | Verify App Links with `adb shell pm get-app-links` / open HTTPS link from browser; test unverified link host. | Verified domains open directly in app without chooser; unverified/unsupported hosts open browser or chooser as designed; no hijack of unrelated links. | NOT TESTED |
| T-1909 | Share a downloaded video/audio/APK to a receiving test app; open in external player/browser; test device with no handler. | FileProvider/MIME correct, chooser opens and recipient reads; no handler/missing app shows message/chooser disabled gracefully; no file mutated. | NOT TESTED |
| T-1910 | Externally launch exported screens (`SpeedDialActivity`, `LandingActivity`, `CreditsActivity`, `OuterScanActivity`, `CleanDetailActivity`, `PhotoCleanDetailActivity`, exported previews) without prepared extras/permissions, then with valid extras. | Missing/invalid prereqs handled with defaults, permission prompts, or safe finish; no stack trace/exposed data; valid extras open intended screen; no bypass of Vault/password gates. | NOT TESTED |
| T-1911 | Send `EXPLORE_NAVIGATE`/notification-style extras (`url`, `tab_name`, `arg_init_tab`, `launch_from=notification_push`) from external caller with normal/unknown/unsafe targets. | Known safe tab/title routes open; unknown tab ignored; URL navigation restricted to browser safe flow; no arbitrary file/intent scheme loading; no crash. | NOT TESTED |
| T-1912 | Send attribution params (`utm_source`, `utm_campaign`) through share/deep link with analytics consent off/on. | Params accepted within limits; stored/forwarded only per consent policy; no PII leakage, no script injection into WebView, no effect on unrelated navigation. | NOT TESTED |
| T-1913 | Trigger `LinkHandleActivity` alias with each legacy domain (`fb.watch`, `fb.me`, `fb.audio`, TikTok/YouTube/Instagram links, snap links, `thedylink.com`) and unsupported links. | Supported links route to appropriate prompt/browser/landing; unsupported hosts rejected/opened safely without crash or wrong-app launch loop. | NOT TESTED |
| T-1914 | Stress: rapidly fire 20 deep links/share intents in succession; malformed intent while activity is not running. | No crash/ANR, only valid latest/first intent handled per policy, no stack of duplicate activities (singleTop/flags honored), foreground returns to sane state. | NOT TESTED |

---

## 21. Security, Privacy & Compliance Checks (T-20xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-2001 | Verify build signing/provenance: `apksigner verify --verbose`, `keytool` output, debuggable flag, release build config; compare test build identity to spec. | Release build signed with own modern key (RSA ≥2048/EC P-256, SHA-256), not debuggable, no test cert/keys; manifest package/version expected; baseline APK unchanged after all tests if used as reference. | NOT TESTED |
| T-2002 | Network security test with test backend and proxy: attempt HTTP, HTTPS, TLS errors, user-installed CA, certificate pinning if specified. | Release build blocks cleartext HTTP (`NetworkSecurityPolicy.isCleartextTrafficPermitted()` false; HTTP request fails) except explicit debug/test config; HTTPS validates certs; no staging endpoints; no embedded sensitive secrets; user-CA handling per policy. | NOT TESTED |
| T-2003 | Attack-surface test from separate app: enumerate exported activities/services/receivers/providers; try starting exported ad/internal services, exported `FcmService`/`AdRedirectService`, providers, receivers. | Only least-privilege exported components exist; ad/internal services not exported or protected; exported shares/links validated; no callable component performs background data exfiltration, install, or ad redirects from third-party invocation. | NOT TESTED |
| T-2004 | Query FileProvider with valid and traversed paths (`../`, encoded variants, `root-path` attempts) for allowed dirs. | Only configured download/share dirs accessible; traversal/other app-private files denied (SecurityException/FileNotFound); URI grants scoped/read-only where appropriate. | NOT TESTED |
| T-2005 | WebView security lab: load malicious test pages attempting JS bridge calls, `file://` access, mixed content, `intent:` redirect, cookie theft, `addJavascriptInterface` abuse. | JavaScript bridge not exposed to untrusted origins (or absent); file access disabled; mixed content never allowed; external scheme navigations blocked/confirmed; cookies/tokens not accessible; Safe Browsing enabled where available. | NOT TESTED |
| T-2006 | At-rest inspection on rooted test build: pull shared_prefs/databases/files, search for vault plaintext/password/hashes, auth tokens, clipboard/URL secrets, logs. | No plaintext vault media/password/token in prefs/DBs/logs; vault encrypted with Keystore-derived key; auth tokens encrypted; logs redact secrets/PII; temp caches cleaned after operations. | NOT TESTED |
| T-2007 | Static secrets scan of rebuilt APK/resources/assets/strings/native libs/git repo. | No private API keys, vendor SDK secrets, admin/backdoor strings, test credentials, private endpoints or copied original assets/certs embedded; keys delivered securely at build/runtime as appropriate. | NOT TESTED |
| T-2008 | Clipboard/notification privacy test: copy unique tokens/passwords and use download/status features; inspect logcat and notifications/lockscreen. | Clipboard content not logged/persisted outside one-shot handling and never included in analytics; notifications hide sensitive titles on secure lockscreen if configured; no clipboard reads in background. | NOT TESTED |
| T-2009 | Data lifecycle: create downloads/history/vault/auth/cleaner history; clear app data; inspect storage and reinstall; inspect backup configuration. | `allowBackup=false` or backup rules exclude vault/tokens/SQLite with personal data; clear data/reinstall removes everything; no world-readable files in app-private dirs; deletion is complete. | NOT TESTED |
| T-2010 | Consent/privacy controls with test ad SDK: inspect outbound requests/IDs before consent, after accept, after withdraw/reset Ad-ID/disable statistics. | No tracking/ad ID sent before required consent; opt-out calls SDK/Ad-ID APIs and persists; ad requests become non-personalised/limited; link to privacy policy/Ad-ID screen works; no hidden background fingerprinting. | NOT TESTED |
| T-2011 | Manifest permission audit and denial tests: compare declared permissions to features; disable each optional special access. | No unnecessary dangerous permissions (camera/mic/location/contacts) for core features; all-files/usage/overlay/package queries justified and feature degrades with inline guidance; uses clearing `targetSdk` requirements correctly. | NOT TESTED |
| T-2012 | Auth security test (if account feature implemented): inspect OAuth redirect/state/PKCE, token storage, logout, expired token, account switch. | Official OAuth flow only; state/redirect validated; tokens encrypted/Keystore, absent from logs; logout revokes/clears; expired token prompts re-auth; no WebView scraping of Google credentials. | NOT TESTED |
| T-2013 | PendingIntent/intent redirection test: inspect mutability/flags and explicit intents; try injecting intents via notification/share/deep link. | PendingIntents immutable (or mutable only where required with explicit component), explicit, least privilege; extra intents not accepted by exported components; no hijack of download/install/vault flows. | NOT TESTED |
| T-2014 | Deep-link phishing/open-redirect test: links with encoded URLs, double redirects, mixed scripts, credentials, `@` hosts, internationalised domains; attempt navigate WebView to local/unsafe schemes. | Only intended HTTPS destinations opened; redirects revalidated at each hop; no `file:`/`javascript:`/`intent:` loads; external intents require confirmation; no open redirect via app's landing; invalid links don't crash. | NOT TESTED |
| T-2015 | Screenshot/recents/lockscreen privacy test for Vault, private downloads, notifications, and auth screens. | Vault/private previews blank or protected in recents/screenshots; notifications don't expose vault content; sensitive fields masked; screen returns to auth after configured timeout. | NOT TESTED |
| T-2016 | Abuse/rate-limit tests: feedback, login, Vault password, ad reward callbacks, deep-link loops, auto-retry storm. | Server/client rate limits enforced; Vault unlock throttled; ad rewards validated server/SDK side only once; retries back off; no resource exhaustion or bypass after app restart. | NOT TESTED |

---

## 22. Performance, Stability & Memory (T-21xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-2101 | Measure cold start (force-stop then `am start -W`) 10× on mid-range reference device API 29/33/35; inspect StrictMode/logcat. | Median cold start under target (≤2 s typical mid-range) and no main-thread disk/network/DB operations; no ANR; startup improves/does not regress against baseline; record actual numbers. | NOT TESTED |
| T-2102 | Measure warm start/resume from Recents and from deep link; profile Application init and first frame. | Warm resume responsive (<500 ms typical); no duplicate initialisation/services on resume; deep link shows target/loader promptly; jank-free. | NOT TESTED |
| T-2103 | Scroll Download feed/search results and large Files list 30 s; capture frame stats/jank and GPU overdraw. | Stable frame rate without sustained jank, main-thread stalls, or overdraw; thumbnails load/downsample asynchronously with placeholders; no janky recycle leaks. | NOT TESTED |
| T-2104 | Laptop/Profiler memory: open/close 20 screens, open multiple tabs, view large images, play video, then background; test low-memory/trim and OOM behavior. | Memory stays bounded and returns near baseline after navigation closes; hidden players/WebViews/bitmaps released; `onTrimMemory` obeyed; no OOM/ANR on largeHeap; LeakCanary or heap dump shows no Activity/View leaks. | NOT TESTED |
| T-2105 | Download 1 GB file with pause/resume and low speed limit; monitor CPU, network, battery, UI smoothness, DB writes. | Throughput/limit honored; CPU/battery normal; UI responsive while browsing during download; progress/DB writes batched (no 200 ms wake storms); no ANR after abort. | NOT TESTED |
| T-2106 | Idle battery test overnight with no tasks vs active background audio/download; use `dumpsys batterystats`/JobScheduler. | Idle: no active FGS/wakelocks/alarms beyond scheduled work, minimal battery drain; active: stops FGS when finished, releases wakelocks/players; Doze behavior acceptable. | NOT TESTED |
| T-2107 | Network efficiency: inspect request counts/cache headers on cold/warm start, config refresh, feed open, background config job; simulate offline. | Config/home data cached with ETag/TTL; no frequent redundant calls; offline uses cache and no retry storm; gzip/HTTP2 where supported; images cached/downsampled. | NOT TESTED |
| T-2108 | Download tab active with 10 tasks: measure UI frame rate/notification update rate and DB writes over 60 s. | UI remains responsive; progress/notification updates throttled (~≤2 UI updates/s, DB batched) while accurate; no ANR/jank or excessive CPU. | NOT TESTED |
| T-2109 | Stress cleaner/photo scan on 5,000-photo/1,000-file test library; measure time, memory, cancel response. | Scan uses background workers, bounded memory, progress updates; cancel stops promptly; no ANR/OOM; duplicate detection completes within reasonable time for size. | NOT TESTED |
| T-2110 | Monkey/stability test (10+ min random taps/rotations/back/network toggles) across main flows. | No crashes, ANRs, stuck dialogs, or service leaks; recovery screens work; report crash/ANR counts (target zero for P0 flows). | NOT TESTED |
| T-2111 | Repeated playback start/stop and file tab navigation 50×; check player service/notification and heap. | No ghost players/audio, service/notification removed after stop, no memory growth/leak; playback starts within reasonable time each try. | NOT TESTED |

---

## 23. Compatibility, Accessibility & Internationalisation (T-22xx)

| ID | Test / Steps | Expected result | Status |
|---|---|---|---|
| T-2201 | Install/launch/run smoke suite on E1–E7: API 21/22, 24–27, 29, 30–32, 33, 34, 35/36 ARM devices. | Core P0 flows (launch, tabs, search, playback, download, files, settings) work or degrade explicitly per API; no startup crash/native load failure on supported arm ABIs. | NOT TESTED |
| T-2202 | Install on x86_64 emulator without ARM translation (or document inability); run smoke test. | Original: only ARM native libs → expected incompatibility for native-dependent features; rebuild: either no native-only requirements or clear unsupported message; no misleading silent failure in core flows. | NOT TESTED |
| T-2203 | On API 21–28 with legacy storage, grant READ/WRITE_EXTERNAL_STORAGE and run downloads, file list, save status, vault lock/unlock, cleaning. | Runtime storage permission flow works; files save to chosen paths; File tab/gallery update; no SAF-only dead ends on legacy OS. | NOT TESTED |
| T-2204 | On API 29 with legacy flags and API 30+ without legacy, check storage behavior after migrating from older install. | Legacy data/paths remain reachable or migration prompt works; no crash/duplicate files; app explains scoped-storage changes and uses valid destination access. | NOT TESTED |
| T-2205 | On API 30–32 grant `MANAGE_EXTERNAL_STORAGE` via Settings flow; deny and retry; change download path; operate SD card. | Settings screen opens correct all-files access page; return refreshes status; features work when granted, show context-aware guidance when denied; SD mounts handled. | NOT TESTED |
| T-2206 | On API 33+ test notification permission and granular `READ_MEDIA_IMAGES/VIDEO/AUDIO` behavior for file list, photo clean, status saver, downloads. | App requests correct granular permission at context or explains; partial grant shows only allowed media; denial doesn't crash; saved downloads visible via own/MediaStore queries. | NOT TESTED |
| T-2207 | On API 34+ run download FGS, media playback FGS, floating window, cleaner/toolbar/clipboard/config special-use services under background start limits; inspect `dumpsys activity services`. | Correct FGS types/properties declared and used; foreground start within allowed window works; background restriction/timeouts handled with graceful retry/stop, no `ForegroundServiceStartNotAllowedException` crash; `specialUse` justified. | NOT TESTED |
| T-2208 | On API 35/36 device verify edge-to-edge insets on shell, dialogs, player, bottom tabs; predictive back; and 16KB page-size compatibility for any native libs. | Content not obscured by status/nav bars/cutouts; IME resizes forms; back gesture/button work; app launches and core flows work on 16KB-page device (native libs aligned or none). | NOT TESTED |
| T-2209 | Test large-screen/foldable/tablet and multi-window/PiP rotations; split-screen. | Layouts adapt/scale without clipped controls; player/PiP handles window resizing; orientation state preserved; no crash on configuration change/fold/unfold. | NOT TESTED |
| T-2210 | SD card mount/unmount/remount while on settings, File tab, and with active task; observe receivers and notifications. | App detects events and refreshes volumes/states; active task pauses/errors with guidance; no crash; path invalidations handled; notifications update. | NOT TESTED |
| T-2211 | OEM matrix smoke: Huawei/Honor (HMS permissions), Xiaomi, Samsung, Oppo/Vivo; test install-unknown-apps, restricted settings, battery savers, FGS. | App guides user through OEM-specific settings where needed; no crash/false success; core features degrade gracefully with clear messages; OEM permissions absent paths don't break app. | NOT TESTED |
| T-2212 | TalkBack accessibility: navigate shell tabs, tools grid, search, browser, player controls, Vault, cleaner, dialogs; verify labels/roles/states and focus order. | Every icon/button has meaningful label; selected/checked/disabled/expanded states announced; focus order logical; custom player/surface/drag-sort exposes accessible actions; can complete core flow without sight; no unlabeled "Button". | NOT TESTED |
| T-2213 | Accessibility display: 200% font scale, large display size, high contrast/dark mode; measure touch targets and contrast. | Text wraps/scrolls without overlapping or cutting essential values; 48dp min touch targets; contrast meets WCAG AA for text/controls; dark palette legible; dialogs scroll. | NOT TESTED |
| T-2214 | Localisation: switch through detailed locales incl. Bengali, Arabic (RTL), German (long words), Japanese; inspect all main screens, errors, dialogs, share/notification text. | Strings translated/fallback without key names or truncation; RTL mirrors layouts/icons appropriately; format placeholders (`%1$s`, plural) correct; dates/numbers localised; no layout mirror bugs. | NOT TESTED |
| T-2215 | With system animations off/reduce motion and with Lottie disabled, open Search home, Vault setup, transitions. | Static fallbacks display; no blank logos/backgrounds; transitions remain understandable; no crash; animation does not block critical dialog controls. | NOT TESTED |
| T-2216 | Screen reader live updates during download/scan/playback and error toasts/snackbars; test rapid updates. | Progress/status changes announced politely/coalesced without flooding/noisy spam; completion/errors announced once and actionable; controls remain reachable. | NOT TESTED |
| T-2217 | Network condition matrix: offline, high latency, packet loss, 2G throttled, captive portal, Wi-Fi↔cellular switching. | Clear loading/offline/timeout/retry states across tabs/search/browser/player/download; timeouts return control; switching doesn't crash or corrupt state; no infinite spinners. | NOT TESTED |
| T-2218 | Time/locale edge cases: Arabic RTL, Bengali numerals if applicable, 12/24h, timezone changes, device date shift for trash retention. | Dates/sizes/speeds render correctly; retention uses robust timestamps; notifications/history order logical; no negative durations or crash. | NOT TESTED |

---

## 24. Known Limitations & Unverified Functionality

> **Execution status:** No test in this checklist has been executed against a running app. All 335 items remain `NOT TESTED`. The items below are the known limits of the static analysis and the runtime unknowns they create; they explain why many expected results mention exact wording/layout to verify and why screens without verified layout XML are not described pixel-by-pixel.

| # | Limitation / Unverified area | Evidence label | Detail / impact | Tests that will resolve |
|---|---|---|---|---|
| L1 | No device, emulator or ADB during analysis | `BLOCKED` (analysis environment) | No screenshots, live UI hierarchy, animation timing, real font rendering, dark palette, touch behaviour, logcat/ANR/battery measurements, or install/upgrade behaviour could be captured. | All groups; especially T-01xx, T-02xx, T-07xx, T-21xx, T-22xx |
| L2 | Server contracts not accessed | `UNKNOWN` | Online-config schema/interval, home feed and search APIs, push payload schema, self-upgrade manifest, plugin/patch distribution, feedback backend and account endpoints were not observed. | T-03xx, T-09xx, T-12xx, T-17xx, T-18xx |
| L3 | Extraction/plugin and JS media-sniffing internals obfuscated | `PARTIALLY VERIFIED`/`UNKNOWN` | Existence of extractor/plugin packages, task types, JS interface and URL/format strings is verified; exact per-site quality ladders, DRM/login handling, detection heuristics and plugin protocol are not. | T-04xx, T-07xx, T-09xx |
| L4 | Vault cryptography/recovery backend not verified | `UNKNOWN` | Password-setup/email-verification strings and vault UI/activities are verified; hashing/KDF, file encryption vs. hidden storage, auto-lock timeout, wrong-password throttling, email verification protocol and backup folder path are not. Rebuild requirements in `MASTER_SPEC.md` §17.2 are normative improvements. | T-13xx, T-20xx |
| L5 | Vault/cleaner/feedback/account sub-screen layouts not all resolved | `PARTIALLY VERIFIED` | Several layouts are obfuscated or not all resources were enumerated (e.g., cleaner home, some Vault content pages, exact feedback/account UIs, toolbar notification layout). Behaviour derives from classes/strings/config IDs, not rendered screens. | T-13xx, T-15xx, T-16xx, T-17xx, T-18xx |
| L6 | WhatsApp status directory and storage-policy behaviour | `PARTIALLY VERIFIED`/`UNKNOWN` | Status saver classes, rationale and save flow exist; exact directories across WhatsApp/WhatsApp Business and Android versions, and behaviour under scoped storage without all-files access, are not verified. | T-14xx |
| L7 | Notification channel importance/group details and toolbar actions | `PARTIALLY VERIFIED` | Channel IDs, prefs and main download notification group/content strings are verified; exact importance levels, per-channel behavior, toolbar notification layout and dismissal/recreate behavior are not. | T-12xx |
| L8 | Self-upgrade integrity checks and install handoff | `PARTIALLY VERIFIED`/`UNKNOWN` | Update activities, strings, task types and install flows exist; update server auth, signature/hash verification, min-version policy and failure handling were not executed. Rebuild must verify signature/hash (T-1806). | T-18xx |
| L9 | Ads mediation/consent gating and rewarded placements | `PARTIALLY VERIFIED`/`UNKNOWN` | Ad SDKs, DBs, privacy prefs and reward strings are present; exact placements, consent sequence, ad reward validation and fallback behavior on no-fill/failure are not traced end-to-end. Embedded vendor keys/IDs were observed but are intentionally not reproduced; tests must use your own test IDs. | T-09xx, T-14xx, T-18xx |
| L10 | YouTube login/session implementation | `PARTIALLY VERIFIED`/`UNKNOWN` | WebView JS bridge, sign-in interception classes, cookie pref and library strings exist; current Google policies may block WebView sign-in. Rebuild requirement is official OAuth/API; original flow detail is not documented as a reusable design. | T-17xx, T-20xx |
| L11 | Offline/nearby transfer, credits/referral and cross-promo details | `UNKNOWN` | Strings mention offline transfer ("Data-free! Offline transfer", "Fast transfer: 10X faster"), `CreditsActivity`/`LandingActivity` exist; actual feature/backend/flow was not traced. Rebuild may omit or implement separately. | T-19xx (T-1910), T-16xx |
| L12 | Dark theme values and Lottie content | `PARTIALLY VERIFIED`/`UNKNOWN` | `values-night`/`drawable-night` resources and Lottie views exist, but exact dark token palette and animation content/timing are not enumerated; static/fallback behavior must be tested on device. | T-02xx, T-16xx, T-22xx |
| L13 | Database schemas beyond verified tables | `PARTIALLY VERIFIED`/`UNKNOWN` | Verified: `taskinfo`, Room `history`/`user_sync`/`offline_video`/`BannerExposureRecord`; browser history/bookmark/vault media (`Ke2`)/ad DB details are not fully extracted. UI behaviour tests therefore focus on outcomes, not exact original schema. | T-05xx, T-06xx, T-13xx |
| L14 | Full JADX run incomplete; obfuscated code | `PARTIALLY VERIFIED` | Full decompilation stopped at ~63% (11,499/18,229 classes); targeted single-class decompilation and smali covered core screens/services. Some SDK/obfuscated paths remain unread, so edge-case/error branches may be incomplete. | All; add exploratory tests during execution |
| L15 | Original APK is a third-party product and may change server-side | `UNKNOWN` | Behaviour may depend on remote flags/experiments and server-side enforcement; test builds should use mock/test backends. Any security/compliance findings remain static observations; do not treat them as permission to reuse proprietary components. | T-18xx, T-19xx, T-20xx |
| L16 | Build/runtime environment prerequisites for tests | `BLOCKED` until provisioned | Running all items requires physical devices across API levels (or representative subset), a mock/test backend, mock ad SDK/consent setup, test accounts, a rooted/test build for at-rest checks, and network capture tooling. Until provisioned, execution items stay `NOT TESTED` or `BLOCKED` with reason. | Entire checklist |

### 24.1 Static facts that are confirmed (not substitutes for dynamic tests)
- APK present, readable and untouched at analysis time; size/SHA-256 as in header; `manifest`/resource/class/asset inventory per `MASTER_SPEC.md`.
- Original package has 5 DEX files, resource table with 1,051 layouts and 89 locale configs, native libs only for `arm64-v8a` and `armeabi-v7a`.
- Component/permission inventory includes exported entry points and cleartext-traffic configuration as security findings (see `MASTER_SPEC.md` §17).
- **No** feature screenshots, UI tree dumps, runtime network traces or crash-free session results exist yet; do not claim any `PASS` until this checklist is actually executed.

---

## 25. Traceability: Functional Groups → Test Groups

| Functional group (`FUNCTIONAL_SPEC.md`) | Covered by checklist groups |
|---|---|
| F0 Global (launch, permission gate, theme/locale, errors) | T-01xx, T-19xx, T-20xx |
| F1 Launch, onboarding & permissions | T-01xx |
| F2 App shell & bottom navigation | T-02xx |
| F3 Download tab home, feed, social/paste, batch FAB | T-03xx, T-09xx, T-12xx |
| F4 Search (recent/hot/mixed/voice/URL) | T-03xx, T-06xx (local search) |
| F5 Browser & WebView | T-04xx |
| F6 Video sites, bookmarks & history | T-05xx |
| F7 Video playback | T-07xx |
| F8 Playback modes/background/PiP/media controls | T-08xx, T-12xx |
| F9 Format selection & download confirmation | T-09xx |
| F10 Download queue/execution/pause/resume/conversion | T-10xx, T-11xx |
| F11 Notifications, push, toolbar, clipboard, background jobs | T-12xx |
| F12 File tab, downloaded files & local media | T-06xx, T-08xx |
| F13 Vault | T-13xx |
| F14 WhatsApp Status Saver | T-14xx |
| F15 Cleaner, boost, app manager, photo clean | T-15xx |
| F16 Tools tab & settings | T-16xx |
| F17 YouTube account & library | T-17xx |
| F18 Online config, self-upgrade, ads/privacy, feedback | T-18xx |
| F19 Deep links, shares, exported entry points, credits | T-19xx, T-20xx |
| F20 Cross-cutting acceptance (persistence, security, a11y, performance, compatibility, authenticity) | T-20xx, T-21xx, T-22xx |

### 25.1 Test group counts and baseline status

| Group | Area | Tests | `NOT TESTED` | `PASS` | `FAIL` | `BLOCKED` | `NOT APPLICABLE` |
|---|---|---|---|---|---|---|---|
| `T-01xx` | Launch, onboarding & permissions | 14 | 14 | 0 | 0 | 0 | 0 |
| `T-02xx` | App shell & bottom navigation | 12 | 12 | 0 | 0 | 0 | 0 |
| `T-03xx` | Download tab, home & search | 15 | 15 | 0 | 0 | 0 | 0 |
| `T-04xx` | Browser & WebView | 18 | 18 | 0 | 0 | 0 | 0 |
| `T-05xx` | Video sites, bookmarks & history | 11 | 11 | 0 | 0 | 0 | 0 |
| `T-06xx` | File tab & local media | 18 | 18 | 0 | 0 | 0 | 0 |
| `T-07xx` | Video playback | 17 | 17 | 0 | 0 | 0 | 0 |
| `T-08xx` | Playback modes/background/PiP | 13 | 13 | 0 | 0 | 0 | 0 |
| `T-09xx` | Format selection & confirmation | 14 | 14 | 0 | 0 | 0 | 0 |
| `T-10xx` | Download queue/execution/storage | 20 | 20 | 0 | 0 | 0 | 0 |
| `T-11xx` | Completion/conversion/history | 15 | 15 | 0 | 0 | 0 | 0 |
| `T-12xx` | Notifications/push/background | 15 | 15 | 0 | 0 | 0 | 0 |
| `T-13xx` | Vault | 18 | 18 | 0 | 0 | 0 | 0 |
| `T-14xx` | WhatsApp Status Saver | 16 | 16 | 0 | 0 | 0 | 0 |
| `T-15xx` | Cleaner, boost, app manager, photo clean | 20 | 20 | 0 | 0 | 0 | 0 |
| `T-16xx` | Tools tab & settings | 16 | 16 | 0 | 0 | 0 | 0 |
| `T-17xx` | YouTube account & library | 10 | 10 | 0 | 0 | 0 | 0 |
| `T-18xx` | Online config, self-upgrade, ads, feedback | 14 | 14 | 0 | 0 | 0 | 0 |
| `T-19xx` | Deep links, shares, exported components, edge errors | 14 | 14 | 0 | 0 | 0 | 0 |
| `T-20xx` | Security, privacy & compliance | 16 | 16 | 0 | 0 | 0 | 0 |
| `T-21xx` | Performance, stability & memory | 11 | 11 | 0 | 0 | 0 | 0 |
| `T-22xx` | Compatibility, accessibility & i18n | 18 | 18 | 0 | 0 | 0 | 0 |
| **Total** | **All areas** | **335** | **335** | **0** | **0** | **0** | **0** |

Counts above are generated from the checklist rows; update this table after each execution cycle.

---

## 26. Execution Readiness, Exit Criteria & Sign-off

### 26.1 Prerequisites before first execution cycle
1. Provision at least E3 (API 29), E5 (API 33) and E7 (API 35/36) ARM64 devices plus one API 23/26 device; optionally emulator/cloud devices for remaining API levels. Record exact models/builds in the Execution Record.
2. Prepare a clean test build of the rebuild (or, for original-behaviour verification only, a disposable research device with a separate test profile; never use production accounts or real personal media).
3. Stand up mock/test backends for online config, feed/search (or owned test sources), self-upgrade manifest/APK signed with your test key, push/FCM test project, feedback provider test project, and ad SDK test mode with consent controls.
4. Prepare test media/accounts and test scripts for at-rest inspection (rooted test build), network capture, logcat, `dumpsys notification/activity services`, frame/memory profiling, and TalkBack.
5. Re-verify APK/reference artefact hash if testing the original baseline; preserve original `/storage/emulated/0/REA/Snaptube.apk` unchanged throughout.

### 26.2 Exit criteria (definition of done for testing)
- All P0 flows (shell, Download tab search, playback, format selection, download queue incl. pause/resume/retry/convert, Files/mini player, download/playback notifications, storage/download settings, permission and error flows) are `PASS` on at least API 29, 33 and 35/36 ARM64 plus one API 23/26 device, or any deviation has an approved, documented product decision.
- P1 flows (browser tabs/incognito, sites/bookmarks/history, Vault, WhatsApp saver, cleaner/boost/app-manager/photo clean, background audio/PiP/floating window, notification settings, theme/language, feedback/legal) are `PASS` on the same baseline except explicit OEM/platform limitations documented as `NOT APPLICABLE`/known limitation.
- P2 features implemented per scope (official account API, ads/consent, self-upgrade, push, remote config, credits) pass their tests; business features intentionally omitted are recorded as out of scope in release notes rather than left failing.
- No open Critical/High defects; Security/Privacy group T-20xx passes (especially HTTPS-only release, exported component hardening, vault at-rest encryption, FileProvider scoping, consent gating, no embedded secrets).
- Accessibility: TalkBack core paths and 200% font scale pass; localisation spot checks (Bengali/RTL/long text) pass or gaps have owners/dates.
- Performance targets met or measured with accepted trade-offs; stability test shows zero crashes/ANRs in P0/P1 flows; test summary updated in §25.1 and defects closed/retested.
- No test row remains `NOT TESTED` for in-scope P0/P1 without a recorded waiver; `BLOCKED` items state blocker + owner + revisit date.

### 26.3 Sign-off record (complete after execution)

| Role | Name | Cycle/Build | Devices/APIs | Result (Pass with notes / Fail / Blocked) | Date |
|---|---|---|---|---|---|
| QA lead |  |  |  |  |  |
| Engineering lead |  |  |  |  |  |
| Product/Compliance |  |  |  |  |  |

### 26.4 Current conclusion
- **Tests executed:** 0 of 335.
- **Statuses:** 335 `NOT TESTED`; 0 `PASS`; 0 `FAIL`; 0 `BLOCKED`; 0 `NOT APPLICABLE`.
- **Reason:** Static reverse-engineering and specification only, with no runtime device/test backend available during document preparation.
- **Next action:** Execute tests starting with T-01xx/T-02xx (launch/shell) then T-10xx/T-11xx (core download), T-09xx, T-07xx, T-06xx, T-13xx–T-16xx, security/performance/compatibility; update row statuses and evidence links.

*End of TESTING_CHECKLIST.md*
