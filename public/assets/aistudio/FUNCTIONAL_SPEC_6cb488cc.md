# FUNCTIONAL_SPEC.md — Snaptube Interaction & Behaviour Specification

**Companion documents:** `MASTER_SPEC.md` (architecture, screens, data, security) · `TESTING_CHECKLIST.md` (verification tests)
**Target:** `/storage/emulated/0/REA/Snaptube.apk` — `com.snaptube.premium` 7.70.0.77069310 (`versionCode` 77069310), static analysis only.

> **How to read this document.** Each interaction specifies **purpose, trigger/input, behaviour, output/state changes, dependencies, errors/edge cases, implementation logic, evidence**. `VERIFIED` means the class/layout/string/permission exists in the decoded APK; runtime sequencing, visual rendering and server-dependent branches are `INFERRED` or `UNKNOWN`. No runtime test was possible (no device attached). A clean-room rebuild should use its own branding, assets, content sources and APIs. Do not reuse Snaptube's obfuscated code, vendor keys, private endpoints or extraction plugins.

**Evidence label legend:** `VERIFIED` · `PARTIALLY VERIFIED` · `INFERRED` · `UNKNOWN` (same meaning as `MASTER_SPEC.md` §0.1).

**Requirement identifiers:** `F<n>` feature group; `F<n>.<m>` interaction. Group-to-test traceability is in `MASTER_SPEC.md` §22 and test IDs `T-xx` in `TESTING_CHECKLIST.md`.

---

## 1. Global Interaction Rules

### F0.1 Launch, first frame and global state
- **Purpose:** Reach the home shell reliably on cold start, warm start and intent-driven start.
- **Trigger/Input:** Launcher tap (`MainExploreAlias` → `ExploreActivity`), launcher intent with extras, or one of the external actions in F19.
- **Observed/required behaviour:** `PhoenixApplication.onCreate` initialises app services (tasks/notifications, ads, push, self-upgrade, locale/theme); `ExploreActivity` (layout `0x7f0c01a3`) immediately installs `HomePageFragment` (layout `0x7f0c01c8`) with Download/File/Tools tabs. Pending intents are dispatched after the shell exists (`onNewIntent` re-routes tabs). [VERIFIED components/layouts; timing INFERRED]
- **Output/state changes:** Three-tab shell visible; selected tab 0 (Download); `KEY_LAUNCH_COUNT` incremented by `ExploreActivity`; optional first-launch language/update/permission prompts according to their own triggers.
- **Dependencies:** Application process alive; resources loaded for selected theme/locale; `HomePageFragment`, navigation graphs `0x7f100000`–`0x7f100003`.
- **Errors/edge cases:** Activity recreated with saved state (restore tab/sub-stack, do not duplicate fragments); process death mid-download (queue restored from `taskinfo` by services, F10/F11); corrupt/missing prefs fall back to defaults; debug/integrity guard in `ExploreActivity` can terminate the app with a debug-not-allowed message (literal in code; rebuild should not copy the guard).
- **Implementation logic:** Use a single launcher Activity with a container fragment; create bottom navigation after parsing initial intent; map navigation intents to tab index + nested route; defer non-critical SDK initialisation off the main thread.
- **Evidence:** `VERIFIED` `ExploreActivity`, `HomePageFragment`, layouts `0x7f0c01a3`/`0x7f0c01c8`; startup ordering `PARTIALLY VERIFIED` (single-class decompile + smali).

### F0.2 Permission gate (global)
- **Purpose:** Request only the access needed by the feature the user is invoking; keep the app usable when optional access is denied.
- **Trigger/Input:** Opening a feature that needs storage/all-files access, notifications, overlay, usage access, install-packages or package listing (mapping per interaction below).
- **Observed/required behaviour:** Show contextual rationale, then the platform request or the relevant Settings screen; on return re-check access and continue the pending action where possible. Storage denials render inline empty/permission states with an "Allow" action (seen in Files, WhatsApp, Vault, cleaner). Notification denial does not block downloads; overlay denial falls back to in-app/PiP playback where available. [VERIFIED string families + classes; exact sequencing INFERRED]
- **Output/state changes:** Permission state re-evaluated on resume; feature either continues, remains in a blocked explanatory state, or falls back.
- **Dependencies:** Manifest permissions (`MASTER_SPEC.md` §5.1); platform API level (legacy storage ≤32, `MANAGE_EXTERNAL_STORAGE` 30+, `POST_NOTIFICATIONS` 33+, granular media 33+).
- **Errors/edge cases:** "Don't ask again"/permanent denial → Settings shortcut, no repeated dialog loop; permission revoked while feature open → re-check before every I/O; SD card removed (F10); Android 13+ photo/video access differs from legacy storage; no crash on denial.
- **Implementation logic:** Central `PermissionCoordinator` returning suspend results; each feature stores a pending action and executes it after grant; on denial show rationale screen; never assume `MANAGE_EXTERNAL_STORAGE` is granted.
- **Evidence:** `PARTIALLY VERIFIED` (permission list + strings `0x7f11002a`, `0x7f11005c`, `0x7f11005f`–`0x7f110066`, `0x7f110409`–`0x7f110412`, `0x7f110525`, `0x7f110528`).

### F0.3 Theme, locale and configuration changes
- **Purpose:** Apply light/dark theme and in-app language without corrupting state.
- **Trigger/Input:** Settings → Theme (`setting_night_mode`: system/light/dark) or Homepage decoration; Language list; system dark-mode/locale change.
- **Observed/required behaviour:** Theme and locale preferences persist; activities declaring `configChanges` handle change in place, others are recreated. Language change may ask "Restart Snaptube to apply the new language?" and restart (string verified). 89 bundled locales incl. `bn`; optional language pack overlay. [VERIFIED resources/prefs/strings; exact restart mechanism INFERRED]
- **Output/state changes:** UI colors/day-night resources and strings update; selected option persisted; current navigation state should be preserved as far as the activity lifecycle allows.
- **Dependencies:** `ThemeChangeActivity`, `ThemeDayNightSettingFragment`, language fragments, `AppCompatDelegate`/resource configuration, `values-night` resources.
- **Errors/edge cases:** Missing/corrupt language pack → fall back to bundled locale; RTL switch; process death during restart; font scale large.
- **Implementation logic:** Store enum in DataStore/SharedPreferences; call `AppCompatDelegate.setDefaultNightMode` or recreate; for locale use per-app locales/restart prompt; follow system by default.
- **Evidence:** `VERIFIED` preference XML `0x7f150011`, strings, locale inventory; runtime use `INFERRED`.

### F0.4 Error and empty-state presentation
- **Purpose:** Every failed or empty operation gives a human-readable cause and a recovery action.
- **Trigger/Input:** Network failure, missing storage/permission, empty lists, extraction failure, playback failure, file missing, etc.
- **Observed/required behaviour:** Inline empty states, toast/snackbar or dialog with action ("Retry", "Allow", "Go to Settings", "Clean up", "Open now"). Destructive actions require confirmation ("This item will be deleted immediately. You can't undo this action."). [VERIFIED string catalogue in `MASTER_SPEC.md` §13.1]
- **Output/state changes:** Error state retained for the affected list/item; retry re-enters the operation; user can navigate away.
- **Dependencies:** Error mapping layer, task fail reasons, connectivity monitor, dialog/snackbar components.
- **Errors/edge cases:** Do not leak raw exceptions; do not show "success" when a save/delete failed; deduplicate repeated toasts; keep error state after rotation.
- **Implementation logic:** Sealed error types → user messages and actions; list adapters support Loading/Empty/Error/Content; one-shot events for snackbars/analytics.
- **Evidence:** `VERIFIED` literals; presentation mechanics `INFERRED`.

---

## 2. F1 — Launch, Onboarding & Permissions

### F1.1 First-run language selection
- **Purpose:** Let a new user choose UI language before using the app.
- **Trigger/Input:** First launch when the launch-language condition is met (mechanism not traced); `LaunchLanguageSettingActivity` exists (portrait, singleTop, theme `0x7f1201e8` translucent fullscreen).
- **Observed/required behaviour:** Present language list with suggested/bundled choices; confirmation applies selected locale and continues to the shell, restarting only if required. [Layout UNKNOWN; strings VERIFIED]
- **Output/state changes:** Locale persisted; launch-language marked complete (mechanism `UNKNOWN`).
- **Dependencies:** Locale list (`languages.json`, `country_languages.json`), resource configurations, preference store.
- **Errors/edge cases:** User cancels/back → keep system/default locale and continue; language not yet downloaded → bundled fallback; configuration change during selection.
- **Implementation logic:** Dedicated onboarding screen shown once; store BCP-47 tag; apply before inflating shell; support 89 locales or your own set.
- **Evidence:** `VERIFIED` activity + strings/resources; trigger and flow `UNKNOWN`/`INFERRED`.

### F1.2 Notification permission rationale
- **Purpose:** Explain value of notifications before/after asking on Android 13+.
- **Trigger/Input:** First relevant launch/settings state (`NotificationPermissionLoggerTask`, strings "Allow notification"/"Show it in the notification bar?"). Exact trigger timing `UNKNOWN`.
- **Observed/required behaviour:** In-app prompt/dialog with rationale and Allow/Don't allow; system request when permitted; denial leaves notifications off and all non-notification features working. Re-enable path via Settings (channel toggles/toolbar). [Strings VERIFIED; sequencing INFERRED]
- **Output/state changes:** Permission granted/denied recorded; channels created; notification settings rows reflect state.
- **Dependencies:** `POST_NOTIFICATIONS`, `NotificationPermissionLoggerTask`, notification settings (F16.4).
- **Errors/edge cases:** Android <13 no runtime permission; permanent denial → Settings shortcut; enabling downloads while denied → in-app progress only.
- **Implementation logic:** Request after a clear rationale at a contextual moment (e.g., before first download or in onboarding); keep download engine independent of permission; deep-link to app notification settings.
- **Evidence:** `PARTIALLY VERIFIED` strings `0x7f110528`/`0x7f110529`/`0x7f11052d`, task/receiver names; flow INFERRED.

### F1.3 Storage / all-files access guidance
- **Purpose:** Obtain access required to save downloads, list local media, clean storage, save WhatsApp statuses and use Vault.
- **Trigger/Input:** Entering a storage-dependent feature or action without access; choosing a download folder; selecting Save.
- **Observed/required behaviour:** Feature-specific explanation (e.g., "Allow files access to save downloaded files", "Allow files access to clean", "Allow storage access to show downloaded files", WhatsApp rationale, Vault lock prompt), Allow button, then platform dialog or Settings. After grant, re-scan/reload and continue. [Strings + empty states VERIFIED; exact API branches INFERRED]
- **Output/state changes:** Access state updated; lists rescanned; pending download/save proceeds.
- **Dependencies:** `READ/WRITE_EXTERNAL_STORAGE` (≤32), `MANAGE_EXTERNAL_STORAGE` (30+), media permissions on 33+, `MediaFileScanner`.
- **Errors/edge cases:** Denial or revocation mid-use → inline permission state, no crash; Android 11+ folder picker cannot grant arbitrary write outside SAF tree without all-files access; SD card unmounted → F10 error path.
- **Implementation logic:** Prefer MediaStore/SAF; if mirroring original model, check all-files access explicitly and guide to `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`; never rely only on legacy flags on 30+.
- **Evidence:** `VERIFIED` strings `0x7f11005f`–`0x7f110066`, `0x7f1108d7`; `PARTIALLY VERIFIED` mapping to API calls.

---

## 3. F2 — App Shell & Bottom Navigation

### F2.1 Switch bottom tabs
- **Purpose:** Move between the three top-level jobs: Download (discovery/search), File (downloaded/downloading media), Tools (utilities/settings).
- **Trigger/Input:** Tap a tab in `main_tab_strip`; or intent/deep link selecting a tab (F19).
- **Observed/required behaviour:** `CommonViewPager` with three tabs, offscreen limit 3; tap selects page; re-tapping selected Download tab invokes its "back/to-root" behaviour (`B1()`) and Files tab accepts repeat actions; indicator/selected icon updates. Tabs: Download → `SearchTabNavigationFragment`; File → `FilesTabNavigationFragment`; Tools → `SettingTabNavigationFragment`. Titles/icons overridable via `BottomTabConfig`; aliases `home→Download`, `myfiles→File`, `me→Tools`. [VERIFIED classes; animation/timing INFERRED]
- **Output/state changes:** Current page saved/restored; per-tab nav back stacks retained; mini-player bar remains independent.
- **Dependencies:** `HomePageFragment`, nav graphs, `BottomTabConfig`, `PagerSlidingTabStrip`, icon state resources.
- **Errors/edge cases:** Unknown tab key → ignore/keep current tab; offline with dynamic config cached → use last known/fallback titles; rapid switching must not duplicate fragments.
- **Implementation logic:** Bottom Navigation with save/restore state; typed routes per tab; resolve dynamic config with defaults; map keys/aliases centrally.
- **Evidence:** `VERIFIED` `HomePageFragment`, `BottomTabConfig`, tab-navigation fragments, layouts `0x7f0c01c8`/`0x7f0c01f4`/`0x7f0c01c6`.

### F2.2 In-tab navigation and back
- **Purpose:** Navigate within each tab without losing the shell.
- **Trigger/Input:** Card/list item tap → nested destination; system/toolbar back/up.
- **Observed/required behaviour:** Downloads tab routes among `SearchTabHomeFragment`, `SearchHomeFragment`/`HotQueryFragment`, `SpeedDialFragment`, `WebHistoryFragment`, `MixedSearchResultFragment`, `YtbUserFragment`, `VideoPlaybackFragment`, `PlaylistVideoFragment`, `ShortsPlayFragment`, `SubscriptionListFragment`, `WhatsAppDownloadFragment`, `SearchWebViewFragment`. Files tab routes `FilesFragment` ↔ `DownloadingTaskFragment` and local search. Tools tab routes `ToolsFragment` ↔ Settings screens. Back pops child first; at tab root follows platform convention (exit or switch tab behavior as implemented; exact root-back behavior INFERRED). [VERIFIED graph destinations; back nuances PARTIAL]
- **Output/state changes:** Back stack updated; selected destination/toolbar title reflect current page.
- **Dependencies:** Navigation component graphs `0x7f100000`–`0x7f100003`, `Navigator` path router.
- **Errors/edge cases:** Deep link to nonexistent destination → fall back to tab root; back after process death restores stack; modal/bottom sheet consumes back first; incognito tabs close first in browser (F5.4).
- **Implementation logic:** One nested nav host per tab; route parsing validates known paths; root tab back via `OnBackPressedDispatcher` callback; singleTop for player.
- **Evidence:** `VERIFIED` navigation XML + classes; exact back ordering `INFERRED`.

### F2.3 Tab-targeted navigation from intents/notifications
- **Purpose:** Open a specific feature directly from notifications, shortcuts, widget/ads/deep links.
- **Trigger/Input:** `EXPLORE_NAVIGATE` (`arg_init_tab`, extras `url`, `tab_name`, `launch_from=notification_push`), `MY_THINGS_NAVIGATE`, `ME_NAVIGATE`, `SEARCH_TAB_NAVIGATE`, `VAULT_SHORTCUT`, `SEND`, `HOME`/`MY_FILES`/`SEARCH`/`CLEAN`/`BOOST`/`MORE`/`BLANK_TOOLBAR`, or download notification (`FILES_DOWNLOADING`-like task state).
- **Observed/required behaviour:** Activity resolves extras into tab/page/route; Files tab with active task state opens downloading view (`/files_downloading`), otherwise downloaded view (`/play_home`). Tools `target_path` opens the specified settings page. If app already running (`singleTop`), `onNewIntent` updates the existing shell. [VERIFIED action handling in `ExploreActivity`; specific dispatch table PARTIAL]
- **Output/state changes:** Target tab/route visible; previous stack preserved or reset per action semantics.
- **Dependencies:** `ExploreActivity` intent parser, nav graphs, notification PendingIntents.
- **Errors/edge cases:** Malformed/missing extras → open default home, never crash; unknown tab name → ignore; security: validate external URIs (F19); rate-limit repeated notification taps.
- **Implementation logic:** Parse intent into typed `AppDestination`; route after `setContentView` and only once per intent; use immutable PendingIntents with explicit component.
- **Evidence:** `VERIFIED` action strings in `ExploreActivity` smali/decompile; Files/Tools routing `VERIFIED` in their host fragments.

---

## 4. F3 — Download Tab (Discovery Home)

### F3.1 Download-tab landing
- **Purpose:** Primary discovery surface with search, categories/tabs, social paste-download and site shortcuts.
- **Trigger/Input:** Open app or select Download tab; optional extras `query`, `query_from`, `SEARCH_TYPE`; action `snaptube.intent.action.DOWNLOAD`.
- **Observed/required behaviour:** `SearchTabNavigationFragment` hosts the Download graph under path `/search_home` and its `FABBatchDownload` (initially gone; shown only for batch-capable contexts). `SearchTabHomeFragment` (layout `0x7f0c01f3`: top `PagerSlidingTabStrip` + `CommonViewPager`) hosts the tabbed content, with at least YouTube/Subscription-related labels referenced in smali; actual tab set is config/server-driven (`UNKNOWN`). The search entry (`SearchHomeFragment`, layout `0x7f0c01ef`) shows brand background/logo, search field, and social paste list. [VERIFIED classes/layouts/literals; exact hierarchy between `SearchTabHomeFragment` and `SearchHomeFragment` PARTIALLY VERIFIED]
- **Output/state changes:** Initial destination, selected top tab and scroll state; recent/hot search data loaded for search entry.
- **Dependencies:** Navigation graph `0x7f100002`, online config/feed endpoints, Glide, Lottie, social platform list.
- **Errors/edge cases:** Offline → cached/static content + retry; server config invalid → safe defaults; empty feed → placeholder; configuration change → restore tab.
- **Implementation logic:** ViewPager tabs with lazy fragment creation; remote config model validated with defaults; FAB shown only when selection/batch download is meaningful; cache last feed with TTL.
- **Evidence:** `VERIFIED` layouts `0x7f0c01f3`/`0x7f0c01f4`/`0x7f0c01ef`, `SearchTabNavigationFragment`; tab content `PARTIAL`.

### F3.2 Search-home visual modes
- **Purpose:** Branded/animated entry that yields to a functional search UI.
- **Trigger/Input:** Enter SearchHome; runtime mode decision (`F1()` in decompiled fragment); reduced-animation/low-end fallback.
- **Observed/required behaviour:** Two pairs exist: static `iv_bg` + `iv_logo` and animated `lottie_bg` + `lottie_logo` (initially gone); `F1()` chooses/hides one pair, shows the other, and sets the search-edit background. Search field (`HomeSearchView`, 24dp horizontal margins, style `0x7f120194`) sits above the social ViewStub list (RecyclerView layout `0x7f0c0316`). [VERIFIED layout/decompile; exact selection rule INFERRED]
- **Output/state changes:** Visible mode toggled; search background/colors applied.
- **Dependencies:** Lottie JSON in assets/raw, drawable `0x7f0807b6`, `bg_home_search_edit`, `HomeSearchView`.
- **Errors/edge cases:** Lottie asset missing/corrupt → static fallback; animation disabled by system → static assets; low memory → avoid both.
- **Implementation logic:** Prefer static or short non-looping animation; respect "remove animations"; avoid recreating Lottie in ViewPager offscreen tabs when hidden.
- **Evidence:** `VERIFIED` `SearchHomeFragment` decompile and layout.

### F3.3 Social / paste-link download shortcuts
- **Purpose:** Download from copied links and popular social platforms without typing URLs.
- **Trigger/Input:** Tap a social platform icon, "Paste link to download" / clipboard content, or share from another app (F19).
- **Observed/required behaviour:** ViewStub `stub_social_list` displays supported platform shortcuts (YouTube/Facebook/Instagram/TikTok etc., per assets/strings); tapping paste uses clipboard URL (first URL if text mixed) and starts resolution/extraction → format selection; unsupported/invalid link shows error and does not enqueue. If clipboard empty, prompt to copy/open platform. Strings: "Copy link then open Snaptube", "Open YouTube/Facebook/Instagram/TikTok, click Share". [VERIFIED strings/ViewStub; exact platform card set/server config PARTIAL]
- **Output/state changes:** Clipboard read (foreground only on Android 10+), link parsed, routed to extraction/format flow or error.
- **Dependencies:** `ClipboardManager`, deep-link parser, extractor plugin layer, social package queries/speed-dial package names.
- **Errors/edge cases:** Clipboard has no URL / non-http scheme → explanatory message; unsupported host → mixed/web search fallback or "No video resource found"; shortened URLs need redirect resolution; permissions/foreground clipboard limits on Android 10+; don't log full clipboard contents.
- **Implementation logic:** URL extractor + allow-check by scheme/host; resolve redirects only over HTTPS; send to F9 format flow; keep a clear empty/help state.
- **Evidence:** `VERIFIED` `SearchHomeFragment` ViewStub, strings ("Paste link to download", "Download from the link you copied?"), `SocialPasteDownloadFragment` existence; full platform list PARTIAL.

### F3.4 Discovery feed and pull-to-refresh
- **Purpose:** Browse recommendations/sites/content without a specific query.
- **Trigger/Input:** Open Download tab, scroll, pull-to-refresh, select category tab, tap a card/site.
- **Observed/required behaviour:** Shows content cards/sections from bundled/remote sources; refresh updates content; site shortcuts open in the browser/WebView; video cards open playback (F7) or detail/format flow. [Strings "Pull Down To Refresh"/"Release To Refresh"/"Refreshing…" and home config classes VERIFIED; feed card layouts vary and are obfuscated → `UNKNOWN` exact design]
- **Output/state changes:** Loading → content/empty/error; card click routes to site/video/download; refresh indicator shown/hidden.
- **Dependencies:** API/feed endpoints, cached config, image loader, browser/player.
- **Errors/edge cases:** Offline → cached content + retry banner, no crash; refresh while offline → error toast; pagination failure keeps loaded items; image failures show placeholder; duplicate/aged content filtered.
- **Implementation logic:** Paging repository with cache; pull-to-refresh `SwipeRefresh` equivalent; deep-link cards to stable IDs; remote config with version/ETag; A/B-safe defaults.
- **Evidence:** `VERIFIED` refresh strings/home shells; feed behaviour `PARTIALLY VERIFIED`/`UNKNOWN`.

### F3.5 Batch download entry (FAB)
- **Purpose:** Start download for a playlist or multiple selected items.
- **Trigger/Input:** Tap `FABBatchDownload` where configured (hidden when not applicable).
- **Observed/required behaviour:** When visible, opens playlist/multi-select or format selection for all items; app can enqueue multiple tasks. Playlist download strings "Playlist download", "Download all", "Download (%d)". [VERIFIED component + strings; full flow PARTIAL]
- **Output/state changes:** Enqueues one task per selected item; progress appears in File tab; notification summary counts items.
- **Dependencies:** Task enqueue pipeline (F10), playlist model, limits.
- **Errors/edge cases:** Partial extraction failures → enqueue successes, report failures; cap huge playlists with user feedback; duplicate items skipped/queued per identity; cancel stops remaining unstarted items.
- **Implementation logic:** Create batch/job group ID; enqueue per-item tasks; show aggregate progress; allow pause/cancel by batch.
- **Evidence:** `PARTIALLY VERIFIED`.

---

## 5. F4 — Search

### F4.1 Open search / hot and recent queries
- **Purpose:** Find videos by text and reuse past searches.
- **Trigger/Input:** Focus search field/submit text; open `/search_hot_query`; "Recent searches", "Hot searches", "Clear recent searches".
- **Observed/required behaviour:** Search is submitted with `SEARCH_TYPE` (default `SearchType.VIDEO`), raw query, optional `query_from`, and trigger tag (e.g., `manual`); hot queries open from `/search_hot_query` with `SEARCH_TYPE` and `SEARCH_HOT_QUERY_SWITCH`. Recent searches are listed and clearable. [VERIFIED `SearchHomeFragment` + strings; exact URL/remote request schema UNKNOWN]
- **Output/state changes:** Query history updated; results/mixed results route opened; hot list loaded.
- **Dependencies:** Search repository, history prefs/db, online config, nav graph `0x7f100002`.
- **Errors/edge cases:** Blank/whitespace query ignored; offline → cached hot/recent + error; "Clear" asks confirmation and clears local history; max history count enforcement (`UNKNOWN` value); server error shows retry.
- **Implementation logic:** Persist recent queries locally (cap e.g. 20; rebuild decision), fetch hot queries with cache; emit analytics event with source tag only if consent.
- **Evidence:** `VERIFIED` hot-query navigation, strings, `SearchHomeFragment`; request schema `UNKNOWN`.

### F4.2 Mixed search results and filters
- **Purpose:** Show search results across content types/sites and let user choose a video or download option.
- **Trigger/Input:** Submitted query; optional search-type switch/tabs.
- **Observed/required behaviour:** `MixedSearchResultFragment`/`MixedSearchActivity` lists results (thumbnails, titles, durations, source); selecting a video opens playback or a direct download/format sheet; web-search option opens `SearchWebViewFragment`. [Classes/graph/strings VERIFIED; result card layout `UNKNOWN`]
- **Output/state changes:** Loading → results/empty; selected result → playback or format flow; queries may be refined.
- **Dependencies:** Search API(s), image loader, playback, browser.
- **Errors/edge cases:** No results → "No result found"/"Search %s online"; partial source failures still show other results; pagination failure preserves results; adult/restricted content handled per source policy.
- **Implementation logic:** Federated repository with per-source timeouts; deduplicate by video ID; show source attribution; route source-specific extraction only when selected.
- **Evidence:** `VERIFIED` destinations/titles; underlying response/format `PARTIALLY VERIFIED`.

### F4.3 Voice search
- **Purpose:** Dictate a search query.
- **Trigger/Input:** Tap microphone/voice icon (strings "Voice search"; recognizer wiring not traced).
- **Observed/required behaviour:** Launch platform speech recognizer; on result populate/query search field; cancel returns to prior input. [INFERRED from string + standard pattern; implementation `UNKNOWN`]
- **Output/state changes:** Recognised text inserted into query; search may auto-submit.
- **Dependencies:** Speech recognition intent/RecognizerIntent, RECORD_AUDIO permission held by recogniser app (app itself declares none), microphone availability.
- **Errors/edge cases:** No recognizer installed, user cancels, no speech/no match, offline recognition unavailable.
- **Implementation logic:** `ActivityResultContracts.StartActivityForResult` with RecognizerIntent; treat empty result as cancel; no extra microphone permission in app.
- **Evidence:** `PARTIALLY VERIFIED` string only; flow `INFERRED`.

### F4.4 URL / web-address search
- **Purpose:** Directly open a URL or search the web when the query is a link.
- **Trigger/Input:** Text starting with http(s)/www, pasted URL, or "Search %s online".
- **Observed/required behaviour:** Valid URL opens in browser tab / WebView or triggers extraction if supported; non-URL text goes to content search or external web search via `SearchWebViewFragment`/browser. [PARTIAL via graph + strings; exact heuristics UNKNOWN]
- **Output/state changes:** Tab opened or extracted link result; otherwise results page.
- **Dependencies:** URL parser, browser subsystem, extractor.
- **Errors/edge cases:** Unsupported scheme (`javascript:`, `file:`, `intent:`) rejected; malformed URL → search; no browser installed → "No browser installed on your phone."; IDN/redirect safe handling.
- **Implementation logic:** Strict URL validation, HTTPS upgrade where possible; never load arbitrary local files; show confirmation for links from untrusted text.
- **Evidence:** `PARTIALLY VERIFIED`.

---

## 6. F5 — Browser & WebView

### F5.1 Open/normal tab and navigate
- **Purpose:** View arbitrary web pages/video sites inside the app and detect downloadable media.
- **Trigger/Input:** Open URL from speed dial/history/search/feed/deep link; "New tab" (`0x7f110501`); address/URL entry in browser content; back/forward/refresh/home.
- **Observed/required behaviour:** `WebTabsActivity` (layout `0x7f0c0324`: `Toolbar`, `PagerSlidingTabStrip browser_tabs`, `ViewPager tab_content_viewpager`) shows Normal tab(s) and optional Incognito group; adapter `C1502s8`; toolbar home-as-up. URL loads in a tab WebView (`VideoEnabledWebView`/`NoCrashWebView`/hybrid variants depending on host). Page title/favicon/progress update in tab/toolbar. Playable media is detected (JS bridge/network inspection) so the user can download via F9. [Host/layout VERIFIED; tab internals/sniff flow PARTIAL]
- **Output/state changes:** New/updated tab, title, navigation stack, cookies/history; loading state.
- **Dependencies:** WebView, `VideoEnabledWebChromeClient`, custom WebView clients, Cronet provider option, extractor/sniff layer, ad-block? (`UNKNOWN`).
- **Errors/edge cases:** Invalid URL/unsupported scheme → reject/search; SSL errors → do not silently bypass; no WebView provider/abnormal install → "The WebView component of your device is installed abnormally…"; renderer crash → recover/reload or close tab; offline → error page/retry; huge pages/memory → close least-recently-used tab.
- **Implementation logic:** Per-tab WebView with isolated state model (URL/title/icon/back-forward); validate schemes (http/https only; block file/content from web); custom WebViewClient error handling; restrict JS bridge to allow-listed first-party origins; download sniffing only through authorised inputs.
- **Evidence:** `VERIFIED` `WebTabsActivity`, layout, WebView classes; JS extraction details `UNKNOWN`.

### F5.2 Tab management
- **Purpose:** Keep multiple pages open, switch and close them.
- **Trigger/Input:** Tap tab strip/"+"/overflow; close tab; long-press/close all.
- **Observed/required behaviour:** Normal and Incognito groups/tabs; "Only %d tabs can be created" when cap reached; "New incognito tab" creates incognito tab; tab title strip at top (start margin 46dp, 16sp, indicator 10dp); options menu has "New tab" and "More". Closing all normal/incognito tabs uses confirm strings "Close normal tabs"/"Close incognito tabs". [VERIFIED strings/layout/menu; exact cap value UNKNOWN]
- **Output/state changes:** Tab list updated; if incognito tab exists it can be selected (`Eq.e.I0()` logic); empty state when no tabs.
- **Dependencies:** `WebTabsActivity`, `C1502s8` adapter, tab limits config.
- **Errors/edge cases:** At cap → toast and no new tab; closing last tab shows homepage/empty or closes browser (INFERRED); tab switching preserves scroll/back stack; process death restores normal tabs, not incognito (`INFERRED`/security requirement).
- **Implementation logic:** Tab manager with max count (choose/document e.g. 20); normal history persisted, incognito never persisted; confirm destructive close-all.
- **Evidence:** `VERIFIED` strings/menu/layout; cap and persistence details `UNKNOWN`.

### F5.3 Incognito mode
- **Purpose:** Browse without keeping local history/cookies for those tabs.
- **Trigger/Input:** "Incognito Mode"/"New incognito tab"; selecting incognito tab group.
- **Observed/required behaviour:** Incognito tabs are a distinct group; browser selects incognito when present; back press closes incognito tabs first (with confirmation as applicable); incognito should not write history/bookmarks automatically. [VERIFIED tab strings/back-order logic; isolation mechanism PARTIAL]
- **Output/state changes:** Incognito tab stack discarded on close; normal tabs unaffected.
- **Dependencies:** Separate WebView cookie/storage handling, `cookieStore` prefs present, history repository, back dispatcher.
- **Errors/edge cases:** Switching between normal/incognito must not share WebView instance state; screenshots/PiP not relevant; if isolation cannot be guaranteed, clearly scope claim to local history only.
- **Implementation logic:** Use separate WebView data directory suffix or ephemeral profile per API level; clear cookies/cache on close; do not persist incognito URLs; label UI clearly.
- **Evidence:** `VERIFIED` group labels/back handling; isolation `PARTIALLY VERIFIED` (`cookieStore` pref).

### F5.4 Browser More menu, bookmarks, history, speed dial
- **Purpose:** Manage page actions from the browser.
- **Trigger/Input:** Open "More" overflow (custom action view layout `0x7f0c02b5`); choose Bookmark/Add to bookmark, Add to speed dial, History, Share, Refresh, Homepage, Downloads, etc.
- **Observed/required behaviour:** Menu items per strings: "New tab", "More", "Bookmark", "Add to bookmark", "Add to speed dial", "Add to speed dial as well", "History", "Incognito Mode", "Close normal tabs", "Close incognito tabs"; add rejects duplicates ("Site already exists"); bookmark success/failure feedback. [VERIFIED strings; exact menu composition PARTIAL]
- **Output/state changes:** Bookmark/speed-dial/history records created; page refreshed/navigated/shared.
- **Dependencies:** Bookmark/speed-dial stores (F6), `WebHistoryFragment`, share sheet.
- **Errors/edge cases:** No page loaded → disable page actions; duplicate bookmark handled; storage failure feedback; "You can add a website to bookmark" hint when empty.
- **Implementation logic:** State-driven menu enablement; persist title+URL+time; update speed dial list on return; confirm before clearing history.
- **Evidence:** `PARTIALLY VERIFIED` strings + view IDs; exact menu list UNKNOWN.

### F5.5 Web page host variants (`VideoWebViewActivity`, Hybrid, CommonWeb)
- **Purpose:** Provide host chrome appropriate to the entry point (video site page, login/hybrid page, policy/help page).
- **Trigger/Input:** Intent to `VideoWebViewActivity` (`VIEW` or `snaptube.intent.action.OPEN_WEBVIEW`), `HybridWebViewActivity`, `CommonWebActivity`, or internal navigation.
- **Observed/required behaviour:** `VideoWebViewActivity` layout `0x7f0c0053` (`Toolbar` + divider + fragment container) with extras `finish_on_back_pressed`, `show_actionbar`, `allow_swipeback`, `show_address_bar`, `show_toolbar`; hosts `VideoWebViewFragment`; `onResume` notifies fragment; back uses fragment handler; options home-as-up/back-to-home. Hybrid WebView uses `SimpleChromeClient`/`CustomWebViewContent`/`WebViewProgressBar` and `AccountHandler` JS bridge for account-like pages. [VERIFIED classes/layout/extras]
- **Output/state changes:** Page displayed with optional toolbar/address bar/swipe-back; back follows finish/stay rules.
- **Dependencies:** `VideoWebViewFragment`, hybrid bridge, WebView wrappers.
- **Errors/edge cases:** Malformed extras default to sensible visibility; external schemes (`intent://`, `market://`, tel/mailto) handled outside or rejected; WebView unavailable alert; login cookies captured for YouTube (F17).
- **Implementation logic:** Reuse a single browser fragment; configure chrome from validated extras; never expose privileged JS bridge to arbitrary origins; handle `onRenderProcessGone`.
- **Evidence:** `VERIFIED` `VideoWebViewActivity`, layouts/classes; hybrid protocol `PARTIALLY VERIFIED`.

### F5.6 Unsupported browser cases
- **Purpose:** Graceful handling when the system WebView/browser is absent or content cannot open.
- **Trigger/Input:** Missing/disabled WebView package, renderer crash, external browser launch request, unsupported URL.
- **Observed/required behaviour:** Show `NoWebViewAlertView` ("The WebView component of your device is installed abnormally and the page can't be loaded properly."); external browser absence → "No browser installed on your phone." / "Install a browser app first."; invalid link errors. [VERIFIED strings/classes; exact recovery actions INFERRED]
- **Output/state changes:** Error dialog/inline message; user may go to Play Store/settings if offered.
- **Dependencies:** PackageManager checks, WebView provider, external intent resolver.
- **Errors/edge cases:** WebView disabled by user; outdated WebView crashing; Play Store missing → "Failed to launch Google Play"; avoid infinite reload loops.
- **Implementation logic:** Check provider availability before load; catch WebView creation errors; offer copy-link/open-in-browser fallback.
- **Evidence:** `VERIFIED` `NoWebViewAlertView`, strings; behaviour INFERRED.

---

## 7. F6 — Video Sites, Bookmarks & Web History

### F6.1 Speed dial / Video Sites list
- **Purpose:** One-tap access to supported video sites and user-saved websites.
- **Trigger/Input:** Open Video Sites (`SpeedDialActivity`, export `app://speeddial`), Tools/tab shortcut, or navigate to `SpeedDialFragment`; tap item; reorder; delete.
- **Observed/required behaviour:** `SpeedDialActivity` (`0x7f0c0051`, `BaseSwipeBackActivity`, label "Video Sites") hosts `SpeedDialFragment` layout `0x7f0c0420` (`Toolbar`, `DragSortListView`, empty `lay_empty`). List contains default sites from `assets/full_sites.json` (48 entries: title/url/largeIconUrl/smallIconUrl; some entries filtered by enum, e.g. Instagram Reels/Twitter in `SpeedDialUtil`) and user-added sites; drag-sort persists order; action mode supports multi-select delete; tap opens site in browser. [VERIFIED classes/layout/assets; item visuals/order persistence mechanism PARTIAL]
- **Output/state changes:** Order saved; deletions remove user/default entries from list (restorable? `UNKNOWN`); browser opens URL.
- **Dependencies:** `SpeedDialUtil$SpeedDial`, assets JSON, online config (`key.speeddial_title/icon`, image CDN default icon), drag-sort list, browser.
- **Errors/edge cases:** Empty custom list → empty view; corrupted stored order → fall back to default order; duplicate URL blocked; missing remote icon → bundled placeholder; no browser → F5.6; very long title truncated.
- **Implementation logic:** Store list in local DB/prefs as typed records (id/title/url/icon/order/packageNames); render drag-sort list; seed defaults on first run; cache icons with Glide.
- **Evidence:** `VERIFIED` `SpeedDialFragment`, layout, strings, assets; library internals `PARTIAL`.

### F6.2 Add a site / add to speed dial
- **Purpose:** Let user add a website or bookmark to speed dial.
- **Trigger/Input:** "Add a new site"/"Add Sites" in SpeedDial; "Add to speed dial" from browser menu/bookmark list.
- **Observed/required behaviour:** Add dialog asks title ("Enter title here", validation "Please enter a title") and address ("Enter web address here", validation "Please enter a valid web address"); checks duplicates ("Site already exists."); on success adds at end and shows confirmation ("Bookmark added to speed dial"). Bulk add from bookmarks reports "%1$s bookmark(s) added to speed dial" / "No bookmark added to speed dial". [VERIFIED strings/class refs; exact dialog layout UNKNOWN]
- **Output/state changes:** New entry persisted; list refreshes; errors shown inline/toast.
- **Dependencies:** Speed dial repository, URL validator, bookmarks source.
- **Errors/edge cases:** Missing scheme → prepend `https://` or reject per spec (choose and document); invalid/unsupported URL rejected; duplicate URL or same site ID; whitespace trimmed; very long input capped; rapid double-add prevented.
- **Implementation logic:** Validate/normalise URL (https default, allow http if explicit), unique constraint on normalized URL, insert with max order+1, return result to caller.
- **Evidence:** `VERIFIED` strings; dialog visuals `UNKNOWN`.

### F6.3 Remove site / bookmarks
- **Purpose:** Manage saved sites/bookmarks.
- **Trigger/Input:** Long-press/action-mode select → delete; bookmark list delete.
- **Observed/required behaviour:** Confirmation "Remove saved site?" / "Delete bookmark(s) ?"; removal feedback ("Bookmark deleted from speed dial", "%1$s bookmark(s) deleted", "Failing to delete from speed dial"). Action mode menu ids 2131298230/2131298219/2131298240 used. [VERIFIED strings/menu ids; exact mapping of ids PARTIAL]
- **Output/state changes:** Selected entries removed; action mode closes; empty state if none remain.
- **Dependencies:** Speed dial/bookmark store, action-mode callback.
- **Errors/edge cases:** Nothing selected → no-op; protected default sites? (`UNKNOWN` whether defaults can be removed); persistence failure → restore UI and show failure; undo not observed.
- **Implementation logic:** Batch delete in transaction; confirm dialog; update live list.
- **Evidence:** `VERIFIED` strings/action mode class; logic `PARTIAL`.

### F6.4 Bookmarks list and editing
- **Purpose:** Save and revisit pages.
- **Trigger/Input:** Open `BookmarkActivity` ("Bookmark") or browser "Add to bookmark"/empty hint.
- **Observed/required behaviour:** Lists saved bookmarks (title/URL/icon); add/edit validates title/URL; delete with confirm; can add to speed dial; empty state "Bookmarks you bookmarked will show up here" (`0x7f1100c1` class inferred). [VERIFIED activity/strings; layout/CRUD details UNKNOWN]
- **Output/state changes:** Bookmark rows created/updated/deleted; speed dial optionally updated.
- **Dependencies:** Bookmark store, browser, speed-dial repository.
- **Errors/edge cases:** Duplicate URL; invalid URL; storage failure; empty list; title fallback to hostname.
- **Implementation logic:** Room/prefs table (id,title,url,favicon,createdAt); validate; open in browser; no automatic incognito save.
- **Evidence:** `PARTIALLY VERIFIED` (manifest, strings, nav/menu references).

### F6.5 Web history
- **Purpose:** Review and clear browsing/search history.
- **Trigger/Input:** Open `WebHistoryFragment` (graph destination `search_web_history`) or browser menu "History"; "Clear search history"/"Clear history".
- **Observed/required behaviour:** Grouped history list with dates (`HistoryDate` class), open/delete entries, clear all with confirmation ("Are you sure you want to clear your search history?" → "Search history cleared"). Incognito browsing should not be recorded. [VERIFIED classes/strings; grouping/layout PARTIAL]
- **Output/state changes:** History rows removed; list updates; empty state.
- **Dependencies:** History store (type `UNKNOWN`—SharedPreferences/DB), browser, date formatter.
- **Errors/edge cases:** Huge history → paginate; corrupted rows skipped; clear while browsing allowed; failed delete feedback.
- **Implementation logic:** Persist only normal-tab URLs with timestamp; cap/prune old entries; group by day in UI; delete/clear transaction.
- **Evidence:** `VERIFIED` destination/strings/classes; persistence store `UNKNOWN`.

---

## 8. F7 — Video Playback

### F7.1 Start playback from a video item
- **Purpose:** Play online/YouTube videos with detail information and download access.
- **Trigger/Input:** Tap video result/feed card/related video/deep link; launch `VideoPlaybackActivity` with `video_play_info` and optional `cover_url`, `playlistUrl`, `key_history_id`, `video_is_live`, `author_is_live`, `author_avtar`, `is_enter_pip_immediately`.
- **Observed/required behaviour:** Activity (singleTop, portrait base, PIP-capable, task affinity `com.snaptube.player`) inflate `0x7f0c0036`, show cover while loading, add `VideoPlaybackFragment` (`0x7f0c020c`). Fragment resolves/prepares ExoPlayer source via extractor/playback helper, then shows video surface, controls, title/metadata, detail tabs and actions. `onNewIntent` forwards new data to fragment. [VERIFIED activity/fragment/extras; resolution internals PARTIAL/UNKNOWN]
- **Output/state changes:** Loading → playing/paused/ended/error; watch progress/history; `key_history_id` recorded; mini-player state saved/restored (`C4922q01`); toolbar/status-bar tint handled by fake status bar.
- **Dependencies:** Extractor/plugin layer, ExoPlayer (`BasePlayerView`), network/DRM/headers (`PARTIAL`), `YtbVideoDetailTabFragment`, `YtbPlaylistTabFragment`, `YtbWaterFallCommentsFragment`, history store.
- **Errors/edge cases:** "Failed to load video." / "Failed to play"; private/age/region-restricted → sign-in or unavailable message; live stream plays but download disabled ("Live video download is currently not supported."); network loss mid-play → buffering/error + retry; malformed/missing `video_play_info` → finish gracefully; deleted/unavailable video message.
- **Implementation logic:** Typed playback request; repository resolves stream via authorised API (e.g., official IFrame/YouTube Data API for rebuild—do not copy bypass extraction); ExoPlayer prepared on main thread with buffering indicator; retry/backoff; restore state via SavedStateHandle; record history locally; release player on destroy.
- **Evidence:** `VERIFIED` `VideoPlaybackActivity`, `VideoPlaybackFragment` (2,231-line decompile), layouts; player resolution/extractor `PARTIALLY VERIFIED`.

### F7.2 Play/pause, seek and gestures
- **Purpose:** Core transport controls usable with touch and hardware media keys.
- **Trigger/Input:** Tap center play/pause; drag progress bar; double-tap left/right (skip 10s each per string "Double tap left or right to skip 10 seconds"); show/hide controls; lock controls.
- **Observed/required behaviour:** Controls overlay toggles on tap; play/pause, seek bar with buffered/current/duration, fast-forward/rewind, next/previous (playlist), repeat (none/one/all), shuffle on/off; player supports background audio mode. Double-tap zones seek ∓10s; lock icon disables accidental control interaction (inferred from "lock controls" strings/implied player UI). [VERIFIED fragment/strings; gesture zones/step timing INFERRED]
- **Output/state changes:** Player position/state; controls visibility (auto-hide timing UNKNOWN); lock state.
- **Dependencies:** ExoPlayer, player controller, gesture detector, MediaSession.
- **Errors/edge cases:** Seek while not prepared ignored; double-tap at boundaries clamps; lock must still allow unlock; hardware key events; headphones disconnect → pause (platform/ExoPlayer behaviour, INFERRED); audio focus loss → pause/duck (INFERRED).
- **Implementation logic:** Player listener → single UI state; custom gesture overlay; accessibility actions on every control; auto-hide controls while playing only.
- **Evidence:** `VERIFIED` fragment/strings/control classes; exact gesture layout `PARTIALLY VERIFIED`.

### F7.3 Quality, speed, subtitles, audio track, fit, loop
- **Purpose:** Adjust playback without leaving the player.
- **Trigger/Input:** Open playback options/settings sheet; choose quality (`PlaybackQualitySelectDialog`/`RichQuality`), playback speed, subtitle/captions off/on and language, audio track/language, fit mode, loop, "Play as audio", PiP, lockscreen music, autoplay-on-Wi-Fi, restricted mode where applicable.
- **Observed/required behaviour:** Speed options 0.5X, 0.75X, 1.0X, 1.25X, 1.5X, 2.0X (and "1.0X(%s)" label); fit modes Auto fit / Fit to height / Fit to width / Original; captions selection `CaptionsSelectDialog` with positions; audio selection `AudioTrackSelectDialog`; quality selection `PlaybackQualitySelectDialog` (source formats `RichQuality`; may require extraction); "Loop video" toggle; "Play as audio"/"Listening as audio for preview"; some options open onboarding/upsell dialogs (`PlaybackOnOffDialog`). Settings UI prefs: PiP default off, lockscreen music default on, Wi-Fi-only autoplay default off. [VERIFIED dialog classes + strings; exact UI per option PARTIAL]
- **Output/state changes:** Applied immediately (speed/quality/track/fit/loop) or persisted preference; captions/audio track switch may reload player preserving position.
- **Dependencies:** ExoPlayer track selector/parameters, `SubtitleView`, format resolver, playback settings SharedPreferences, feature flags.
- **Errors/edge cases:** No audio tracks "No audio tracks available for this video."; no captions "No available subtitles/cc"/"No captions available for this video."; selected language/subtitle load failure messages; unsupported quality → fall back to nearest; switching failure keeps previous track; captions styling default.
- **Implementation logic:** Load available tracks/qualities from extractor result; show only supported options; on selection rebuild media source with `startPosition`; persist preference keys; default auto quality based on network/device (rebuild choice).
- **Evidence:** `VERIFIED` dialog class names/strings/prefs; exact option availability server/source-dependent.

### F7.4 Detail tabs, comments, sharing
- **Purpose:** Inspect description/related/playlist/comments and share.
- **Trigger/Input:** Scroll below player; switch detail tab; open comments; share; add to Watch Later; like/subscribe (F17).
- **Observed/required behaviour:** Below-player content hosted in `NestRecyclerViewFrameLayout` → `listView`/`playlist`, with `YtbVideoDetailTabFragment` (details/related videos "Related videos (You may also like)"), `YtbPlaylistTabFragment` (playlist), `YtbWaterFallCommentsFragment` (comments, replies, "Add a comment…"); `SharePopupFragment` offers share targets/actions ("Share video via"; "Copy link" inferred). Player area collapses/expands on scroll (custom scroll behavior). Mini-player/listening mode may continue while browsing. [VERIFIED classes/layout/strings; waterfall display/timing INFERRED]
- **Output/state changes:** Tab selection, playlist index, like/watch-later status, share intent launched; detail scroll affects player layout.
- **Dependencies:** YouTube data repository, account session (F17), share intents, RecyclerView adapters, layout `0x7f0c0481` player overlay.
- **Errors/edge cases:** Signed-out user tapping like/subscribe → sign-in prompt; comments disabled/empty → empty state; network failure per tab → inline retry; share target absent → system chooser fallback; playlist ends → autoplay next/related or stop per setting.
- **Implementation logic:** Paging lists; hoist player above nested content; keep playback independent of tab loading; use official API/authorised WebView for actions; refresh state after login.
- **Evidence:** `VERIFIED` child fragment classes + literals; data/API details `PARTIALLY VERIFIED`/`UNKNOWN`.

### F7.5 Shorts / playlist playback
- **Purpose:** Vertically swipe short videos or play ordered playlist items.
- **Trigger/Input:** Open `ShortsPlayFragment` (`shorts_play`) or `PlaylistVideoFragment` (`path_videos`); select item; playback ends/next/previous.
- **Observed/required behaviour:** Shorts destination exists; auto-advance/next item behavior expected; like comment share actions retained. Playlist route exists and `FABBatchDownload`/title playlist handling in player. [Graph destinations/classes VERIFIED; exact UI/autoplay logic PARTIAL]
- **Output/state changes:** Current item index; next/previous; viewed history.
- **Dependencies:** Shorts/playlist data, player, detail views.
- **Errors/edge cases:** Item unavailable skip to next with message; end of playlist stops/repeats; removing current item while playing; network stall.
- **Implementation logic:** Pager/vertical list for Shorts with only one active player; playlist as queue in MediaSession; prefetch metadata/thumbnail.
- **Evidence:** `PARTIALLY VERIFIED`.

### F7.6 Playback errors and preview limits
- **Purpose:** Inform users when playback or full content is unavailable.
- **Trigger/Input:** Failed load, live stream download tap, unauthorised/restricted content, preview-only listening, corrupted media.
- **Observed/required behaviour:** Messages: "Failed to load video.", "Failed to play", "Can't play this file", "The file you selected exceeds the size limit", "This video may be private or inappropriate. Sign in to YouTube to continue downloading.", "Download is not available in your country or region", "Live video download is currently not supported.", "Restricted mode" info, "Listening as audio for preview"/"Play as audio". [VERIFIED strings; gating mechanics PARTIAL]
- **Output/state changes:** Error state/fallback to audio preview; download button blocked with explanation where live.
- **Dependencies:** Error mapper, auth state, feature flags.
- **Errors/edge cases:** Don't loop retries indefinitely; preserve last position where possible; show sign-in CTA only when it can help; respect restricted-mode preference.
- **Implementation logic:** Map extractor/network errors to typed actions (retry, sign in, open in browser, dismiss); disable download for live.
- **Evidence:** `VERIFIED` literals, classes for dialogs; sequencing INFERRED.

---

## 9. F8 — Playback Modes & Media Controls (PiP, Floating Window, Background Audio, Mini Player)

### F8.1 Picture-in-Picture
- **Purpose:** Keep video visible in a small system window while using other apps.
- **Trigger/Input:** Home/gesture leaving app while playing, PiP button (if shown), `is_enter_pip_immediately` extra, or PiP setting enabled/disabled (`setting_enable_window_play` default false is for floating window setting, PiP availability from manifest/PiP UI).
- **Observed/required behaviour:** `VideoPlaybackActivity` declares `supportsPictureInPicture`; PIP hides cover layer (`ll_image_container`), keeps fragment playback; activity handles PIP lifecycle; state restored on return. [VERIFIED manifest/activity logic; exact auto-enter parameters UNKNOWN]
- **Output/state changes:** Activity enters PiP mode; orientation/config changes; playback continues; exit returns full player.
- **Dependencies:** PIP API (24+), player state, manifest configChanges, `PictureInPictureParams` aspect ratio/actions.
- **Errors/edge cases:** API <24 → fallback background audio/mini-player; PiP unsupported by device/OEM → ignore; entering PiP when player idle → no-op; multi-window.
- **Implementation logic:** Update PiP params on aspect ratio/play state; onUserLeaveHint enter PiP only if playing; hide video surface in PiP if audio mode; request immutable actions.
- **Evidence:** `VERIFIED` manifest/activity; PIP parameter details `PARTIALLY VERIFIED`.

### F8.2 Floating window (overlay) and window playback service
- **Purpose:** Small always-on-top player like a mini window over other apps.
- **Trigger/Input:** Player option/Window permission flow; `WindowPlaybackService`; notification/RemoteViews stop action `com.snaptube.premium.WINDOW_CLOSE`.
- **Observed/required behaviour:** FGS type `mediaPlayback` with notification id 101; RemoteViews player layout `0x7f0c04a0` (app icon, "Snaptube" 11sp, stop control, thumbnail, title 14sp max 2 lines, play/pause overlay, progress/controls). Floating overlay uses `SYSTEM_ALERT_WINDOW` (helpers under `Oo2`); `WindowPermissionActivity` guides to "Display over other apps"/turn on Snaptube notification. Service reacts to configuration changes and closes via action. [VERIFIED service/layout/helpers; full window drag/resize UX UNKNOWN]
- **Output/state changes:** Floating player shown; notification shown; stop closes window and updates player; config change repositions/resizes.
- **Dependencies:** `SYSTEM_ALERT_WINDOW`, `WindowManager` overlay, `PlayerService`/media session, notification permission 33+, FGS.
- **Errors/edge cases:** Overlay permission denied → explanatory guidance/no window; FGS start failure logs `window_startForeground_failed` (graceful); notification permission denied → overlay may still show if granted (platform permitting); process death; screen rotation.
- **Implementation logic:** Check `Settings.canDrawOverlays`, request via `ACTION_MANAGE_OVERLAY_PERMISSION`; create typed overlay with drag/close; start FGS with notification; bind player state; remove view in onDestroy.
- **Evidence:** `VERIFIED` `WindowPlaybackService` decompile/layout/strings; overlay manager `PARTIAL`.

### F8.3 Background audio, media session and lockscreen
- **Purpose:** Keep audio playing when screen is off/other apps open, controllable from notifications/lockscreen/headsets.
- **Trigger/Input:** "Play as audio"/"Listening as audio for preview"; play with app backgrounded or screen locked; `PlayerService` bound/started by playback/files; media button events.
- **Observed/required behaviour:** `PlayerService` is non-exported FGS `mediaPlayback`, uses full media session mediator and online playback helpers, exposes notification/MediaStyle controls; setting "Play music on lockscreen" default true, "Play music on lockscreen" strings, "Turn on Snaptube notification so you can check audio play controller at the top notification bar". Mini bar in Files (`MusicBarFragment` in `music_bar_container`) continues local/online playback. [VERIFIED service/prefs/strings; exact notification builder PARTIAL]
- **Output/state changes:** MediaSession playback state/metadata updated; notification shows artwork/title/controls; seek/play/pause/next act on same player; audio focus handled (INFERRED).
- **Dependencies:** `PlayerService`, ExoPlayer, MediaSession, notification channels, audio focus, `MediaButtonReceiver` equivalent, Bluetooth.
- **Errors/edge cases:** No notification permission → playback continues, controls absent from notification; audio focus loss/headphone unplug → pause/duck; service killed → restore queue/state best-effort; multiple players (online video + local music) — enforce single active audio focus (design decision).
- **Implementation logic:** One player owner per audio session; MediaSessionService or bound service with notification; MediaStyle actions; handle `ACTION_AUDIO_BECOMING_NOISY`; manifest FGS types; lockscreen toggle governs visibility/behavior.
- **Evidence:** `VERIFIED` `PlayerService` manifest + `FilesFragment` binding + strings; detailed session code `PARTIALLY VERIFIED`.

### F8.4 Mini player and `BlackPlayer`/window transitions
- **Purpose:** Compact continuation of playback while browsing Files or leaving the player.
- **Trigger/Input:** Back from player while playing (root back), mini-player preference/config `configs.a.n()`; tap mini bar; close mini bar; notification tap.
- **Observed/required behaviour:** `VideoPlaybackFragment.onDestroyView` decides back-play mode based on config; mini-player state (`C4922q01.b`) saved/restored; Files `MusicBarFragment` reflects active playback and can reopen/stop; `WindowPlaybackService` and PiP are alternative modes. [VERIFIED classes/fields; visual layout of mini player PARTIALLY VERIFIED]
- **Output/state changes:** Player preserved in compact form or stopped; reopened full player continues at position.
- **Dependencies:** Player service/controller, config flag, FilesFragment binding, notification actions.
- **Errors/edge cases:** Stop from mini bar releases player and clears notification; choose only one of mini-bar/PiP/window to avoid duplicate controls; back when root of task follows NavigationManager.
- **Implementation logic:** Shared player state holder/service; mini-bar observes state; back-press strategy setting with default; close stops playback.
- **Evidence:** `PARTIALLY VERIFIED`.

---

## 10. F9 — Format Selection & Download Confirmation

### F9.1 Resolve media and show available formats
- **Purpose:** Turn a selected video/link into concrete downloadable variants (video/audio/subtitle) with valid URLs/streams.
- **Trigger/Input:** Choose Download from search result, player, browser/sniff result, paste/share link, or batch item.
- **Observed/required behaviour:** Extraction layer (pluggable extractor/plugin) resolves source metadata (title, thumbnail, duration, author/source) and available formats; `ChooseFormatActivity` hosts `plugin.extension.nonlifecycle.root.ChooseFormatFragment` with `ChooseFormatViewModel`, `ChooseFormatLoadingView`, ad-reward binder/view-model, and `ChooseFormatStyle` variant; related activities `SingleAllFormatActivity`, `ExternalYoutubeAllFormatActivity`, `AudioTrackChoiceActivity`, `LanguageChoiceActivity`, `SubtitleChoiceActivity`. UI shows "Download video as", quality/format rows ("High quality (%s)", "1080p", "MP4", "WEBM", "MP3 (160K)…", "M4A (128K)…", "Convert to audio", "More formats", "Choose subtitles"/"Select a subtitle language", "Audio language"). Loading state shows "Preparing to download..."/"Confirming file size". [VERIFIED classes/strings/task types; exact row layout and per-site ladder `UNKNOWN`]
- **Output/state changes:** Selected link becomes an extract result (video ID, title, formats, subtitles, audio tracks, sizes if known); user proceeds to download confirmation or playback.
- **Dependencies:** Network, extractor plugin layer (`com.snaptube.extractor.pluginlib.*`), online plugin/patch config, auth/cookies for restricted content (F17), subtitle/audio-track services.
- **Errors/edge cases:** Unsupported URL/site → "No video resource found"; extraction timeout/unplayable/login-required/live-offline/HTTP 401/media unavailable/sign-in expired map to `FailReason` codes and user messages; live → "Live video download is currently not supported."; private/age/region → sign-in/region message; missing size permitted (confirm later); retry action; partial format list (e.g., audio only).
- **Implementation logic:** `Extractor` interface returning typed `MediaInfo(title, thumb, duration, source, videoFormats, audioFormats, muxedFormats, subtitles, audioTracks)`; use official APIs where possible; validate returned URLs; show skeleton/loading; cache short-lived extract results; retry with backoff and user feedback; never persist signed URLs beyond task start without re-extraction.
- **Evidence:** `VERIFIED` class/activity names, task enums, strings; extraction internals `PARTIALLY VERIFIED`/`UNKNOWN`.

### F9.2 Select a format/quality/audio/subtitle option
- **Purpose:** Pick the exact output file characteristics.
- **Trigger/Input:** Tap a format row/quality chip; choose "More formats"; open subtitles/audio language selectors; toggle "Convert to audio"/MP3/M4A; choose audio track.
- **Observed/required behaviour:** Video options include progressive/adaptive quality tiers (1080p/high quality etc.), container variants (MP4/WebM; WebM→MP3 variant exists as task type), audio-only MP3/M4A, audio extraction from video, and subtitle sidecar selection. Multi-audio/multi-language sources expose audio-track/language pickers (`yt_audio_track_id` persisted). Subtitle choice uses `SubtitleChoiceActivity`/`CaptionsSelectDialog`-style selector; selection state is highlighted and reflected in "Start Download". [VERIFIED enums/dialogs/strings; exact options driven by extractor `PARTIAL`]
- **Output/state changes:** Draft request stores type (TASK_VIDEO/TASK_MP3/TASK_M4A/TASK_1080P/TASK_WEBM/TASK_EXTRACT_AUDIO/TASK_SUBTITLE…), format tag, URL, headers/referer, audio track ID, subtitle language; UI updates selected row.
- **Dependencies:** Format list model, subtitle/audio track metadata, download request builder.
- **Errors/edge cases:** No subtitles → "No available subtitles/cc"/"No captions available…"; no audio tracks → message; unsupported audio language → "Failed to load the selected audio language."; downloading a format whose URL expires → re-extract at start; keep defaults deterministic (recommend highest MP4 with audio or M4A for audio).
- **Implementation logic:** Render list from typed format models; each option carries immutable download spec; subtitle fetched as separate task or muxed if supported; persist selected `formatTag`/`finalFormatTag`; avoid duplicate labels by bitrate/codec details.
- **Evidence:** `VERIFIED` task enums, activity/dialog names, strings; mapping `PARTIAL`.

### F9.3 Confirm download / download wrapper / pre-download ad
- **Purpose:** Final confirmation, optional ad gate, and transition to a queued task.
- **Trigger/Input:** Tap "Start Download"/"Download"/"Confirm Download" from format selection, playlist, batch FAB, or external share/download intent.
- **Observed/required behaviour:** `DownloadDialogWrapperActivity` (extends `BaseSwipeBackActivity`) is a translucent wrapper (`windowBackground 2131232685`); on attach it shows the confirmation/next screen; unless `key_skip_start_download_ad` is true it runs pre-download ad logic through `StartDownloadAdViewModel` (extras `key_start_count`, `key_interval`, `key_ad_shown`); tapping outside (`onTouchEvent`) finishes the wrapper; custom finish transitions `2130771988`/`2130771990`; `ExternalDownloadDialogWrapperActivity` handles external dialog intents. Ad-reward gates appear in strings ("Watch ad to download"), but exact gating conditions/eligibility are `PARTIALLY VERIFIED`. [VERIFIED class logic/strings/layout ids; ad decision logic PARTIAL]
- **Output/state changes:** A download task is created (F10.1) and UI shows "Start downloading…"/"Download started!"; wrapper finishes; if ad required, ad shown before continuing; cancellation leaves no task.
- **Dependencies:** `DownloadManager`/enqueue API, `StartDownloadAdViewModel`, ad SDK/mediation, task storage, notification permission (optional).
- **Errors/edge cases:** Storage/path not set or unavailable → F9.4/F10; not enough space → warning; duplicate task → "Download again"/duplicate prompt (exact duplicate behavior PARTIAL); ad failed/unavailable → proceed without reward (should not dead-end); permission absent; double-tap Start → single enqueue (idempotency requirement); rotation/outside touch cancels safely.
- **Implementation logic:** Treat ad as optional gate: load ad only if policy says; on dismiss/complete invoke single enqueue; disable button while enqueuing; use `key_skip_start_download_ad` as internal bypass for flows that already showed an ad/granted reward; never block offline downloads on ad network failure; close transparent wrapper with slide animation.
- **Evidence:** `VERIFIED` `DownloadDialogWrapperActivity` decompile, strings; ad gating `PARTIAL`.

### F9.4 Download preconditions: path, permissions, storage, vault lock mode
- **Purpose:** Ensure chosen destination is writable, has space and matches user's privacy choice before downloading.
- **Trigger/Input:** Start download when no path/permission, after choosing "Download path" or when "Lock into Vault"/lock mode is enabled; low disk space.
- **Observed/required behaviour:** If storage access or download path is missing/invalid, guide to allow access or pick another path (F16.2). Pre-check free space (warning if insufficient; messages in `MASTER_SPEC.md` §13.1). When lock mode is enabled and Vault password exists, task is marked private (`lock=1`, `originPath`, `lockTime`) and saved into Vault, hidden from File tab; if no Vault password, "To download files into Vault, please set password first"; strings "Lock mode is ON. This file will be downloaded privately and locked into Vault." [VERIFIED task columns/strings; exact UI placement PARTIAL]
- **Output/state changes:** Validated destination (internal/SD/SAF URI) attached to task; lock flags stored on task; blocked flows return to permission/path/Vault-password screens.
- **Dependencies:** `ChooseDownloadPathActivity`/`SwitchStorageActivity`, storage stats, permissions, Vault password helper.
- **Errors/edge cases:** SD card removed mid-task (F10.3); SAF URI permission lost; low space for estimated size AND conversion temp files; path contains invalid characters; vault locked/locked-file collision → unique name; never write plaintext to public folder in vault mode.
- **Implementation logic:** Validate/resolve destination via `DestinationResolver`; estimate needed bytes = content length + temp buffer; use StorageStatsManager; store content URI/tree permission if SAF; request write permission; branch to VaultRepository: encrypt to private storage; reflect in task record.
- **Evidence:** `VERIFIED` task columns/strings/activities; flow `PARTIAL`.

---

## 11. F10 — Download Queue, Execution & Post-processing

### F10.1 Enqueue task and persist
- **Purpose:** Create a durable task so downloads survive UI/process restarts and can be observed by all components.
- **Trigger/Input:** Confirmed download (F9.3), batch item, share/paste, self-upgrade, plugin/patch, subtitle, WhatsApp save (if handled as task), audio conversion.
- **Observed/required behaviour:** Create record in `taskinfo` via `SnaptubeContentProvider` (insert returns `.../id/<rowId>`); `query` sets notification URI; fields populated (`type`, `title`, `thumbnailUrl`, `requestUrl`, `filePath`, `referer`, `formatTag`, `contentType`, `status` PENDING, `createdTime`, `identity`, `extra`, `visible=1`, etc.); `DownloadService`/`DownloadManager` notified and foreground service starts for active tasks. [VERIFIED provider/table fields/service logic; enqueue call-chain PARTIAL]
- **Output/state changes:** Row with PENDING (or PAUSED when policy blocks) appears in downloading list; FGS/notification updates.
- **Dependencies:** SQLite `snaptube.db` v21, ContentProvider, `DownloadManager`, task adapters, permission/path validation.
- **Errors/edge cases:** DB write failure → user error, no ghost progress; duplicate identity → dedupe or prompt; invalid URL/file path → "Missing download link"/validation error; too many tasks → still queue PENDING subject to max concurrent; process killed immediately after enqueue → row persists and service restarts on next app/scheduler event.
- **Implementation logic:** Single `TaskRepository.enqueue(request)` in DB transaction; assign UUID + dedupe hash; return row ID; schedule work/start FGS idempotently; separate raw download tasks from derived conversion/subtitle tasks via parent ID/extra (rebuild design).
- **Evidence:** `VERIFIED` `SnaptubeContentProvider` behavior, `taskinfo` columns, enums; orchestration `PARTIAL`.

### F10.2 Run active tasks (network engine, HLS, progress)
- **Purpose:** Download bytes reliably with concurrency/speed/network policy control.
- **Trigger/Input:** Scheduler picks PENDING tasks (subject to `setting_max_download_task`, connectivity policy, Wi-Fi/cellular thread settings, speed limit); user pauses/resumes.
- **Observed/required behaviour:** Low-level engine progresses through `ST_CONFIRMING_TOTAL_SIZE` → `ST_TOTAL_SIZE_CONFIRMED` → `ST_CREATING_FILE` → `ST_FILE_CREATED` → `ST_DOWNLOADING` → `ST_FINISHED`/`ST_ERROR`; direct HTTP uses Range/Content-Range for resume and multi-segment (default 4 threads/task via `download_threads_per_task`, clamped 1–10; Wi-Fi/cellular defaults differ; max 9 on slider +1 display, notice about slowing phone); HLS uses m3u8 downloader, segment download and merge (`MediaRemuxer`, `MergeStrategy`); progress/speed/ETA persisted and published; a ~200 ms polling loop in `DownloadService` refreshes UI/notifications while active. [VERIFIED classes/enums/settings strings/service logic; exact scheduling algorithm PARTIAL]
- **Output/state changes:** Task moves to RUNNING, updates `current_bytes`, `total_bytes`, `progress`, `download_speed`, `runningDescription`; partial file/segments on disk; observers update.
- **Dependencies:** Network stack, range/retry handling, file system/SAF, `TaskInfo` store; no direct evidence of a specific HTTP client; `current_download_id` column suggests optional platform DownloadManager use for some types (`UNKNOWN`).
- **Errors/edge cases:** Unknown total size → indeterminate; server ignores Range → restart safely/truncate; HTTP 416/redirect loops; 403/expired URL → retry/re-extract; timeouts → retry policy; no space → pause/fail with specific reason; network switch Wi-Fi↔cellular → policy re-evaluation; speed limit applies per task or global (design choice; original `UNKNOWN`); app killed → on restart reconcile partial files; HLS segment 404 → retry/fail; concurrent writes to same destination → unique names.
- **Implementation logic:** WorkManager/foreground service + OkHttp; per-task segment pool bounded; random-access file/SAF `openFileDescriptor`; resume from persisted progress validated by ETag/Last-Modified or re-fetched ranges; HLS parser downloads AES-128 keys if provided (only for authorised content), sequential/limited parallel segments, merge with ExoPlayer/M3U8 writer or Media3 Transformer; throttle by token bucket; connectivity callback; checkpoint progress at most every 500 ms–1 s; keep a single source of truth.
- **Evidence:** `VERIFIED` state enum, settings/layout, Range classes, service polling; engine internals `PARTIALLY VERIFIED`.

### F10.3 Pause, resume, retry, cancel, delete, failure handling
- **Purpose:** Keep the user in control and recover from failures without corrupting files/history.
- **Trigger/Input:** Pause/resume per task or "Pause all"/"Continue all"; "Retry"/"Retry download"; cancel/delete task; system/network/storage events; task failure.
- **Observed/required behaviour:** `TaskStatus`: RUNNING, PENDING, ERROR, PAUSED, FINISH, DELETED, WARNING; fail reasons for extraction/download/conversion; `task_fail_times`, `has_auto_retry`, `has_manual_retry`, `start_times`, `finishedTime` track retries; UI copy "Pause all", "Continue all", "Sure to quit downloading the selected videos?", "Are you sure you want to delete this task?", "Retry", "Download failed, click to retry", "Delete Task", "View download history", "Check deleted download history to find more.", "Download again". Pause stops network and keeps partial data; resume continues; ERROR allows retry; DELETE removes row/file or keeps history depending on action (PARTIAL). [VERIFIED enums/columns/strings; exact transition graph PARTIAL]
- **Output/state changes:** Status and timestamps updated; partial/final file removed on delete; notification/UI reflect; auto-retry increments counters; media/history updated on delete.
- **Dependencies:** Task repository, workers, file store, media DB/history, SD mount receivers.
- **Errors/edge cases:** Pause during conversion → wait for safe point/cancel conversion temp; delete running task → cancel worker then delete; resume after process death → reset transient RUNNING tasks; 403/expired URL → re-extract if plugin available; insufficient space; SD card removed → "The SD card is pulled out and the downloaded file will be stored in the Internal Storage" or fail with path error; no auto-retry infinite loops; don't resume when cellular allowed=false; WARNING state (e.g., completed with metadata limitation) treated as non-fatal.
- **Implementation logic:** Explicit state machine; cancelling coroutine/worker scoped by task ID; mark RUNNING → PAUSED/ERROR on app/service restart; retry policy exponential backoff capped, then manual; remove temp files on cancel; keep deleted record in `history` only if user chose record-only delete; MediaStore cleanup.
- **Evidence:** `VERIFIED` enums/columns/strings; exact UI confirmation mapping `PARTIAL`.

### F10.4 Post-processing, conversion and completion
- **Purpose:** Produce the requested final format and make it visible to the user and system.
- **Trigger/Input:** Raw download finished for TASK_MP3/TASK_M4A/TASK_WEBM/TASK_WEBM_MP3/TASK_EXTRACT_AUDIO/TASK_1080P/TASK_LYRIC/TASK_SUBTITLE etc.; or merged HLS output.
- **Observed/required behaviour:** After bytes download, if conversion/remux is required, status text shows "Download completed, converting"/"Converting %d%%…"/"Processing file %1$d%%"/"Conversion started"; native converters (`libmp3cvt.so`, `libvideo_v1*.so`) and FfmpegTaskScheduler perform conversion; resulting file takes final path/format (`finalFormatTag`); task becomes FINISH; history/media scanner updates; completion notification/action ("Download completed, click to play/check/install"). [VERIFIED enums/strings/native libs/columns; native invocation details UNKNOWN]
- **Output/state changes:** Final file at `filePath`; temp/raw files removed; media DB/history rows added; task fields finished; notification posted; if vault-locked, file encrypted/private and hidden from public views.
- **Dependencies:** Converter scheduler/native libs, temporary storage ≥2× output, media scanner, notification manager, history DB, file provider.
- **Errors/edge cases:** Conversion failure → DOWNLOAD_CONVERT error + retry (re-download? partial?); "Not enough space to convert"; unsupported codec/container; interrupted conversion cleans temp; output filename collision → suffix; audio extraction from video with no audio track → clear error; conversion ETA/progress updates; storage removed.
- **Implementation logic:** Media3 Transformer/FFmpegKit or licensed converter for rebuild; work in app cache/temp on same volume then atomic move; pre-check output space; update status runningDescription; rename with conflict resolution; MediaStore insert/scan on completion; finalize history transaction then notify UI.
- **Evidence:** `VERIFIED` task types/strings/native libs/fields; conversion pipeline `PARTIALLY VERIFIED`.

### F10.5 Download service lifecycle & recovery
- **Purpose:** Keep downloads alive when app is backgrounded and stop cleanly when idle.
- **Trigger/Input:** Task enqueue/start/status changes; all tasks finish/pause/error; playback active; boot/alarm/work manager triggers.
- **Observed/required behaviour:** `DownloadService` starts while active tasks exist or playback state requires it, shows grouped FGS notification (`group_key_downloading`, channel `A_Channel_Id_Download_Progress`), polls task state (~200 ms) and observes task provider; sets global manager flag; stops/suspends itself when idle; `BackgroundDownloadService` specialUse exists for ExoPlayer download restart action. [VERIFIED service decompile + components; some wiring PARTIAL]
- **Output/state changes:** Service foreground/stopped; notification updates/removes; global download flag.
- **Dependencies:** `FOREGROUND_SERVICE_DATA_SYNC`/`MEDIA_PLAYBACK`/`SPECIAL_USE`, `WAKE_LOCK`, notification channels, provider observers.
- **Errors/edge cases:** FGS start restrictions (background start on recent Android) → schedule expedited work/retry; notification permission denied → service still runs (notification may be hidden by system); OS kills service → restart pending tasks on next valid trigger; no tasks → stopSelf prevents battery drain; duplicate service starts idempotent.
- **Implementation logic:** `onStartCommand` returns START_STICKY only when needed; startForeground promptly with required type; replace 200 ms polling by Flow/callback in rebuild; stopForeground/stopSelf when idle; WorkManager fallback with expedited work.
- **Evidence:** `VERIFIED` `DownloadService` decompile, manifest; scheduling specifics `PARTIAL`.

---

## 12. F11 — Notifications, Push, Clipboard & Background Helpers

### F11.1 Download notifications & channel toggles
- **Purpose:** Show progress/completion/failure outside the app and let users control notifications.
- **Trigger/Input:** Task starts/progress/completes/fails; tap/action on notification; toggles in Settings → Notification (`setting_setting_channel_download`, `setting_setting_channel_download_complete`).
- **Observed/required behaviour:** Channel `A_Channel_Id_Download_Progress` for ongoing (group `group_key_downloading`), `B_Channel_Id_Download_Completed` for completion; content titles "Downloading %1$s %2$s", "Download complete", "Download completed, click to play/check/install", "Download failed, click to retry", "%d download tasks finished!"; action intents routed via `TaskReceiver` (open, list, hide, list-hide, open self-upgrade APK); tapping opens File/Download list. Toggles persist and disable corresponding channel/notifications. [VERIFIED channels/strings/service/receiver; exact channel importance and individual toggle implementation PARTIAL]
- **Output/state changes:** Notification posted/updated/cancelled; tap opens app destination; unread/task flags may update.
- **Dependencies:** `NotificationManagerCompat`, channels, PendingIntents, `TaskNotificationManager`, `TaskReceiver`, prefs, POST_NOTIFICATIONS.
- **Errors/edge cases:** No permission → post is no-op; channel disabled by user in system settings → in-app toggle should reflect/guide; many tasks → progress summary + limited per-task rows to avoid spam; hide action should not cancel actual downloads; task stale/deleted → PendingIntent no-op with "task unavailable" handling; API <26 channels not required.
- **Implementation logic:** Stable channel IDs; `PendingIntent.FLAG_IMMUTABLE|UPDATE_CURRENT`; group summary; throttle progress updates; notification actions call task use cases directly; map user toggle to channel enable/disable or skip posting.
- **Evidence:** `VERIFIED` service/constants/strings/settings prefs; importance flags `UNKNOWN`.

### F11.2 Tools bar notification service
- **Purpose:** Provide quick access to cleaner/tools from a persistent notification bar.
- **Trigger/Input:** Enable "Toolbar"/"Tool notifications" (`setting_show_music_tools_bar` default true, `setting_toolsbar_on`); package replace; tap notification/action.
- **Observed/required behaviour:** `ToolbarService` FGS `specialUse` manages notification toolbar (`Channel_Id_Tools_Bar`); prefs switches; turning off prompts confirmation "Once you turn off ToolBar, you can't quick access to clean tools (Not Suggested)" with "Keep it on"/"Turn off"; enabling copy "Toolbar, keep it on to clean faster"; `NotificationToolBarReceiver` handles close action; `ToolbarSelfUpdateReceiver` refreshes on `MY_PACKAGE_REPLACED`; slot deliver activities exist. [VERIFIED components/strings/prefs; notification layout/actions UNKNOWN]
- **Output/state changes:** Notification present/absent; toggles persisted.
- **Dependencies:** FGS types, notification channels, cleaner entry intents (`clean_from_toolbar`), ad/tool slot config.
- **Errors/edge cases:** FGS restriction/notification permission denial; process restart → restore only if pref on; package replace refresh; user swipes away → service may recreate or respect dismissal (UNKNOWN).
- **Implementation logic:** Rebuild as optional persistent notification with clean action shortcuts; respect user choice; do not silently re-enable after disabled; start FGS on boot only as allowed; use `specialUse` property if implemented.
- **Evidence:** `VERIFIED` classes/strings/prefs; runtime behavior `PARTIAL`.

### F11.3 Push messaging (FCM)
- **Purpose:** Deliver server messages: recommended content, update announcements, tool notifications, deep-link pushes.
- **Trigger/Input:** FCM message to `FcmService` (exported, `MESSAGING_EVENT`, process `:message`); token/registration.
- **Observed/required behaviour:** `FcmService` receives message → `PushEntityParseService` parses entity; persisted in `sp_fcm_push_intent`/`sp_fcm_push_intent_record`; category handling controlled by `setting_setting_channel_push` (Recommended content), `setting_setting_channel_upgrade` (Snaptube updates), `setting_setting_channel_cleaner` (Tool notifications), channel `Channel_Id_Push`; displayed notification/in-app message; on tap routes to `ExploreActivity` extra `launch_from=notification_push`, URL, tab name (`arg_init_tab`/`url`/`tab_name`) or in-app message center. [VERIFIED service/provider/prefs/strings/ExploreActivity handling; payload schema UNKNOWN]
- **Output/state changes:** Push record stored; notification/message shown; navigation on tap; read state updated.
- **Dependencies:** Firebase Messaging, `POST_NOTIFICATIONS` (33+), channel, `MessageProcessProvider`, routing.
- **Errors/edge cases:** Invalid/malformed payload ignored; unsupported type/target; category disabled → no visible notification; app foreground vs background behavior; duplicate collapse key; expired campaign; missing deep-link target → fallback home; token refresh failure.
- **Implementation logic:** Validate JSON schema; whitelist target types; store pending intent; create channel; permission-aware display; sanitize URL/target before navigation; support data-only messages.
- **Evidence:** `VERIFIED` components/prefs/strings; protocol `UNKNOWN`.

### F11.4 Clipboard link monitor
- **Purpose:** Offer to download when user copies a supported link and returns to the app.
- **Trigger/Input:** Clipboard contains an http(s) URL, app in foreground (`ClipMonitorService` FGS specialUse); user taps prompt "Open now"/dismiss.
- **Observed/required behaviour:** Shows prompt "Download from the link you copied?" with "Open now"/dismiss (exact UI form UNKNOWN — activity/notification); on accept routes URL to extraction/download flow; respects cooldown to avoid repeated prompts. [VERIFIED service/strings; exact trigger frequency/UI PARTIAL]
- **Output/state changes:** Pending link stored/handled; prompt shown once per link; no background clipboard reads on Android 10+ (requires foreground).
- **Dependencies:** `ClipboardManager` (primary clip + MIME/text), foreground lifecycle, app prefs for last handled link, notification permission if notification prompt used.
- **Errors/edge cases:** Non-text clip, huge text, no URL, unsupported scheme → ignore; same link copied again should not loop; sensitive clipboard content must not be logged/persisted; Android 10+ restricts clipboard access outside focus; user already in download flow → suppress.
- **Implementation logic:** Observe `PrimaryClipChangedListener` only while app foreground or use periodic foreground check; hash URL for dedupe; show snackbar/dialog; never auto-download without confirmation.
- **Evidence:** `VERIFIED` service/class manifest + strings; trigger mechanics `PARTIAL`.

### F11.5 Cleaner and scheduled background tasks
- **Purpose:** Remind users to clean and keep config/update checks alive.
- **Trigger/Input:** `Channel_Id_Cleaner` reminder schedule; `SnapTubeOnlineConfigScheduleReceiver` (`CHECK_ONLINE_CONFIG`), `CheckSelfUpgradeReceiver` (`CHECK_SELF_UPGRADE`), `RebirthJobService`, `AlarmService`, WorkManager jobs.
- **Observed/required behaviour:** Periodic/scheduled jobs fetch online config/update/clean reminders subject to preference toggles; cleaner notification opens `CleanActivity` with `clean_from=clean_notification_entrance`; scheduled receivers exist with manifest filters. Intervals and exact job content `UNKNOWN`. [VERIFIED components/strings/prefs]
- **Output/state changes:** Config/update cache refreshed; notifications shown; jobs rescheduled after boot.
- **Dependencies:** AlarmManager/JobScheduler/WorkManager, `RECEIVE_BOOT_COMPLETED`, notification channels, network.
- **Errors/edge cases:** Doze delays; reboot loses alarms unless rescheduled; no network → retry later; disabled toggles stop notifications; avoid exact alarms unless core.
- **Implementation logic:** WorkManager periodic minimum 15 min with constraints; unique work; store last-run; respect toggles; boot receiver re-registers; foreground not required for fetch.
- **Evidence:** `VERIFIED` manifest components; schedules `UNKNOWN`.

---

## 13. F12 — File Tab & Local Media Management

### F12.1 File tab landing and downloaded list
- **Purpose:** Show user's downloaded media and files with filters, sort, local search and mini player.
- **Trigger/Input:** Select File tab; `FilesFragment` loads; optional extra `extra.L.task_status`; first app launch media scan; local search; filter/sort.
- **Observed/required behaviour:** `FilesFragment` layout `0x7f0c01c5`: top status-bar space; white header "Downloaded" (`status_layout`, gone until data/condition) + `DownloadEmptyView`; `CoordinatorLayout` with transparent `AppBarLayout` hosting expandable `DownloadingHeaderView` (gone; scroll|exitUntilCollapsed) and `downloaded_container` hosting `DownloadedTaskFragment`; bottom `music_bar_container` (MusicBarFragment); centered loading `ProgressBar`. Empty variants: no-files ("No files yet… Try the ways below to download" with CTA) and no-storage-access ("Allow storage access to show downloaded files", "Allow files access to save downloaded files", button "Allow"). First launch triggers media scan (`MediaFileScanner$From.APPLICATION_FIRST_LAUNCH`). List supports filter chips All / Music only / Picture etc. / Video only / Cancel filter and sort/date/size/title controls; `DownloadedSelectFragment` enables multi-select; `ApkAdViewHolder` may insert an ad row. [VERIFIED layout/class/strings; exact header visibility logic PARTIAL]
- **Output/state changes:** Files shown/empty/permission state; filter/sort persisted or session state; loading hides when scan finishes; tapping downloads opens preview (F12.4); mini bar shown when player active.
- **Dependencies:** `snaptube.db`/Room history, media DB/index, MediaStore scan, storage permission, PlayerService, Glide thumbnails, `DownloadedTaskFragment`.
- **Errors/edge cases:** Permission denied → empty permission variant; file deleted externally → row refresh/removed or "The file does not exist."; corrupt media → error on open; scan in progress; large libraries → paging; migration from legacy storage; directory name conflicts.
- **Implementation logic:** Repository merges completed tasks + MediaStore/local index; Flow-driven UI; MediaStore query on API 29+ with permissions/SAF; empty/loading/error states; pull-to-refresh optional; sort/filter via enum persisted in DataStore; run initial scan on first launch in background.
- **Evidence:** `VERIFIED` `FilesFragment` decompile/layout/strings; data merge `PARTIAL`.

### F12.2 File item actions (open, play, rename, delete, share, details, download again)
- **Purpose:** Manage each downloaded file/record.
- **Trigger/Input:** Tap item; overflow/long-press → action sheet (`DownloadItemActionDialog`); select multiple items; confirm dialogs.
- **Observed/required behaviour:** Tap plays video/audio in local preview/player or opens supported file; music files feed PlayerService/mini bar. Actions supported by strings/classes: share, rename ("Edit file name", validation "File name can't exceed %d characters"), delete (confirmation; possibly record-only vs file), view details (title, size, date, duration, format, source), "Open", "Download again", "Delete record", "View download history", "Check deleted download history to find more.", "Copy link"? (not verified). File operations errors: "File not found, failed to open", "The file does not exist.", "Delete failed. Try again later.", "Delete successful.", "Unsupported file type", "The format is not supported.", "No App found supporting video preview". [VERIFIED class names + strings; exact action set per item PARTIAL]
- **Output/state changes:** File renamed/deleted/opened/shared; index/history updated; task re-created on "Download again"; UI list updates.
- **Dependencies:** File storage/SAF, FileProvider, preview activities, share intents, task repository, dialog helper.
- **Errors/edge cases:** Target app absent for share/open; file missing on disk; permission revoked; name collision/empty/illegal chars/path traversal blocked; delete failure leaves row; deleting playing file stops playback; content URI grant expiry; large file share.
- **Implementation logic:** Use repository use-cases per action; for rename sanitize and validate length/extension, ensure unique sibling path; delete via SAF/MediaStore with confirmation; share via FileProvider with narrow path; details from DB/filesystem; "Download again" reuse original request spec.
- **Evidence:** `VERIFIED` strings/classes, FileProvider; action mapping `PARTIAL`.

### F12.3 Downloading list controls (file tab header / DownloadingTaskFragment)
- **Purpose:** Monitor and control in-progress downloads from the File tab.
- **Trigger/Input:** Open downloading section/header or destination `/files_downloading` via notification/task state; tap Pause all/Continue all/individual control/delete/select.
- **Observed/required behaviour:** `DownloadingHeaderView` / `DownloadingTaskFragment` with view holders (`DownloadingViewHolder`, `ApkAdViewHolder`), showing title/thumbnail/progress/speed/status text per task; actions pause/resume/cancel/retry; batch "Pause all"/"Continue all"; delete confirm "Are you sure you want to delete this task?"/"Sure to quit downloading the selected videos?"; after all finish and items move to downloaded section, list may hide (status-driven). [VERIFIED classes/strings/layout IDs; exact interaction mapping PARTIAL]
- **Output/state changes:** Task status changes via repository (F10.3); list updates from ContentProvider/Flow; header collapses/expands.
- **Dependencies:** Task repository/provider, DownloadManager, notification actions, adapters.
- **Errors/edge cases:** Tap on already finished task → open file instead; stale task row → removed; controls debounced; service not running but tasks pending → enqueue restart; ad row should not shift selection indices incorrectly.
- **Implementation logic:** RecyclerView with DiffUtil keyed by task ID; controls call single task use cases; batch actions iterate current visible non-finished tasks; empty → "No downloading task yet"; observe DB as single source of truth.
- **Evidence:** `VERIFIED` classes/strings/service; exact header behavior `PARTIAL`.

### F12.4 Local preview, gallery and media playback
- **Purpose:** Play downloaded audio/video and view images full-screen.
- **Trigger/Input:** Tap local audio/video/image; exported VIEW from other apps (`LocalMediaPreviewActivity` for content audio/video, `ImagePreviewActivity` for images); WhatsApp gallery; File tab music.
- **Observed/required behaviour:** `LocalMediaPreviewActivity` (exported) plays local audio/video with ExoPlayer and shows relevant errors; `ImagePreviewActivity`/`ImagePreviewFragment` previews images with pager; `PlayerService` supports audio playback in background and mini-player; strings include "Can't play this file", "Failed to play", "Unable to access, please try other files", "The file you selected exceeds the size limit", "This file has been deleted.", "This file has been restored.", "Play All", "Playing as audio for preview". [VERIFIED activities/classes/strings; UI layout of preview screens PARTIAL/UNKNOWN]
- **Output/state changes:** Playback state in PlayerService; viewed history?; image paging state.
- **Dependencies:** ExoPlayer, PlayerService, MediaSession, storage permissions/URI grants, image decoder (Glide).
- **Errors/edge cases:** Unsupported codec/container → error message; file missing; permission revoked; size limit for external preview; audio focus; rotate during video; content URI from external app access validity.
- **Implementation logic:** Request persistent URI permission only if needed; Media3 player with error listener; audio service for background; image pager with subsampling; validate URI scheme/authority on exported entry points.
- **Evidence:** `VERIFIED` manifest, classes, strings; visual UI `UNKNOWN`.

### F12.5 Local search
- **Purpose:** Find downloaded/local media quickly.
- **Trigger/Input:** Open local search (`LocalSearchFragment`/`LocalSearchActivity` destination `search_local`); type query; voice (if present); no-result state.
- **Observed/required behaviour:** Filter local media/files by name/title; empty/no-result shows "No result found, search for %s online" or "Can not find the result you want? Search %s online" linking to online search; recent local search persistence `UNKNOWN`. Vault has separate `VaultLocalSearchActivity` for vault items. [VERIFIED destinations/activities/strings; UI layout UNKNOWN]
- **Output/state changes:** Query string, results list; navigation to preview or online search.
- **Dependencies:** Local media repository, search index/DB query, online search route.
- **Errors/edge cases:** Case/diacritic-insensitive matching (design choice); empty query shows all/recent; deleted file disappears; large library debounce; permission loss.
- **Implementation logic:** Room FTS or in-memory filtering with debounce; highlight matches; recent local queries optional; route online fallback with same query.
- **Evidence:** `VERIFIED` nav/activities/strings; implementation `PARTIALLY VERIFIED`.

---

## 14. F13 — Vault (Private Locker)

### F13.1 Enter Vault, set password, unlock
- **Purpose:** Protect selected photos/videos/files behind a user password and keep them out of public media lists.
- **Trigger/Input:** Tools card Vault; `VaultActivity` with `vault_from` (`homescreen`, `myfile_pull_down`, `safe_box`); `VAULT_SHORTCUT`; slide-down gesture ("Slide down into Vault"); `SingleVaultActivity`/`LockFromSendActivity` from external share; password entry; first-time "Set password".
- **Observed/required behaviour:** First run shows password-setup dialog/card (layout `0x7f0c0188`: "Protect private files", "We suggest that you set a password for Vault", primary "Set password", secondary "Exit anyway"); entering a new password requires confirmation ("Confirm password"); after setup, a password entry screen unlocks the vault; wrong/empty input rejected and "Show password" toggles visibility. When Vault is empty after creating a password, main vault UI opens. [VERIFIED strings/layout/activity class; password rules/hash not evidenced]
- **Output/state changes:** Vault password state created/verified; locked/unlocked UI state (the specific key/passcode policy is implementation-defined, not copied); `vault_from=homescreen` finishing Vault may finish `ExploreActivity`; custom transitions `myfile_pull_down`/`safe_box` applied.
- **Dependencies:** `BaseSafeBoxActivity`, `safe_box_content_sp`, `Ke2` media DB, Vault password helper, Vault media container.
- **Errors/edge cases:** Weak/empty password rejected (policy `UNKNOWN`); mismatch confirmation; forgotten password → F13.3; repeated wrong attempts (rate limiting not verified; rebuild must add); process/background auto-lock policy `UNKNOWN`; configuration change preserves input state; back exits without leaving decrypted previews in recents.
- **Implementation logic:** Derive key via PBKDF2/Argon2 + random salt stored in encrypted prefs / Android Keystore; store verifier not plaintext; encrypt files individually in app-private directory with AES-GCM streaming; `.nomedia`; lock on background timeout; clear clipboard/recents thumbnails (`FLAG_SECURE` optional if product allows).
- **Evidence:** `VERIFIED` `VaultActivity` decompile, layout `0x7f0c0188`, strings; password rules/crypto `UNKNOWN`.

### F13.2 Browse, search and preview vault media
- **Purpose:** View locked items without exposing them to the Play/File tab.
- **Trigger/Input:** Unlocked Vault main UI; switch media tabs; tap item; local search (`VaultLocalSearchActivity`); mini playback controls.
- **Observed/required behaviour:** Main layout `0x7f0c01e5`: `Toolbar safe_box_tool_bar` (title "Vault"), anchor `view_more_anchor`, `TabLayout tab_media` (non-scrollable custom tabs), `CommonViewPager vp_medias` (4dp top margin), lock-tip include `0x7f0c0302` (invisible; "Slide down into Vault" hint), float include `0x7f0c0296`, `music_control_bar_container`. Items are images/videos/other supported media stored privately; preview activities (`ImagePreviewActivity`, `ImagePreviewFragment`, video preview) display within vault context; "Files in Vault won't be seen in Play tab" (`0x7f11087b`). [VERIFIED layout/classes/strings; exact tab set per media type PARTIAL]
- **Output/state changes:** Selected tab/page; preview state; vault-scoped search results; playback state if audio/video.
- **Dependencies:** Vault media index/DB, encrypted file provider/decrypting data source, Glide/ExoPlayer integration, search.
- **Errors/edge cases:** Corrupt/undecryptable file → "Unable to access, please try other files"/skip; missing thumbnail → generic placeholder; huge library paging; media codec unsupported; decryption failure never crashes; lock during preview → close and lock.
- **Implementation logic:** Decrypt to memory/temp app-private file on demand only for active viewer; never expose vault paths via public MediaStore/FileProvider; clear temp on close; use thumbnail generation after decryption or encrypted thumbnail store; local search checks after unlock.
- **Evidence:** `VERIFIED` layout/strings/classes; crypto/index implementation `UNKNOWN`.

### F13.3 Change password, security email and recovery
- **Purpose:** Let users change password and reset a forgotten one through a verified email.
- **Trigger/Input:** Vault settings/security options: "Change password", "Forgot password", "Security settings", "Set security email"; enter email → receive/verify code or link → reset.
- **Observed/required behaviour:** Strings: "Change password", "Change your password", "Forgot password", "Set security email", "Please set security email to help you retrieve password if necessary", "Select an email to set as the security email in case you forget your password", "Log in to your security email account to verify and reset your password", "Verify your security email to reset your password.", "Security email set", "Security verified. Update in snaptube", "Verify your security email to reset your password". Changing password should re-wrap the data key rather than re-encrypting everything (rebuild design). [VERIFIED strings; email verification mechanism/backend `UNKNOWN`]
- **Output/state changes:** Password updated; security email stored; verification state updated; on success user can set a new password and access vault.
- **Dependencies:** Email verification service (original backend protocol UNKNOWN), password helper, secure prefs.
- **Errors/edge cases:** No email configured → explain and offer set email; invalid email; network failure; expired/mistyped code; verification link reuse; account enumeration avoided; resend rate-limit; if verification cannot be supported offline, rebuild should offer documented fallback (e.g., recovery key) rather than fake recovery.
- **Implementation logic:** Rebuild: local recovery key or backend-verified reset; never store plaintext password/email verification secret; invalidate sessions and require fresh login after reset; update key wrapper atomically; show clear "verified" state.
- **Evidence:** `VERIFIED` strings; protocol `UNKNOWN`/`INFERRED`.

### F13.4 Lock files into Vault
- **Purpose:** Move selected local files/photos/videos or received shares into private storage.
- **Trigger/Input:** Share/send (`LockFromSendActivity`, exported SEND/SEND_MULTIPLE), `SingleVaultActivity` (exported), `ImageChooseActivity`/`ImageChooseLandingActivity` from picker ("Lock into Vault", "Lock %d files", "Lock 1 file", "How to lock files from gallery"), `LockFromInsideActivity`, file-manager action.
- **Observed/required behaviour:** Requires Vault password; selected files are copied/encrypted into Vault and removed/hidden from original publicly visible location after success; UI shows "Locking..."/"Lock %d files"/"Unlocking..."; feedback "Lock failed" on failure; system files blocked ("No access to lock system files"); locking mode for downloads ("Lock mode is ON. This file will be downloaded privately and locked into Vault."). [VERIFIED classes/strings; migration ordering/original deletion behavior PARTIAL]
- **Output/state changes:** Vault index entries added; source file deleted or moved atomically per implementation; Play tab refreshed; download task flags set for lock-mode downloads.
- **Dependencies:** Storage permissions/URI grants (including persistable permissions for external send URIs), Vault crypto, `Ke2`, MediaStore cleanup, password gate.
- **Errors/edge cases:** User cancels password; wrong password; file already in vault; insufficient space; source deleted during move; unsupported URI/file type; multiple selection partially succeeds → report per-item result; do not lose data if encryption fails (only delete source after verified write + commit); external share URIs may be short-lived.
- **Implementation logic:** Stage encrypted temp in vault dir, verify, update DB, then delete source (or mark hidden where deletion not allowed); for download-lock mode route bytes directly to vault writer without plaintext public file; return counts/failures.
- **Evidence:** `VERIFIED` exported activities/strings; atomicity/flow `PARTIAL`.

### F13.5 Unlock / restore from Vault
- **Purpose:** Move vault content back to public storage or a backup folder.
- **Trigger/Input:** Select vault items → "Unlock from Vault"; choose restore action; original path unavailable.
- **Observed/required behaviour:** Prompts before restoring; attempts original path; if unavailable asks "The original path is unavailable. Do you want to unlock the file(s) to the backup folder?" and after success shows "File has been unlocked to the following folder" (`0x7f11027b`); failures show "Unlock failed". Restored files become visible in MediaStore and File tab after scan. [VERIFIED strings; exact backup folder path/name `UNKNOWN`]
- **Output/state changes:** Decrypted file written to destination; vault DB record removed/moved; source in vault deleted after success; media scan; public listing refreshed.
- **Dependencies:** Storage destination/SAF, MediaStore, vault crypto, media scanner.
- **Errors/edge cases:** No space, destination read-only, original folder missing (e.g., SD removed), file name conflict → unique name, permission revoked, interruption → keep vault copy until write verified; exposure warning (restored file becomes visible).
- **Implementation logic:** Choose destination (original if valid else app backup folder), decrypt to temp on target volume, atomic rename, MediaStore insert/scan, then remove vault record/encrypted file; verify checksum before deletion.
- **Evidence:** `VERIFIED` strings; exact flow `PARTIAL`.

### F13.6 Vault trash and 30-day retention
- **Purpose:** Recover accidentally deleted vault items and purge after retention.
- **Trigger/Input:** Delete item inside Vault; open "Trash"/"Recently deleted"; restore or permanently delete; retention expiry.
- **Observed/required behaviour:** Deleted items go to Trash; strings "Trash", "Trash is empty", "No recently deleted files found.", "Recently deleted", "Files will be permanently deleted after 30 days." Restore ("This file has been restored.") and permanent delete; after 30 days cleanup; "No cleanup history yet" refers to cleaner history (F15). [VERIFIED strings; automatic purge mechanism `UNKNOWN`/INFERRED]
- **Output/state changes:** Trash entries created/restored/purged; storage freed after purge; empty-trash UI.
- **Dependencies:** Vault DB with deletedAt, scheduled Worker/cleanup on app start, crypto keys.
- **Errors/edge cases:** Restore when password/key unavailable; purge while app killed → next app start resolves; storage full during restore; clock changes affect 30-day calculation (use elapsedRealtime/DB timestamp policy).
- **Implementation logic:** Soft-delete metadata with deletedAt; encrypted bytes stay in private dir; daily WorkManager purge older than 30 days; restore returns to vault only if password unlocked; permanent delete overwrites/removes key and file.
- **Evidence:** `VERIFIED` strings; behavior `INFERRED`.

---

## 15. F14 — WhatsApp Status Saver

### F14.1 Open Status Saver and grant access
- **Purpose:** Detect available WhatsApp status media and obtain the access needed to read/copy it.
- **Trigger/Input:** Tap Tools card "Status Saver" (`WhatsAppStatusActivity`/`WhatsAppStatusFragment`) or related shortcut; permission state read.
- **Observed/required behaviour:** Layout `0x7f0c020f`: top `title_bar` with close image `iv_close`, centered "How to download", download icon `iv_download`, help icon `iv_how_to_use`; content include `0x7f0c0160`; transient banner `tv_added` ("%s status updated"). On no storage permission shows `WhatsAppNoPermissionFragment` with rationale "Please allow Snaptube to access media and files so that you can save WhatsApp status." (`0x7f1108d7`) and Allow action. On grant, scans WhatsApp status directories for images/videos and displays them. [VERIFIED layout/classes/strings; exact source directories/WhatsApp variants `UNKNOWN`]
- **Output/state changes:** Permission state; media list populated; banner may appear when new status files detected (`%s status updated`).
- **Dependencies:** Storage/all-files access, media permission on 33+, file APIs on WhatsApp status folders, `MediaStore`, WhatsApp/WhatsApp Business install state.
- **Errors/edge cases:** WhatsApp not installed or no statuses → empty/help state; scoped storage prevents access on some versions → guide to folder picker/SAF or explain limitation; permission revoked; storage unmounted; WhatsApp Business folder; empty/zero-byte temp files.
- **Implementation logic:** Do not hard-code only one path; candidates: `Android/media/com.whatsapp/WhatsApp/Media/.Statuses`, legacy `WhatsApp/Media/.Statuses`, Business equivalents; filter `.statuses`?/media extensions; on API 30+ use app-specific allowed access/SAF if all-files not granted; show transparent explanation of limits.
- **Evidence:** `VERIFIED` `WhatsAppStatusFragment` decompile/layout/strings; directories `PARTIALLY VERIFIED`.

### F14.2 Browse statuses and view full screen
- **Purpose:** Preview status images/videos and pick what to save.
- **Trigger/Input:** Select status thumbnail in grid/list; swipe between items; video play/pause/seek; share/close.
- **Observed/required behaviour:** Clicking opens `GalleryActivity` + `GalleryItemFragment` with `ImageGalleryView`/`VideoGalleryView`, `VideoCoverView`, `SeekbarWrapperView`; images full-screen with zoom/pan likely (gesture support not confirmed); videos play via ExoPlayer with seekbar; header download/save and help actions. [VERIFIED classes/layout include refs/strings; visual pager/zoom details PARTIAL]
- **Output/state changes:** Selected media index; playback state; share/save actions.
- **Dependencies:** WhatsApp status files (read-only), image/Video views, ExoPlayer, media DB.
- **Errors/edge cases:** File disappears while viewing ("This file is unavailable"/"Unable to access, please try other files"); unsupported video codec; corrupt file; rotation; back returns to list.
- **Implementation logic:** Read-only MediaStore/file index; pager with one video player active; seekbar lifecycle tied to fragment; share via content URI (FileProvider) with validated MIME; do not modify originals.
- **Evidence:** `VERIFIED` classes/strings; interactions `PARTIAL`.

### F14.3 Save status to gallery / download
- **Purpose:** Copy selected WhatsApp status media to the device gallery or download folder.
- **Trigger/Input:** Tap download/save icon or per-item save; "save all" if offered; watch-ad prompt "Watch status you want to save" / "Watch ad to download" if gated; optional "How to download" tutorial flow.
- **Observed/required behaviour:** Copy status file into user's media location (`MediaStore` insert or download folder), show added/confirmation banner or notification, trigger media scan; "How to download" explains "Watch full status you want to download"/"Download viewed status from %s"/"Open WhatsApp Status" steps. Some flows may require watching an ad/reward before saving (strings; gating conditions PARTIAL). [VERIFIED layout/classes/strings + MediaStore insert in helper; exact gating/cooldown PARTIAL]
- **Output/state changes:** New public MediaStore/file copy created (original untouched); item marked added; banner "status updated" or toast; media scanner notified.
- **Dependencies:** Storage write access, MediaStore, FileProvider, ad SDK (optional), `WhatsAppDownloadFragment`, `GalleryActivity`.
- **Errors/edge cases:** No write permission → rationale; no space → error; duplicate save → suffix/overwrite prompt (design choice; original `UNKNOWN`); destination folder missing → create; MIME type wrong → extension mapping; saving while file is mid-write by WhatsApp; ad unavailable → allow save or show retry (must not lose item).
- **Implementation logic:** Validate source is within status directory; stream copy to temp then MediaStore insert with `RELATIVE_PATH`/legacy path; verify copy size/hash; show success only after insert; no ad gate for already-owned local file? (policy decision); expose download location to user.
- **Evidence:** `VERIFIED` classes/layout/strings/MediaStore helper; runtime behavior `PARTIAL`.

### F14.4 How-to-use and help
- **Purpose:** Teach users how to generate/view statuses and troubleshoot.
- **Trigger/Input:** Tap help icon (`iv_how_to_use`) or "How to download" header/empty state.
- **Observed/required behaviour:** Shows `WhatsAppHowToUseFragment`/`WhatsAppHelpFragment` steps (open WhatsApp Status, view the status you want, return to Snaptube, save), with platform instructions ("Open WhatsApp Status"; strings "1. Play the video you want to download...", "Ready to download!"). [VERIFIED classes/strings; exact illustrated steps PARTIAL]
- **Output/state changes:** Help screen shown/dismissed; no data changes.
- **Dependencies:** Static layouts/assets/instructions.
- **Errors/edge cases:** Copy should not promise functionality unavailable due to Android storage policy; update copy per OS version; back returns to saver.
- **Implementation logic:** Simple scrollable help with steps and localised strings; link out to WhatsApp if installed; detect path limits on newer Android.
- **Evidence:** `VERIFIED` fragments/strings.

---

## 16. F15 — Cleaner, Boost, App Manager & Photo Clean

### F15.1 Cleaner dashboard and scan
- **Purpose:** Show reclaimable junk, tool shortcuts and device health, then scan on demand.
- **Trigger/Input:** Open Cleaner from Tools card ("Clean"), notification/toolbar, shortcut (`OuterScanActivity`), `PhoneBoostActivity`, or `clean_from` entry (`homescreen`, `shortcut_entrance`, `clean_notification_entrance`, `clean_from_toolbar`); start scan.
- **Observed/required behaviour:** `CleanActivity`/`CleanBaseActivity` host fragments (`CleanHomeV3Fragment`, `BoostFragment`, `AppManageFragment`, `LargeFilesCleanFragment`, `NewTrashFragment`, `TrashPreviewFragment`, `WhatsAppCacheQuickCleanFragment`, photo-clean detail). Home shows headline "%s junk available to clean"/"Cleaner", "Quick clean to release phone space", category cards (Junk files/App Cache/App Data/Residual files/Large files/WhatsApp clean/Photos/Phone boost/Trash/App Manager), last cleaned, and upgrade prompt. Scan states: "Scanning files"/"Scanning for issues & optimizations…"/"Calculating…" → results; "No junk found", "Phone Runs well". [VERIFIED fragments/strings; exact home layout not enumerated `UNKNOWN`]
- **Output/state changes:** Scan progress/state and category totals; last-cleaned info; notification state.
- **Dependencies:** Storage/all-files access, `StorageStatsManager`/PackageManager (app cache/sizes), MediaStore/file scanning, cleaner repositories/use-cases, `PACKAGE_USAGE_STATS` for app manager, FGS/foreground watcher.
- **Errors/edge cases:** Permission missing → rationale/guide; scan cancelled or interrupted → idle/partial results; storage removed; concurrent scan prevented; huge storage → streaming scan; OEM-protected directories skipped; low-memory/large file lists paginated.
- **Implementation logic:** WorkManager/coroutine scan with progress Flow; compute sizes with `StorageStatsManager` when permitted; present transparent categories and totals; no deceptive "phone runs well" claim without actual checks; allow rescan; cancel on background/stop.
- **Evidence:** `VERIFIED` classes/strings/repositories; UI layout `UNKNOWN`.

### F15.2 Junk/cache/app-data cleaning
- **Purpose:** Free storage safely with user confirmation.
- **Trigger/Input:** Select junk categories / "Clean up" / "Quick clean"; choose "Clean App Data" or cache items; confirm cleanup; notification entry.
- **Observed/required behaviour:** Lists junk/cache/data/residual APKs/empty folders/compressed files with sizes ("%s junk files found", "%s residual APKs found", "Cleaned: %s", "This will delete temporary files", exact copy varies); user selects/cleans; progress and result totals shown; last-cleaned stored; cleanup history/trash; notification channel `Channel_Id_Cleaner` for reminders. App-data cleaning is riskier and must be explicit; system restrictions mean other apps' private data may not be truly deletable — the rebuild must not fake it. [VERIFIED strings/classes; exact deletion APIs/permissions PARTIAL/UNKNOWN]
- **Output/state changes:** Cache/temp/junk files deleted; app data cleared only where permitted (e.g., via `PackageManager.clearApplicationUserData`? not evidenced); totals/reclaimed bytes updated; history record.
- **Dependencies:** All-files access, PackageManager/StorageStats, file walker, MediaStore for media duplicates, rules to skip protected paths.
- **Errors/edge cases:** Deleting file in use, read-only/protected dirs, SD card removed, cancellation mid-clean, partial failure reporting, never delete personal media without explicit selection, WhatsApp database/media tied to account, "It comes back if you view it in WhatsApp" note, Android 11+ restrictions.
- **Implementation logic:** Build typed CleanTarget with size/safety class; confirmation lists exact files/categories; delete only app caches/temp and explicitly safe junk; compute reclaimed bytes from actual deletion; move recoverable items to app trash if supported; keep audit log locally.
- **Evidence:** `VERIFIED` strings/repositories; deletion backend `PARTIALLY VERIFIED`.

### F15.3 WhatsApp clean
- **Purpose:** Review and remove large WhatsApp media/cache safely.
- **Trigger/Input:** Tools tab "WhatsApp clean" cards (`card_whatsapp_cache`, `card_whatsapp_more`, layout `0x7f0c0476` in `ToolsFragment`), Cleaner WhatsApp section, or `WhatsAppCacheQuickCleanFragment`.
- **Observed/required behaviour:** Shows sizes/counts ("WhatsApp files take up %s storage", "%s WhatsApp junk files found", "No WhatsApp files take up phone storage", "WhatsApp files scanned", "WhatsApp used"), categories such as images, videos, audios, documents, stickers, voice notes; quick clean/card opens list; note "It comes back if you view it in WhatsApp" for cache; clean with confirmation. "WhatsApp cache" and "more" cards in ToolsFragment open cleaner. [VERIFIED layout/strings/ToolsFragment mapping; exact deletion paths PARTIAL]
- **Output/state changes:** Selected WhatsApp junk removed/reclaimed size; UI refresh; WhatsApp caches may regenerate.
- **Dependencies:** All-files access, WhatsApp media directories, media scanner, cleaner repository.
- **Errors/edge cases:** WhatsApp not installed/no files → empty message; Android 11+ `.Statuses`/media inaccessible; deleting recent messages still needed; never delete `msgstore.db`/account data; backup before risky deletes; storage unmounted.
- **Implementation logic:** Scan WhatsApp media folders with explicit file categories; exclude databases/keys; confirm and delete files via MediaStore/SAF/all-files; report actual freed bytes; keep "more" entry to full category list.
- **Evidence:** `VERIFIED` ToolsFragment layout/strings/cards; deletion list `PARTIAL`.

### F15.4 Large files, residual APKs and other junk categories
- **Purpose:** Help users find high-impact files and installers to remove.
- **Trigger/Input:** Open "Large files clean"/"Residual APKs found"/"APK files"/"Compressed files"/"Empty folders" from cleaner; sort/filter; select; delete.
- **Observed/required behaviour:** `LargeFilesCleanFragment` lists large files by size with selection and "Large files clean"; strings "Residual APKs found"/"Tap to uninstall them to free up space"/"Clean up"; delete confirmation. [VERIFIED classes/strings; details PARTIAL]
- **Output/state changes:** Selected files removed; reclaimed total; history record.
- **Dependencies:** File scanner, all-files access, MediaStore, PackageInstaller archive info maybe.
- **Errors/edge cases:** Large file counts; system-owned/read-only skips; deleting APK used for install; duplicate large media; false positives labelled clearly; SD card unmounted.
- **Implementation logic:** Stream large-file discovery from MediaStore + `File` walk (with permission); sort size desc; confirm exact items; don't delete app-required or system files; provide recovery via trash where feasible.
- **Evidence:** `VERIFIED` strings/fragments; UI `UNKNOWN`.

### F15.5 Photo cleaner (similar/duplicate/screenshots/keep/transfer)
- **Purpose:** Find duplicate/similar/large/screenshot photos and help user delete or transfer.
- **Trigger/Input:** Cleaner "Photos clean"/"Photos to clean", `PhotoCleanDetailActivity` (exported), `OuterScanActivity` flow; open nav graph `0x7f100001`; scan; select.
- **Observed/required behaviour:** Destinations: `PhotoResultFragment` → preview → similar/same(duplicate)/screenshot/keep/transfer. Photo preview layout `0x7f0c01e0` has `ViewPager2 vp_photos`, `MaterialToolbar tb_header`, `cl_selector` with `tv_keep` "Keep"/`cb_select`/`tv_select` "Select", gesture view, indicator, `ImageFilterView iv_photo`, bottom checkbox; per-item selection and "Keep" marking. Limits/warnings: "Can't select the images larger than %1$d MB", "Can't select images and videos at the same time", "The number of photos/videos exceeds the limit", "Delete %d photos?", "You can't recover these files after deletion", "Photos to clean", "%1$d images over %2$d MB. Original will be unchecked". [VERIFIED layout/graph/strings; duplicate detection algorithm PARTIAL — native `libimagehash.so` indicates perceptual hashing `INFERRED`]
- **Output/state changes:** Keep list/exclusions; selected deletion set; deleted photos removed from MediaStore; results counts updated; transfer destination optional.
- **Dependencies:** Photo permissions/storage access, MediaStore, image hashing/decoding, `PhotoPreviewFragment`, adapters, possibly network transfer feature (`TransferPhotoFragment` purpose UNKNOWN).
- **Errors/edge cases:** Huge libraries → efficient hashing/paging; permission denied → rationale; photo deleted externally during review; zero-size/corrupt images; user deselects "keep"; cloud-only photos not accessible; free space before transfer; never delete without final confirmation and clear selected count.
- **Implementation logic:** Scan MediaStore images with paging; compute perceptual hash + similarity groups off main thread; keep best/highest-resolution candidate; explicit "Keep" wins; confirm count → `MediaStore.createDeleteRequest` on API 30+ or delete with permission; report failures individually.
- **Evidence:** `VERIFIED` layout `0x7f0c01e0`, graph, strings, `libimagehash.so`; algorithm `INFERRED`/`PARTIAL`.

### F15.6 Phone Boost
- **Purpose:** Reduce background load and memory pressure quickly.
- **Trigger/Input:** Open `PhoneBoostActivity` (exported MAIN) or BoostFragment; tap boost/"Boost to free up"/"Freeze %s Apps"; charge state/battery-low prompt.
- **Observed/required behaviour:** Shows memory usage/threshold ("Memory has exceeded %s", "Memory has been used up to %s"), battery alerts ("Battery is about to run out", "Tap to freeze apps to charge faster", "%s Apps are slowing down charging speed", "Tap to freeze battery draining app"), lists background apps; action attempts to stop/freeze selected apps, shows result/reclaimed memory. [VERIFIED strings/activity; actual freezing mechanism and permissions `PARTIAL`/`UNKNOWN`]
- **Output/state changes:** Running-app state/memory estimate updates; selected apps stopped where Android permits; boost history? (`UNKNOWN`).
- **Dependencies:** `ActivityManager` running processes, `KILL_BACKGROUND_PROCESSES`, app list, usage/standby access; Android limits on killing other apps (must not claim what is not permitted).
- **Errors/edge cases:** Protected/system/important foreground apps not killable; battery-optimisation/OEM restrictions; usage access denied for "seldom used"; boost quickly re-filled; charge state detection; avoid killing active media/music app (including own player).
- **Implementation logic:** Show memory info from `ActivityManager.MemoryInfo`; list killable background processes; call `killBackgroundProcesses`; on modern Android guide user to system settings for force-stop where needed; measure before/after honestly; do not fake "freezing".
- **Evidence:** `VERIFIED` strings/components/permissions; mechanism `PARTIAL`.

### F15.7 App Manager and uninstall recommendations
- **Purpose:** Identify rarely used/large apps and uninstall them.
- **Trigger/Input:** Open `AppManageFragment` (cleaner/Tools); grant usage access if prompted; sort by last used/name/size; select apps; tap "Uninstall %s".
- **Observed/required behaviour:** Shows installed apps with icon/name/size/last-used and tags "Never used"/"Unused for %s days"/"Last used: %s"; summary "%s seldom used apps are taking %s space"/"Seldom used apps occupy plenty storage"; multi-select then system uninstall prompt via `ACTION_DELETE`/PackageInstaller; usage access guidance: "Usage access required", "Please enable usage access for Snaptube to better manage apps", "Quickly scan seldom used apps and accurately calculate app storage data.", "Go to Settings". [VERIFIED strings/permissions/components; exact UI `UNKNOWN`]
- **Output/state changes:** Installed app list/sorts; after uninstall prompt result, list refreshes; `REQUEST_DELETE_PACKAGES`/`QUERY_ALL_PACKAGES` support.
- **Dependencies:** `PackageManager`, `UsageStatsManager` (special access), `StorageStatsManager`, `GET_PACKAGE_SIZE`, `QUERY_ALL_PACKAGES`/queries, `REQUEST_DELETE_PACKAGES`.
- **Errors/edge cases:** Usage access denied → limited view/prompt; package removed during list; system apps not uninstallable; size unavailable on older versions → hide/unknown; don't uninstall self/launcher without guard; OEM kill prevention.
- **Implementation logic:** Enumerate launchable apps; usage stats only if permission; sizes via StorageStatsManager; sort/filter; multi-select → `ACTION_UNINSTALL_PACKAGE`/`ACTION_DELETE` or `PackageInstaller.uninstall`; refresh on `PACKAGE_REMOVED`; clearly state unavailable data.
- **Evidence:** `VERIFIED` strings/classes/permissions; UI `UNKNOWN`.

### F15.8 Cleaner trash/history, settings, notifications and ads
- **Purpose:** Review cleanup history, adjust cleaner settings/notifications, and handle cleaner-specific monetisation.
- **Trigger/Input:** Open "Trash"/recently cleaned, "Cleaner Notification" toggle/`CleanSettingActivity`, notification (`CleanReceiver`, `NotificationClickReceiver`, `CleanForegroundWatcher`), `CleanSplashAdActivity`/`CleanAdRedirectActivity`.
- **Observed/required behaviour:** "No cleanup history yet", "Last cleaned: %s", "Cleaned: %s"; trash/preview fragments for deleted items (retention period UNKNOWN; vault trash explicitly 30 days); settings guide (`SettingsGuideActivity`) for permissions/notifications; cleaner notifications governed by `Channel_Id_Cleaner` and `setting_setting_channel_cleaner`; upsell strings ("Upgrade cleaner", "Upgrade Cleaner to get deeper cleaning", "Cleaner Notification", "99% of users have already upgraded", "Upgrading Cleaner, please wait...") and ad redirect/splash activities exist. [VERIFIED components/strings; exact upsell flow/price `UNKNOWN`]
- **Output/state changes:** Cleanup history entries; trash restores/purges; notification/settings prefs; ad/upsell screen shown where triggered.
- **Dependencies:** Cleaner repository/DB, NotificationManager, settings, ad SDK, deep links (`clean_from`).
- **Errors/edge cases:** Notification permission/channel off; empty history; trash item missing; ad failure must not block clean action; clearly label ads/upsell and price; no dark-pattern auto-purchase (IAP not evidenced).
- **Implementation logic:** Record cleanup sessions (timestamp, bytes, categories, trash refs); trash retention with purge job; notification scheduling via WorkManager; ad placements isolated behind policy/consent; no fake network-needed upsell.
- **Evidence:** `VERIFIED` classes/strings; exact flows `PARTIAL`.

---

## 17. F16 — Tools Tab & Settings

### F16.1 Tools home grid
- **Purpose:** Hub for utilities (cleaner, vault, status saver, account, language, settings, share, feedback).
- **Trigger/Input:** Select Tools tab (default label "Tools", overridable) or `ME_NAVIGATE`.
- **Observed/required behaviour:** `ToolsFragment` layout `0x7f0c01fe`: vertical `NestedScrollView`; sections "WhatsApp clean" (two half-width cards: cache/more), "System clean" (junk/more), and "Tools" rows composed from two-column ConstraintLayout cards (`0x7f0c02e3` / `0x7f0c0476`, 16dp outer margins, 6dp gap): Vault, Status Saver, Recover deleted files, YouTube account, Language, Settings, Share Snaptube, Feedback. [VERIFIED layout/String refs in smali; card visuals partly INFERRED]
- **Output/state changes:** Tap launches target feature (`CleanActivity`, `VaultActivity`, `WhatsAppStatusActivity`, trash/recovery, YouTube account/library, `LanguageListFragment`, `SettingsHomeFragment`, system share sheet, feedback UI). Clicking account while signed out opens sign-in flow (F17).
- **Dependencies:** Navigation/activities in `MASTER_SPEC.md` §6/§7; share intents; `SettingTabNavigationFragment` graph `0x7f100003`.
- **Errors/edge cases:** Feature activity missing/disabled → no crash (log); permission-gated target handles its own gate; double-tap opens one screen; offline still opens local tools/help.
- **Implementation logic:** Static grid with typed destinations; dynamic badges optional; keep account state reactive; no hidden shortcuts that bypass permission checks.
- **Evidence:** `VERIFIED` `ToolsFragment` smali/layout `0x7f0c01fe`, string refs; exact icons/titles `PARTIAL`.

### F16.2 Settings main screen
- **Purpose:** Central place to configure downloads, playback, notifications, theme, language, privacy, and view about/policies.
- **Trigger/Input:** Tools → Settings; or `target_path` navigation (F2.3); tap rows/back.
- **Observed/required behaviour:** `SettingsHomeFragment` shows toolbar "Settings" and `SettingsPreferenceFragment` inside `fragment_container`. Preference keys found: `setting_max_download_task`, `setting_download_path`, `setting_speed_limit`, `setting_enable_download_via_mobile_data`, `setting_enable_wifi_only`, `setting_night_mode`, `setting_about`, `setting_toolsbar_on`, `setting_page_toggle`, `setting_page_open_unchange`/`setting_page_open_update`, `setting_show_music_tools_bar`, and notification keys `setting_setting_channel_push/download/download_complete/cleaner`; routes `/setting_2.0`, `/setting_theme_day_night`. Rows appear grouped with switches, values and drill-down screens; some rows launch nested fragments/activities (`DownloadSettingFragment`, `NotificationSettingFragment`, `PlaybackSettingFragment`, theme screen). [VERIFIED keys/routes/classes; exact row order/icons/labels partly INFERRED]
- **Output/state changes:** Preference values persisted and reflected in summaries; navigation into sub-screens; back returns to list preserving scroll.
- **Dependencies:** AndroidX Preference/DataStore, settings fragments, navigation router.
- **Errors/edge cases:** Unknown/removed key ignored; missing sub-screen → stay; permission-gated row shows rationale; state restored after rotation; default values apply on fresh install.
- **Implementation logic:** DataStore-backed typed settings exposed as Flow; preference screen observes changes; values validated/clamped; deep links resolve `/setting_*` only to allow-listed destinations.
- **Evidence:** `VERIFIED` `SettingsHomeFragment` decompile + `SettingsPreferenceFragment` smali keys; full row layout `PARTIAL`.

### F16.3 Download settings
- **Purpose:** Control where/how downloads are saved and resource limits.
- **Trigger/Input:** Settings → Download path, Max download tasks, Download speed limit, Download via mobile data, advanced thread/speed dialog; choose values/folders.
- **Observed/required behaviour:**
  - **Path:** opens folder picker (`ChooseDownloadPathActivity`/`SwitchStorageActivity`) with internal/SD/external storage options; validates writability; warns on SD card removal/uninstall data loss and scoped-storage folder restrictions; errors "Snaptube cannot access the download path: %s, please pick another one.", "The download path you've chosen is missing, possibly due to SD card being removed or damaged", "Download Path Error".
  - **Max tasks:** numeric selector; caps simultaneous active tasks (`setting_max_download_task`); excess tasks stay PENDING.
  - **Speed limit:** default "Unlimited"; options/dialog set throttle (`setting_speed_limit`); exact units/options `UNKNOWN`.
  - **Mobile data:** switch `setting_enable_download_via_mobile_data` default `true`; summary "Media will be downloaded using cellular data"; when disabled, cellular downloads wait for Wi-Fi ("Waiting for network") and streaming may warn "Mobile network warning: You are using mobile network, it will consume your mobile data." `setting_enable_wifi_only` exists as related policy key.
  - **Threads (speed settings):** dialog layout `0x7f0c0072` (300dp wide) with `thread_seekbar_wifi`/`thread_seekbar_cellular` (max 9, labels `threadnum_wifi`/`threadnum_cellular`), notice "Turning up this number might slow down your phone." Defaults: `download_threads_per_task` 4 (clamp 1–10), Wi-Fi default from config, cellular default 2; per-task concurrency affects engine throughput. Entry point/visibility of this dialog `PARTIALLY VERIFIED`.
  [VERIFIED layout/prefs/strings/classes; value pickers/option ladders partially UNKNOWN]
- **Output/state changes:** New path stored and used by subsequent tasks (active tasks continue old path? UNKNOWN; define policy); limits applied immediately to scheduler/throttle; switch policy evaluated when network changes.
- **Dependencies:** SAF/storage permission, storage volumes/mount state, task scheduler, network monitor, `download_threads_per_task`/`wifi_download_thread`/`data_download_thread`.
- **Errors/edge cases:** Denied picker; read-only/removed SD; folder deleted later → fall back to prompt; low space destination warning; speed limit 0 means unlimited; invalid values clamped; path change while tasks active must not orphan partial files; scoped-storage inaccessible folders; Android 11+ repeat permission prompt for root/storage dirs.
- **Implementation logic:** Validate tree/URI with write test + free-space check; persist volume identity (not just path) and listen mount events; max tasks 1..N (pick 3–5, original default UNKNOWN); throttle with token bucket; network policy from `ConnectivityManager`; thread count 1–10; migrate/restart active tasks only with user notice.
- **Evidence:** `VERIFIED` preferences XML `0x7f150001`, dialog layout, smali keys, strings; exact defaults/options `PARTIAL`.

### F16.4 Notification and playback settings
- **Purpose:** Let users choose which notifications appear and how playback behaves in background/PiP.
- **Trigger/Input:** Settings sub-screens → toggle switches/rows.
- **Observed/required behaviour:**
  - Notification settings: download progress (`setting_setting_channel_download` → `A_Channel_Id_Download_Progress`), download completed (`setting_setting_channel_download_complete` → `B_Channel_Id_Download_Completed`), push/recommended (`setting_setting_channel_push` → `Channel_Id_Push`), Snaptube updates (`setting_setting_channel_upgrade`), tool notifications/cleaner (`setting_setting_channel_cleaner` → `Channel_Id_Cleaner`), toolbar (`setting_show_music_tools_bar` default true). Disabling suppresses corresponding posts/channels; toolbar toggle prompts keep-on/turn-off confirmation.
  - Playback settings (XML `0x7f15000a`): PiP (`setting_enable_window_play`, default false, "Enable to play videos in floating window"); lockscreen music (`setting_experiments_music_locker`, default true, "Enable to play music on locked screen"); Wi-Fi-only autoplay (`setting_wifi_autoplay`, default false). [VERIFIED keys/defaults/labels; XML title reported as playback settings per mapping, confirm in test]
- **Output/state changes:** Preferences updated; notification channels enabled/disabled or guarded at post time; playback/overlay behavior changes immediately/at next playback; confirmation dialog when disabling toolbar.
- **Dependencies:** `NotificationManager` channels, prefs, player/overlay controllers, `POST_NOTIFICATIONS`.
- **Errors/edge cases:** System-level channel blocked → in-app switch may still read on; guide to system settings; API <26 channel ops no-op gracefully; permission denied remains off; changing PiP while playing applies next video; toolbar disable while service running stops/posts nothing.
- **Implementation logic:** Map each toggle to both stored pref and channel state; post checks permission + pref; toolbar disable runs confirm then stops service/notification; settings default consistent with XML.
- **Evidence:** `VERIFIED` XML `0x7f150009`/`0x7f15000a`, fragments, smali keys, strings; exact channel importance `UNKNOWN`.

### F16.5 Theme, homepage decoration and language
- **Purpose:** Personalize appearance, home content and language.
- **Trigger/Input:** Settings → Theme (`/setting_theme_day_night`, `ThemeDayNightSettingFragment`/`ThemeChangeActivity`); choose Use system setting/Light/Dark; toggle Homepage decoration (`setting_home_decoration`); Language list (`LanguageListFragment`, `setting_language_list`).
- **Observed/required behaviour:** Theme radio choices; applying may recreate/restart UI; homepage decoration toggle shows/hides decorative home elements (exact elements/animations `UNKNOWN`). Language list shows all/suggested languages (89 bundled incl. Bengali, plus downloadable `lang.pack`); selecting asks "Restart Snaptube to apply the new language?" and restarts or applies on supported versions; strings "Choose your language", "Confirm your language". [VERIFIED prefs/strings/classes; exact UI/restart mechanism PARTIAL]
- **Output/state changes:** Theme/locale/home decoration persisted; UI resources update; app may restart; homepage decorative mode switched.
- **Dependencies:** `AppCompatDelegate`/configuration, resource qualifiers, language manager (`lang.pack`), restart navigator.
- **Errors/edge cases:** Missing translation → English fallback; corrupt language pack → ignore and use bundled; RTL/layout adjustment; theme switch during download/playback must not kill FGS playback/download (rebuild requirement); no premature restart before persisting.
- **Implementation logic:** Persist choice synchronously before applying; use AppCompat per-app locales on API 33+; for full parity recreate activities or show restart prompt; avoid restarting during active tasks.
- **Evidence:** `VERIFIED` XML `0x7f150011`, strings/classes/locales; runtime effect `INFERRED`.

### F16.6 About, policies, support and sharing app
- **Purpose:** Show version/legal info, get help, share the app.
- **Trigger/Input:** Tools → Share Snaptube / Feedback; Settings → About / Policies; About rows Check for updates, Policies & Guidelines, Ads and privacy; version display.
- **Observed/required behaviour:** About shows app name/version (`Version %s`), "Check for updates", "Open Source Licenses", "Share Snaptube", "Feedback", "Policies & Guidelines" (Privacy Policy, Community Policies), "Ads and privacy" (Ad-ID/OAID statements; F18.3). `MePoliciesActivity`/`CommonWebActivity` show policy pages; "Share Snaptube" opens system share sheet with app/share text; Feedback opens support form (F18.4); Check for updates runs F18.2. [VERIFIED activities/strings; exact page URLs/contents UNKNOWN]
- **Output/state changes:** Web/activity opened; share intent; update check; back returns.
- **Dependencies:** WebView/common web host, browser fallback, share intents, update checker, Zendesk/Intercom.
- **Errors/edge cases:** Offline policy page → cached/error + retry; no browser/webview → error; share target missing → message; malformed version string; update check rate/timing unknown.
- **Implementation logic:** Ship policy pages as bundled HTML or own hosted HTTPS pages; version from BuildConfig/PackageInfo; share via `ACTION_SEND` chooser; update check via signed manifest.
- **Evidence:** `VERIFIED` activities/strings; exact flows `PARTIAL`.

---

## 18. F17 — YouTube Account & Library

### F17.1 Sign in / sign out
- **Purpose:** Connect a YouTube account to personalise library and actions (Watch Later, subscriptions, likes, history).
- **Trigger/Input:** Tools → YouTube account, library sign-in CTA, like/subscribe while signed out, restricted-mode switch; sign out in account/library.
- **Observed/required behaviour:** `YouTubeLoginActivity`/`YoutubeVideoWebViewActivity` load YouTube sign-in in WebView; `VideoEnabledWebView` registers JS interface `_VideoEnabledWebView`, plugin `YTWebViewSignInPluginImpl` observes sign-in/relogin WebView client/cookies; successful cookies stored in `user_youtube_account.pref`; account state unlocks library/actions; sign-in benefits copy: "Sync YouTube Library", "History and Watch Later", "Like videos with your YouTube account", "Sync all the channels you subscribed", "Add to your Watch Later list". [VERIFIED classes/JS interface/strings/pref; full login flow PARTIAL]
- **Output/state changes:** Auth/session stored and account UI updates; library queries use account context; sign-out clears session and personal lists (cache cleanup details `UNKNOWN`).
- **Dependencies:** WebView, YouTube pages/InnerTube access, cookie storage, account repository, library fragments.
- **Errors/edge cases:** User cancels/back → no state change; wrong credentials/2FA handled by web page; "WebView component installed abnormally"; network loss; sign-in expired → "Sign in expired"/login-required prompt; Google may block embedded WebView sign-in → rebuild must use official OAuth/device flow or system browser, not cookie scraping.
- **Implementation logic:** Rebuild with official OAuth 2.0 (system browser/Custom Tabs) and Data API v3 scopes; store refresh token in encrypted storage/Keystore; never inject JS into Google login or scrape cookies; support sign-out revoke token.
- **Evidence:** `VERIFIED` classes/pref/strings; protocol and full flow `PARTIAL`/`UNKNOWN`.

### F17.2 Library lists (history, Watch Later, subscriptions, liked, playlists, mixes)
- **Purpose:** Browse and play personal YouTube collections inside the app.
- **Trigger/Input:** Tools account card → `MeYouTubeLibraryFragment`; tabs for history, Watch Later, subscriptions, liked videos, playlists, mixes, offline? ; select item; refresh/paging.
- **Observed/required behaviour:** Signed-in library lists load from account; select plays via F7 or opens playlist; `user_sync` Room table stores local history-to-user sync state; empty/sign-in-required states ("Sign in now to get your favorite YouTube videos.", "Log in to get more accurate search results", "Sign in with YouTube"); strings "History and Watch Later", "Sync YouTube Library", "Play All". [VERIFIED classes/tables/strings; list layout/API `PARTIAL`/`UNKNOWN`]
- **Output/state changes:** List cache loaded; selection starts playback; watch history sync state recorded; login prompt if signed out.
- **Dependencies:** Auth session, YouTube data repository, playback, Room `history`/`user_sync`, paging.
- **Errors/edge cases:** Token expired → prompt sign in; quota/rate limit → cached/retry; empty account; private/deleted list items skipped; offline → cache/empty state; pagination failure keeps items.
- **Implementation logic:** Paged repository via official Data API; cache metadata respecting ToS; sync local history where API permits; clear caches on sign-out.
- **Evidence:** `VERIFIED` class/table/strings; endpoint schemas `UNKNOWN`.

### F17.3 Account actions: like, subscribe, watch later, comments, restricted mode
- **Purpose:** Let users act on YouTube content from player/detail screens.
- **Trigger/Input:** Tap Like/unlike, Subscribe/unsubscribe, Add to Watch Later/remove, comment/reply, enable/disable Restricted mode; signed-out state prompts sign-in.
- **Observed/required behaviour:** Actions call account-backed YouTube operations; success/failure feedback ("Added to Watch Later"/"Failed to add to Watch later", "Added to / Failed to add to Watch later", "Like videos with YouTube account", "Likes and followers", "Subscribe/Unsubscribe"); comment composer/replies in comments sheet; restricted-mode setting warns "This helps hide potentially mature content. No filter is 100% accurate" and "Restart app to turn on restricted mode". [VERIFIED strings/classes; exact wiring PARTIAL]
- **Output/state changes:** Like/subscribe state toggled; Watch Later list updated; comment posted (pending/refresh); restricted-mode pref applied; failures revert optimistic UI and show message.
- **Dependencies:** Auth session, YouTube Data API (official rebuild), comment UI, playback detail state, prefs.
- **Errors/edge cases:** Not signed in; token expiry; video comments disabled; rate limiting; duplicate taps (disable while pending); network failure → revert; content policy/abuse reporting absent (`UNKNOWN`).
- **Implementation logic:** Disable control while request in flight; optimistically update then revert on error; persist restricted-mode and apply at startup/restart; show sign-in sheet when needed.
- **Evidence:** `VERIFIED` strings; implementation `PARTIAL`.

### F17.4 Offline/local behaviour with account signed out
- **Purpose:** Keep core download/player/cleaner/file features usable without Google account.
- **Trigger/Input:** Use app signed out, or after token expiry/sign-out.
- **Observed/required behaviour:** Shell, browser, download, playback (public content), Files, Vault, cleaner, WhatsApp saver, Settings remain accessible; YouTube personal library/actions show sign-in prompts instead of failing silently; local downloads unaffected. [INFERRED from feature separation + strings; specific gating `PARTIAL`]
- **Output/state changes:** App continues; personal lists cleared/locked; downloads/tasks remain.
- **Dependencies:** Feature flags/auth gate, local repositories, navigation.
- **Errors/edge cases:** Account removal mid-download; 401 on playback → sign-in CTA or unavailable; ensure no crash from null profile; don't delete local files on sign-out.
- **Implementation logic:** Nullable session with auth interceptor; gate only account-scoped actions/lists, not local/engine features; refresh token handling.
- **Evidence:** `PARTIALLY VERIFIED`.

---

## 19. F18 — Online Config, Self-upgrade, Ads/Privacy & Feedback

### F18.1 Remote configuration and dynamic content
- **Purpose:** Update tabs, homepage slots, site catalog replacements, feature/experiment switches, and self-upgrade state without an app release.
- **Trigger/Input:** Startup, periodic `CHECK_ONLINE_CONFIG` (`SnapTubeOnlineConfigScheduleReceiver`), refresh/home open; network availability.
- **Observed/required behaviour:** Fetches online config from app endpoints (`api.thejeu.com`/static hosts; staging in code) and stores prefs (`pref.content_config`, `pref.sites_replace_rules`, other config prefs); drives `BottomTabConfig` overrides, homepage decoration/slots, speed-dial title/icon overrides, online ads config, self-upgrade checks, plugin info. On failure use last cached config and bundled defaults (`full_sites.json`, standard tabs). [VERIFIED pref keys/hosts/receivers/classes; schemas and intervals `UNKNOWN`]
- **Output/state changes:** Config cached with version/time; UI/tab/site list updates next render; experimental features toggled.
- **Dependencies:** HTTP client, JSON parser/serializer, prefs/cache, feature flags, background scheduler.
- **Errors/edge cases:** Malformed JSON/type mismatch → ignore field/use default; partial config; server outage; clock skew; stale cache expiry; incompatible config version; offline cold start; config changes while UI open; never execute arbitrary URLs/code (validate hosts/schemes).
- **Implementation logic:** Versioned, schema-validated config DTO with defaults and size limits; ETag/TTL cache; WorkManager periodic fetch (≥15 min) with jitter/backoff; apply only allow-listed keys; A/B assignment local, privacy-safe; no remote code execution/plugin download without signed verification.
- **Evidence:** `VERIFIED` prefs/classes/receivers/hosts; remote schema `UNKNOWN`.

### F18.2 Self-upgrade checks and in-app update
- **Purpose:** Detect mandatory/optional new versions, download an update APK, and hand off to system installer.
- **Trigger/Input:** Settings Check for updates; scheduled `CHECK_SELF_UPGRADE`; startup online config; `ACTION_SELF_UPDATE_AVAILABLE`; update card/dialog.
- **Observed/required behaviour:** `NormalUpdateActivity` ("New version is available", "Discover new version V%1$s", "Update now", "Download APK to upgrade", "Update to official version"), `ForceUpdateActivity` (blocking: "Current version is no longer supported", "Please update to latest version %s"), `InstallNewPackageActivity`, `InstallGuideOverlayActivity`, `GPInstallTipActivity`. Downloading update shows progress and handles storage/errors; successful download opens install flow (`REQUEST_INSTALL_PACKAGES`; `InstallActivity`/install result receiver); self-upgrade/download task types `TASK_APK`/`SELF_UPGRADE_APK`; receiver `TaskReceiver` action `DOWNLOAD_OPEN_SELF_UPGRADE_APK`. [VERIFIED classes/strings/manifest/task enums; exact version manifest format/signature checks UNKNOWN]
- **Output/state changes:** Update state/version info cached; APK downloaded to private storage; system package-installer prompt; "Update download succeeded/failed"; after install/restart new version; force screen blocks app until update.
- **Dependencies:** HTTPS update manifest, download engine, APK verification, FileProvider, `REQUEST_INSTALL_PACKAGES`, Android package installer, `MY_PACKAGE_REPLACED`.
- **Errors/edge cases:** "Not enough storage to update, please clear storage first"; download failure/retry; missing/invalid download link ("Missing download link"/"Unable to open download link"); corrupted/tampered APK; install permission denied → guide; vendor/OEM blocks unknown apps; install canceled; downgrade attack; stalled download; offline; `file://`/`content://` URI grants on API 24+; signature mismatch must abort with clear message; forced-update while offline → retry screen, don't loop.
- **Implementation logic:** Prefer Play In-App Updates for Play distributions; otherwise signed version manifest over pinned HTTPS with min supported version/force flag; download via own task system; verify SHA-256 + APK signing certificate continuity (never accept unsigned/untrusted cert), package name/versionCode monotonic; FileProvider + `ACTION_VIEW`/PackageInstaller session with user consent; no silent install; safe retry/backoff.
- **Evidence:** `VERIFIED` activities/strings/task types/permissions; protocol/integrity checks `PARTIAL`/`UNKNOWN`.

### F18.3 Ads, consent, Ad-ID/OAID privacy controls
- **Purpose:** Monetise with ads while giving users controls/information about ad identifiers and privacy.
- **Trigger/Input:** App open/home/splash, pre/post-download wrappers, file list native ad rows (`ApkAdViewHolder`), cleaner upsell/splash ad/redirect activities, server push/promo, and Settings → "Ads and privacy" / "About Ad-ID/OAID".
- **Observed/required behaviour:** Ad SDKs/mediation present (Pangle, Huawei Ads, Meta, InMobi, Vungle, MBridge, self-built ads) with ad DBs (`ad_guardian.db`, `ad_resource.db`) and `AdCloseTaskMonitorService`; strings mention "Watch ad to download"/"Watch status you want to save" reward gates, ad-free? (`UNKNOWN`), privacy statements for Ad-ID/OAID, "Reset Ad-ID"/"Disable collection of Ad-ID statistics"/"About OAID". Consent/referrer prefs exist (`consent_confirm_sp`, `pref.ad.preferrer`); implementation paths exist for settings screen and `AdsPrivacyFragment`-like UI (class name `UNKNOWN`). Full placement map/mediation/consent gating `PARTIAL`. [VERIFIED SDK names/classes/strings/prefs; unit IDs/eCPM flows not analysed/undocumented]
- **Output/state changes:** Ad loaded/shown/dismissed (reward granted for rewarded placements); consent/ads privacy choices stored; Ad-ID reset/opt-out request forwarded to SDK/platform; ad-free state if purchased/upgraded (payment flow NOT verified).
- **Dependencies:** Ad SDK adapters, mediation config, consent management, `AD_ID` permission, `AdvertisingIdClient`, OAID providers (Huawei/Honor), network, non-personalised ads fallback.
- **Errors/edge cases:** No ad fill/offline → app must proceed (pause/skip reward ad if required for owned action or explain retry without soft-lock); consent declined → non-personalised ads; user resets ID; child-directed/Play Families `UNKNOWN`; ad SDK init failure/crash isolated; no hidden background redirects (exported `AdRedirectService` is a risk to fix); ad click must be genuine user action.
- **Implementation logic:** Rely only on supported ad SDKs and each SDK's consent API/UMP; initialise after consent where required; keep ad identifiers behind a consent flag; no embedded vendor IDs copied; cap full-screen ads and never place between tap and safety-critical confirmation; rewarded ad callback must be authoritative and handle failure; store consent with timestamp/version; include "Ads and privacy" screen and reset path.
- **Evidence:** `VERIFIED` SDK inventory/classes/strings/prefs; exact placement/consent gating `PARTIAL`/`UNKNOWN`.

### F18.4 Feedback, support and messages
- **Purpose:** Let users report bugs/ask for help and receive replies.
- **Trigger/Input:** Tools → Feedback; Settings/About → Feedback; push/message-center reply; in-app support chat if configured.
- **Observed/required behaviour:** Support SDKs Zendesk and Intercom are bundled (`ZendeskActivity`/`ZendeskPushActivity`; Intercom services/input gallery); feedback form accepts description/attachments (image picker via Matisse/Zendesk), shows character counters/limits ("Characters entered %1$d of %2$d", "Character limit exceeded %1$d of %2$d"), sends request and shows confirmation; rate-limit message "Your feedback was sent too frequently, please try again later"; replies appear in message center/push ("Your feedback has new reply", "Reply to feedback"); discard prompt "Discard feedback?". [VERIFIED SDKs/components/strings; exact active provider/form fields `PARTIAL`]
- **Output/state changes:** Ticket/conversation created; draft discarded/sent; attachments uploaded; unread reply state.
- **Dependencies:** Zendesk/Intercom SDK or own backend, network, file/image picker, push, account/email optional.
- **Errors/edge cases:** Offline → preserve draft? (rebuild requirement) and show retry; upload fails; oversized/unsupported attachment; max length; rate limit; no email app; duplicate submits; SDK key/config missing → disable entry gracefully. Vendor credentials must be replaced by your own and not extracted here.
- **Implementation logic:** Pick one support SDK with own project keys; validate form fields and attachments; save draft locally; queue submission with idempotency; handle push/deep link to conversation; collect diagnostics only after consent (no clipboard/sensitive files); show ticket status.
- **Evidence:** `VERIFIED` SDK components/strings; active UI flow `PARTIAL`.

---

## 20. F19 — Deep Links, Share Intents, Exported Entry Points & Credits

### F19.1 Incoming app/deep links
- **Purpose:** Turn links from websites, messaging apps and other apps into the right in-app destination (download flow, playback, web view, landing or tab).
- **Trigger/Input:** `LinkHandleActivity` (alias → `DeepLinkActivity`), `LandingActivity`, `ExploreActivity` actions (`EXPLORE_NAVIGATE` scheme `navigation`, `MY_THINGS_NAVIGATE`, `VAULT_SHORTCUT`, `SEND` etc.), `app://speeddial`, `app://credits`, `snaptube://deeplink`, hosts `share.getsnap.link`, `getsnap.link`, `www.snaptubeapp.com`, `www.thedylink.com`, generic http/https VIEW, `WEB_SEARCH`.
- **Observed/required behaviour:** Parse scheme/host/path/query (`url`, `title`, `utm_source`, `utm_campaign` observed); convert `snap` scheme to `https`; route URL to landing/browser/playback/download resolution; `app://speeddial` → `SpeedDialActivity`; `app://credits` → `CreditsActivity`; `LandingActivity` for promotional/landing links; attach campaign/referrer; invalid/unrecognised link falls back home or browser. [VERIFIED manifest filters/activity/decompile; full parameter allow-list and landing logic PARTIAL]
- **Output/state changes:** Target screen opened; optional deep-link URL/return intent handled; campaign info stored for attribution; account/vault shortcuts open gated flows.
- **Dependencies:** Intent filters (exported), URI parser, navigator, extraction flow, browser/player, prefs/attribution.
- **Errors/edge cases:** Malformed URI, missing `url` param, double-encoded URL, redirect chains, unsupported custom scheme, non-http target (`javascript:`, `intent:`, `file:`, `content:`), oversized/deep nested input, untrusted text; fallback to home without crash; validate external links before invoking privileged intents.
- **Implementation logic:** App Links with `autoVerify` on your own verified hosts; strict URI allow-list (https only for targets); resolve redirects with limits; map route to typed destination after `MainActivity` starts; strip/reject control characters; never auto-execute extraction/download from an exported link without showing the relevant screen.
- **Evidence:** `VERIFIED` manifest filters + `DeepLinkActivity` decompile; exact routing table `PARTIAL`.

### F19.2 Share-to-app / send intents
- **Purpose:** Accept text links and media sent from other apps (browser share, gallery share, WhatsApp/system send).
- **Trigger/Input:** `ActionSendDispatchActivity` (exported `SEND`), `LockFromSendActivity` (exported `SEND`/`SEND_MULTIPLE`), `ExploreActivity` `SEND`, `LocalMediaPreviewActivity`/`ImagePreviewActivity` VIEW content URIs, `VideoWebViewActivity` `OPEN_WEBVIEW`.
- **Observed/required behaviour:** Text share: extract URL from `EXTRA_TEXT`/`EXTRA_SUBJECT` and dispatch to the download/search flow or show prompt; multiple/text-only/unsupported → explanatory message. Media share to vault: request Vault password, encrypt selected content URIs. Local preview/VIEW entries open content URI in correct player/image viewer with permission checks. [VERIFIED manifest filters + activity names/strings; exact parsing heuristics PARTIAL]
- **Output/state changes:** Shared text/URL handed to flow; shared media moved/copied to Vault; preview opened; content URI grant consumed.
- **Dependencies:** Exported activity filters, URI permission reading, clipboard-free share parsing, Vault crypto, preview activities.
- **Errors/edge cases:** No URL in shared text; multiple URLs pick first valid or let user choose (define); non-http scheme rejected; revoked URI grant (`SecurityException`) → error; huge/stream media; multiple files partial failure; vault locked/password absent → setup dialog; `SEND` while app shell already running (singleTop) handled via intent.
- **Implementation logic:** Parse only HTTP(S) from shared text; validate MIME and URI authority; persist URI permission only if needed; stage/copy shared media securely; never log full shared content; return result/count UI.
- **Evidence:** `VERIFIED` manifest/activity strings; detailed selection UX `PARTIAL`.

### F19.3 Share-out and external handoff
- **Purpose:** Share downloaded media/APK/link and open external players/browsers when needed.
- **Trigger/Input:** File item/preview/player Share; "Share video via"/"Share audio via"/"Share with friend nearby"; "Open in external player"; "Open in browser"; install APK; open download link.
- **Observed/required behaviour:** Share uses system chooser with content URI from `GenericFileProvider` or MediaStore for downloaded media; strings for "Share video via", "Share audio via", "Share APK", "Share download link", "Data-free! Offline transfer"/"Fast transfer: 10X faster" indicate a nearby/offline transfer promo (`implementation UNKNOWN`); external handoff launches installed apps through intents; missing target shows "No App found supporting video preview"/"Please install %s first"/"No browser installed on your phone." [VERIFIED strings/provider; exact offline-transfer feature not traced `UNKNOWN`]
- **Output/state changes:** Share sheet/external app opened; no mutation of file.
- **Dependencies:** FileProvider scoped paths, MIME mapping, Android chooser, external intents, nearby APIs if implemented.
- **Errors/edge cases:** No target app; MIME unknown (`*/*` fallback with warning); FileProvider URI outside roots denied; large files; external app cannot read transient permission; security of `root-path .` (rebuild must narrow); user cancels share no state change.
- **Implementation logic:** Share only allowed directories with `FLAG_GRANT_READ_URI_PERMISSION`; correct MIME; add chooser title; optionally implement nearby sharing only on supported APIs with explicit opt-in; avoid bundling cross-promo for unrelated third-party cleaners/players.
- **Evidence:** `VERIFIED` strings/FileProvider; offline transfer `UNKNOWN`.

### F19.4 Exported component hardening (extension hooks)
- **Purpose:** Make external entry points safe while preserving useful app links/share integration.
- **Trigger/Input:** Any external app invoking exported activities/services/receivers/providers listed in `MASTER_SPEC.md` §17.1 S3.
- **Observed/required behaviour:** Original exports `DeepLinkActivity`/alias, `SpeedDialActivity`, `LandingActivity`, `CreditsActivity`, `ActionSendDispatchActivity`, `LockFromSendActivity`, `SingleVaultActivity`, `ImagePreviewActivity`, `LocalMediaPreviewActivity`, `OuterScanActivity`, `CleanDetailActivity`, `PhotoCleanDetailActivity`, exported receivers (`MediaMountReceiver`, `MediaScannerReceiver`, `AppFirstStartReceiver`, `NotificationTimeoutReceiver`, `InstallResultReceiver`, `StaticAppInstalledReceiver`, `ReceiverDelegate` etc.), `FcmService`, `AdRedirectService`, and providers `SnaptubeExportedProvider`, `UDIDProvider`, `PPSECProvider` (no permission on several). [VERIFIED manifest]
- **Output/state changes:** Invocation either accepted with validated inputs and shown to user, or rejected/ignored safely.
- **Dependencies:** Manifest exported flags/permissions, input validation, component internal checks.
- **Errors/edge cases:** Malicious extras (`file://`, path traversal, huge intents), forged broadcasts causing install/update/notification actions, provider queries leaking device IDs/task data, exported service start by third party, PendingIntent hijack; denial-of-service via repeated starts.
- **Implementation logic:** Rebuild defaults to `exported=false`; only launcher/verified app links/share receivers exported; use signature permissions for internal broadcasts/services; validate every extra and URI; providers exported only if required and protected; no exported ad services; narrow FileProvider paths; set explicit PendingIntent mutability flags; drop process-keeper components.
- **Evidence:** `VERIFIED` manifest; exploitability not runtime-tested `INFERRED`.

### F19.5 Credits and referral entry
- **Purpose:** Present app credits/rewards/landing content for `app://credits` and referral/landing links.
- **Trigger/Input:** `CreditsActivity` exported filter `app://credits`; `LandingActivity` via deep link.
- **Observed/required behaviour:** Activities exist and are exported; strings mention credits/referral/landing pages only indirectly; content, reward mechanics and backend `UNKNOWN`. [VERIFIED components; purpose `PARTIALLY VERIFIED`]
- **Output/state changes:** Screen shown; any credit/referral is server/account dependent (not evidenced).
- **Dependencies:** Common web/landing host, network, deep-link routing.
- **Errors/edge cases:** Unreachable landing page → fallback browser/home; invalid referral params; do not credit users client-side.
- **Implementation logic:** Implement only if product requires; load your own landing URL; validate/sanitise params; server-authoritative rewards.
- **Evidence:** `UNKNOWN` details; component existence `VERIFIED`.

---

## 21. F20 — Cross-Cutting Acceptance Criteria (Persistence, Privacy, Accessibility, Performance, Compatibility)

### F20.1 State persistence and lifecycle
- **Purpose:** Survive rotation, backgrounding, process death and reboot without losing task/download/user choices.
- **Trigger/Input:** Configuration change/rotation, low-memory kill, force-stop, reboot, permission dialog round-trip, language/theme change.
- **Observed/required behaviour:** Download tasks persist in SQLite (`taskinfo`) and are resumed/paused according to F10; selected tab/route restores; form inputs/preview positions preserve; incognito tabs/URLs not persisted; preferences persisted; process killed during scan/preview recovers to idle (no corrupt state); rotation to landscape swaps player layout (`layout-land` resources exist). [PARTIAL/INFERRED]
- **Output/state changes:** Restored UI/tasks exactly once; transient state cleared; no duplicate enqueue after restore.
- **Dependencies:** `SavedStateHandle`, Room/SQLite, WorkManager, FGS, lifecycle observers.
- **Errors/edge cases:** Double fragment creation on restore, duplicate notifications, orphan partial files (cleanup on start), stale RUNNING tasks (convert to PAUSED/retry), expired tokens.
- **Implementation logic:** Single source of truth repositories; ViewModels for presentation; SavedStateHandle for ephemeral IDs; WorkManager unique work per task ID; startup reconciliation; verify idempotent actions.
- **Evidence:** `VERIFIED` DB/service/state hints; end-to-end restore `PARTIALLY VERIFIED`/`INFERRED`.

### F20.2 Privacy and security requirements for a rebuild
- **Purpose:** Deliver equivalent behaviour without replicating privacy/security weaknesses found in the APK.
- **Trigger/Input:** All features; external inputs; account/ads/privacy; vault; network.
- **Observed/required behaviour (original findings):** Cleartext traffic globally allowed; legacy 1024-bit SHA1 signing cert; many exported components without permission; broad FileProvider `root-path`; package enumeration; device ID/Ad-ID/OAID collection; embedded vendor keys; WebView JS interface enabled; no certificate pinning observed (see `MASTER_SPEC.md` §17).
- **Required rebuild acceptance:** HTTPS-only network config with cleartext exceptions only in debug builds; modern signing key (RSA ≥2048/EC P-256, SHA-256); verified App Links; exported components minimal and validated; scoped FileProvider; secrets/server keys never embedded; consent-gated analytics/ads; data minimisation and local privacy controls (reset Ad-ID/opt-out); encrypted Vault with secure key derivation and rate-limited unlock; WebView hardened (JS restricted, no file access, navigation allow-list); no device fingerprinting beyond product need; clipboard content never logged/persisted beyond the one-shot prompt; account tokens in Keystore/encrypted storage; no copying proprietary vendor keys.
- **Output/state changes:** User can exercise features with informed consent; denial degrades gracefully; deletion/clear-history removes local data.
- **Dependencies:** Network security config, signing, manifest, security libraries, Keystore, consent SDK.
- **Errors/edge cases:** MITM/HTTP downgrade; malicious deep links/intents; rooted/tampered device (do not add abusive anti-tamper); backup/screenshot leakage of Vault; data remnants after delete; ad SDK data sharing.
- **Implementation logic:** See `MASTER_SPEC.md` §17.2 and §21.1; run security tests `T-20xx` before release.
- **Evidence:** Original findings `VERIFIED`; rebuild requirements normative (`INFERRED` from findings/platform rules).

### F20.3 Accessibility and internationalisation
- **Purpose:** Make all interactions usable with TalkBack, large text, RTL and 89 locales (incl. Bengali) or the rebuild's locale set.
- **Trigger/Input:** Screen reader, 200% font scale, dark theme, RTL locale, keyboard/D-pad, reduced animation.
- **Observed/required behaviour:** Original has 89 locales and `supportsRtl=true`; many layouts lack explicit content descriptions → `PARTIAL`/gap. Rebuild MUST provide content descriptions/labels for icon-only buttons (close, download, help, play/pause, tabs), 48dp touch targets (original buttons 44dp min), focus order, state announcements (selected tab, progress, download complete), text contrast ≥4.5:1, scalable text without truncation, no reliance on color alone, and RTL layouts. Lottie/animations respect reduce-motion. [Original resources VERIFIED; accessibility quality UNKNOWN]
- **Output/state changes:** Accessible focus/announcements; localization updates.
- **Dependencies:** String resources/plural/format specifiers, Material components, accessibility APIs, RTL-aware layouts.
- **Errors/edge cases:** Long translated strings overflow; `%1$s` ordering preserved; font scaling clips fixed-height tabs (avoid fixed `dp` text containers); TalkBack on custom views (`HomeSearchView`, player surface, drag-sort list) needs virtual nodes/actions.
- **Implementation logic:** Include accessibility checks in UI review; test with TalkBack; use `contentDescription`, `stateDescription`, custom actions for drag-sort; min touch target 48dp; RTL start/end margins.
- **Evidence:** `VERIFIED` locale inventory/RTL flag; accessibility specifics `UNKNOWN`/gap.

### F20.4 Performance, battery and reliability
- **Purpose:** Keep startup, scrolling, downloads and playback responsive and battery-conscious.
- **Trigger/Input:** Cold/warm start, long lists, 1GB download, 50-item playlist, multiple tabs, background playback, low memory, poor network.
- **Observed/required behaviour:** Original uses `largeHeap`, heavy Application init, offscreenPageLimit 3, 200 ms polling loop, FGS, many SDKs. Rebuild targets: cold start <2 s mid-range; no disk/DB on main thread; list jank-free with paging/image downsampling; correct FGS types with prompt stop when idle; progress updates throttled (≤2/s UI, batch DB); retries with backoff; memory released for hidden tabs/players; only one audio focus owner; handle `onTrimMemory`.
- **Output/state changes:** Smooth UI; downloads continue in background within platform limits; battery not drained by idle services/polling.
- **Dependencies:** Startup library, coroutines/Flow, ViewBinding/Compose, Media3/ExoPlayer, WorkManager, OkHttp, Glide/Coil.
- **Errors/edge cases:** ANR from main-thread I/O, OOM from full-res images/tab proliferation, wake locks not released, upload/download loop on poor network, FGS timeout, low storage stalls, download speed throttling misapplied per task vs global (define).
- **Implementation logic:** Baseline profiles/Macrobenchmark; StrictMode in debug; lazy SDK init via App Startup; pagination + image resizing; Flow-driven task UI (drop 200 ms polling); WorkManager expedited + FGS; release wake locks; monitor memory; structured logging/analytics without PII.
- **Evidence:** `VERIFIED` observed design choices; targets normative.

### F20.5 Compatibility matrix requirements (summary)
- **Purpose:** Work across declared minSdk 21 → targetSdk 36 with graceful degradation.
- **Trigger/Input:** Install/run on API 21, 23, 26, 29, 30, 31, 33, 34, 35, 36; arm64/armv7 devices; SD card; tablet/large screen; OEM skins (Huawei/Honor, Xiaomi, Samsung, Oppo/Vivo, Pixel).
- **Observed/required behaviour:** Platform-specific storage model (legacy ≤28, `requestLegacyExternalStorage` on 29, all-files/SAF on 30+), notifications (channels 26+, runtime 33+), FGS types/limits (29/34+), PiP (24+), overlay permission guide, granular media permissions 33+, package visibility 30+ (`<queries>`), install-unknown-apps flow, edge-to-edge/insets on 35+, 16KB page alignment for any native libs (target 36). Only arm64/v7a original native libs (no x86); rebuild should avoid native libs unless needed or provide x86_64 for emulators. [Platform rules + manifest `VERIFIED`; actual behavior `UNKNOWN` until `T-22xx`]
- **Output/state changes:** Feature availability adapts; fallback UI/message otherwise.
- **Dependencies:** API-level checks, manifest `maxSdk` on legacy permissions, `FOREGROUND_SERVICE_*` declarations, SAF/MediaStore.
- **Errors/edge cases:** OEM background killers/FGS restrictions; unknown-sources dialog variants; SD mount/unmount; foldables/multi-window; 16KB page-size crash for non-aligned .so.
- **Implementation logic:** Use `Build.VERSION.SDK_INT` branches via repository abstractions; test matrix in `TESTING_CHECKLIST.md` T-22xx; request `dataSync`/`mediaPlayback`/`specialUse` accurately; migrate off legacy storage; support edge-to-edge insets.
- **Evidence:** `VERIFIED` min/target SDK + original ABI libs; behaviour per API `INFERRED`.

### F20.6 Content, legal and clean-room constraints
- **Purpose:** Ensure the rebuild is distributable and does not reproduce infringing/bypass components.
- **Required behaviour:** Use your own name/logo/icons/animations/strings; do not copy Snaptube branding, bundled `full_sites.json`/`lang.pack` content, decompiled code, plugin extraction logic, private endpoints or vendor SDK keys. Use authorised content APIs/sources and respect platform terms; do not bypass DRM, paywalls, geo-restrictions, rate limits or login/cookie protections; support user reports/takedown and content policy; comply with Play Data Safety, permissions declarations (e.g., `MANAGE_EXTERNAL_STORAGE` allowed use policy, `QUERY_ALL_PACKAGES` policy, ads policy), and local law. [Normative]
- **Errors/edge cases:** Unauthorised source/plugin request → refuse/disable; third-party ToS changes → update or remove source; user data deletion requests → clear local account/history/vault with warning that vault recovery impossible without key.
- **Implementation logic:** Clean-room reimplementation from this behavioural specification; legal review before release; server-side controls for sources/updates.
- **Evidence:** `VERIFIED` original assets/code observations; rebuild constraints normative.

### F20.7 Definition of Done (behavioural parity)
- All P0 features (shell, Download tab entry, search, browser/sites, playback, format selection, download engine with pause/resume/retry/convert, Files list/player, settings download/notifications/theme, permission/error states) pass their `T-` tests on at least API 29, 33, 35/36 arm64 plus one API 23/26 device.
- P1 features (Vault, WhatsApp saver, cleaner/boost/app manager/photo clean, browser bookmarks/speed dial/history/incognito, background audio/PiP/floating window, language/theme, notification settings, feedback/legal) pass on the same baseline except known OEM limitations.
- P2 features explicitly scoped (account via official OAuth/API, ads with consent, self-upgrade with signature verification, push, config, credits, nearby share) either implemented per spec or documented as out of scope; no `T-` item remains `FAIL` or unexplained `BLOCKED`.
- Security/privacy acceptance F20.2 verified; accessibility and performance targets measured; residual `UNKNOWN` items from `MASTER_SPEC.md` §20 resolved or accepted in writing.

*End of FUNCTIONAL_SPEC.md*
