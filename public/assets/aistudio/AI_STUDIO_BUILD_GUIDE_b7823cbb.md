# AI_STUDIO_BUILD_GUIDE.md — BipSave Phased Build Playbook for Google AI Studio (Android)

**Companion documents:** `MASTER_SPEC.md` (architecture, security, screens) · `FUNCTIONAL_SPEC.md` (interaction rules `F0`–`F20`) · `TESTING_CHECKLIST.md` (335 acceptance tests `T-01xx`–`T-22xx`).
**Prepared:** 2026-12-25. **Last updated:** 2026-12-25.
**Purpose:** Tell the BipSave team (and the AI Studio build agent) exactly what to prepare, how to feed the specification into Google AI Studio, which prompts to use in which order, what AI Studio can and cannot do, and how to verify each milestone.
**Nature of this file:** Build-operations guide, not a replacement for the three specification documents. All screen behaviour, data rules, error states and acceptance tests remain defined in those documents.

> **BipSave identity and locked policies (updated 25 Dec 2026).**
> - **App name:** BipSave
> - **Package ID / applicationId:** `com.bipsave.app` (permanent)
> - **Design style:** Premium, Natural, Modern
> - **Brand palette:** Primary `#0F3D3A` · Secondary `#F4B13B` · Accent `#E0745E` · Background `#F2E6D6` (accessible usage tokens in §0.4.3)
> - **Ads:** **100% ad-free, permanently** — no ad SDK, advertising ID, ad slot, rewarded ad, sponsored content or ad consent UI in any version (§0.4.1). Phase 12C is now an ad-free verification audit, not an ad integration phase.
> - **Sign-in:** **persistent "always signed in" local profile** (no login wall or repeated sign-in); optional approved official online account (Phase 11 only) stays signed in across restarts/reboots/updates until explicit sign-out, revocation, account disablement, or app-data clear/uninstall (§0.4.2).
> - **Versioning & APK:** every feature phase bumps `versionName` and monotonically increases `versionCode`; the built APK is copied to the project root as `BipSave-v<versionName>-<buildType>.apk` (§0.5 and §6.5).
> - **Two build tracks — choose one before starting (full steps in §0.0):**
>   - **Track A — Play-ready main:** Phases 0–13 as written in the rest of this guide; **no** YouTube/third-party extraction, no yt-dlp and no GPL dependency. Use it for a clean store/public build.
>   - **Track B — Personal, sideload-only:** the core phases plus **Appendix P** (yt-dlp via youtubedl-android + FFmpeg, with regular update rules). It is a **separate personal project/branch**, never merged into Track A, never uploaded to Google Play or any store, adds GPL-3.0 obligations if the APK is shared, and keeps the permanent ad-free and no-bypass rules. Use Track B if you personally want YouTube download support inside BipSave.

> **Clean-room and lawful-use notice.** The analysed APK is a third-party product. Build a new app with your own name, package ID, logo, icons, copy, visual design, signing key and lawful content sources. Never ask AI Studio to copy or reproduce Snaptube code, branding, bundled `full_sites.json`/`lang.pack` data, obfuscated extraction logic, private endpoints, vendor keys/IDs, or signing keys. Do not implement DRM/paywall/login/cookie/geo-restriction bypass or unauthorised downloading from third-party platforms. Features that depend on such conduct are out of scope for this playbook and must be replaced by authorised APIs/content or omitted. Obtain legal/policy review before public release.

---

## 0. How to Use This File

### 0.0 START HERE — giving this guide to a fresh AI Studio session

**Step 1 — choose one track (never mix them):**

| | **Track A — Play-ready main** | **Track B — Personal, sideload-only (YouTube-enabled)** |
|---|---|---|
| Use when | You want a clean app for Google Play / public distribution | You personally want YouTube downloads inside BipSave (what Appendix P is written for) |
| Scope | Phases 0–13 in this guide; owned/authorised media only | Core Phases 0–7 (+ optional 8–10), **plus Appendix P** (yt-dlp); skip Phases 11, 12A, 12B, 13 unless you explicitly want them; Phase 12C ad-free audit still applies |
| YouTube extraction | **None** | Only inside the Appendix P personal module; public/permitted content only; no DRM/login/cookie/PO-token/bot bypass |
| Dependencies | No yt-dlp, no youtubedl-android, no GPL library | Adds `io.github.junkfood02.youtubedl-android:library` + `:ffmpeg` (GPL-3.0) |
| Distribution | Store/Play allowed after the usual review | **Never** Play or any store; sideload only; GPL-3.0 source obligation if you give the APK to anyone |
| Project | Its own AI Studio project | A **separate** AI Studio project (if pushed to GitHub, keep it on the `personal` branch) — never merge with a Track A project |
| Header + prompts | §2.4 Context Header + §4 phase prompts + §8 library | **§P.7.0a Track B Context Header** + §4 phase prompts + **§P.7.1** for the module + **§P.7.2** for updates |

**Step 2 — attach the right files in a new AI Studio Android project:**

- Attach the four Markdown files: `AI_STUDIO_BUILD_GUIDE.md`, `MASTER_SPEC.md`, `FUNCTIONAL_SPEC.md`, `TESTING_CHECKLIST.md`.
- **Do not attach `Snaptube.apk`** — it is not needed and must never be uploaded to a build tool. This is a clean-room rebuild: no Snaptube code, assets, names, keys or endpoints.
- Never attach keystores, passwords, API keys, cookies or tokens to any prompt.
- If the file picker cannot take all four files at once, attach the guide and paste the spec sections that each phase prompt names; Phase 0 lists exactly what to read.

**Step 3 — first message (Track B — the usual choice when you want YouTube downloads):**

1. Create a new project: AI Studio Build mode → **Android** → start fresh (do not remix an unrelated app).
2. Paste the **P.7.0b fresh-session kickoff prompt** (Appendix P §P.7). It already contains the Track B Context Header and the Phase 0 task, so nothing else is needed for the first message.
3. Expect **Phase 0 only** back: plan, BipSave scaffold, versionName `0.1.0` / versionCode `1`, root APK `BipSave-v0.1.0-personal-debug.apk` (or the exact workspace limitation + standard Gradle output path). If it starts adding yt-dlp, ads or Phase 1+ features, reply: "Stop. Phase 0 only. Remove out-of-scope changes."
4. Check the Phase 0 gate: app name **BipSave**, package **`com.bipsave.app`**, three tabs (Download/Home, Files, Tools), palette §0.4.3, no ad dependencies, no yt-dlp/GPL/native dependencies yet, `CHANGELOG.md` + root APK task present.

**Step 4 — every later phase (in this order):**

- Paste **P.7.0a Track B Context Header** + the phase prompt from §4: Phase 1 → 2 → 3 → 4 → 5 → **Personal downloader phase (Appendix P §P.7.1, version 0.7.0)** → Phase 6 (0.8.0) → Phase 7 (1.0.0) → optional Phases 8–10 (1.1.0–1.3.0) → Phase 12C ad-free audit (no version bump unless it makes fixes). Skip Phases 11, 12A, 12B and 13 in Track B unless you explicitly want them.
- After each phase: download the project ZIP, keep the root APK and its SHA-256, run the phase's `T-` tests on a real device (Appendix P adds `P-01`–`P-14`), and only then move on.
- Ongoing engine/library updates: three layers of §P.5 — in-app **Check for engine update** (STABLE channel, no APK rebuild), GitHub Actions daily upstream check + `personal-build.yml`, and manual recovery when YouTube changes; use prompt **§P.7.2** for a versioned update build.

**Step 5 — if AI Studio refuses or cannot do part of Track B:**

- AI Studio (or any model) may refuse to write YouTube extraction code, or may not support the native yt-dlp libraries. Do not trick it, hide intent or bypass its policy, and never claim a build/APK exists when it does not.
- Continue the clean core phases with AI Studio; implement Appendix P later via GitHub Actions / local Gradle (§6.5, §P.5) with a coding agent that follows Appendix P — or simply use the standalone **Seal / YTDLnis / NewPipe** app for YouTube downloads meanwhile (§P.1).
- Track A users follow the same steps using §2.4 + §4 prompts and **never** paste Appendix P prompts into that project.

**Sanity check before pasting:** right track and track-specific header? Four Markdown files attached, `Snaptube.apk` not attached? No secrets in the prompt? Project fresh and empty? One phase at a time?

### 0.1 What Google AI Studio can do for Android (checked 25 Dec 2026)

Official AI Studio documentation at the preparation date supports building **native Android apps** in Build mode:

- Generates a standard Gradle project using **Kotlin + Jetpack Compose + Material 3**, with a **single-activity, single-module** architecture and ViewModels.
- Previews the app in a **browser-based Android emulator**, installs an APK on a physical device over WebUSB/ADB, and exports the project as a **ZIP**.
- Can publish a build to the Play Console **internal testing track** (requires a Google Play Developer account and developer profile; official docs state a one-time US$25 registration fee).
- Supports **Firebase** integration (Firestore, Firebase Authentication, Firebase AI Logic/App Check); Android apps with Firebase require a standard Google Cloud/Firebase project, not the Starter Tier.
- Manages Gradle dependencies; generated projects can be opened in Android Studio for deeper debugging or native work.

**Known AI Studio Android limits (design around these):**

| Limit | Consequence for this rebuild | Workaround |
|---|---|---|
| Single-activity, single-module | No multi-module architecture inside AI Studio | Use Compose Navigation + package-by-feature folders; export ZIP to Android Studio only if multi-module is later required |
| Compose only, no XML layouts | Cannot reuse the original APK's XML layouts or XML resource patterns | Recreate UI as Compose with your own design; use the docs as behavioural reference, not as XML to copy |
| No NDK / native C/C++ code | No native media-conversion or remux code inside AI Studio | Use pure-Kotlin libraries (Media3/ExoPlayer/Transformer, OkHttp, Room); if native is truly needed, export to Android Studio and review licences |
| Client-side only / no server-side runtime in the Android project | Cannot run a server runtime, keep server secrets, or send push notifications from the app | Build your own backend later (Cloud Run, Firebase/Cloud Functions, VPS); use mock/local repositories in MVP |
| Browser emulator lacks Play Services, camera, NFC, Bluetooth; GPS is simulated | Sign-in, push delivery, permissions, background services and real network switching cannot be fully validated there | Test those items on a physical device |
| Large prompts and long chats | Asking for "the whole app" at once produces shallow, inconsistent code | Use the phased prompts in §4 and reference specific spec/test IDs |
| Runtime visuals in the source documents are partly `UNKNOWN`/`INFERRED` | AI Studio will design unverified screens itself | Supply your own mockups/design tokens or accept and record new design decisions |
| Android projects: ZIP export only per current docs; publishing restricted to internal testing | No production release button; no GitHub sync guarantee for Android builds | Download ZIP after every phase; manage production signing/release in Play Console or your own distribution |

Check the current AI Studio UI and your account's quotas/pricing before starting; features and labels evolve.

### 0.2 Division of labour across the four files

| File | Role in the build | How AI Studio should use it |
|---|---|---|
| `MASTER_SPEC.md` | Architecture, data model, screen map, security baseline, rebuild rules | Primary reference for structure, naming, data classes, security constraints and offline/caching rules |
| `FUNCTIONAL_SPEC.md` | Exact interaction-level behaviour (`F0`–`F20`) | Primary reference for each phase's UI flows, validation, errors, edge cases, state changes |
| `TESTING_CHECKLIST.md` | Acceptance tests with statuses (`T-01xx`–`T-22xx`) | Defines "done" for each phase; tests must be run on real devices/emulators and evidence recorded |
| `AI_STUDIO_BUILD_GUIDE.md` | Build sequence, prompts, platform limits, release operations | Process driver; not a substitute for reading the relevant spec sections |

### 0.3 Non-negotiable guardrails to repeat in prompts

1. **Own identity:** BipSave, `com.bipsave.app`, own icon/logo/theme/copy; no Snaptube name, package, brand assets, screen text, database names or bundled data.
2. **Lawful content only (Track A):** MVP phases use owned/authorised test media and local/mock data. No YouTube/social-platform extraction, no DRM/paywall/login/cookie bypass, no scraping. Track B's only exception is the Appendix P personal module in its own separate project (§0.0, §P.7.0a).
3. **No secrets in the APK:** no server API secrets, vendor keys, service-account JSON, original keys or hard-coded tokens. Secrets live on a backend; user auth tokens stay in encrypted storage.
4. **Least privilege and modern security:** HTTPS-only release build, scoped FileProvider, minimal exported components, validated deep links/intents, Android Keystore/vetted crypto for Vault, no `root-path .`, no legacy shared-storage flags unless required for an API-level test build.
5. **No fake functionality:** do not fabricate download completion, cleaner gains, account actions or push behaviour. BipSave has no ads to fake or gate; unsupported/unavailable functionality shows a clear explanation/disabled state.
6. **No invented backend:** behind every server-backed feature define a `Repository` interface with a `Fake...Repository`/local implementation used until a real backend exists.
7. **Real-device verification:** a green preview in the browser emulator is not acceptance. Mark each relevant `T-` test only after real-device evidence; otherwise leave `NOT TESTED`.

---

### 0.4 BipSave locked product policies (apply to every phase)

#### 0.4.1 Permanently ad-free (no ads of any kind)

BipSave ships with **zero advertising** as a product rule, not a temporary setting:

- **No ad dependencies or SDKs:** do not add Google Mobile Ads/AdMob, AdSense, ad mediation, ad consent SDKs, attribution/tracking SDKs, or any third-party ad network. Do not declare advertising-ID/ad-services permissions or dependencies (e.g., `com.google.android.gms.permission.AD_ID`, `ACCESS_ADSERVICES_AD_ID`, `ACCESS_ADSERVICES_ATTRIBUTION`).
- **No ad surfaces or mechanics:** no banner, interstitial, rewarded, native, app-open or push ads; no "watch an ad to download/save/unlock"; no sponsored feed entries, ad labels, placeholders, ad containers, ad-click handlers or ad-related feature flags. Leave no dormant ad code for a later release.
- **No ad identifiers or monetisation tracking:** do not read/transmit the advertising ID, do not add ad attribution/analytics for ads, and do not create an ad account for this app. Privacy text and store declarations must truthfully say that BipSave shows no ads and includes no advertising SDK.
- **Cost/benefit is explicit:** ad-free means no ad revenue. It also avoids ad-account setup, UMP/consent UI, AdMob policy review and ad SDK data-sharing complexities. Build/platform costs still apply (see §7).
- **Testing:** ad-related checklist rows `T-0906`, `T-1407` and `T-1808`–`T-1810` are `NOT APPLICABLE` for BipSave (ad-free product decision). Record that reason in the checklist; never add ad SDK test IDs. Phase 12C is an audit-only check that no ad code exists.

#### 0.4.2 Persistent sign-in ("always signed in")

- **Local-first default:** BipSave opens directly into the user's local profile and stays signed in across app restarts, process death and device reboots. There is **no login wall and no repeated sign-in prompt** for local features. The profile state is stored in DataStore.
- **Local profile is convenience, not security:** "signed in" locally does not encrypt app data or bypass device lock. Vault (Phase 8, if built) keeps its own password/biometric-style gate and auto-lock; persistent app sign-in must never unlock Vault or expose vault data.
- **Optional official account (Phase 11 only, approved API required):**
  - Sign in once through the provider's official OAuth flow (Custom Tabs + AppAuth/PKCE); never use WebView credential entry or store the user's password.
  - Keep only encrypted token material (Android Keystore + vetted crypto) and non-sensitive display profile data; never log tokens.
  - Persist the session across app restarts, device reboot, app updates and process death; silently refresh access tokens while a valid refresh token exists; show cached profile/library while offline; do not re-prompt for login on every launch.
  - The session ends only when the user taps **Sign out**, the account is disabled/deleted, the provider revokes/expires the session beyond refresh, or the user clears app data/uninstalls. After explicit sign-out, remain signed out. If refresh fails, show one clear re-authentication prompt (no loops).
  - "Permanent sign-in" means **a durable session until sign-out/revocation**, not an eternal non-expiring access token and not a bypass of provider security. Never claim otherwise.
  - Core BipSave features stay usable signed out; do not add dead account buttons. No account is added in Phases 0–10.

#### 0.4.3 Design language and accessible palette (Premium, Natural, Modern)

**Direction:** calm warm-sand canvas, deep-teal structure, amber for primary emphasis and terracotta as a selective natural accent. Generous spacing, clear hierarchy, medium/soft corners (12–16dp), fine dividers, custom linear/duotone vector icons, restrained organic shapes, no visual clutter, no neon/gradient cliché and no imitation of Snaptube's layout, icons, fonts or artwork. Build every screen from Material 3 tokens with light/dark/system support.

| Brand token | Hex | Primary use | Contrast / constraint |
|---|---|---|---|
| Primary | `#0F3D3A` | App bars, primary buttons, selected states, headings, body text on light surfaces | White on primary ≈12.0:1; primary on background `#F2E6D6` ≈9.8:1 |
| Secondary | `#F4B13B` | Highlights, badges, secondary buttons, selected-chart accents, warm decorative surfaces | Deep teal text on secondary ≈6.4:1; **never** small text on `#F2E6D6` (≈1.5:1) |
| Accent | `#E0745E` | Selective highlights, icons/illustrations, large emphasis, progress/error-adjacent decoration | On white ≈3.1:1, on cream ≈2.5:1, on primary ≈3.9:1 — **not** normal-size body text on light surfaces; for accent-coloured text on light use derived `#9E4434` (≥5.1:1 on background, ≈6.0:1 on white); accent fill with dark ink `#2B0F0A` ≈5.8:1 |
| Background | `#F2E6D6` | Light scaffold/canvas | Use with primary text; derived elevated surface `#FFF9F1` for cards/sheets; do not place amber text directly on it |

**Derived accessibility tokens (implementation details; they do not replace the brand colours):**
- Light scheme: primary `#0F3D3A`, onPrimary `#FFFFFF`, primaryContainer `#CBE8E2`, onPrimaryContainer `#00201D`, secondary `#F4B13B`, onSecondary `#0F3D3A`, background `#F2E6D6`, surface `#FFF9F1`, onSurface `#14201F`, accent `#E0745E`, accentText `#9E4434`, error/other tokens chosen to meet WCAG AA.
- Dark scheme: background `#0E1514`, surface `#14201F`, onSurface `#F2E6D6`, primary `#7FD1C7`, onPrimary `#00201D`, secondary `#F4B13B`, accent `#E0745E`; verify every text/background pair you actually use.
- Hard rules: WCAG AA contrast for normal text (≥4.5:1) and large text/icons (≥3:1); state never conveyed by colour alone; ≥48dp touch targets; layout survives 200% font and RTL; every user-facing string in resources.

### 0.5 Versioning, build actions and the root APK

**Can versioning increase step-by-step and can an APK be produced? Yes — make it mechanical.**

1. **Version rules:** `versionName` uses `MAJOR.MINOR.PATCH`. A feature phase increments MINOR (`0.1.0 → 0.2.0 → … → 1.0.0` at MVP) and resets PATCH to 0; fixes within a phase increment PATCH; breaking changes increment MAJOR. `versionCode` is one positive integer that **strictly increases by 1 for every version built**, is never reused or decreased, and remains far below Android's integer limit. Bump **once per phase gate** (not on every chat message), at the start of the phase's implementation, and record it in a root `CHANGELOG.md` (date, versionName, versionCode, phase, features/fixes, tests).
2. **Suggested train (edit only if the phase is skipped; then bump from the last used code, never reuse):**

| Phase | versionName | Phase | versionName |
|---|---|---|---|
| 0 | 0.1.0 | 7 (MVP) | 1.0.0 |
| 1 | 0.2.0 | 8 (P1) | 1.1.0 |
| 2 | 0.3.0 | 9 (P1) | 1.2.0 |
| 3 | 0.4.0 | 10 (P1) | 1.3.0 |
| 4 | 0.5.0 | 11 (P2) | 1.4.0 |
| 5 | 0.6.0 | 12A | 1.5.0 |
| 6 | 0.7.0 | 12B | 1.6.0 |
|  |  | 12C (ad-free audit) | 1.6.x only if fixes; otherwise no bump |
|  |  | 13 (release) | 1.7.0 or next minor from last built |

3. **Build artifact in the project root:** every phase's implementation must add/keep Gradle tasks (or the agent's build-action equivalent) that assemble the APK and copy it to the **project root** (the folder that contains `settings.gradle.kts`, which is the root of the exported ZIP):
   - Debug/development: `BipSave-v<versionName>-debug.apk` (installable on a test device).
   - Release: `BipSave-v<versionName>-release.apk` only after the user's own signing config exists; if signed release output cannot be produced, report that instead of copying an unsigned APK as if it were release-ready.
   - The AI Studio build agent must run the build action, copy the APK, and verify `applicationId = com.bipsave.app`, `versionName`, `versionCode` (e.g., with `apkanalyzer`/`aapt2` if available), file size and SHA-256. Record the path and hash in the phase report. Illustrative Gradle snippet (verify task names against the generated AGP version):

```kotlin
// app/build.gradle.kts — illustrative root APK copy tasks
android {
    namespace = "com.bipsave.app"
    defaultConfig {
        applicationId = "com.bipsave.app"
        versionCode = 1
        versionName = "0.1.0"
    }
}
val bipVersionName = providers.provider { android.defaultConfig.versionName }
tasks.register<Copy>("copyDebugApkToRoot") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk/debug")) { include("*.apk") }
    into(rootProject.layout.projectDirectory)
    rename { "BipSave-v${bipVersionName.get()}-debug.apk" }
}
```

4. **Honest AI Studio boundary:** if the current AI Studio workspace allows build actions/shell tasks, ask it to run the copy task; if it can only produce a downloadable build output, or if root-level build artifacts do not survive ZIP export, the agent must say so plainly and give the standard Gradle output path. **Fallback:** keep the root Gradle tasks in the exported project and run them in GitHub Actions/local Gradle (§6.5) so the same root artifact is produced reproducibly. Never claim an APK exists at the root unless it was verified.
5. **What repeated versioned builds consume:** no per-version Android fee, but every build uses AI Studio/model quota and build time; CI uses GitHub Actions minutes (free allowances vary by account/repo visibility); exported ZIPs/APKs consume local storage (each APK commonly tens of MB); publishing to Play requires a fresh `versionCode` and the US$25 one-time developer registration. Ad-free means no ad revenue to offset these costs. See §7.

---

## 1. Before Opening AI Studio — Decisions and Prerequisites

Fill this in first. AI Studio should not guess legal scope, brand identity or backend details.

### 1.1 Product identity worksheet

| Field | BipSave choice (locked unless marked) | Guideline |
|---|---|---|
| App name | **BipSave** (locked) | Original name; never use Snaptube or a confusingly similar mark |
| Package ID | **`com.bipsave.app`** (locked, permanent) | Must match every Gradle `namespace`/`applicationId`; different from `com.snaptube.premium` |
| Tagline / short description | `Save what matters, privately.` (working tagline; edit any time) | Own wording; do not copy store copy |
| Design style | **Premium, Natural, Modern** (locked) | Warm, calm, premium; see §0.4.3 |
| Brand palette | Primary `#0F3D3A` · Secondary `#F4B13B` · Accent `#E0745E` · Background `#F2E6D6` (locked) | Use accessible tokens/contrast rules in §0.4.3; no Snaptube colours or logo |
| Min / target SDK | API **26** (min) / API **36** (target & compile) | Keeps modern notification/FGS/PiP/storage support; optional API 24 support adds compatibility burden |
| Primary language | English (default) + Bengali (`bn`) | Keep every string in resources; change the second locale before Phase 1 if targeting another language |
| Theme | Material 3 light/dark/system using the BipSave palette; system default font | Seed/primary `#0F3D3A`, background `#F2E6D6`; dark scheme derived per §0.4.3 |
| Logo / app icon | Own SVG/XML/vector + adaptive icon layers referencing BipSave | No Snaptube icons, Lottie files or brand art |
| Fonts | System default or licensed font you may bundle | No fonts copied from the APK (keep it that way unless licensed) |
| Signing key | Own release keystore (or Play App Signing) | Never use the original certificate/key |
| Ads / ads SDK | **None — permanently ad-free** | No AdMob/AdSense/UMP/ad IDs/placeholders (§0.4.1) |
| Sign-in model | Persistent local profile (always signed in locally); optional approved online account stays signed in until sign-out/revocation (§0.4.2) | No repeated login wall; no password stored; no fake account |
| Versioning / APK | Phase-based versions in §0.5; project-root APK `BipSave-v<versionName>-<buildType>.apk` | Bump `versionName` + `versionCode` each feature gate |
| Owned domains | `[DOMAIN]` — not yet provided | Required later for App Links, privacy/support URLs and update/config hosting; do not add verified-domain features until a real domain/host exists |

### 1.2 Legal, policy and feasibility gate (feature by feature)

| Feature area (spec) | Risk / platform reality | Safe rebuild decision for this playbook |
|---|---|---|
| Generic authorised downloads (`F9`, `F10`) | Downloading copyrighted content without permission is unlawful/infringing | MVP: direct HTTP(S) downloads from your owned/authorised test URLs and public-domain test streams only |
| Video-site extraction / format ladder (`F4`, `F7`, `F9`) | Extraction from YouTube/social sites typically violates platform terms; may infringe copyright | Do not replicate third-party platform extraction. Use your own sample manifest/API of authorised media formats. For an optional, separate personal-use sideload branch (yt-dlp), see Appendix P — it never enters the Play build |
| YouTube account/library (`F17`) | Unofficial WebView login/cookie interception is insecure and contrary to Google policies; downloading YouTube content is not permitted | P2 only, official OAuth + official API, playback/library features only; omit if no approved API access |
| Vault / private locker (`F13`) | Sensitive data; mistakes leak private files | P1: real encryption with Keystore + vetted crypto library, `FLAG_SECURE`, no password recovery unless backend-backed recovery is genuinely implemented |
| WhatsApp status saver (`F14`) | Private data of other users; scoped storage may block direct folder access; platform policy risk | P1: only with explicit user action via SAF folder picker/share-import, or omit if not feasible on target Android versions |
| Cleaner / boost / app manager (`F15`) | Android 11+ prevents clearing other apps' private cache; "RAM boosters" are often deceptive; Play policy restricts `QUERY_ALL_PACKAGES`/`MANAGE_EXTERNAL_STORAGE` | P1 "platform-honest" version: own-app cache cleanup, user-selected public junk via SAF, storage/usage insights, app-uninstall via system dialog; no fake memory claims |
| Ads, rewarded gates (`F9.3`, `F14.3`, `F18.3`) | Not applicable by product decision: BipSave is permanently ad-free | **Excluded forever.** No ad SDK/account/IDs/consent UI/placeholders; ad-related tests (`T-0906`, `T-1407`, `T-1808`–`T-1810`) are `NOT APPLICABLE`; Phase 12C audits absence (§0.4.1) |
| Self-upgrade (`F18.2`–`F18.4`) | Side-loaded self-update needs `REQUEST_INSTALL_PACKAGES` and Play policy scrutiny; must verify signatures | Play builds: Play in-app updates. Direct builds: own signed manifest + signature/hash verification; no silent install. Defer until after MVP |
| Remote config / push / feedback (`F11`, `F18`) | Requires backend; malformed remote input risks crashes; push needs FCM server | P2 after backend is ready; validated JSON with defaults/cache; feedback via email/URL fallback first |
| Floating overlay window (`F8`) | `SYSTEM_ALERT_WINDOW` is highly sensitive for Play review; not required for core playback | Start with PiP + background audio + media controls; add overlay only if product explicitly requires it after review |
| Deep links / share (`F19`) | Exported components can be abused; open redirects/phishing | Include verified own-domain App Links and validated share handling; keep exported components minimal |

### 1.3 MVP (Phase 1–7) scope

Ship this first, with local/mock data, no online account, no ads (ever) and no self-upgrade:

- App shell with bottom navigation (`Download`, `Files`, `Tools`), theme, accessibility basics.
- Download/Home tab: own-branded home, search input, recent searches, mock hot/feed lists, empty/loading/error states; no third-party extraction.
- Browser: secure WebView, tabs, incognito group, history/bookmarks, own default speed dial entries.
- Player: Media3 ExoPlayer for owned HLS/MP4/M4A test media, basic controls, quality/speed where the test stream supports it, PiP/background audio (real-device tests).
- Format selection sheet backed by a mock/authorised resolver, confirmation and pre-checks; no ad surface or reward gate (BipSave is permanently ad-free).
- Download engine: Room task store, foreground-service downloads, pause/resume with HTTP Range validation, retry/cancel, Wi-Fi-only toggle, concurrency limit, progress/completion notifications.
- Files tab: list app downloads, filter/sort, local preview, mini audio bar, delete/rename/share via scoped FileProvider; Settings for download path (SAF), playback/notification/theme/language.
- Security/privacy/accessibility hardening for the MVP scope.

### 1.4 Backend decision (choose before Phase 1, implement after Phase 7)

| Option | Use when | What you must provide | Cost note |
|---|---|---|---|
| **Option A — Local/mock only** (recommended for MVP) | Validating UI, download engine, player, file manager, settings | Nothing external; fake repositories with local sample media/test URLs | Near-zero; works offline |
| **Option B — Firebase** | You need account sign-in, cloud sync, FCM push, crash analytics/AI | Firebase project + `google-services.json`; standard Google Cloud/Firebase project per Android docs; Auth providers; Firestore rules; FCM server/service account | Free quotas exist but standard project/billing terms and overage costs apply; verify current pricing |
| **Option C — Own backend** | Online config, search/feed APIs, feedback tickets, optional accounts, update manifest | HTTPS API endpoints, auth, DB, rate limiting, config/update hosting, domain + TLS, push service account, privacy/support pages | Hosting/domain/maintenance costs; avoids vendor lock-in |

### 1.5 Accounts, services and assets checklist

- Google account for AI Studio; if publishing: Google Play Developer account + completed profile and $25 one-time fee.
- Firebase project (only if Phase 11/12 needs Auth/Firestore/FCM) and `google-services.json`.
- **No ad accounts or ad SDKs:** do not create AdMob/UMP configuration, ad unit IDs or advertising-ID permissions; BipSave is permanently ad-free (§0.4.1). No ad-related items are pending before build.
- Own domain + HTTPS hosting for privacy policy, terms/community policy, update/config manifest, and optional `.well-known/assetlinks.json` (App Links).
- Own app icon/logo, launcher/adaptive icon, Play Store icon (512×512), feature graphic (1024×500), at least 2–4 phone screenshots, short/full description.
- Owned/authorised sample media: small MP4 (H.264/AAC), audio M4A/MP3, public-domain HLS test stream (e.g., your own generated HLS set), large synthetic file (≥1 GB), images, corrupt/zero-byte file for error tests, a test APK for update-flow experiments.
- Test backend (later): mock JSON server for config/feed; local HTTP/HTTPS server supporting Range/206, redirects, missing `Content-Length`, throttling, 403/404/500, dropped connections; test FCM project; test APK signing key for update tests.
- Devices: at least one API 29, one API 33, one API 35/36 ARM64 device; optionally one older (API 23/26) and one OEM device. Real devices are mandatory for notifications, foreground services, PiP/overlay, SAF/storage, Vault, emulator limitations.

### 1.6 What this file does not decide

- Final visual mockups for screens marked `UNKNOWN`/`PARTIAL` in `MASTER_SPEC.md` §9.
- Exact extraction/format support beyond authorised direct media and test streams.
- Whether optional P1/P2 features (Vault, Status Saver, cleaner, account, self-upgrade) are in your product at all. They are sequenced later so the MVP is never blocked by them. **Ads are not optional: BipSave is permanently ad-free (§0.4.1).**

---

## 2. How to Operate Google AI Studio

### 2.1 Create the project

1. Open AI Studio Build mode → choose **Android** in the platform picker.
2. Enter the **Kick-off Prompt (Phase 0, §4)** with your filled-in identity fields. Prefer creating a fresh project over remixing an unrelated gallery app.
3. Wait for the generated Gradle/Kotlin/Compose project and browser emulator preview.
4. Open the **Code** tab and confirm the generated app name **BipSave**, package **`com.bipsave.app`**, version **0.1.0 / versionCode 1**, palette from §0.4.3 and zero ad dependencies before continuing.

### 2.2 How to give AI Studio the documents

- Attach/upload the four Markdown files if the current UI allows files in the prompt (use the `+`/Add files control) or paste only the sections needed for the phase when the file is large.
- The three specs total ~448 KB (~110k+ tokens of English/Markdown). They may fit a large-context model, but do not rely on the agent recalling every line across a long build. **For each phase, explicitly name the sections and test IDs the agent must read**, e.g. "Read `FUNCTIONAL_SPEC.md` §F5, `MASTER_SPEC.md` §10, and run T-0401–T-0418."
- Keep one "Context Header" (below) pinned as the first instruction of each new phase conversation, and paste the phase prompt after it.
- Never paste secrets/keys into prompts. Describe them generically and configure external services in their own consoles.
- **Fresh session / track choice:** read §0.0 first. §2.4 and §4 prompts describe Track A (Play-ready). Track B (personal, YouTube-enabled via Appendix P) uses the standalone **P.7.0a** header instead of §2.4 and the same four Markdown files — never `Snaptube.apk`.

### 2.3 One-phase working loop

1. **Prompt:** Send Context Header + phase prompt (ready-to-paste prompts in §4).
2. **Plan check:** Ask the agent to first restate scope, files to create/change, and assumptions. Reject anything outside the phase scope.
3. **Build/preview:** Let it implement; inspect the browser emulator for layout and basic navigation.
4. **Review code:** Check package identity, permissions in manifest, no copied brand/content, no secrets, and that unimplemented features show honest empty/disabled states.
5. **Fix loop:** Use the Bug-fix / Test-failure prompts (§8) for issues; keep each change focused.
6. **Build + export:** Confirm the phase prompt bumped `versionName`/`versionCode`, `CHANGELOG.md` is updated and the APK is at project root as `BipSave-v<versionName>-debug.apk` (or the agent gave the exact limitation and Gradle output path). Download the project ZIP at every milestone: `BipSave-phase-N-v<versionName>-YYYYMMDD.zip`; store the ZIP + APK hash safely.
7. **Device check:** Install the root/exported APK via AI Studio's Install on Device or Android Studio/ADB; run the phase's `T-` tests on real hardware; record outcomes/evidence.
8. **Sign-off:** Mark the phase gate only when required tests pass or deviations are recorded; otherwise leave them `NOT TESTED`/`FAIL` and fix before moving on.

### 2.4 Universal Context Header (paste before every phase prompt)

**Track A (Play-ready main) only.** Track B (personal, YouTube-enabled, Appendix P) uses the standalone **Track B Context Header (§P.7.0a)** instead of this header.

```text
You are the Android build agent for BipSave (package com.bipsave.app), a NEW clean-room app.
Platform: Google AI Studio Android build — Kotlin, Jetpack Compose, Material 3, single-activity, single-module, no NDK/native code.
Design: Premium, Natural, Modern. Palette: Primary #0F3D3A, Secondary #F4B13B, Accent #E0745E, Background #F2E6D6; use accessible light/dark tokens and contrast rules from AI_STUDIO_BUILD_GUIDE.md §0.4.3.
Source documents (read the sections named in this phase):
- MASTER_SPEC.md — architecture, data models, screen map, security baseline, rebuild rules.
- FUNCTIONAL_SPEC.md — interaction behaviour F0–F20.
- TESTING_CHECKLIST.md — acceptance tests T-01xx–T-22xx (all currently NOT TESTED).
- AI_STUDIO_BUILD_GUIDE.md — phase plan and prompts (this file).

Locked BipSave product rules:
- 100% ad-free, permanently: NEVER add an ad SDK, ad unit, advertising-ID/ad-services permission, UMP/ad-consent UI, sponsored entry, rewarded gate, ad placeholder or ad feature flag. There is no ad revenue in this product.
- Persistent sign-in: the local BipSave profile opens directly with no login wall and stays signed in across restarts/reboots. Optional official online account (only if this phase explicitly implements it with approved API access) stays signed in until explicit sign-out/revocation; never store passwords; persistent sign-in must never bypass Vault's own lock.

Non-negotiable rules:
1. Do not use Snaptube or any third-party brand name, package, logo, icons, original strings, bundled site/language data, decompiled code, private endpoints, vendor keys or signing material.
2. Lawful content only. Do not implement extraction/download from YouTube or other third-party platforms, DRM/paywall/login/cookie/geo bypass, or scraping. Use owned/authorised sample URLs, mock repositories and local data unless this phase explicitly adds an approved backend.
3. Never hard-code API secrets, service-account files or tokens in the APK. Release network policy is HTTPS-only.
4. Request runtime permissions in context and only when the feature is used. Use scoped storage/SAF/MediaStore. Release builds must not include SYSTEM_ALERT_WINDOW, MANAGE_EXTERNAL_STORAGE or QUERY_ALL_PACKAGES unless this phase has an approved, policy-compliant reason.
5. Validate all URLs, intents, file names and remote JSON. No remote code execution. Keep exported components minimal; FileProvider paths must be scoped; PendingIntents explicit/immutable where applicable.
6. Implement honest states: no fake progress, fake completion, fake storage gains or fake account/push results. Unsupported features show a clear disabled/explanation state.
7. Put data behind repository interfaces with fake/local implementations where no backend exists. Use Room for structured local data and DataStore for preferences unless the spec says otherwise.
8. Work in small, reviewable changes. Before coding, reply with: scope, files to create/change, assumptions, and the requirements/test IDs you will satisfy. After coding, reply with: what changed, what is testable in the browser emulator, what requires a real device, known limitations, and exact T- test IDs to run.
9. Never claim a test PASS unless it was executed on a real device with evidence. Use only NOT TESTED / PASS / FAIL / BLOCKED / NOT APPLICABLE in test notes.
10. Stay inside the requested phase. Never add ads of any kind; do not add account, remote config, self-upgrade, Vault, cleaner or status-saver features early.
11. Version + artifact: at the start of this phase, bump versionName/versionCode exactly as AI_STUDIO_BUILD_GUIDE.md §0.5 specifies, update CHANGELOG.md, and update Gradle. Keep/add the root copy task. After building, copy/extract the built APK to the project root as BipSave-v<versionName>-debug.apk (or -release.apk only when a real release signing config exists), verify package com.bipsave.app + versionName + versionCode, record its SHA-256, and report the exact path. If AI Studio cannot create a root APK in this workspace, state that limitation clearly and give the standard build output path instead of pretending it exists.
12. Before finishing, confirm: no ad SDK/dependency/permissions/IDs were added, the package is com.bipsave.app, the palette/policy are respected, no original Snaptube assets/secrets were copied, and only this phase's features changed.
```

### 2.5 Iteration hygiene and common failure modes

| Symptom | Likely cause | Fix prompt / action |
|---|---|---|
| Agent adds 20 screens at once | Phase prompt too broad or no scope restatement | "Stop. Implement only the requirements listed. Remove out-of-scope files/changes. Re-state the phase scope first." |
| Fake/download-complete UI with no file | Agent mocks repository success path as final | "Use a real OkHttp download to a `.part` file for Phase 5; mock success is allowed only for UI previews and must be labelled Debug/Fake." |
| Missing or copied branding | Context not pinned | Re-send guardrails; ask it to use the BipSave name/package and §0.4.3 palette, and remove third-party names/assets |
| Agent adds an ad SDK, ad slot or ad consent UI | Training-data habit or leftover template | "BipSave is permanently ad-free. Remove all ad dependencies, permissions, IDs, layouts and placeholders; ad tests are NOT APPLICABLE." |
| Version did not change or root APK missing | Phase prompt not followed | Re-send Context Header rule 11; require versionName/versionCode bump, CHANGELOG entry, root APK name/SHA-256 or explicit workspace limitation |
| Breaks previous phase | No regression check | "Re-run checks for phase N-1; list impacted T- test groups." Then re-test critical flow on device |
| Generates unsupported feature (e.g., clears other apps' cache) | Over-optimistic prompt/response | Point to §1.2 platform-honesty row; require limitation message instead of misleading claims |
| Build errors / missing dependency | Large change or wrong API | Ask it to "fix build errors first, show Gradle/Compose logs and changed files"; if persistent, export ZIP and debug in Android Studio |
| Context too long / instructions forgotten | Very long single chat | Start a new phase chat with Context Header + the files + phase prompt; reference section/test IDs, not the whole history |
| Permission prompt missing or crashes on Android 13+/14+ | Runtime permission/FGS type not handled | Use the Compatibility Fix prompt (§8); test on API 33/34+ device; do not lower targetSdk to avoid it |

---

## 3. Platform Reality Map (what AI Studio can/cannot implement alone)

| Capability from original app | Buildable in AI Studio project? | Notes / required deviation for rebuild |
|---|---|---|
| Compose UI, navigation, lists, theming, DataStore, Room | Yes | Main strength; keep lists paginated/lazy and images downsampled |
| WebView browser, tabs, JS-restricted bridge | Yes | You own the JS interface (if any); avoid arbitrary `@JavascriptInterface` exposure; test WebView security |
| Media3/ExoPlayer playback, MediaSession, PiP | Yes, with Gradle dependency | Real device required for PiP, audio focus, background playback, FGS |
| Foreground-service downloads, notifications | Yes, with platform-compliant service types and runtime `POST_NOTIFICATIONS` | API 34+ has FGS start restrictions/timeouts; test real device; API 33+ notification permission |
| HTTP Range resume, retries, concurrency | Yes (OkHttp + Room + coroutines) | Validate server `Accept-Ranges`/206 + ETag/validator; handle servers ignoring Range safely |
| Music/video conversion, HLS remux to MP3/M4A | Partly | Media3 Transformer/ExoPlayer offline or pure-Kotlin libraries; native FFmpeg/NDK not available in AI Studio. Validate supported formats; unsupported -> honest message |
| Floating overlay window over other apps | Technically possible with `SYSTEM_ALERT_WINDOW` | Sensitive Play permission; defer until approved and user-visible; PiP preferred |
| Broad storage access / all-files management | Limited and policy-sensitive | Avoid `MANAGE_EXTERNAL_STORAGE` in Play builds; use app-specific directories, MediaStore, SAF user-selected folders |
| Clearing other apps' cache / RAM boost | Not permitted for normal apps | Only own-app cache and user-selected public junk; no deceptive boost |
| Direct WhatsApp status folder access | API/version-dependent | Use SAF folder picker or share-import; do not bypass scoped storage |
| Official OAuth/API account | Yes via browser Custom Tabs/OAuth + backend if API approved | No WebView credential entry, no cookie scraping, no YouTube media download |
| Push notifications | Client side: yes via Firebase Messaging | Sending push requires FCM backend/service account; test with Firebase console test messages |
| Online config / self-upgrade / feedback | Client scaffold yes | Requires hosted backend/manifest/ticket endpoint; Play builds use Play in-app updates |
| Ads | **No — permanently out of scope for BipSave** | Do not add ad SDKs, ad IDs, consent UI or placeholders; audit absence in Phase 12C; ad tests are `NOT APPLICABLE` |
| Play licensing/content | Requires own legal review | AI Studio can build code; it cannot grant rights to content or guarantee Play approval |

---

## 4. Phased Build Plan, Prompts and Gates

### 4.0 Phase overview

| Phase | versionName | Outcome | Primary spec refs | Acceptance test groups | Backend / accounts |
|---|---|---|---|---|---|
| 0 | 0.1.0 | Product brief + clean BipSave scaffold + root APK task | `MASTER_SPEC` §3, §6, §21.1; `F0`; guide §0.4–§0.5 | smoke: T-0101, T-0201 | None |
| 1 | 0.2.0 | Onboarding (English/Bengali), shell, Download/Home tab, mock search | `F0`–`F4`; S-01–S-03 | T-0101–T-0104, T-0111–T-0113; T-0201–T-0208, T-0211–T-0212; T-0301–T-0315 | None (fake repositories) |
| 2 | 0.3.0 | Browser, tabs/incognito, Speed Dial, Bookmarks, Web History | `F5`, `F6`; S-10–S-13 | T-0401–T-0418; T-0501–T-0511 | None |
| 3 | 0.4.0 | Media3 player, controls, PiP, background audio & media controls | `F7`, `F8`; S-04 | T-0701–T-0717; T-0801–T-0813 (overlay tests deferred) | Owned test streams |
| 4 | 0.5.0 | Format selection, confirmation, queue skeleton (ad-free) | `F9` | T-0901–T-0905, T-0907–T-0914 (T-0906 NOT APPLICABLE; conversion only if available) | Owned sample formats |
| 5 | 0.6.0 | Download engine, pause/resume/retry, notifications, completion | `F10`, `F11` core; `F12` downloading list | T-0601, T-0603, T-0611, T-0613, T-0614; T-1001–T-1020; T-1101, T-1108–T-1115; T-1201–T-1207, T-1212–T-1214 | Test media server |
| 6 | 0.7.0 | Files tab, local preview, mini player, Settings core | `F12`, `F16.1`–`F16.6`, `F8.4`, `F11.1` | T-0601–T-0618; T-1601–T-1616 (implemented settings only); T-12xx notification toggles | None |
| 7 | 1.0.0 | MVP hardening: security, privacy, performance, accessibility, compatibility | `F20`; guide §0.4; `MASTER_SPEC` §17–§19 | T-1901–T-1914 (implemented entry points); T-2001–T-2016; T-2101–T-2111; T-2201–T-2218 | None |
| 8 | 1.1.0 | Vault (P1) | `F13`; S-14 | T-1301–T-1318 | Optional backend only for verified email recovery |
| 9 | 1.2.0 | Cleaner / App Manager / Photo Clean, platform-honest (P1) | `F15` | T-1501–T-1520 (feasible subset; record deferrals) | None |
| 10 | 1.3.0 | WhatsApp Status Saver via SAF/share-import (P1) | `F14` | T-1401–T-1416 (T-1407 NOT APPLICABLE; device/version dependent) | None |
| 11 | 1.4.0 | Official account & library (P2, approved API only) | `F17` | T-1701–T-1710 | Official OAuth/API access, backend, Play Console config |
| 12A | 1.5.0 | Remote config, push, feedback, App Links/share | `F18` (config/push/feedback), `F19` | T-1801, T-1802, T-1811–T-1814, T-1901–T-1914; T-1207–T-1215 | Own backend, Firebase/FCM, domain, privacy/support URLs |
| 12B | 1.6.0 | Self-upgrade (Play in-app updates or signed direct distribution) | `F18.2`, `F18.4` | T-1803–T-1807 | Play Console or signed update host + own key |
| 12C | 1.6.x only if fixes | **Ad-free verification audit** — no ad integration ever | `F9.3`, `F14.3`, `F18.3`, `F0`; guide §0.4.1 | T-0906, T-1407, T-1808–T-1810 = `NOT APPLICABLE`; dependency/manifest/UI audit | None |
| 13 | 1.7.0 | Release engineering & store readiness + final root APK | `F20.7`, `MASTER_SPEC` §21; guide §0.5, §6.3, §6.5 | T-2001, T-2002, T-2007, T-2009, T-2011 + full regression | Play Console + own signing/domain |

**Rules for all phases:** build only the listed scope; keep previous phases working; the Context Header (§2.4) precedes every prompt. At the start of each phase, bump `versionName`/`versionCode` per §0.5, update `CHANGELOG.md`, and after building copy the APK to project root as `BipSave-v<versionName>-debug.apk` per Context Header rule 11. If you skip a phase, bump from the last used `versionCode`; never reuse one. Bracketed placeholders (e.g., `[DOMAIN]`) must be filled from §1 before sending, or the related server-backed feature remains hidden.

---

### Phase 0 — Product Brief and Clean Scaffold

**Objective:** Create a compiling, clean-room Android project with the agreed identity, package structure and three-tab scaffold; no feature logic yet.
**Gate:** Builds and previews; app name/package correct; three tabs navigate to placeholder screens; manifest contains only `INTERNET` and `ACCESS_NETWORK_STATE`; no copied assets/branding.

```text
PHASE 0 — BipSave product brief and clean scaffold.

Read AI_STUDIO_BUILD_GUIDE.md §0.4, §0.5, §1.1–§1.5, MASTER_SPEC.md §3, §6, §21.1, FUNCTIONAL_SPEC.md F0 and F2, and TESTING_CHECKLIST.md T-0101, T-0102, T-0201, T-0202.

Locked identity and policies (use everywhere):
- App name: BipSave; package/applicationId/namespace: com.bipsave.app
- versionName 0.1.0; versionCode 1 (per guide §0.5; bump each later phase)
- minSdk 26; targetSdk/compileSdk 36
- Design style: Premium, Natural, Modern
- Palette: Primary #0F3D3A, Secondary #F4B13B, Accent #E0745E, Background #F2E6D6; use accessible light/dark tokens from guide §0.4.3; system default font; own simple vector launcher icon/adaptive icon
- Permanently ad-free: zero ad SDKs/dependencies/permissions/ad IDs/placeholders. No AdMob/UMP/ad services.
- Persistent local sign-in: app opens directly into the local BipSave profile; no login screen, no fake account data. Online accounts are not added in this phase.
- Create root CHANGELOG.md with the 0.1.0 / code 1 entry.

Create only the project scaffold:
1. Gradle Kotlin DSL project (Kotlin + Jetpack Compose + Material 3), single activity (MainActivity), single module. Set up Gradle version config or version catalog so versionName/versionCode are easy to bump.
2. Package structure: core/, data/, domain/, ui/ (shell, home, files, tools, theme), download/, player/, browser/. Do not create feature logic inside MainActivity.
3. AppTheme with BipSave light/dark/system colour schemes (not Material defaults or purple), typography and shapes following Premium, Natural, Modern; edge-to-edge with correct insets. Apply all contrast constraints in §0.4.3.
4. MainActivity hosts a Compose app with a bottom NavigationBar containing exactly three top-level destinations in order: Download/Home, Files, Tools. Each has an icon + text label, selected state and contentDescription. Tapping switches screens; selected tab survives rotation/recreation. Use Compose Navigation or an equivalent state holder with per-tab back stacks ready for later phases. Localize all strings in resources (English default + Bengali bn).
5. Each destination is a placeholder screen with BipSave-branded title and an honest "Coming in a later phase" empty state (release-ready wording, no developer placeholders). Do not invent features or copy third-party names.
6. Set up DataStore preference store (theme, language, local profile "signed in" flag default true) and empty Room database skeleton (version 1) with exportSchema disabled for now; do not add tables until a phase needs them.
7. Manifest: only INTERNET and ACCESS_NETWORK_STATE permissions. No exported components except the launcher activity. No ad or advertising-ID permissions. Application theme, label and icon set from resources. allowBackup=false unless a later backup design is approved.
8. Root APK build action: add a Gradle Copy task (e.g., copyDebugApkToRoot) that depends on assembleDebug and copies the APK to the project root as BipSave-v0.1.0-debug.apk. Run the build action; if the workspace supports it, verify the APK's package, versionName, versionCode and SHA-256. If AI Studio cannot expose the root APK, report that limitation and the standard Gradle output path; never claim a root file exists if it does not.
9. Add one basic test for navigation/tab route definitions and a check that no ad SDK/dependency is present.

Before coding, state your plan and files. After coding, report: file tree, versionName/versionCode, root APK path (or limitation) + SHA-256, build/preview status, and which T- tests can be observed now. Then stop; do not start Phase 1.
```

---

### Phase 1 — Onboarding, Shell, Download/Home Tab and Search (Mock Data)

**Objective:** Implement `F0`–`F4` with local/mock repositories, including a one-time language choice, independent tab stacks, home/feed/search UI, recent/hot searches, paste-link validation and loading/empty/error states. No network search or third-party extraction.
**Gate:** All Phase-1 flows work in the browser emulator with owner-provided mock data; rotation/back works; TalkBack labels present; no crashes on empty/invalid input; tests listed below are executed where possible and recorded.

```text
PHASE 1 — Onboarding, shell, Download/Home tab and Search (local/mock only).

Read FUNCTIONAL_SPEC.md F0, F1, F2, F3, F4, MASTER_SPEC.md §8, §9 S-01–S-03, §21.2, and TESTING_CHECKLIST.md T-0101–T-0104, T-0111–T-0113, T-0201–T-0208, T-0211–T-0212, T-0301–T-0315. Keep all Context Header rules.

Scope:
1. Onboarding: first-run screen (own design) to choose UI language from English and Bengali (`bn`). Store the choice in DataStore; apply immediately; never show again after selection. No notification/storage prompts yet.
2. Shell: finalize the three-tab architecture from Phase 0. Each tab keeps its own back stack; reselecting the active tab pops that tab to its root; system Back closes an open modal/sheet first, then goes to the tab root, then background/exit per Android norms. Support predictive back where available. Preserve selected tab and child route across configuration changes.
3. Download/Home tab (S-01/S-02):
   - Own-branded header, search field (keyboard action Search) and explicit "Paste link" button.
   - Paste link reads the clipboard only on that tap, validates http/https URL, stores nothing and logs nothing; invalid/empty clipboard shows guiding inline message/snackbar and never crashes.
   - Mock Home feed from FakeHomeRepository via a repository interface: cards/sections with title, subtitle and optional placeholder image, loading indicator, pull-to-refresh, empty and error/retry states. No real network calls.
   - Recent searches: max 10, newest first, persisted in DataStore/Room, delete one, clear-all with confirmation; cancelled confirmation changes nothing; empty state.
   - Hot searches: list from a fake repository; tapping runs a search.
4. Search (S-03): dedicated search route showing loading, result list from FakeSearchRepository (paginated/lazy), no-result state with "Try another search" guidance, error/retry state. Every result opens a placeholder detail or shows "Playback is added in Phase 3"; nothing may fake playback or download. Search trims input; blank/whitespace input does nothing.
5. Paste-link result: if the URL matches an entry in the local sample manifest, show a summary with a "Continue" button that is explicitly labelled as available from Phase 4 onward; otherwise show an honest unsupported-link explanation. Do not extract formats or download anything in this phase.
6. UI quality: Material 3 tokens, spacing and typography consistent with MASTER_SPEC §8; light/dark/system theme; no fixed-height text containers that clip at 200% font; icon-only buttons have contentDescription; touch targets >= 48dp; state changes announced accessibly where practical; use string resources for all user-facing text.
7. Tests: add unit tests for URL validation, recent-search trimming/deduping and mock repository state; add Compose previews/tests where feasible. Update no checklist statuses yourself; list exact T- IDs to verify manually in the emulator.

Do not add WebView, ExoPlayer, download engine, real HTTP calls, analytics, any ad SDK/placeholder or extra permissions. After coding, report changed files, tests, version/root APK status and real-device items. Then stop.
```

---

### Phase 2 — Browser, Speed Dial, Bookmarks and Web History

**Objective:** Implement `F5`–`F6`: secure WebView browser with tabs/incognito, own default speed-dial entries, bookmarks and history backed by Room. No media extraction or downloads yet.
**Gate:** Browser loads your own HTTPS test pages; tabs/incognito isolate data; bookmarks/history/speed-dial CRUD persists; invalid URLs/unsafe schemes rejected; WebView hardening checklist passes.

```text
PHASE 2 — Browser, Speed Dial, Bookmarks and Web History.

Read FUNCTIONAL_SPEC.md F5 and F6; MASTER_SPEC.md §10, §9 S-10–S-13, §17.2; TESTING_CHECKLIST.md T-0401–T-0418 and T-0501–T-0511. Keep all Context Header rules.

Scope:
1. Browser route/screen:
   - Toolbar: back/forward (enabled by history state), reload/stop, home, tab count button, overflow menu, and address/search field accepting HTTPS/HTTP URLs or search terms; normalise input safely and reject unsupported schemes without loading them.
   - AndroidView WebView with progress indicator and page title/URL state. Use a single reusable WebView per tab and release/destroy it when a tab closes. Persist normal tabs (URL + title + favicon key) in Room/DataStore so they can be restored on relaunch.
   - Tabs strip/sheet: create tab, switch, close, close all; enforce a documented tab cap (default 20) with a clear message; never create duplicates from rapid taps.
   - Navigation: in-page back through WebView history; at first entry, Back closes the tab or browser route per documented flow; forward; handle onPageStarted/Finished/ReceivedError and show an inline error/retry state for main-frame failures.
2. Security hardening:
   - Load only http/https URLs in WebView. Disable file and content access (allowFileAccess=false, allowContentAccess=false). Mixed content must never be allowed. Do not enable universal access from file URLs.
   - JavaScript may be enabled for authorised HTTPS pages, but expose NO arbitrary @JavascriptInterface bridge in this phase. If a bridge is ever added later, it must validate origin and use an explicit allowlist.
   - Block navigation to javascript:, file:, content:, intent: and unknown schemes inside WebView. For supported external links (e.g., mailto/tel), ask the user before handing off to an external app; otherwise show an inline "link not allowed" error.
   - Disable WebView debugging in release builds; no logging of full URLs containing tokens/queries. Clear WebView data for incognito tabs on close.
3. Incognito tabs:
   - Separate visual indicator and group/session; at most one incognito group active; URLs/searches/titles never written to history, bookmarks, recent-search storage or normal tab persistence.
   - Closing the last incognito tab (or confirming "Close incognito tabs") clears that session's WebView storage/cookies for the incognito context and returns to a normal tab or browser home. Use separate WebView instances so normal tabs are unaffected.
4. Speed Dial:
   - Own default sample entries pointing to your authorised/own HTTPS pages only; icons generated from site initial if no favicon is available (never fetch/copy original APK icons/data).
   - Add/edit/delete/reorder; validate non-empty title and http/https URL; duplicate URL shows "Site already exists" style error; deletion asks confirmation or enters selection mode; order persists across relaunch; empty state with add action.
   - Long-press/drag reorder must not open the site accidentally; provide accessible move up/down actions as an alternative to drag.
5. Bookmarks: Room entity (id, title, url, createdAt, faviconKey optional); add/edit/delete from browser overflow and bookmark list; validation messages; empty state.
6. History: Room entity (id, title, url, visitedAt); record only successful normal-tab page visits, grouped by date; open in a new/current tab; delete single; clear all with confirmation; empty state. No incognito entries.
7. No download sniffing, no media extraction, no downloading. Browser overflow "Download" action may show an honest "Available from Phase 4" placeholder only if the spec requires the entry; otherwise omit it.
8. Tests: unit tests for URL normalisation/scheme rejection, duplicate speed-dial validation, history grouping, and incognito exclusion; Compose/UI checks where possible. List exact T- tests to verify in emulator and on a real device (WebView behaviour requires real-device verification).

After coding, report changed files, security settings used, test evidence and T- IDs still requiring real devices. Then stop.
```

---

### Phase 3 — Playback, PiP, Background Audio and Media Controls

**Objective:** Implement `F7`–`F8` playback for owned/authorised media using Media3/ExoPlayer; basic player controls, quality/speed/captions only when real tracks exist; PiP where the device supports it (feature-checked; `enterPictureInPictureMode` exists from API 24, though phone support is commonly API 26+) and MediaSessionService background audio. **No floating overlay / `SYSTEM_ALERT_WINDOW` in this phase.**
**Gate:** Real-device playback, seek, speed, rotation, audio focus/noisy handling, background audio controls and PiP work; only real available tracks/controls are shown; player releases resources cleanly.

```text
PHASE 3 — Playback, PiP, background audio and media controls.

Read FUNCTIONAL_SPEC.md F7 and F8; MASTER_SPEC.md §9 S-04, §14, §17.2, §18; TESTING_CHECKLIST.md T-0701–T-0717 and T-0801–T-0813 (floating-overlay tests T-0805/T-0806 are deferred; overlay cases in T-0807 are deferred until an overlay exists). Keep all Context Header rules.

Scope:
1. Add Media3 ExoPlayer/MediaSession (and UI module) via Gradle. Create a small OwnMediaRepository containing only owned/authorised sample MP4, M4A/MP3 and HLS URLs supplied through a non-secret build/App config or test manifest. Do not scrape or extract URLs from any third-party site.
2. Player screen (S-04):
   - 16:9 video surface with loading/buffering/error/retry states; title/creator/short description from the sample metadata; close button.
   - Controls: play/pause, seek bar with scrub preview/time, play/pause state, lock control, overflow with speed (0.5x–2.0x), fit modes (fit/fill/zoom as supported by layout), loop toggle, and captions/quality only if the current media actually exposes those tracks. Hide controls after 3 seconds of playback; tap shows them; double-tap left/right zones seeks -/+10s with clamping and visual feedback without triggering when tapping controls.
   - Save/restore playback position across rotation within the same session; pause/resume on lifecycle; release ExoPlayer when the player screen is finished.
   - Landscape layout uses the available width/height; handle insets/cutouts; predictive back exits cleanly.
3. Background/audio modes (F8):
   - Implement background audio with Media3 MediaSessionService (foreground service type mediaPlayback). Play/pause/seek/next-track controls appear as media notification/style on API 26+ and on the lock screen where the OS allows; metadata shown correctly.
   - Handle audio focus: pause on focus loss, duck/resume only as allowed; pause on ACTION_AUDIO_BECOMING_NOISY (headphones unplugged); stop when playback finishes/session is closed.
   - Request POST_NOTIFICATIONS at the moment it is needed (API 33+) with a short rationale; if denied, continue audio where possible, do not loop prompts or crash, and explain that lock-screen/media notification controls are unavailable.
   - Mini-player / player state must be app-wide single source of truth: never run two audio streams or create duplicate MediaSessionService instances. Mini-bar UI in the File/Tools areas is finalized in Phase 6.
4. PiP (F8.1):
   - Where the device supports PiP (check `PackageManager.FEATURE_PICTURE_IN_PICTURE`; the API exists from 24, while many phones enable it from 26+), enter PiP from the player when the user leaves the app or taps the PiP action if eligible. Update PiP params (aspect ratio, actions play/pause/close) and hide full-screen chrome in PiP. Tapping PiP returns to the player in the same state; closing it pauses/cleans up. On unsupported API levels, fall back to background audio/in-app pause without crashing.
   - Do NOT request SYSTEM_ALERT_WINDOW or draw over other apps in this phase. Floating-window overlay is a separate, policy-sensitive decision for later; if it is never approved, mark T-0805/T-0806 as NOT APPLICABLE with the product decision.
5. Shorts/playlists/related content are not implemented here; show the player for a single sample item. Do not fake related videos, comments or playlists.
6. Tests: pure unit tests for time formatting, seek clamping and track availability; instrumented/device tests for audio focus, PiP and notification actions. Report exact T- tests verified on real device vs left NOT TESTED.

After coding, report dependencies added, manifest service/foregroundServiceType declarations, permission rationale, device test evidence, and items deferred. Then stop.
```

---

### Phase 4 — Format Selection, Download Confirmation and Queue Skeleton

**Objective:** Implement `F9` format selection and confirmation using a `FormatResolver` interface with an authorised sample resolver; create Room download tasks in `PENDING` state. **No third-party extraction/scraping. BipSave is permanently ad-free, so there is no ad gate and no ad UI.**
**Gate:** Format sheet shows only real formats supplied by the resolver; confirmation prevents duplicate enqueue and cancels cleanly; preconditions show honest errors; pending tasks persist; no fake completion claims.

```text
PHASE 4 — Format selection, confirmation and download queue skeleton.

Read FUNCTIONAL_SPEC.md F9 (treat F9.3's optional pre-download ad as excluded); MASTER_SPEC.md §11 (task/taskinfo model), §9 S-05 and S-19; TESTING_CHECKLIST.md T-0901–T-0905, T-0907–T-0914. T-0906 is NOT APPLICABLE (BipSave is permanently ad-free). Ignore conversion expectations that depend on unavailable formats. Keep all Context Header rules.

Scope:
1. Domain models:
   - FormatOption(id, label, container, mimeType, qualityLabel, bitrateKbps?, audioTrack?, subtitleTracks, estimatedBytes?, requiresConversion flag, sourceUrlRef).
   - FormatResolver interface: resolve(mediaRef): Result<List<FormatGroup>, ResolveError>.
   - AuthorisedSampleFormatResolver: works only for sample items present in our own manifest/test repository and returns only formats physically available from our owned test URLs (e.g., MP4 720p, MP4 360p, M4A audio). Never accept arbitrary third-party site URLs or attempt scraping/extraction. Unsupported links return a clear, non-crashing "Format not supported" state.
2. Format Selection UI (S-05):
   - Opens from a sample item while Download button is tapped; shows loading state, then header (thumbnail/title/duration/source label), segmented or grouped options (Video / Audio), selected row state, "More formats" expandable list for lower-priority formats. No fake options; if only one format exists, show it honestly.
   - Start/Continue button shows the chosen format summary (label, container, estimated size if known). Back/cancel returns without side effects and does not start playback by accident.
3. Download Confirmation (S-19):
   - Bottom sheet/dialog with title, format label, destination summary, estimated size, and "Start Download". Tapping outside or Back cancels without creating a task. Disable/guard the button against double taps so exactly one task is created.
   - BipSave is permanently ad-free: never add an ad/reward gate, ad container, ad consent/label, 'watch ad' button or countdown UI. Do not create placeholder ad space.
4. Preconditions before creating a task:
   - Format resolution succeeded; URL is https (or explicitly configured local test http only in debug builds); destination is set and writable (placeholder path in app-specific external files dir until Phase 6 adds SAF selection); sufficient free space if estimatedBytes is known (use StorageManager/StatFs); mobile-data preference placeholder considered later.
   - On failure show specific inline messages (unsupported link, no network during resolve, not enough space, destination problem) with a way back/retry; do not create a broken task.
5. Download queue skeleton:
   - Room `download_tasks` table now (version bump >1 with proper migration or fallback strategy documented for a pre-release app): id (UUID), identityKey, title, sourceUrl, formatLabel, container, mimeType, filePath (nullable until engine), status (PENDING/PAUSED/RUNNING/COMPLETED/FAILED/CANCELLED), bytesDownloaded, totalBytes?, errorCode?, retryCount, createdAt, updatedAt.
   - `DownloadTaskRepository` interface + Room implementation. On confirm, insert a PENDING record after duplicate check (same identityKey: show "Already in queue" and offer "Add again" only if intended; no silent duplicates). Emit StateFlow of tasks.
   - Do NOT start network transfers or claim completion in this phase. If a task is PENDING because the engine arrives in Phase 5, the UI explains "Queued — download engine is added in the next phase" in debug builds; do not use fake progress.
6. Tests: unit tests for resolver validation (unsupported link fails), duplicate identity handling, precondition errors, and exactly-once enqueue; Compose UI test for cancel/double tap if practical. List T- tests for emulator/device.

After coding, report schema, repository API and what Phase 5 must implement. Then stop.
```

---

### Phase 5 — Download Engine, Pause/Resume, Notifications and Completion

**Objective:** Implement `F10` and the core of `F11`: real resumable HTTP(S) downloads for owned/authorised files, Room-backed queue, foreground service + notifications, pause/resume/cancel/retry, concurrency and network constraints, completion/error states. **No HLS extraction, third-party extraction or audio/video conversion in this phase.**
**Gate:** Real downloads complete with correct bytes; pause/resume works against a Range-capable test server; network loss, process kill, low storage and HTTP errors are handled honestly; FGS/notifications behave on API 29/33/35-36 devices; no wake/notification storms.

```text
PHASE 5 — Download engine, queue, pause/resume, notifications and completion.

Read FUNCTIONAL_SPEC.md F10 and F11 (download progress/completed notifications), F12 downloading-list behaviour; MASTER_SPEC.md §11 (task states, taskinfo, engine, notification channels) and §14; TESTING_CHECKLIST.md T-1001–T-1020, T-1101, T-1108–T-1115, T-1201–T-1207, T-1212–T-1214. Keep all Context Header rules.

Scope:
1. Engine architecture (download/ package):
   - DownloadEngine + DownloadTaskRepository backed by Room (extend Phase 4 schema safely; pre-release migration fallback must be documented).
   - A foreground service `DownloadForegroundService` with foregroundServiceType="dataSync", started only from an explicit foreground user action (confirm download / resume). Call startForeground promptly; catch ForegroundServiceStartNotAllowedException and SecurityException gracefully; stopSelf when no active tasks. Declare FOREGROUND_SERVICE and FOREGROUND_SERVICE_DATA_SYNC; never start FGS from a background receiver.
   - OkHttp client: HTTPS only in release (explicit debug-only exception for local test server), connect/read/call timeouts, follow redirects only for http/https and no more than 5 hops, own app User-Agent, no logging of full URLs/tokens in release.
   - State is persisted in Room on every meaningful transition, not only on completion. Progress emission must be throttled (~2 updates/second per active task via StateFlow) — do not poll every 200 ms.
2. Download behaviour:
   - Save to app-specific external downloads directory for this phase (getExternalFilesDir(DIRECTORY_DOWNLOADS)); no broad storage permission. Check free space before start and before writes; classify ENOSPC.
   - Write to "<target>.part"; on success close/flush, atomically rename to final unique filename; never overwrite an existing completed file (append " (1)" etc.). On cancel/delete remove the .part file. On pause keep .part and persist bytesDownloaded.
   - Resume with HTTP Range: send "Range: bytes=<existingBytes>-". Accept 206 and append; if server returns 200, restart cleanly from zero by truncating .part; if 416 and existing size equals known total, finalize; otherwise treat as an error. Persist and validate ETag/Last-Modified/total size when available; if the remote file changed, restart safely rather than corrupting.
   - Handle redirects, missing Content-Length (indeterminate progress), unknown total size, connection drops, timeouts, HTTP 403/404/410/429/5xx, Wi-Fi/cellular changes. Automatic retries only for transient errors, bounded (e.g., 2–3) with backoff; otherwise set FAILED with an action for manual Retry.
   - Pause stops network promptly and keeps partial data; resume continues from saved bytes. Pause-all / continue-all, cancel (running or pending), retry failed, delete task + partial data.
   - Respect max concurrent tasks from preferences (default 2, range 1–3) via a queue/semaphore; respect network preference from preferences (exact default and label from FUNCTIONAL_SPEC.md F10/F16; document the chosen default). When metered network is disallowed, pause/wait with a clear waiting state and no data transfer; resume eligible tasks when the network condition is met. Use ConnectivityManager callbacks, not tight polling.
   - Process death/relaunch: persist PENDING/RUNNING/PAUSED/COMPLETED/FAILED/CANCELLED. On app start, convert any stale RUNNING task to PAUSED with an honest "interrupted" notice; do not auto-start a foreground service from background. User can resume from the list. Duplicate confirm for an existing completed task asks whether to download again with a unique file name.
3. Notifications & permissions:
   - Create own channels: "Download progress" (low importance, ongoing summary only while tasks are active) and "Download completed" (default importance). Do not use the original app's channel names as brand identifiers; use your app's own text/IDs.
   - Progress notification (single summary/grouped) shows active count/progress and opens the Files/downloading route; it must update at the throttled rate and be removed when no active tasks remain. Completed notification opens the Files tab or player; mark completed items unread as appropriate. No per-percent notification spam.
   - Request POST_NOTIFICATIONS contextually on API 33+ (before starting downloads); if denied, downloads still work in the foreground/FGS where Android allows, with no crash or permission loop. If FGS cannot start, show a clear in-app error and fall back to foreground-only downloading while the app is visible if feasible.
4. Completion:
   - Persist COMPLETED only after the final file exists and is nonzero (or legitimately zero if test case demands); update the local files repository. No .part file is listed as completed. Completed items appear in the Files tab (full UI in Phase 6; minimal list for verification now).
   - Do not implement audio/video conversion, MP3 extraction or HLS merging in this phase. Do not offer formats requiring those. Unsupported format requests show an honest message.
5. Error mapping: every failure sets a stable errorCode + user-readable message (no raw stack traces/URLs): offline, timeout, HTTP code, no space, storage unavailable, invalid URL, server changed/unsupported range, permission/FGS failure, unknown. Retry transitions only through valid states; no infinite loops.
6. Tests:
   - Unit tests for state transitions, unique filename, Range restart/append decision logic (use MockWebServer or an equivalent local JVM test server if available) and backoff cap.
   - Real-device checks: start/pause/resume/complete with a Range test file; server ignoring Range; unknown length; offline/online; Wi-Fi-only toggle; force-stop mid-download; low storage; notification permission deny/allow; inspect notifications/FGS. Report exact T- IDs and evidence.

Priority is correctness and honest state over speed: a sequential resumable download is acceptable for MVP. After coding, report schema changes, manifest additions, test results and device items. Then stop.
```

---

### Phase 6 — Files Tab, Local Media Preview, Mini Player and Settings Core

**Objective:** Implement `F12`, the implemented parts of `F16`, the mini-player bar (`F8.4`) and notification/preference wiring (`F11.1`): complete download library, filter/sort/search, rename/delete/share, local playback with mini bar, SAF download folder, concurrency/mobile-data settings, notification toggles, playback preferences, theme/language, About and honest Tools cards.
**Gate:** Downloaded files can be found, filtered, previewed, renamed, shared and deleted safely; settings persist and affect real behaviour; only implemented settings/cards are shown; scoped storage works on API 29/33/35+ without broad permissions.

```text
PHASE 6 — Files tab, local preview, mini player and core Settings.

Read FUNCTIONAL_SPEC.md F12, F16, F8.4 (mini-player bar), F11.1 (notification toggles); MASTER_SPEC.md §9 S-06, S-07, S-08, S-09, S-18, S-20, §12, §15, §17.2, §21.2; TESTING_CHECKLIST.md T-0601–T-0618, T-1201–T-1212 (relevant notification tests), T-1601–T-1616, T-0801–T-0813 (mini-bar parts, especially T-0810). Keep all Context Header rules.

Scope:
1. Completion library & Files tab (S-06):
   - One repository exposing completed local downloads (Room metadata + verified file existence). Each row: title, MIME/type, size, date, duration if known, local URI/path, status, optional thumbnail placeholder by type. Never list missing files; reconcile stale rows on load with an honest "File missing" cleanup option, not a crash.
   - Group/expand "Downloading" section bound to the live DownloadTask StateFlow; empty state when none; completed list below. Pull-to-refresh or automatic UI updates.
   - Filter chips (All + only implemented types, e.g., Video/Audio/Image/Other), sort options (date newest/oldest, size, name), and local search over title/filename. Empty-filter and no-search-result states with clear query/retry.
   - Download again opens Phase 4's format flow for the item if a sample format still resolves; otherwise show honest "Source unavailable".
2. Item actions:
   - Open preview: image viewer (zoom/pan optional, share), video/audio opens the single app player session from Phase 3 at that file; unsupported/missing file shows "The format is not supported"/"File not found" style message. Do not start two players/audio streams.
   - Rename: strip path separators/control characters, validate non-empty and max length, prevent collisions with a clear error or unique-suffix confirmation; update Room only after file rename succeeds.
   - Delete: confirmation; removes file and row together; failure leaves row and shows retry guidance; if currently playing, stop playback first.
   - Share: expose the file via a scoped FileProvider with content:// URI + FLAG_GRANT_READ_URI_PERMISSION and system chooser; provider paths limited to the app's downloads directory (never root-path "."); if the file is missing, show error.
   - Multi-select: long-press/selection mode with count, Select all/Clear, delete selected, share selected; Back exits selection first. Do not build batch operations that are not safely implemented.
3. SAF custom download folder (Settings > Download path):
   - Use ACTION_OPEN_DOCUMENT_TREE, takePersistableUriPermission, validate the tree and write through ContentResolver/DocumentFile semantics. Persist the URI; if permission is revoked/unavailable, show a "Download Path Error" state and ask the user to select another folder before starting a task. Without a chosen folder, use the app-specific downloads directory. Do not request MANAGE_EXTERNAL_STORAGE.
   - All download write/rename/delete logic must work via an abstraction supporting both app-private files and SAF documents. Completed files in a user-selected tree are listed from our metadata (no full-device scanning).
4. Mini player (F8.4; mini-bar behaviour is also referenced in F12):
   - Bottom mini bar above the bottom navigation, visible only while a player session is active, showing title/thumbnail placeholder, play/pause, next/previous only if a real queue exists, close (stop + release session), and tap-to-expand player. Must observe the single PlayerRepository/MediaSessionService; never create a second player or duplicate service. Hide correctly on player screen and when session ends.
5. Settings core (S-09; sub-screens S-18):
   - Download: current folder/path picker; max concurrent downloads (1–3) with summary; allow downloads on mobile data / Wi-Fi-only toggle enforced by the engine; any additional advanced controls (speed limit/thread count) may be added ONLY if truly implemented and measured; otherwise omit them.
   - Notifications: toggles for implemented categories (download progress, download completed, playback/media notifications if applicable) implemented by suppressing notification posting and/or channel state, without breaking active FGS requirements; explain if system-level notification permission is off. No fake toggles for push/cleaner/toolbar/ads until those features exist (ad toggles are never added).
   - Playback: PiP on/off (default off per F16.4); play music on lock screen on/off (default on, if it controls background audio); autoplay on Wi-Fi only (default off) only if autoplay/queue exists; otherwise omit the toggle.
   - Appearance: theme System/Light/Dark using the BipSave palette and accessible tokens from guide §0.4.3 (Premium, Natural, Modern); language (English + Bengali `bn`); optional homepage animated/static decoration toggle if both variants actually exist.
   - About: versionName + versionCode from BuildConfig, open-source licences (if libraries require notices), privacy policy and support URLs only if configured (hide otherwise; no dead buttons), optional Check for updates hidden until Phase 12. Privacy copy must honestly state that BipSave has no ads. There is no ad-consent or 'Ad privacy settings' entry because there are no ads or ad SDKs.
   - Sign-in/session: the local profile is already signed in persistently (no login wall). Do not add account/Sign in UI in this phase; show an honest 'Account available later' state only if the Settings information architecture requires it, not a dead button.
   - Use DataStore, expose typed flows; changes apply immediately and persist after relaunch/process death. Screen accessible at 200% font and RTL.
6. Tools tab (S-08):
   - Show a Tools home with only implemented cards/sections; for Vault/Cleaner/Status Saver not yet built, either omit them or show a clearly labelled disabled "Coming in a later phase" card in debug builds only. Never add a tappable dead card or fake cleaner button. Add functional Settings, About, Help/Share app (Android share sheet with own text/link if a configured URL exists) entries.
7. Tests: unit tests for rename validation, filtering/sorting, SAF path fallback and settings persistence; Compose tests where possible. Run T-06/T-16/T-12 subsets on device and report. Request no new permission beyond POST_NOTIFICATIONS and SAF user consent.

After coding, report settings implemented vs deferred, permission changes, test results and device checks. Then stop.
```

---

### Phase 7 — MVP Hardening (Security, Privacy, Performance, Accessibility, Compatibility)

**Objective:** Turn the Phase 0–6 app into a release-candidate MVP satisfying `F20` requirements in scope. Fix issues; do not add new features (no Vault/cleaner/online account yet; ads are permanently excluded).
**Gate:** Manifest/permission audit clean (including zero ad SDK/ad-ID permissions); BipSave palette/accessible contrast applied; release network policy HTTPS-only; no secrets/copied assets; scoped FileProvider; WebView hardened; accessibility & 200% font checks; API 29/33/35-36 real-device smoke passes for implemented P0 flows; version bumped to **1.0.0** and root `BipSave-v1.0.0-debug.apk` verified (or workspace limitation recorded); all known failures/waivers recorded.

```text
PHASE 7 — MVP hardening and release-candidate preparation.

Read FUNCTIONAL_SPEC.md F20; MASTER_SPEC.md §17–§19, §21.2; TESTING_CHECKLIST.md T-1901–T-1914, T-2001–T-2016, T-2101–T-2111, T-2201–T-2218. Keep all Context Header rules.

Perform a hardening pass only on features built in Phases 0–6:
1. Manifest & permissions audit:
   - List every permission, service, receiver, provider and exported component. Keep only what implemented features need (expected: INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS, plus optional ACCESS_WIFI_STATE only if needed). Remove SYSTEM_ALERT_WINDOW, MANAGE_EXTERNAL_STORAGE, QUERY_ALL_PACKAGES, REQUEST_INSTALL_PACKAGES, READ/WRITE legacy storage, advertising-ID/ad-services permissions (`AD_ID`, `ACCESS_ADSERVICES_*`) and any unused permission.
   - Set android:allowBackup="false" (or explicit backup/data-extraction rules excluding all user data); no cleartext traffic in release; add network_security_config that permits cleartext only for debug-local test hosts if needed; verify release builds use HTTPS.
   - Only the launcher activity is exported; all services/receivers/providers are not exported (FileProvider is non-exported with grantUriPermissions=true and scoped paths). PendingIntents are explicit and immutable; no implicit mutable intents carrying user data.
2. Security & privacy:
   - Confirm no API keys/secrets/vendor data/copy of original assets in code, resources, Gradle files or BuildConfig. No analytics/tracking or ad SDK in MVP; no ad unit IDs, UMP/ad consent code, ad slots or ad placeholders anywhere.
   - Confirm release logging is minimal: no full URLs with tokens, clipboard contents, file paths of Vault (not present yet), or personal data. Disable WebView debugging for release; WebView settings per Phase 2; no universal file access.
   - Validate all external inputs (paste-link, browser URLs, settings/SAF URI, exported intents, target filenames). No path traversal in file operations; reject unsupported schemes.
   - Verify privacy notes in-app ("About > Privacy") accurately describe local-only data, permissions and the permanent ad-free/no-ad-SDK policy; no false claims. The app opens directly to the persistent local profile with no login wall, and no account/token data exists in this phase.
3. Reliability/performance:
   - Ensure no disk/DB/network work on the main thread; Compose lists are lazy; images are downsampled (Coil or Compose image loader) and cached; player/WebView/session resources are released; downloads use throttled StateFlow updates, not polling; Room queries are bounded/paged; WorkManager/coroutines honour lifecycle.
   - Test a long feed list, many bookmarks, and a large file list in debug StrictMode if available; fix leaked Threads/WebViews/players and ANRs. Keep heap bounded; avoid large bitmap decoding.
4. Accessibility & i18n:
   - Audit every screen for contentDescription on icon-only controls, headings/semantics, selected/checked/disabled state descriptions, logical focus order, minimum 48dp touch targets, no color-only status, readable contrast in light/dark using the BipSave palette/derived tokens in §0.4.3 (in particular never amber text on the cream background or small accent-coloured text on light surfaces), and consistent Premium, Natural, Modern styling.
   - Check at 200% font and with long strings (German-style pseudo-loc or your second locale); RTL readiness using start/end padding and mirrored icons where relevant. Replace hard-coded strings with resources/plurals.
5. Compatibility:
   - Verify API-level branches: runtime notifications on 33+, FGS types/start behaviour on 34+, edge-to-edge insets/cutouts/predictive back on 35/36, SAF/scoped storage on 29/30+, PiP on 26+, no permission introduced that is missing from the manifest.
   - Confirm the project builds/runs on x86_64 emulator (no native libs) and ARM64 device.
6. Honest UX audit:
   - Tap every visible control in implemented phases: it must work, show an honest unavailable state, or be removed/disabled with explanation. No dead settings cards, fake progress, misleading labels or unreachable empty states. Verify offline/empty/error/retry states.
7. Verification:
   - Run available unit/UI tests and build a debug + release variant if supported. Provide a manual test report template for T-19xx/T-20xx/T-21xx/T-22xx implemented items with exact pass/fail evidence needed. Do NOT mark checklist statuses PASS without device execution.
   - Version/build gate: bump to versionName 1.0.0 and next versionCode per guide §0.5, update CHANGELOG.md, build `BipSave-v1.0.0-debug.apk` at project root and verify package/version/SHA-256 (or report the exact workspace limitation + standard output path).
   - Export instructions: remind the user to download the ZIP (`BipSave-phase-7-v1.0.0-YYYYMMDD.zip`) for the MVP release candidate.

Output a short hardening report: findings fixed, residual limitations (e.g., conversion not present, online account deferred, ads intentionally absent forever), version/root APK status + SHA-256, real-device tests still needed, and any manifest/permission diff. Then stop; do not start P1 features.
```

---

### Phase 8 — Vault / Private Locker (P1, high-security)

**Objective:** Implement `F13` encrypted local vault. This is security-critical; use vetted libraries only and test on real devices. If AI Studio cannot reliably implement the cryptography with a maintained library, stop and move this feature to Android Studio/manual review rather than writing custom crypto.
**Gate:** Real encryption at rest (no plaintext in vault dir/prefs/cache/logs/backups/recents), password gate, add/unlock/delete/trash/restore/change-password, honest no-backend recovery limits; at-rest and lifecycle tests pass on device.

```text
PHASE 8 — Vault (P1, encryption-critical). Do not use custom/home-grown cryptography.

Read FUNCTIONAL_SPEC.md F13; MASTER_SPEC.md §9 S-14, §17.2 (security baseline), §15; TESTING_CHECKLIST.md T-1301–T-1318. Keep all Context Header rules.

If the framework/libraries available in this project cannot support a credible encryption design, first reply with your proposed library/design and risks and do NOT implement a fake/insecure vault.

Requirements (use a vetted, maintained library such as Google Tink or equivalent; check licences):
1. Cryptography/key management:
   - Unique random 256-bit data encryption key (DEK) per vault or keys per file; AES-256-GCM with unique random nonce per encryption; authenticated metadata where supported. Never reuse nonces.
   - Protect the DEK with a key derived from the user's password (strong memory-hard KDF such as Argon2id via a vetted library, or PBKDF2-HMAC-SHA256 with strong calibrated iterations if Argon2 is unavailable) AND a device-bound Android Keystore key (hardware-backed where available). Store only salt, nonce, parameters and wrapped key material — never the password, plaintext DEK or plaintext file bytes.
   - Do not write plaintext to temp/cache files; stream encryption from SAF URIs directly to app-private vault files. Zeroise sensitive byte arrays where practical; disable logs of content/paths.
2. Vault UI/flow (S-14):
   - First run: explain purpose, set password with strength/confirmation rules; show "Exit anyway" behaviour consistent with F13. Unlock screen with password field, show/hide, rate-limit failed attempts with increasing delay (survives app restart via stored counter/timestamp, not fake security).
   - Vault home: media grid/list from encrypted vault only; tabs/filters for images/videos/audio/files as implemented; search within vault titles only; lock button; settings/change password; trash/recycle bin.
   - Add/lock files: SAF document picker or photo picker; for each item encrypt to vault, verify write, then remove the public source copy only after explicit user confirmation in this flow. Do not scan or delete photos silently in the background. Show per-item success/failure; invalid/unsupported/missing-permission items are skipped with an explanation.
   - Open/decrypt only in-memory/stream to a secure preview composable; do not create a public/plaintext temp copy. AndroidView/ExoPlayer/Image must not write decrypted bytes to disk. For unsupported preview types, offer "Unlock/restore" only.
   - Unlock/restore: decrypt to a user-chosen SAF folder or app-selected destination with collision-safe names, verify and then offer deletion from vault; if destination unavailable, keep vault item intact and show error. Do not silently overwrite files.
   - Trash: soft-delete moves items to a vault trash list; restore supported; permanent delete requires confirmation; purge trash older than 30 days with WorkManager and on app start.
   - Change password: verify old password, re-wrap the DEK with a new password-derived key; data must remain decryptable; old password must fail. No email/recovery UI unless a real verified backend exists; if not implemented, state clearly that a forgotten password cannot be recovered and offer "Exit anyway" only at setup.
3. Screen privacy:
   - Persistent BipSave sign-in must NEVER bypass Vault: the vault always requires its own password/unlock, stays locked by default after relaunch/background lock, and clearing the app's local profile does not unlock it.
   - Set FLAG_SECURE on vault screens/dialogs/preview so screenshots/recents thumbnails are blocked; do not expose private thumbnails/titles in notifications; stop playback on leaving/locking; auto-lock after a configurable/inactivity timeout and on process stop; clear in-memory decrypted data on lock.
   - Exclude vault data from backup (allowBackup=false or explicit exclusion). Vault components are not exported. No deep-link shortcut that bypasses password/setup in this phase.
4. Tests:
   - Unit tests for crypto round-trip, wrong password, tampered ciphertext detection, unique nonce generation, re-wrap on password change (use the library's test APIs; no real secrets committed).
   - Device/instrumented tests: lock/unlock, lock/restore, cancel, 30-day purge clock hook, rotation/background auto-lock, screenshots blocked, and at-rest inspection of app-private storage on a debug build via run-as/instrumentation to confirm no plaintext file/JPEG/MP4 headers exist. Report exact T- IDs and evidence.

After coding, report library/version, key hierarchy, threat model limits, files added, tests executed and anything deferred (e.g., email recovery). Then stop.
```

---

### Phase 9 — Cleaner, App Manager and Photo Clean (P1, platform-honest only)

**Objective:** Implement only the lawful, technically feasible, non-deceptive parts of `F15`. Android does not allow normal apps to clear other apps' private caches or magically boost RAM; do not fake it.
**Gate:** Every shown size/action is real; deletions are user-confirmed and use permitted APIs; no `QUERY_ALL_PACKAGES`/`MANAGE_EXTERNAL_STORAGE`; unavailable features are omitted or explained, and tests are mapped honestly (many T-15xx items become `NOT APPLICABLE`/deferred).

```text
PHASE 9 — Cleaner, App Manager and Photo Clean (platform-honest subset).

Read FUNCTIONAL_SPEC.md F15; MASTER_SPEC.md §2, §5, §17; TESTING_CHECKLIST.md T-1501–T-1520. Keep all Context Header rules.

Hard platform constraints to respect:
- Do not request MANAGE_EXTERNAL_STORAGE or QUERY_ALL_PACKAGES for this feature. Do not claim to clear other apps' private cache/data or "boost RAM" — normal apps cannot do that on modern Android.
- Every reported size must come from a real file/cache calculation; every deletion must be confirmed by the user and performed only where the app has lawful access.

Implement the feasible subset:
1. Cleaner (own + user-selected junk):
   - Scan only: the app's own cache/temp directories, stale .part files owned by the app that are not referenced by active tasks, and (optionally) a folder/tree the user explicitly selects via SAF. "Scan" shows real categories/sizes; empty state when nothing found.
   - Clean selected categories only after an explicit confirmation dialog listing categories/sizes; delete via permitted APIs; measure freed bytes (or recompute actual size) and report honestly. No prefilled fake "GBs of junk". Last-cleaned timestamp/history stored locally; optional Trash only if truly implemented with restore.
   - If SAF-selected files are removed, update the list; handle revoked permission/errors per file without crashing.
2. Photo Clean (exact duplicates / screenshots / large photos):
   - Request photo access contextually using the Android Photo Picker or READ_MEDIA_IMAGES (API 33+) / READ_EXTERNAL_STORAGE (older) only when this screen opens; if denied, show rationale and Settings guidance.
   - Scan MediaStore images we can read using background coroutines/WorkManager; group EXACT duplicates by SHA-256 content hash (streaming, bounded memory). Similar-photo/screenshot/large-file categories only if implemented with real data. Paginate results.
   - Preview screen with Keep/Select toggles; clearly show selected count and reclaimable size; never allow deleting all copies of an image by accident (keep at least one per duplicate group or warn explicitly).
   - Delete via MediaStore.createDeleteRequest on API 30+ (system confirmation) or ContentResolver delete on older APIs with granted permission, after an in-app confirmation. Report per-item results and removed/failed counts. No silent background deletion.
3. App Manager (only if store-policy compliant):
   - Listing all installed apps requires package visibility that Play policy restricts; if you cannot justify/query it under current policy, omit the "all apps" list and instead surface only this app's own storage/cache and a button to open Android's system Storage/Apps settings.
   - If implementing a limited manager: use PackageManager to list visible apps only where policy permits; uninstall via Intent.ACTION_DELETE with the system confirmation dialog; never try to clear another app's data or kill its processes. Usage access (PACKAGE_USAGE_STATS via Settings) is optional and requested with explanation; storage stats via StorageStatsManager only when access is granted; show "Unavailable" if not. No memory boosting.
4. Tools tab integration:
   - Add cards only for the cleaner/photo/app sub-features actually implemented; cards show honest labels (e.g., "Clean temporary files" not "Boost RAM"). Do not include ad cards, promotional cards or fake "Phone Boost"/"WhatsApp cleaner" entries; BipSave is permanently ad-free and only real feasible features get cards.
5. Tests:
   - Unit tests for category size calculation, duplicate grouping (at least one copy retained), and SAF permission error handling. Device tests using owned test files/photos: scan, confirm/cancel, permission deny/allow, SAF revoke, delete via MediaStore request. Map T-15xx items: mark infeasible/deferred items honestly (NOT APPLICABLE with platform-policy reason or NOT TESTED if environment missing). Report the mapping.

After coding, report which T-15xx items the rebuild can support, which are deliberately not applicable and why. Then stop.
```

---

### Phase 10 — WhatsApp Status Saver (P1, privacy & scoped-storage aware)

**Objective:** Implement a lawful, permission-honest media saver for status files the user can legitimately access, without bypassing scoped storage or exposing other people's private data. If direct status-folder access is not available on target Android versions, use SAF folder selection or share-to-app import and explain the limitation.
**Gate:** On a real device with prepared test media, the chosen access path lists images/videos, previews them, saves copies to your app's gallery collection, leaves the original untouched, handles no-permission/empty/revoked cases, and never accesses files without user action. If the environment/access path is unavailable, record tests as `BLOCKED`/`NOT TESTED` and do not fake behaviour.

```text
PHASE 10 — Status media saver (P1, privacy/scoped-storage aware).

Read FUNCTIONAL_SPEC.md F14 (treat F14.3's optional ad-gated save as excluded); MASTER_SPEC.md §9 S-15 and S-16, §5 (permissions/storage), §17.2; TESTING_CHECKLIST.md T-1401–T-1416. Keep all Context Header rules. BipSave is permanently ad-free: T-1407 is NOT APPLICABLE; saving is direct with no ad gate, and no ad/placeholder UI is added.

Scope:
1. Access strategy (no bypasses):
   - Do not use MANAGE_EXTERNAL_STORAGE, root, hidden APIs, or attempt to read other apps' private data. Do not assume direct access to WhatsApp/WhatsApp Business status directories across Android versions.
   - First check supported public/shared media access relevant to status media on the device (e.g., permitted MediaStore queries only if such media is indexed and readable by your app). If the files are not readable through standard permitted APIs, offer:
     a) a SAF folder picker where the user selects the status folder (with an in-app help guide explaining how to try on their Android version; no absolute path promises), and/or
     b) "Share/Import to BipSave" (ACTION_SEND image/video intents) so a user can send a status file to the app explicitly.
   - Clearly explain in Settings/Help which access method is active and that Android version restrictions may prevent automatic listing.
2. UI:
   - Permission/rationale state with an action to grant/choose folder; empty state with help ("Open WhatsApp/How to save status"); tabs for Images/Videos if both present; responsive grid/list with thumbnails from safely decoded thumbnails (bounded memory) and loading/error states.
   - Full-screen image viewer with swipe between items and back navigation; video player using the single MediaSession/PlayerRepository or a local ExoPlayer instance inside the viewer that is released on exit; play/pause/seek; stop playback when leaving.
   - Save action: copy the selected item's bytes to MediaStore (Pictures/BipSave or Movies/BipSave, API 29+) or app-visible shared storage on older APIs with legacy permission only if your minSdk + targetSdk design requires it and policy allows. Use RELATIVE_PATH/IS_PENDING correctly, then scanner/MediaStore visibility. Final filename sanitized + unique suffix; original file untouched; never save zero-byte/corrupt files as success.
   - Save-all (optional) only if implemented with per-item results; skip/copy duplicates per documented policy; cancel/no-op quickly.
   - Help screen: own localized "How to" steps + button "Open WhatsApp" via package manager launch intent (handle not installed with an explanatory message). No fake step counters.
3. Lifecycle/privacy:
   - Refresh via ContentObserver/lifecycle only while this screen is visible/resumed; unregister on stop. Handle revoke/unmount/deleted files and save failures (low space, read-only, revoked SAF permission) with honest messages and no crash.
   - Do not log file paths/names or share data with third parties; do not upload media. FileProvider access only for explicit share-out of saved copies.
4. Tests:
   - Unit tests for filename sanitization/unique suffix and duplicate policy.
   - Real-device tests on at least API 29, 33 and 35/36 with prepared status-like test files in a user-selected folder / shared media: empty/no WhatsApp, permission deny/allow, folder revoke, save image/video, open gallery/app, play/pause/back, rotate/background, low storage, unreadable file. Report exact T- IDs and environment. If direct listing isn't possible by policy/OS, tests must reflect the SAF/share import path instead, and any unmet original T- item must be honestly recorded as BLOCKED/NOT APPLICABLE with reason.

After coding, report which access path(s) work on which Android versions, permissions requested, test results and limitations. Then stop.
```

---

### Phase 11 — Official Account & Library (P2, only with approved API access)

**Objective:** Implement the compliant subset of `F17` only if you have an approved official OAuth/API integration. **No WebView credential entry, no cookie interception, no YouTube media extraction/downloading, no reverse-engineered private API.** If you do not have approved API access, skip this phase and leave the account entry point hidden with an honest note in release notes. When built, sign-in must be **persistent**: stay signed in across restarts/reboots/updates until explicit sign-out or revocation.
**Gate:** Official sign-in via Custom Tabs/AppAuth works with your own OAuth client; session persists across restart/reboot/update with encrypted tokens and silent refresh; tokens are encrypted and revocable; only API-exposed features appear; the rest of the app remains fully usable signed out; no prohibited scraping/downloading code exists.

```text
PHASE 11 — Official account & library (P2, approved APIs only).

Read FUNCTIONAL_SPEC.md F17; MASTER_SPEC.md §17.2, §16, §21; TESTING_CHECKLIST.md T-1701–T-1710. Keep all Context Header rules.

STOP AND CHECK FIRST: list the exact official APIs/scopes you will use and confirm they are approved for this app. Do NOT use WebView-based Google/YouTube login, cookie extraction, reverse-engineered endpoints (including InnerTube/charts endpoints found in the original APK), or any video/audio downloading. If you cannot identify a compliant official API for a feature, omit it with an honest "Not available" state.

If approved APIs are available:
1. Use an OAuth 2.0 Authorization Code + PKCE flow in Custom Tabs (e.g., AppAuth library) with your own client ID and redirect URI; validate state; no client secret in the APK. If a backend is required for token exchange, put secrets server-side. Never collect or store the user's password.
2. Store tokens in encrypted storage backed by Android Keystore (vetted library); never log tokens or full auth URLs; clear tokens and user-specific cache on sign-out; handle revoked/expired tokens by prompting re-authentication once.
3. Persistent session (required): default session to 'stay signed in'. On every app launch, if an encrypted refresh token exists, restore the signed-in state silently without showing a login screen. Refresh access tokens proactively/on 401; keep the user signed in across app restart, process death, device reboot and app updates. Persist only minimal non-sensitive profile data for offline display. Session ends on explicit Sign out, refresh-token expiry/revocation, account disablement or app data clear/uninstall; after sign-out stay signed out. If silent refresh fails, show a single clear re-auth message and keep local features usable; never loop or silently discard local data.
4. Account screen: signed-out explanation + Sign in; signed-in profile name/avatar from API plus a visible Sign out action with confirmation; show an honest session-expired state if refresh fails; account entry in Tools only when the integration is configured. Other tabs/features must work signed out.
5. Library: show only lists the approved API actually exposes (e.g., your own playlists/subscriptions if available). Implement pagination, loading/empty/error/sign-in-required states, and playback of items only where lawful and supported by the player (no downloading). Like/subscribe/watch-later actions only if your approved API scopes permit them; on failure revert optimistic UI and show the API error honestly.
6. No download button for account videos; no background scraping; no stored cookies for third-party sites; no hidden account data collection; no ad/promotional content in account or library.
7. Tests: unit tests for auth-state/token storage wrapper, persisted-session restore and repository parsing with mock responses. Real-device tests with your test OAuth account: sign in, cancel, silent refresh, kill/relaunch app and reboot device while signed in (no login screen), library pagination, expired/revoked token (single re-auth prompt), network loss/offline cached profile, explicit sign out then relaunch remains signed out, signed-out use of the rest of the app. Report exact T- IDs and any API scopes/features unavailable.

If no approved API exists, report "Phase 11 skipped — no approved API access" and do not add placeholder buttons that open broken flows.
```

---

### Phase 12A — Remote Config, Push, Feedback, Verified App Links & Share Entry Points

**Objective:** Add the server-backed features from `F11` (push), `F18` (config/feedback) and `F19` (deep links/share) now that a backend exists. Each must have safe defaults, validation and an honest offline/error path. **Use your own endpoints/domains only. BipSave remains permanently ad-free: never add ad config, ad flags, sponsored feed entries or promotional/ad push.**
**Gate:** Valid/invalid/oversized config handled safely and contains no ad/monetisation controls; functional push reaches the app with validated routing and opt-out; feedback submit succeeds/fails honestly without duplicates; App Links open only your verified domains; shared text/URLs/media are validated and require explicit user confirmation; hostile inputs and exported components are safe; no ad SDK/promotional messaging is introduced.

```text
PHASE 12A — Remote config, push, feedback, verified App Links and share.

Read FUNCTIONAL_SPEC.md F18.1, F18.4, F19, F11.3 (push); MASTER_SPEC.md §16, §17, §21; TESTING_CHECKLIST.md T-1801, T-1802, T-1811–T-1814, T-1901–T-1914, T-1207–T-1215. Keep all Context Header rules.

Prerequisites: your own HTTPS backend endpoints and domains; your own Firebase project/google-services.json if push is enabled. Never use the original APK's endpoints, vendor IDs or keys. `[DOMAIN]`/`[YOUR_DOMAIN]` must be a real domain you control for verified App Links; if you do not have one yet, skip the App Links part and hide unconfigured links rather than using placeholders. BipSave is permanently ad-free: no ad config, ad units, AdMob/UMP, sponsored entries or ad/marketing pushes.

1. Remote config (F18.1):
   - Fetch a small versioned JSON document from your own HTTPS endpoint with ETag/If-None-Match and a timeout; validate with a strict schema/DTO and allowlist only known UI/config fields. Unknown fields ignored; invalid/oversized payload rejected and logged locally without PII. Cache last-known-good config in DataStore/App-specific storage; use safe defaults when absent; never execute remote code/scripts or load arbitrary WebView URLs.
   - Apply only harmless config (e.g., feature flags for features that exist, own feed/site/sample entries, help text/links); all dangerous features default off. Never allow config to enable ads, ad SDKs, sponsored entries, ad placements, tracking, overlay/window permissions or unknown native code. Scheduled refresh via WorkManager with network constraint and backoff; manual refresh available but not required for app start.
2. Push notifications (F11.3, F12):
   - Integrate Firebase Messaging on the client only if functional push is desired. Ask POST_NOTIFICATIONS contextually; respect an in-app push opt-out toggle; no push permission prompt on first launch. Send only functional, user-relevant notifications (no ads, promotions, sponsored content or cross-promotion); use your backend/Firebase console with your own service account (never embedded).
   - Validate incoming data payloads (action types allowlisted; URLs restricted to https and your allowlist; no auto-download/auto-install). Without notification permission, do not crash or loop. Tapping a push opens an allowlisted in-app route after shell initialization; cold-start pending intent handled once; unknown/malformed payloads ignored safely. Do not include secrets/sensitive personal data in payload.
3. Feedback (F18.4):
   - If you have a backend: form with category, message (character limits/counter), optional contact (validated email), optional screenshot/attachment only via system picker with size/type limits; explicit consent to send diagnostics; upload via HTTPS with retry/offline draft; disable button while submitting; show ticket confirmation and prevent duplicate submits; handle rate limits with a clear message.
   - If no backend yet: use an email intent fallback with prefilled text (user taps Send in their mail app) or hide the in-app ticket form; label it honestly. Never auto-attach logs/PII or pretend a ticket was submitted.
4. Verified App Links & share (F19):
   - Declare one launcher activity plus verified HTTPS intent filters ONLY for your own domain(s), with `android:autoVerify="true"` and a matching `https://[YOUR_DOMAIN]/.well-known/assetlinks.json` hosted by you. Do not claim hosts/links belonging to third-party platforms.
   - DeepLink handler: accept only https URLs for own verified hosts + action routes on an explicit allowlist; parse and validate parameters; reject `javascript:`, `file:`, `content:`, `intent:`, unknown schemes, malformed/nested URIs, path traversal; never auto-execute downloads or log full query strings with tokens. Route to an allowlisted Compose destination after shell init; back returns to a sensible screen. Unknown route falls back to Home with a short message.
   - Share-in: ACTION_SEND for text/plain extracts the first valid https URL after validation and opens an explicit confirmation/search/download-preview step (never auto-download); no URL shows guidance. ACTION_SEND for image/video opens a share-import preview where the user confirms saving to app library or Vault (if implemented), using temporary URI read grants and copying via ContentResolver; no background scraping. Handle ACTION_SEND_MULTIPLE with partial failures.
   - Share-out: FileProvider scoped content:// links for app files + system chooser. Exported receivers/services/providers stay minimal; no exported ad/internal services. Do not add `QUERY_ALL_PACKAGES`; use explicit package checks where needed. Do not add an ad SDK, ad consent UI, UMP, ad config keys, sponsored cards or promotional push.
5. Tests: unit tests for URL validation/allowlist, config schema rejection (including an attempted ad-enable field), deep-link parser, share text parsing; real-device tests with your test deep links, malformed links, functional push messages (foreground/background/killed, tap, opt-out), config server returning valid/invalid/timeout/oversize, feedback success/failure/double-tap, share text/media from another app. Report exact T- IDs and environment.
6. Ad-free check: confirm no ad SDK/dependency/permission/ID/placeholder was introduced; ad tests remain NOT APPLICABLE.

After coding, report endpoints/domains used (no secrets), manifest exported entries, version + root APK path/SHA-256 (or workspace limitation), test results and any blocked items. Then stop.
```

---

### Phase 12B — Self-Upgrade (only after choosing a distribution channel)

**Objective:** Implement `F18.2`–`F18.4` safely for **one chosen distribution channel** (keep applicationId `com.bipsave.app` in all cases):
- **Google Play build (recommended):** use Play In-App Updates; never download/install an APK yourself or request `REQUEST_INSTALL_PACKAGES`.
- **Direct-distribution build (only if BipSave is not distributed on Play under this package):** fetch a signed update manifest, verify signature/hash/package/version, then hand off to the system installer with explicit user confirmation.
If you distribute only through Play, do not build the direct updater; if you distribute directly, skip Play libraries. Never mix both in one unreviewed build, and do not change the locked package name to create a second parallel updater.

```text
PHASE 12B — Self-upgrade (choose ONE distribution channel).

Read FUNCTIONAL_SPEC.md F18.2; MASTER_SPEC.md §14, §17.2; TESTING_CHECKLIST.md T-1803–T-1807. Keep all Context Header rules.

First state which channel this build uses: PLAY (recommended) or DIRECT. If DIRECT, you must own and protect the release signing key and host a signed update manifest on your HTTPS domain; this package must not also be live on Play. Keep applicationId com.bipsave.app and bump versionName/versionCode per guide §0.5 for every release.

A. PLAY channel:
- Use the Play In-App Updates library (Play Core) with an in-app update check/update flow if you need explicit update UX; otherwise check the app version and direct the user to the Play Store listing. Do NOT declare REQUEST_INSTALL_PACKAGES, do NOT download APKs, do NOT use a custom update server. Play handles signing/download/install.
- Handle update-unavailable, network error, user cancel and "update downloaded/installed" states honestly; do not block the app unless you intentionally implement a Play-compliant minimum-version gate backed by your own backend.
B. DIRECT channel (single direct-distribution build, same package com.bipsave.app):
- Fetch your own HTTPS update manifest (versionCode, versionName, minSupportedVersion, apkUrl on HTTPS, sha256, optional notes). Validate size limits/JSON schema. Cache last known info; offline falls back with clear retry.
- Download to app-private storage via the Phase 5 transfer primitives with progress/pause/resume where practical. Verify SHA-256 and that APK package matches com.bipsave.app, versionCode > installed, and signing certificate matches your release signer (use PackageManager/APK signature APIs available on minSdk). Reject corrupt/tampered/downgrade/wrong-package files with visible errors and delete them.
- Only after verification: show install prompt and launch system installer via FileProvider URI + ACTION_VIEW/ACTION_INSTALL_PACKAGE/package installer with FLAG_GRANT_READ_URI_PERMISSION and explicit user consent. Handle "install unknown apps" by guiding the user to the per-app Settings screen; never install silently. Request REQUEST_INSTALL_PACKAGES only in this DIRECT flavor and only if truly needed for the chosen installer flow.
- Force-update gate (optional): only if a server-signed minSupportedVersion requires it, show a blocking screen with retry/exit; no bypass via Back that resumes the app; offline still allows retry/exit. Do not brick users irreversibly.
C. Tests:
- Unit tests for manifest validation, semantic version/code comparison, hash/signature failure paths.
- Device tests with your own test APK signed with your test key: valid update offered -> user approves -> system installer appears; cancel leaves app intact; tampered/wrong-package/lower-version rejected (T-1806); unknown-sources permission denied/granted; network loss. On Play channel, test via internal testing track only. Report T- IDs, channel, version, and root release APK path + SHA-256 if DIRECT or workspace limitation.

If the distribution channel is undecided, skip this phase and report it as deferred; do not add updater code or REQUEST_INSTALL_PACKAGES. If this phase is skipped, still keep the version/root-APK routine from Context Header rule 11 for the next phase.
```

---

### Phase 12C — Ad-Free Verification Audit (mandatory, NO ad integration)

**Objective:** Prove BipSave is **100% ad-free** and remove any accidental ad/monetisation/tracking remnants before release. This phase **never adds advertising**: there is no ad account, ad SDK, ad consent UI, ad placement, ad test ID or placeholder ad space.
**Gate:** Gradle/dependencies contain no ad/monetisation/attribution SDK; manifest contains no advertising-ID/ad-services permissions or ad components; code/resources/UI contain no ad IDs, ad slots, sponsored entries, rewarded gates or ad-consent settings; ad-related checklist rows are honestly marked `NOT APPLICABLE`; privacy/store text states no ads/advertising ID.

```text
PHASE 12C — Ad-free verification audit (no ad integration, ever).

Read AI_STUDIO_BUILD_GUIDE.md §0.4.1, FUNCTIONAL_SPEC.md F0 and the ad-conditional clauses F9.3, F14.3, F18.3 ONLY to verify they are excluded, MASTER_SPEC.md §17, §21, and TESTING_CHECKLIST.md T-0906, T-1407, T-1808–T-1810. Keep all Context Header rules.

Do NOT add ad SDKs, ad accounts, ad unit IDs, consent SDKs (UMP/CMP), ad layouts, test ads or placeholder ad containers. This phase only audits, removes remnants and verifies.

Tasks:
1. Dependency audit: search every Gradle file/version catalog for Google Mobile Ads/AdMob/AdSense, mediation, UMP, ad attribution/measurement SDKs or any ad network. Remove anything found and explain why. Verify no com.google.android.gms.ads* or com.google.android.ump code is compiled.
2. Manifest/permission audit: verify no AD_ID, ACCESS_ADSERVICES_AD_ID, ACCESS_ADSERVICES_ATTRIBUTION, ACCESS_ADSERVICES_CONFIG or ad-related receivers/providers/services. Keep only permissions needed by real BipSave features.
3. Code/resource/UI audit: search for ad unit IDs (e.g., ca-app-pub-), ADMOB, AdView, rewarded, interstitial, sponsored, banner, "watch ad", "Ad privacy settings", ad consent, ad feature flags, ad placeholder containers, or third-party ad domains. Remove anything ad-like. Verify download confirmation and Status Saver save never check/require an ad, and no screen is gated on an ad. No 'Ad privacy settings' entry should exist because BipSave has no ads/tracking; keep only genuine data/privacy information.
4. Privacy/store accuracy: confirm in-app privacy copy and draft Play Data Safety/ads declarations say BipSave has no ads and no advertising ID/ad SDK. No ad account or revenue integration exists. Keep other URLs/entries hidden if `[DOMAIN]`/backend is not configured.
5. Tests/checklist: DO NOT run ad scenarios as product tests. Record T-0906, T-1407, T-1808–T-1810 as NOT APPLICABLE with reason "BipSave permanently ad-free (product decision, Phase 12C audit)". If practical, add a lightweight CI/unit check that fails if known ad SDK dependencies, ad permissions or ca-app-pub-style IDs appear.
6. Version/build: if the audit passes with no code changes, do not bump the version. If code changes are required, bump PATCH + versionCode per guide §0.5, update CHANGELOG.md, build, copy BipSave-v<versionName>-debug.apk to project root, verify package/version/SHA-256 (or report the exact workspace limitation).

After finishing, report: dependency/manifest/ID/UI audit results, any removals, exact checklist rows to mark NOT APPLICABLE, version/root-APK status, and confirmation that BipSave remains completely ad-free. Then stop.
```

---

## 5. Verification with `TESTING_CHECKLIST.md` During the Build

### 5.1 Status discipline

- All 335 tests start as `NOT TESTED`. A browser preview or code reading is **not** a `PASS`.
- Allowed status values only: `NOT TESTED`, `PASS`, `FAIL`, `BLOCKED`, `NOT APPLICABLE`.
- `PASS` requires the exact device/build/OS, steps performed, expected-vs-actual result, and evidence reference (screen recording/screenshots, logcat, `dumpsys`, network capture, at-rest inspection).
- `NOT APPLICABLE` requires a reason (e.g., feature intentionally omitted for policy reasons, or API capability absent on that OS version). `BLOCKED` requires the blocker and owner.
- When a phase gate is reached, execute the phase's test subset on real devices, log defects, fix/retest, then update the row statuses and summary counts in `TESTING_CHECKLIST.md` §25.1. Any item not executed stays `NOT TESTED` even if the phase is otherwise signed off.
- BipSave ad-free decision: record `T-0906`, `T-1407`, `T-1808`–`T-1810` as `NOT APPLICABLE` with reason "BipSave is permanently ad-free (no ad SDK/UI); Phase 12C audit" — do not test ad flows that do not exist.

### 5.2 Minimum device/environment set per milestone

| Environment | When required | What to verify |
|---|---|---|
| Browser Android emulator (AI Studio) | Every phase | Layout, navigation, mock flows, basic Compose/unit tests; no Play Services/PiP stability/direct tests |
| API 29 ARM64 phone (or emulator image for non-hardware items) | Phase 1–7 | Scoped storage transition, legacy flags, PiP, runtime permissions, download core |
| API 33 ARM64 phone | Phase 3–7+ | `POST_NOTIFICATIONS`, granular media permission, FGS notifications, downloads |
| API 35/36 ARM64 phone | Phase 1–7+ | Edge-to-edge/insets, predictive back, FGS timeouts/restrictions, targetSdk 36 behaviours |
| API 26 device (minSdk floor, optional but recommended) | Compatibility checks | Minimum-API fallbacks (notifications, PiP availability, SAF/storage) |
| OEM device (optional) | Later QA | Huawei/Honor/Xiaomi/Samsung/Oppo/Vivo battery/FGS/install quirks |
| Rooted debug build / `adb run-as` | Vault/security tests | At-rest plaintext search (only on your own debug/test account data) |
| Network test lab | Phases 4–5+ | Range/206, 200-instead-of-206, 416, redirects, no Content-Length, slow/dropped connections, HTTP 4xx/5xx, Wi-Fi/cellular switching, captive portal |

**Test-server checklist (build before Phase 5):** a local HTTPS (or debug-only HTTP) server with directories exposing: a small file, a 1 GB synthetic file that supports Range, a file served without Range, a file without `Content-Length`, redirects, 403/404/500 paths, a throttled endpoint, and a URL that changes content (ETag change) to test safe restart. Use only your own test media and owned HLS/sample streams. For FCM/self-upgrade tests create separate test projects/test signing keys—never point tests at third-party production endpoints or include production secrets.

### 5.3 Evidence capture quick reference

| Evidence | Command/tool | Used for |
|---|---|---|
| Screen recording/screenshots | `adb shell screenrecord`, device capture | UI flow, visual state, empty/error states |
| Logcat (filtered by your package) | `adb logcat` | crashes, permission denials, FGS, network errors; never log secrets |
| Notification dump | `adb shell dumpsys notification --noredact` | channels, grouped progress/completed, actions (test builds only) |
| Service/Job dump | `adb shell dumpsys activity services`, `dumpsys jobscheduler` | FGS lifecycle, WorkManager, idle cleanup |
| Permission/AppOps | `adb shell dumpsys package com.bipsave.app` / `appops` | granted/revoked permissions and runtime behaviour |
| Network capture | Test-server logs/proxy with your own test certs | Range/resume, redirects, retries, config/push requests (no ad traffic should exist) |
| Root APK verification | `apkanalyzer`/`aapt2` + `sha256sum` (or Gradle build report) | `applicationId = com.bipsave.app`, versionName/versionCode, root APK path, hash |
| At-rest inspection | `adb run-as com.bipsave.app` on debug build | Vault encryption, no plaintext cache, prefs/database contents |

---

## 6. Export, Signing, Publishing and Hand-off

### 6.1 Milestone export routine

1. After each phase gate, build/preview once more, confirm the root APK (`BipSave-v<versionName>-debug.apk`) and its package/version/SHA-256, and download the project **ZIP** from AI Studio.
2. Name it `BipSave-phase-N-v<versionName>-YYYYMMDD.zip`; keep the ZIP + root APK + a short note of passed tests, open defects and APK hash.
3. Before starting the next phase, if the chat is long or context has drifted, start a fresh chat/project from the latest ZIP (or attach the ZIP + context header) and continue.
4. Keep the generated project in a Git repository if available (either import from Git or initialise Git locally after export); commit each phase separately with `CHANGELOG.md`. Never commit keystores/passwords/secrets; treat root APKs as build artifacts unless you intentionally choose a release-assets branch.

### 6.2 Signing and release channels

| Channel | Signing | What to do | Constraints |
|---|---|---|---|
| AI Studio preview/install on device | AI Studio-managed (debug/testing) | Use for quick device checks | Not a store release; managed keystore may differ from production |
| Play Console internal testing via AI Studio | AI Studio-managed signing for uploaded build | Requires Play Developer account ($25 one-time, per official docs) and completed profile | Internal testing track only from AI Studio; limited testers |
| Play Console production (recommended for store distribution) | You/Play App Signing with your own release keystore | Export ZIP/AAB via Android Studio, or upload through Play Console; complete store listing, Data Safety (no advertising ID), content rating, privacy policy, ads declaration = **No** (BipSave is permanently ad-free), app access/test instructions | Production releases are managed in Play Console; you are responsible for compliance/policy declarations |
| Direct APK distribution (outside Play) | Your own release keystore, never the original APK key | Build a signed release APK (`BipSave-v<versionName>-release.apk`) in Android Studio/Gradle Actions, copy to project root, host on HTTPS, provide update/signing key protection | No Play review, but legal/security/update burden is yours; some features/policies still apply and app stores may reject. Do not run this as a parallel updater with a Play build of the same package |

**Signing key rules:** generate your own keystore with modern algorithms (RSA ≥ 2048 or EC P-256; SHA-256); store keystore + passwords offline/secure; never commit them; never reuse any key/certificate from the analysed APK. Losing a release key can prevent updates (unless Play App Signing recovery applies). Keep debug and release keys separate.

### 6.3 Phase 13 — Release Engineering and Store Readiness

**Gate:** Ad-free audit (Phase 12C) passed; signed release build installs on real devices; release smoke passes on API 29/33/35-36; no debug/test-only features/endpoints/IDs remain; store listing + privacy policy + Data Safety (no advertising ID) + content declarations are ready (ads declaration = No); version bumped and root `BipSave-v<versionName>-debug.apk` (plus signed `-release.apk` if direct distribution) verified or limitation documented; residual `NOT TESTED`/deferred items are documented.

```text
PHASE 13 — Release engineering and store readiness.

Read MASTER_SPEC.md §21, FUNCTIONAL_SPEC.md F20.7, TESTING_CHECKLIST.md §26, and the Phase 7 hardening report. Keep all Context Header rules.

Tasks:
1. Make a release build variant (if supported): minify/shrink rules if enabled, no debug logging, no test endpoints/test ads/ad placeholders (BipSave is permanently ad-free), no debug-only "coming soon" cards or fake data toggles, no StrictMode/WebView debugging. Verify R8/ProGuard does not strip Room/Compose/serialization classes (test the release APK, not only debug).
2. Remove/disable every unimplemented placeholder card/button from release UI; hide settings for absent features; ensure no dead links or "Phase N" text in user-facing release strings.
3. Manifest/security final check: exported components, permission list vs store declarations, allowBackup=false/data-extraction rules, HTTPS-only network config, FileProvider scopes, no secrets or third-party brand assets, no AD_ID/ACCESS_ADSERVICES_* or ad SDK/dependencies/placeholders. Confirm applicationId `com.bipsave.app`, versionName/versionCode per §0.5, and identity distinct from any third-party app.
4. Store/user-facing materials checklist: privacy policy URL (reachable), support/terms URLs, Data Safety answers matching actual data collected/shared (for local-only MVP state accurately; add push/account/feedback only when present), content rating questionnaire, **ads declaration = No** (no ads, no advertising ID; BipSave is permanently ad-free), app access instructions, screenshots and descriptions in your own words, own icon/feature graphic. Verify targetSdk requirement and all permission declarations (e.g., foreground service types, notifications, photo/media access) match actual use.
5. Versioning and update path: bump to versionName 1.7.0 or next minor + next versionCode per §0.5, update CHANGELOG.md; for Play builds ensure the update mechanism is Play-compliant (no REQUEST_INSTALL_PACKAGES/self-hosted APK updater); if you chose direct distribution in Phase 12B, verify update manifest/signature flow and produce the signed root release APK (`BipSave-v<versionName>-release.apk`) from your own keystore.
6. Final verification: run the release candidate through the relevant T- groups on the real-device matrix; record pass/fail/blocked with evidence in TESTING_CHECKLIST.md, including ad rows T-0906/T-1407/T-1808–T-1810 as NOT APPLICABLE. Produce a "Residual limitations & deferred features" list (e.g., conversion not present, YouTube download intentionally not supported, P2 skipped) to accompany release notes.
7. Build root artifacts: `BipSave-v<versionName>-debug.apk`; also `BipSave-v<versionName>-release.apk` only if you have a real release signing config for direct distribution. Verify package/version and report SHA-256 (or state exact workspace limitation).
8. Export the final ZIP (`BipSave-phase-13-v<versionName>-YYYYMMDD.zip`) and list the exact steps the user must do outside AI Studio (Play Console declarations, signing, upload, legal review).

Do not attempt to publish to production from this prompt; only prepare and report readiness. After finishing, output: versionName/versionCode, root APK path + SHA-256 (or workspace limitation), ad-free audit confirmation, build status, release checklist results, residual risks, and files changed.
```

### 6.4 In-app content vs store policy (read before any public release)

- **Downloader features:** this playbook intentionally limits the MVP to authorised/owned media and test streams. If you later add third-party platform downloading or DRM/login/paywall/cookie bypass, do not use this playbook's approval assumptions: those features can violate platform terms, copyright law and Google Play/AdSense/AI Studio policies, and can get the app/account removed. Obtain legal advice and permission first. The only sanctioned exception is the Track B personal, sideload-only yt-dlp module in Appendix P: it is never uploaded to Play/any store, its GPL-3.0 obligations apply, and DRM/login/paywall/cookie/anti-bot bypass is never allowed even there.
- **Sensitive permissions:** avoid `MANAGE_EXTERNAL_STORAGE`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW` (unless a core user-facing feature requires it and Play declaration is approved), `REQUEST_INSTALL_PACKAGES` (Play builds should not self-update) and background location/microphone/camera (not in scope). Play Console requires accurate declarations; omissions/misuse can cause rejection or removal.
- **Data safety:** if you add account, push, analytics, feedback or backend, declare data types collected/shared and security practices truthfully. BipSave has no ads and no advertising SDK/ID, so state that accurately in Data Safety and ads declarations; do not collect data the product does not need. If Phase 11 persistent sign-in is built, declare account info/tokens handling truthfully and never log tokens.
- **YouTube / third-party platform downloads:** BipSave does not include YouTube downloading or extraction from YouTube/other platforms. This is **not merely an AI Studio limitation**: bypassing platform restrictions or downloading copyrighted content without permission can breach terms of service and copyright law, and AI Studio/Play policies may prohibit such features. The legal, supported options are official playback/embed or opening links in the official app, licensed/owned content, and downloading direct files you are authorised to download. Do not promise users YouTube download or add extraction/anti-bot bypass code. (An optional, separate personal-only sideload branch using yt-dlp is defined in Appendix P; it is never part of the Play/store build and does not relax these rules.)
- **Store listing imitation:** do not use Snaptube's name, icons, screenshots, reviews or look-alike branding; describe your app in your own words and clearly state it is an independent app.

### 6.5 Build actions and APK artifacts at the project root (GitHub Actions fallback)

BipSave's root APK routine uses two layers:

1. **AI Studio agent actions (primary):** Context Header rule 11 tells the build agent to bump `versionName`/`versionCode`, update `CHANGELOG.md`, run the Gradle build/copy task, and verify the APK at the project root. If AI Studio's environment gives you the file/preview, install it on a real device. If it cannot run/copy to root, it must state that limitation and give the standard output path (`app/build/outputs/apk/debug/...`).
2. **GitHub Actions / local Gradle (reproducible fallback):** after exporting the ZIP to a Git repository, let CI run the same root copy task. The APK appears at the repository root inside the runner, then is uploaded as a durable workflow artifact. Do not rely on a runner's root file persisting after the job ends; download the uploaded artifact. The workflow does not need secrets for debug builds. Release signing uses repository secrets set in GitHub (never committed); direct-distribution releases need your own keystore, while Play builds upload an AAB signed for Play/App Signing.

Illustrative `.github/workflows/android-build.yml` (the agent must adapt Java/Gradle versions to the generated project; verify before trusting):

```yaml
name: BipSave Android build

on:
  workflow_dispatch:
  push:
    branches: [ main ]

jobs:
  debug-apk:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: gradle/actions/setup-gradle@v4
      - name: Build debug and copy APK to project root
        run: |
          chmod +x ./gradlew
          ./gradlew assembleDebug copyDebugApkToRoot --stacktrace
      - name: Verify root APK and hash
        run: |
          ls -lh BipSave-v*-debug.apk
          sha256sum BipSave-v*-debug.apk | tee apk.sha256
      - name: Upload root APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: bip-save-debug-apk
          path: |
            BipSave-v*-debug.apk
            apk.sha256
```

**Rules:** the root APK in the repository/CI workspace is a **build artifact**, not source; never commit a keystore, signing password or secret into the repo/workflow. Name artifacts exactly `BipSave-v<versionName>-debug.apk` (or `-release.apk` only when signed with your own release config), and verify `applicationId = com.bipsave.app`, versionName, versionCode and SHA-256 after every build. A push to GitHub should trigger this workflow only after the phase's code is ready; do not let CI or the agent silently bump versions — bump once per phase gate and record it in `CHANGELOG.md`.

---

## 7. Free vs Paid Reality Check (practical guardrails)

| Item | Can you start for free / near-zero? | Likely cost / limit to plan for |
|---|---|---|
| Google AI Studio model/project usage | Free quotas/plan limits may exist; check your account's current pricing/limits | Heavy usage, higher limits or paid model tiers may cost; limits change over time |
| Android Studio + local build/debug | Free | Requires a computer; learning time; logcat/real device debugging |
| Local-only MVP (Phases 0–7 with local test server) | Yes — code, build, sideload and test with your own device/test server at minimal cost | Your time; test devices; possible AI Studio/model quota; storage for ZIPs/APKs |
| Phase-by-phase version bumps + root APK builds | No per-version Android fee; debug builds can run locally/CI for free within allowances | Every build consumes AI Studio/model quota and build time; GitHub Actions minutes have free limits that vary by plan/repo visibility; Play requires a new versionCode per upload |
| Firebase Auth/Firestore/AI Logic + standard GCP project | Has free usage tiers, but Android+Firebase requires a standard Google Cloud/Firebase project with billing terms; verify current quotas | Overages; account setup; Cloud project cannot be assumed free/unlimited |
| FCM push | Sending from Firebase console has no direct per-message fee in typical use | Needs backend/service account for automated sends; compute/hosting costs |
| Backend API/config/update host | Small mock/local server free | Domain, HTTPS hosting, DB, maintenance; anti-abuse/rate limits |
| Google Play Developer account | Not free upfront | US$25 one-time registration fee per current docs + developer profile; production releases require Play Console work |
| Direct APK distribution | No Play fee | Signing key custody, hosting/update infrastructure, user trust and security; no Play payments/billing/in-app updates unless you build them and comply with policies |
| Ads / consent | **Not used — BipSave is permanently ad-free** | No ad account, UMP/consent setup or ad SDK cost; also **no ad revenue** to offset costs |
| Persistent sign-in | Local profile: no cost | Online account (Phase 11, approved API only) may need OAuth/API approval and backend hosting; tokens stored encrypted, no password storage |
| Official media/API access | Depends on platform policies | May require app review, quotas, licences or paid API tiers; some APIs (e.g., YouTube download) are not available/compliant |

**Recommendation:** complete Phases 0–7 with mock/local data and a local test server before committing money or accounts. Ads are permanently out; decide only on optional backend/Firebase/Play after the MVP works on real devices. Version bumps themselves are free at the Android level; the real consumption is AI Studio/model quota, CI minutes, build time and storage for each versioned APK/ZIP.

---

## 8. Prompt Library for Common Situations

**Track note:** §8.1–§8.5 are shared by both tracks, but in Track B (personal, Appendix P) any clause saying "no YouTube/third-party extraction" means "no extraction outside the Appendix P yt-dlp module". Track B always uses the P.7.0a Context Header. Never paste Appendix P prompts into a Track A project.

### 8.1 Bug-fix prompt

```text
Bug fix in BipSave (Phase [N]).
Observed: [exact symptom].
Steps to reproduce (on device/API [version]): 1) ... 2) ... 3) ...
Expected: [spec/test ID, e.g., T-1008].
Scope: Fix only this defect. First identify root cause; then make the smallest coherent change. Do not add features, ads or unrelated refactors. After fixing, list changed files, why the fix works, and which earlier T- tests might be affected. If the issue cannot be reproduced in the browser emulator and needs a real device, say so. If a new build is produced, bump PATCH + versionCode per guide §0.5, update CHANGELOG.md, rebuild/copy BipSave-v<versionName>-debug.apk to project root, and report its SHA-256 (or workspace limitation).
```

### 8.2 Test-failure prompt (use after real-device testing)

```text
A real-device test failed.
Test ID: [e.g., T-1012]   Build/phase: [N]   Device/API: [model, API level]
Steps executed: ...
Expected: ...
Actual: ... (include logcat excerpt/screenshot reference; no secrets)
Analysis so far: ...
Tasks:
1. Trace the failing path against FUNCTIONAL_SPEC.md [section] and MASTER_SPEC.md [section].
2. Propose the root cause and minimal fix; list files changed.
3. Add/adjust a unit or instrumentation test that would catch this regression.
4. List regression checks (T- IDs) to rerun.
Do not mark the test PASS; the user will re-run it on the device and update TESTING_CHECKLIST.md. Do not add ads or YouTube/third-party extraction as a fix.
```

### 8.3 Scope-reset / drift prompt

```text
Stop and re-align. The current work went beyond Phase [N] scope.
1. List every out-of-scope file, screen, permission or dependency added since the Phase [N] prompt.
2. Revert/replace them with the scope defined in AI_STUDIO_BUILD_GUIDE.md Phase [N].
3. Re-confirm the Context Header rules (BipSave identity/palette, permanent ad-free policy, lawful content only, no YouTube/third-party extraction, no third-party keys/assets, no fake features, persistent sign-in rules).
4. Produce the build again, verify version/root APK, and report only Phase [N] results.
```

### 8.4 Security review prompt (run before each gate/minor release)

```text
Perform a security and privacy review of the current project as of Phase [N].
Check: manifest permissions/exports, FileProvider paths, intent/deep-link validation, PendingIntent flags, WebView settings, storage/SAF handling, secrets/keys in project, logging/PII, network cleartext config, backup rules, crypto (if Vault exists), data collection/trackers. Map findings to MASTER_SPEC.md §17.2 and relevant T-20xx tests. Provide a findings table: severity, file/location, risk, concrete fix. Fix Critical/High findings within phase scope; do not invent features to compensate. State clearly which checks require a real device/rooted test build. Also confirm no ad SDK/advertising-ID permission/IDs exist, no YouTube/third-party extraction code exists, and any persistent account session restores encrypted tokens safely without logging them.
```

### 8.5 Compatibility fix prompt

```text
Harden compatibility for the current feature without lowering targetSdk.
Affected flows: [e.g., downloads notifications / SAF path / PiP / notification permission].
Check API branches for minSdk 26 through targetSdk 36:
- runtime permissions (POST_NOTIFICATIONS API 33+, granular media API 33+, legacy storage <= 28);
- scoped storage/SAF/MediaStore (29/30+);
- foreground service type/permissions/start restrictions/timeouts (29/34+);
- edge-to-edge/insets/predictive back (35/36);
- PiP availability (26+) and unsupported fallback.
List each change and how it degrades gracefully when permission/API is unavailable. Add tests where possible and list real-device T- items to rerun.
```

### 8.6 Context header + next-phase prompt checklist

- Identity is locked: BipSave, `com.bipsave.app`, minSdk 26 / target 36, Primary `#0F3D3A`, Secondary `#F4B13B`, Accent `#E0745E`, Background `#F2E6D6`, Premium/Natural/Modern, English + Bengali (`bn`), permanently ad-free, persistent local sign-in. Only supply `[DOMAIN]` when you own one; `[TAGLINE]` is optional.
- Attach the four files if the UI allows; otherwise paste only the phase's scope plus the Context Header.
- At the start of the prompt, explicitly say "Do not start the next phase" / "Stop after this phase." Confirm it actually stops and reports gate status, versionName/versionCode, and root APK path/SHA-256 (or workspace limitation).
- Confirm no ad SDK/dependency/permissions/IDs/placeholders were added before accepting any phase.
- Never ask AI Studio to "copy Snaptube", "implement 150 screens" or "finish everything by tonight", and never ask it to add YouTube extraction in the main/Play build. Appendix P is a separate personal-only branch with its own prompt; AI Studio may still refuse it — never try to trick the tool or bypass its policy.

### 8.7 Version-bump + root APK build prompt (use before a phase build or release)

```text
Prepare a versioned BipSave build without adding features.
- Current version in Gradle: versionName [X.Y.Z], versionCode [N].
- Target per AI_STUDIO_BUILD_GUIDE.md §0.5 for Phase [N]/[feature or fix]: versionName [A.B.C], versionCode [N+1].
- Update app/build.gradle.kts (or version catalog), CHANGELOG.md (date, version, phase, summary, tests), and any About/version references that use BuildConfig.
- Confirm no ad SDK/dependency/advertising-ID permission/ad placeholder exists (BipSave is permanently ad-free); app id is com.bipsave.app; palette/policy unchanged.
- Run the Gradle build and the root APK copy task. Produce BipSave-v[versionName]-debug.apk at the project root (or -release.apk only if a real release signing config is provided).
- Verify applicationId, versionName, versionCode and SHA-256; report the root APK path, size and hash. If AI Studio cannot create the root APK in this workspace, state the limitation and give the exact standard Gradle output path; do not claim a root artifact exists when it does not.
Do not start the next feature phase.
```

---

## 9. Top Build Mistakes to Avoid

1. **One-shot mega prompt:** asking for the entire Snaptube-equivalent in one request. Always use phases.
2. **Copying the original assets/data:** using the analysed APK's logo/strings/`full_sites.json`/endpoints/keys in prompts. Use placeholders and your own content.
3. **Confusing analysis with a usable content licence:** the specs describe observed behaviour, not rights to third-party services or content.
4. **Enabling risky features early:** Vault/cleaner before core download/file/player flows are stable; trying to add ads violates BipSave's locked ad-free policy (no ad SDK, ad IDs, UMP or placeholders).
5. **Asking AI Studio to go beyond its platform:** NDK/FFmpeg heavy conversion, server runtime, multi-module builds, automated Play production publishing.
6. **Trusting the browser emulator:** PiP, FGS, notifications, FCM, SAF/storage, audio focus and Vault at-rest security must be checked on real hardware.
7. **Ignoring Play policy:** broad storage, package visibility, overlay, self-update APK install and downloader features cause rejection/removal risk; keep them out or obtain approval/legal review.
8. **Leaving test artifacts in release:** ad SDK/ad unit IDs/ad placeholder containers (never allowed), debug endpoints, "Coming soon" cards, fake repos, StrictMode, WebView debugging, verbose logs. Phase 7/12C/13 must clean them.
9. **Mixing YouTube downloading into the main/Play build:** the main BipSave line intentionally has no YouTube/third-party platform extraction and no anti-bot/DRM bypass; that is a legal/platform-policy boundary, not a missing feature. If you personally accept the ToS/licence trade-offs, use **Appendix P** only on the separate sideload-only `personal` branch — never merge it into `main`, never ship it to Play, and never use it for DRM/login/cookie bypass.
10. **Forgetting the version/artifact gate:** not bumping `versionName`/`versionCode`, not updating `CHANGELOG.md`, or claiming a root APK exists when AI Studio could not create one. Follow §0.5 and report the real path/hash or limitation.

---

## 10. Traceability (Spec → Phase → Tests)

| Functional group (`FUNCTIONAL_SPEC.md`) | Build phase(s) | Checklist groups (`TESTING_CHECKLIST.md`) |
|---|---|---|
| F0 Global rules | 0, 1, 7, 13 | T-01xx, T-19xx, T-20xx |
| F1 Launch, onboarding & permissions | 1 (storage/notifications as features arrive in 3–6) | T-01xx |
| F2 App shell & navigation | 0, 1, 7 | T-02xx |
| F3 Download tab / home discovery | 1, 7 | T-03xx |
| F4 Search | 1, 7 (real backend optional 12A) | T-03xx |
| F5 Browser & WebView | 2, 7 | T-04xx |
| F6 Video sites / speed dial / bookmarks / history | 2, 7 | T-05xx |
| F7 Video playback | 3, 7 | T-07xx |
| F8 Playback modes (PiP, background audio, media controls) | 3, 6, 7 (overlay deferred/post-review) | T-08xx |
| F9 Format selection & confirmation | 4, 7, 12C (ad-free audit; T-0906 NOT APPLICABLE) | T-09xx |
| F10 Download engine | 5, 7 (HLS/conversion only if verified) | T-10xx, T-11xx |
| F11 Notifications, push, clipboard, toolbar/jobs | 5, 6 (downloads toggles), 12A (push) | T-12xx, T-16xx |
| F12 File tab & local media | 5 (minimal), 6, 7 | T-06xx |
| F13 Vault | 8 (P1) | T-13xx |
| F14 WhatsApp Status Saver | 10 (P1, platform-honest; T-1407 NOT APPLICABLE) | T-14xx |
| F15 Cleaner / App Manager / Photo Clean | 9 (P1, feasible subset) | T-15xx |
| F16 Tools & Settings | 6, 7, 12A/12B (added settings only when features exist) | T-16xx |
| F17 Official account & library | 11 (P2, approved API only; persistent session required) | T-17xx |
| F18 Online config, self-upgrade, privacy/feedback, ad-free audit | 12A, 12B, 12C | T-18xx (T-1808–T-1810 NOT APPLICABLE) |
| F19 Deep links, shares, exported entry points, credits | 12A (security hardening in 7/13); credits out of scope unless a lawful own backend feature is designed | T-19xx, T-20xx |
| F20 Cross-cutting acceptance | 7 (MVP), then after every phase; 13 final | T-20xx, T-21xx, T-22xx |

### 10.1 Phase sign-off template (copy into your build log)

| Field | Entry |
|---|---|
| Phase / date | Phase [N] — [YYYY-MM-DD] |
| Version | versionName `[X.Y.Z]` / versionCode `[N]` (matches `CHANGELOG.md`) |
| Project build/ZIP | `BipSave-phase-[N]-v[X.Y.Z]-[YYYYMMDD].zip` |
| Root APK | `BipSave-v[X.Y.Z]-debug.apk` — size, SHA-256, verified applicationId/versionName/versionCode (or workspace limitation + standard Gradle path) |
| Prompt/context version | `AI_STUDIO_BUILD_GUIDE.md` phase prompt as written (note any edits) |
| Tests executed | T- IDs + environment (device/API) |
| Passed / failed / blocked / not tested | Counts with evidence links |
| Ad-free check | No ad SDK/dependency/permissions/IDs/placeholders; T-0906/T-1407/T-1808–T-1810 = NOT APPLICABLE where in scope |
| Deferred/out-of-scope decisions | e.g., floating overlay deferred, credit feature omitted, HLS conversion deferred, YouTube download intentionally excluded |
| Open defects | Defect IDs + severity + owner |
| Next phase allowed? | Yes/No + conditions |

---

## Appendix P. Personal-Use YouTube Downloader Addendum (yt-dlp, Sideload Only)

**Status:** this appendix defines **Track B** (§0.0): a separate, **sideload-only personal build** that adds YouTube downloading (yt-dlp) to BipSave for personal, lawful use. The rest of this guide (Track A) stays Play-ready and contains **no** YouTube extraction, yt-dlp or GPL dependency. **Never merge Track B into Track A, never upload a Track B build to Google Play or any store, and never copy any part of Snaptube.** In AI Studio, Track B is simply its own separate project (if you later host it on GitHub, keep it on a `personal` branch). If you only need downloads on your phone today, installing the standalone **Seal**, **YTDLnis** or **NewPipe** app is simpler and needs no build; this appendix is for putting the feature inside your own personal BipSave build.

**Track B scope and order (use together with §0.0):** Phases 0–5 from §4 → **Personal downloader phase (§P.7.1, version 0.7.0)** → Phase 6 (0.8.0) → Phase 7 (1.0.0) → optional Phases 8–10 (1.1.0–1.3.0) → Phase 12C ad-free audit. **Skip Phases 11, 12A, 12B and 13** (online account, backend remote config/push/self-upgrade, store readiness) unless you explicitly want them — they need accounts, domains and Play Console and are not required for a personal sideload build. Paste the **P.7.0a** Context Header before every Track B phase prompt (instead of §2.4), and use **P.7.0b** as the first message of a fresh session.

### P.1 Engine choice — yt-dlp wins for reliability and updates

**Chosen engine: yt-dlp**, embedded with `youtubedl-android` + FFmpeg (the approach Seal uses).

| Option | Decision | Reason |
|---|---|---|
| **yt-dlp via youtubedl-android + FFmpeg** | **Use this** | Most actively maintained open-source extractor (latest checked 2026-12-12), widest site/format support, handles separate video+audio merging and audio extraction/MP3 via FFmpeg. YouTube fixes arrive fastest; in-app engine update is supported |
| NewPipeExtractor | Fallback only if minimal APK size is critical | Lighter library (GPL-3.0-or-later, v0.27.2), but you must implement the downloader and muxer yourself, and it tracks YouTube changes separately. More work, less reliable for audio/merge |
| Standalone Seal / YTDLnis / NewPipe | Best zero-code option | No integration or GPL obligation for your own app. Use if BipSave integration is not essential |
| cobalt / Grayjay / Tubular | Not chosen | cobalt's main instance has YouTube disabled (YouTube blocking, 2026); Grayjay is source-available, not open source (Source First License); Tubular is discontinued (2026) |

**Honest limits and rules (apply to every part of this appendix):**
- **No tool gives "zero problems forever".** YouTube changes (SABR, PO tokens, bot checks) can break any downloader; that is why §P.5 defines regular updates and a quick recovery routine.
- **Public, permitted content only.** No DRM, paid, private, members-only, age/login-gated or geo-restricted content; **no cookie import, login scraping, PO-token bypass, proxy tricks or anti-bot bypass**. If YouTube asks for sign-in/bot verification, show an honest error, update the engine (§P.5) and stop.
- **YouTube Terms of Service and copyright still apply.** YouTube's ToS prohibit downloading unless YouTube itself offers a download link for that content. "Personal use" is not a universal legal defence; download only content you own, that is licensed for reuse, or where your local law clearly permits it. Never share, sell, re-upload or publicly redistribute downloaded files. This is not legal advice; get local legal advice if unsure.
- **Permanent ad-free rule is unchanged.** No ads, ad SDKs, ad IDs, sponsored rows or ad gates in the personal build either. Persistent local sign-in is unchanged; Vault lock remains independent; no new login wall.
- **No secrets in the APK/repo.** No keystore, GitHub token, API key or personal cookie in code, resources, Gradle or CI.

**Licences (read before distributing anything):**
- **yt-dlp:** Unlicense (permissive); its official release binaries may contain components under other licences — ship the notices from the artifact.
- **`io.github.junkfood02.youtubedl-android` (library, ffmpeg) and Seal:** GPL-3.0; bundled Python/FFmpeg/QuickJS components keep their upstream licences.
- Embedding a GPL-3.0 library makes the **combined personal build** a GPL-3.0-or-later work. **If you give the APK to anyone else (even free),** you must provide the complete corresponding source of that exact build under GPL-3.0-or-later, the licence texts/notices and build scripts without extra restrictions. Private use without distribution does not require offering source to others, but keep your source in a recoverable form. **Play distribution is not allowed** for this build.
- Do not use "NewPipe", "Seal" or "yt-dlp" logos/names as your app name or icon. Factual attribution under "Open-source licences" is fine. Keep the BipSave name, package, palette and Premium/Natural/Modern design.

### P.2 Branch, build isolation and version rules

- `main` (Track A) = the clean Play-ready BipSave from the main guide. `personal` (Track B) = a separate personal project/branch that alone may add yt-dlp/GPL dependencies. In AI Studio, Track B is its own fresh project; when the project is in Git, keep Track B on its own `personal` branch. **Never merge `personal` into `main`**; keep the Track A Phase 12C ad-free audit and dependency checks passing.
- **Package ID:** keep locked `com.bipsave.app` in the personal build when it is the only BipSave installed on your phone. If you must install it side by side with a Play-signed BipSave, set `applicationIdSuffix = ".personal"` on the `personal` branch only (result: `com.bipsave.app.personal`); never change the main/Play package. Signing keys differ, so one cannot update the other.
- **Versioning:** follow §0.5 independently on the `personal` branch. Start from the latest main version; bump **PATCH** (`1.3.0 → 1.3.1 → 1.3.2 …`) for engine/dependency/security updates; bump **MINOR** only for a new personal feature. On a new Track B build the Appendix P module is inserted after Phase 5 as **0.7.0** (MINOR), then Phase 6 is **0.8.0** and Phase 7 is **1.0.0**. Increase `versionCode` by **exactly 1** for every built/installed APK; never reuse a code. Do not bump or build just to create noise when nothing changed. Record a "Personal build (Track B)" entry in `CHANGELOG.md` with: version, versionCode, date, yt-dlp engine version, youtubedl-android version, ABI, test results and SHA-256.
- **Root APK name:** before the engine is added (no native libraries) use the universal `BipSave-v<versionName>-personal-debug.apk` — e.g., Phases 0–5 — so the AI Studio browser emulator can still run it; once the arm64-v8a ABI filter/split for youtubedl-android exists, use `BipSave-v<versionName>-personal-arm64-debug.apk` (e.g., `BipSave-v0.7.0-personal-arm64-debug.apk`, later `BipSave-v1.3.1-personal-arm64-debug.apk`). Produce it with the same root-copy approach as §0.5 (adapt the Gradle Copy task to the personal output and ABI). Only use `-personal-release.apk` with your own real release keystore, never committed; a debug-signed APK is acceptable for private sideload, but keep the same signing key across updates or Android will refuse to update it (back up the keystore).
- **About screen label:** "Personal build — YouTube downloads for personal, lawful use. Not for store distribution. GPL-3.0 source available on request [or repo link]."
- **Some AI Studio sessions may refuse to write YouTube extraction code.** That is expected; do not try to trick the tool or bypass its policy. Use GitHub Actions/local Gradle (§6.5 and §P.5) with an AI coding agent that follows this appendix, or integrate the open-source library yourself. Never claim a build/APK exists unless you actually produced it.

### P.3 Gradle and manifest setup (Track B / personal build only)

Pin versions in `gradle/libs.versions.toml` (check Maven Central for a newer stable before first use; `0.18.1` was the latest documented on 2026-12-25):

```toml
[versions]
youtubedlAndroid = "0.18.1" # io.github.junkfood02.youtubedl-android

[libraries]
youtubedl-android-library = { module = "io.github.junkfood02.youtubedl-android:library", version.ref = "youtubedlAndroid" }
youtubedl-android-ffmpeg = { module = "io.github.junkfood02.youtubedl-android:ffmpeg", version.ref = "youtubedlAndroid" }
```

```kotlin
// app/build.gradle.kts (Track B / personal build only)
dependencies {
    implementation(libs.youtubedl.android.library)
    implementation(libs.youtubedl.android.ffmpeg)
    // Do NOT add aria2c unless a measured need exists; skipping it keeps the APK smaller.
}

android {
    defaultConfig {
        // Target the phone you actually use; add splits only if you need more than one ABI.
        ndk { abiFilters += listOf("arm64-v8a") }
    }
}
```

- Add `mavenCentral()` to `dependencyResolutionManagement`/repositories (standard).
- Set `android:extractNativeLibs="true"` in `<application>` per the library README; if the manifest merger/AGP complains, follow the library's current README rather than forcing a broken setting.
- **Output storage:** run yt-dlp with output inside an app-private work directory, then publish the finished file to the user's chosen SAF tree or to `MediaStore.Downloads`/`Movies` on API 29+. On API 26–28 use a SAF tree or an app-specific directory + FileProvider share; do **not** request `WRITE_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE` (the library README's direct `/sdcard/Download` example is for older/simpler apps and needs broad storage; skip it).
- **Permissions:** no new permissions beyond the existing INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, FOREGROUND_SERVICE and FOREGROUND_SERVICE_DATA_SYNC. Keep `allowBackup=false`, HTTPS-only network config, and a non-exported `PersonalDownloadService` with `foregroundServiceType="dataSync"`.
- **Source isolation:** put all yt-dlp code in a dedicated package (e.g., `feature/personal/` or `download/personal/`) behind an interface/factory. In a repository where Track A and Track B share code, put it in `src/personal/` (personal-only source set/flavor) so `src/main/` never imports `com.yausername.youtubedl_android`; a pure Track B AI Studio project (separate project, single module) may keep it in that module as a clearly separated package. Add a dependency check to the Track A/main CI that fails if a Track A build includes `youtubedl-android`. The Track A/Play build must remain free of GPL/yt-dlp dependencies.

Illustrative engine initializer (verify against the exact library version you pin):

```kotlin
// Personal-only. Run off the main thread (e.g., a coroutine on Dispatchers.IO).
try {
    YoutubeDL.getInstance().init(appContext)
    FFmpeg.getInstance().init(appContext)
} catch (e: YoutubeDLException) {
    // Show an honest "Downloader engine unavailable" state with Retry; do not crash.
}
```

### P.4 Feature requirements (what the personal build must do)

1. **Entry point:** a clearly labelled card/screen "Personal downloader" in Tools (plus optional share-sheet text import and paste). Use the locked BipSave palette/design and English + Bengali strings. Do not disturb the main Download/Home tabs or other features.
2. **URL intake:** accept only `http(s)://` URLs; single-video scope in v1. Reject `file:`, `content:`, `intent:`, empty or oversized input. For playlists/channels/live, show "not supported yet" honestly (use `--no-playlist` by default). Share text is parsed for the first URL and confirmed by the user before fetching.
3. **Metadata and choices:** fetch info with a fixed request (`--dump-single-json`, `--no-playlist`, `--ignore-config`, no arbitrary options). Show title, uploader, duration, thumbnail and real available choices; never invent formats.
   - Video: default best up to 1080p, e.g. `bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080]/best`; optional 720p; "best available" only if the user chooses it, and cap at 4K only when yt-dlp actually reports it.
   - Audio: original audio (M4A/Opus) by default; MP3 via FFmpeg (`--extract-audio --audio-format mp3`) only when FFmpeg initialized.
   - Subtitles: optional when the video offers them; do not fail the download if none exist.
4. **Execution:** run `YoutubeDL.getInstance().execute(request, processId, callback)` in a non-exported foreground service with a progress/cancel notification, or a unique WorkManager job that starts that FGS. Show progress and ETA/bytes when available; cancel via `destroyProcessById(processId)`; retry once on transient network failure. On success, publish the single final file via MediaStore/SAF, verify size > 0, then delete temp files; on cancel/failure show an honest state and clean temp files (or offer "Clear temporary files"). Do not fake completion or background persistence.
5. **Fixed allowlist — no command injection:** all yt-dlp options come from app code; never take flags, format strings or output paths from the URL, title, share text, clipboard, remote config or user text. Explicitly disallow `--exec`, `--exec-before-download`, `--config-location`, `--config-locations`, `--plugin-dirs`, `--download-script`, `--external-downloader`, `--downloader`, `--paths`, `--cookies`, `--cookies-from-browser`, `--username`, `--password`, `--netrc`, `--proxy`, `--update`, `--update-to` and arbitrary `-o` templates. Use `--ignore-config` and a fixed output template inside the app-private work dir (e.g., `-o <privateDir>/source.%(ext)s`), then rename for display/MediaStore using a sanitized title. Do not load yt-dlp config files or third-party plugins.
6. **Honest errors:** map failures to clear messages: sign-in/bot check not supported; DRM/paid/private/members-only not supported; unsupported URL/site; network lost; insufficient storage; extractor outdated → "Update engine". Use bounded backoff on retry; no request loops. Keep a short in-app diagnostic log (no cookies, tokens, full query strings or personal paths). Never add cookie/login scraping or anti-bot bypass to "fix" errors.
7. **Transparency/About:** show engine version (`YoutubeDL.version(context)` / `versionName(context)`), "Check for engine update", licence notices (yt-dlp, youtubedl-android, and FFmpeg/Python/QuickJS as shipped), the personal-build label + source link, and a one-line notice "Download only content you have the right to save."
8. **Do not change:** identity, palette, ad-free policy, persistent local profile, Vault component/security, the main Play build, or any main-branch feature. No analytics, no ads, no remote config enabling new flags.

### P.5 Regular updates ("প্রতিনিয়ত আপডেট") — three layers

**Layer 1 — in-app yt-dlp engine updates (primary; no APK rebuild).**
- In Settings → Personal/Engine, show the current engine version and a **Check for engine update** button. Call `YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)` off the main thread; handle `UpdateStatus.DONE` / `ALREADY_UP_TO_DATE`; on `YoutubeDLException`, keep the old engine if present and show an honest error + Retry. Never update while a download is running.
- Optional periodic check: a WorkManager `PeriodicWorkRequest` (e.g., weekly or every 3 days) with network + charging constraints that only **checks and notifies** (or asks permission) before updating. Default OFF or "notify only"; no silent background engine swap, no retry storm.
- Use **STABLE** only; do not add custom channel URLs, NIGHTLY/MASTER, or third-party binary mirrors. **Security caveat:** the library's updater checks the GitHub release tag and downloads the `yt-dlp` asset over HTTPS; it does **not** verify a pinned checksum/signature (verified in upstream source on 2026-12-25). Treat it as convenience trusted to GitHub/TLS. For stricter assurance, disable in-app updates and update only via reviewed CI builds (Layer 2).
- After an update, run a smoke check (fetch metadata of a known public test video, then a short download) and show old → new version. If YouTube breaks, tap this button first — fixes from yt-dlp usually land quickly.

**Layer 2 — GitHub Actions builds for app/library updates and a fresh bundled fallback engine.**
- Workflow `personal-build.yml` (illustrative; adapt Gradle task names/Java version to the generated project): runs on `workflow_dispatch`, pushes to `personal`, and a weekly cron; builds the `personal` debug APK for `arm64-v8a`, copies it to the root, verifies package/version/ABI/SHA-256, and uploads it as an artifact.
- Workflow `personal-update-check.yml`: daily cron checks the latest `yt-dlp` and `youtubedl-android` versions; if the pinned `youtubedl-android` is older than Maven Central's latest, it opens/updates an `engine-update` issue (no auto-merge, no automatic version bump). You then run the §P.7.2 update prompt. If you prefer, tag a release `personal-v<versionName>` and attach the APK + `.sha256` to GitHub Releases; keep the same signing key so updates install over the old app. Never attach APKs to public releases without shipping GPL source/licence notices.

```yaml
# .github/workflows/personal-build.yml — illustrative; verify before trusting
name: BipSave personal build

on:
  workflow_dispatch:
  push:
    branches: [ personal ]
  schedule:
    - cron: '17 3 * * 1' # weekly, Monday 03:17 UTC

permissions:
  contents: read

jobs:
  build-personal:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - uses: gradle/actions/setup-gradle@v4
      - name: Build personal debug APK (arm64-v8a) and copy to root
        run: |
          chmod +x ./gradlew
          ./gradlew assembleDebug copyPersonalApkToRoot --stacktrace
      - name: Verify root APK and SHA-256
        run: |
          set -euo pipefail
          APK=$(ls -1 BipSave-v*-personal-arm64-debug.apk | head -n 1)
          test -f "$APK"
          ls -lh "$APK"
          sha256sum "$APK" | tee "$APK.sha256"
          AAPT2=$(ls -1 "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -n 1)
          "$AAPT2" dump badging "$APK" | grep -E "^(package:|sdkVersion:|targetSdkVersion:)"
      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: bipsave-personal-debug-apk
          path: |
            BipSave-v*-personal-arm64-debug.apk
            BipSave-v*-personal-arm64-debug.apk.sha256
          if-no-files-found: error
```

Notes: the build job runs from the `personal` branch and must not bump versions by itself; bump versions only with a real change (prompt §P.7.2). Add a main-branch CI dependency check (e.g., inspect `debugRuntimeClasspath`) that fails if `youtubedl-android` appears on `main`; never disable it.

```yaml
# .github/workflows/personal-update-check.yml — illustrative; verify before trusting
name: BipSave personal upstream check

on:
  schedule:
    - cron: '23 4 * * *' # daily 04:23 UTC
  workflow_dispatch:

permissions:
  contents: read
  issues: write

jobs:
  check-upstream:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Compare pinned youtubedl-android with Maven Central
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          set -euo pipefail
          LATEST_YTDLP=$(gh api repos/yt-dlp/yt-dlp/releases/latest --jq .tag_name)
          LATEST_YDL=$(curl -fsSL https://repo1.maven.org/maven2/io/github/junkfood02/youtubedl-android/library/maven-metadata.xml \
            | grep -oE '<version>[^<]+' | sed 's/<version>//' | grep -v SNAPSHOT | sort -V | tail -n 1)
          PINNED=$(sed -nE 's/^[[:space:]]*youtubedlAndroid[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' gradle/libs.versions.toml | head -n 1)
          echo "yt-dlp latest: $LATEST_YTDLP | youtubedl-android latest: $LATEST_YDL | pinned: $PINNED"
          if [ -z "$PINNED" ] || [ "$LATEST_YDL" = "$PINNED" ]; then
            echo "No youtubedl-android bump needed. (The in-app engine updater handles yt-dlp releases: $LATEST_YTDLP.)"
            exit 0
          fi
          TITLE="Personal build: youtubedl-android $LATEST_YDL available (pinned $PINNED)"
          if [ "$(gh issue list --state open --search "$TITLE in:title" --json number --jq 'length')" != "0" ]; then
            echo "An open issue already tracks this update."
            exit 0
          fi
          gh label create engine-update --color 0E8A16 --force >/dev/null 2>&1 || true
          gh issue create --title "$TITLE" --label engine-update --body "Upstream youtubedl-android has a newer stable release. Latest yt-dlp: $LATEST_YTDLP. Run the Appendix P update prompt on the personal branch: bump PATCH + versionCode by 1, update CHANGELOG, build the arm64 personal APK, verify SHA-256, and test on device."
```

**Layer 3 — manual recovery routine when YouTube changes.**
1. Tap "Check for engine update" (STABLE) and retry.
2. If it still fails, check official yt-dlp releases/issues for that error; never use unofficial patched binaries or random "mod" APKs.
3. If `youtubedl-android` releases a fix, bump the dependency + PATCH + versionCode, update CHANGELOG, run the CI build, install over the old version, and re-run the relevant P checks.
4. Never "fix" a failure by adding cookies, passwords, login scraping, PO-token bypass, proxies or downloader mods.

### P.6 Personal-branch acceptance checks (independent of `TESTING_CHECKLIST.md`)

`TESTING_CHECKLIST.md` belongs to the main app and stays untouched for this appendix. Track P checks separately; `PASS` requires real-device evidence (device, OS/API, build version, steps, expected-vs-actual, recording/logcat/screenshot).

| ID | Check | Evidence required |
|---|---|---|
| P-01 | Main branch still builds Play-ready with no yt-dlp/youtubedl-android/GPL dependency or YouTube UI; ad-free audit still clean | Dependency list/grep, build log |
| P-02 | Personal build installs on API 26/29/33/35–36 test devices; engine initializes and shows version; failure shows honest retry | Device/OS/build, screen recording, logcat |
| P-03 | Valid public URL → metadata + honest format list; 720p/1080p video downloads, merges audio/video, plays from device; file published via MediaStore/SAF | Screen recording + playable file probe |
| P-04 | Audio-only (original + MP3 if FFmpeg on) and optional subtitles succeed; missing subtitle does not fail the download | Output files, metadata |
| P-05 | Share-sheet URL import and paste work; malformed/non-http(s) URL rejected; playlist/channel/live shows honest "not supported"; unsupported-site error is clear | Screen recording |
| P-06 | Cancel, retry, network loss, airplane-mode resume, disk-full, process kill + relaunch behave honestly; no fake 100% | Screen recording + logcat |
| P-07 | Sign-in/bot-check/DRM/paid/private/age-gated content shows a clear unsupported error; no cookie/login/PO-token bypass attempt exists in code | Screen recording + code review |
| P-08 | Engine update: current version shown; up-to-date case, successful update (old → new), failure retains a working state; periodic check is consented/off by default; no custom URLs | Screen recording, prefs/logcat |
| P-09 | Permissions/exports audit: only expected permissions; `PersonalDownloadService` non-exported; no `MANAGE_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`/ad permissions/IDs; HTTPS-only config | Merged manifest, `apkanalyzer`/`aapt2` output |
| P-10 | Option-injection review: URL/title/share text cannot add flags or escape the output dir; `--ignore-config`; no config/plugins/cookies/exec paths; no secrets/tokens in APK | Code review + crafted-input tests |
| P-11 | Licences/About: Personal build label, GPL source location, yt-dlp/youtubedl-android/FFmpeg/Python notices; source tag matches APK | Screenshots, repo tag |
| P-12 | Version/artifact gate: PATCH + versionCode + 1, CHANGELOG entry, root APK exists (or limitation stated), package/version/ABI/SHA-256 verified | Build log + `sha256sum` |
| P-13 | CI: `personal-build.yml` uploads a root APK artifact; update-check workflow reports correctly; main isolation check still fails if yt-dlp leaks into main | Workflow runs/logs |
| P-14 | After an engine update and after a YouTube breakage, the §P.5 recovery routine is followed; no unofficial APKs/cookies used | Notes + evidence |

### P.7 Ready prompts (Track B / personal build only)

**P.7.0a Track B Context Header — paste before every Track B phase prompt (replaces §2.4).**

```text
You are the Android build agent for the BipSave PERSONAL build (Track B; package com.bipsave.app), a NEW clean-room app.
Platform: Google AI Studio Android build — Kotlin, Jetpack Compose, Material 3, single-activity, single-module; native yt-dlp/FFmpeg only through the Appendix P Gradle libraries (never hand-written NDK code).
Track: PERSONAL, SIDELOAD-ONLY. This is a separate line from the Play-ready BipSave — never upload it to Google Play or any store, never merge it with a Track A project, never copy Snaptube.
Design: Premium, Natural, Modern. Palette: Primary #0F3D3A, Secondary #F4B13B, Accent #E0745E, Background #F2E6D6; use accessible light/dark tokens and contrast rules from AI_STUDIO_BUILD_GUIDE.md §0.4.3.
Source documents (read the sections named in this phase):
- MASTER_SPEC.md — architecture, data models, screen map, security baseline, rebuild rules.
- FUNCTIONAL_SPEC.md — interaction behaviour F0–F20.
- TESTING_CHECKLIST.md — acceptance tests T-01xx–T-22xx for the core app (kept untouched; personal module checks P-01–P-14 live in Appendix P §P.6).
- AI_STUDIO_BUILD_GUIDE.md — phase plan, prompts and Appendix P.

Locked BipSave product rules:
- 100% ad-free, permanently: NEVER add an ad SDK, ad unit, advertising-ID/ad-services permission, UMP/ad-consent UI, sponsored entry, rewarded gate, ad placeholder or ad feature flag.
- Persistent sign-in: the local BipSave profile opens directly, no login wall, and stays signed in across restarts/reboots. No online account unless a phase explicitly adds one with approved API access; persistent sign-in never bypasses Vault's own lock.

Non-negotiable rules:
1. Do not use Snaptube or any third-party brand name, package, logo, icons, original strings, bundled site/language data, decompiled code, private endpoints, vendor keys or signing material.
2. Content rules (Track B): the ONLY permitted third-party extraction is YouTube downloading through the Appendix P yt-dlp module (io.github.junkfood02.youtubedl-android + FFmpeg), and only when a phase prompt explicitly builds or uses that module. Everything else uses owned/authorised sample URLs, mock repositories and local data. HARD LIMITS everywhere, including the module: public/permitted content only; NO DRM, paid, private, members-only, age/login-gated or geo-restricted content; NO cookie import, login/credential scraping, PO-token or anti-bot/geo-restriction bypass, proxy tricks or unofficial patched binaries. Sign-in/bot verification → honest error, not a workaround. YouTube ToS and copyright apply; never redistribute downloaded media.
3. Never hard-code API secrets, service-account files, tokens, keystores or cookies in the APK/repo. Release network policy is HTTPS-only.
4. Request runtime permissions in context and only when a feature is used. Scoped storage/SAF/MediaStore only. No SYSTEM_ALERT_WINDOW, MANAGE_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE or QUERY_ALL_PACKAGES unless a phase has an approved, policy-compliant reason.
5. Validate all URLs, intents, file names and remote JSON. No remote code execution. Keep exported components minimal; scoped FileProvider paths; explicit/immutable PendingIntents. In the personal module: fixed yt-dlp option allowlist from app code only — no flags, format strings or paths from URLs, titles, share text or user input; always --ignore-config; never --exec, --config-location, --plugins, --cookies, --cookies-from-browser, --username, --password, --proxy, --update or arbitrary -o paths; never load third-party yt-dlp plugins/config.
6. Implement honest states: no fake progress, fake completion, fake storage gains or fake account results. Unsupported features and unsupported videos show a clear disabled/explanation state.
7. Put data behind repository interfaces with fake/local implementations where no backend exists. Room for structured data, DataStore for preferences unless the spec says otherwise.
8. Work in small, reviewable changes. Before coding, reply with: scope, files to create/change, assumptions, requirements/test IDs you will satisfy, and whether this phase touches the personal module. After coding, reply with: what changed, what is testable in the browser emulator, what requires a real device, known limitations, exact T-/P- IDs to run, and licence/permission impact.
9. Never claim a test PASS unless it was executed on a real device with evidence. Use only NOT TESTED / PASS / FAIL / BLOCKED / NOT APPLICABLE in test notes.
10. Stay inside the requested phase. Never add ads; never add yt-dlp/GPL dependencies or the "Personal downloader" UI before the Appendix P personal phase; never add Vault, cleaner, status-saver or account features early.
11. Version + artifact (per §0.5 and §P.2): at the start of the phase bump versionName/versionCode as specified, update CHANGELOG.md and Gradle. After building, copy the APK to the project root as BipSave-v<versionName>-personal-debug.apk (or -personal-arm64-debug.apk once the arm64 ABI filter for youtubedl-android exists), verify package com.bipsave.app + versionName + versionCode, record SHA-256 and report the path. If AI Studio cannot create a root APK, state the limitation and give the exact standard Gradle output path — never pretend the file exists.
12. Licences: yt-dlp (Unlicense); youtubedl-android, FFmpeg and bundled components (GPL-3.0 / upstream licences). Keep the "Open-source licences" screen accurate; Track B builds are GPL-3.0-or-later combined works — never upload them to a store, and if you give the APK to anyone, provide the complete corresponding source.
13. Before finishing, confirm: no ad SDK/dependency/permissions/IDs were added; package is com.bipsave.app; palette/policy respected; no Snaptube assets/secrets copied; no bypass code or cookies added; only this phase's features changed.
```

**P.7.0b Fresh-session kickoff — paste as the very first message of a new AI Studio Android project (Track B), with the four Markdown files attached.**

```text
TRACK B KICKOFF — BipSave personal-only build (sideload; Appendix P YouTube downloader planned). Fresh session, Phase 0 only.

Adopt the Track B Context Header from AI_STUDIO_BUILD_GUIDE.md Appendix P §P.7.0a as your standing rules for this session (it replaces §2.4).

Attached: AI_STUDIO_BUILD_GUIDE.md, MASTER_SPEC.md, FUNCTIONAL_SPEC.md, TESTING_CHECKLIST.md. Snaptube.apk is intentionally NOT provided and must not be requested or used.

Read first: AI_STUDIO_BUILD_GUIDE.md §0.0, §0.4, §0.5, §1.1–§1.5, §4 Phase 0, §6.5 and Appendix P; MASTER_SPEC.md §3, §6, §21.1; FUNCTIONAL_SPEC.md F0, F2; TESTING_CHECKLIST.md T-0101, T-0102, T-0201, T-0202.

Overall scope of this project: build BipSave for personal sideload use in this phase order — Phase 0 → 1 → 2 → 3 → 4 → 5 → Personal downloader phase (Appendix P §P.7.1, version 0.7.0) → Phase 6 (0.8.0) → Phase 7 (1.0.0) → optional Phases 8–10 → Phase 12C ad-free audit. Phases 11, 12A, 12B and 13 are skipped. The Appendix P module (yt-dlp) is approved for later, ONLY through the pinned youtubedl-android + FFmpeg libraries and its fixed option allowlist — not in this phase.

Now execute ONLY Phase 0 (§4 Phase 0 prompt) with these Track B specifics:
- Same identity: BipSave, com.bipsave.app, versionName 0.1.0, versionCode 1, minSdk 26, target/compile SDK 36.
- Do NOT add yt-dlp/youtubedl-android/GPL dependencies, ABI filters, the Personal downloader UI or any Appendix P code yet; keep the APK universal so the browser emulator can run it.
- Root APK name for this phase: BipSave-v0.1.0-personal-debug.apk (per §P.2); keep the Gradle root-copy task ready for later names.
- Create CHANGELOG.md with a "Personal build (Track B)" 0.1.0 / code 1 entry.

If your policy does not allow YouTube extraction (Appendix P) at all, say so honestly in your Phase 0 report and continue only with the clean core phases. Never fake code/builds, never attempt workarounds, never use another app's code or name.

Before coding: state your plan, files and assumptions. After coding: report the file tree, versionName/versionCode, root APK path/size/SHA-256 (or exact limitation + standard output path), build/preview status, what needs real-device testing, and the Phase 0 gate status. Then STOP; do not start Phase 1.
```

**P.7.1 Personal downloader phase — implement the personal-only module** (Track B, right after Phase 5; version 0.7.0). Paste the P.7.0a Context Header first, then this prompt in this Track B project (or a local coding agent); never paste it into a Track A project.

```text
PERSONAL-ONLY BUILD — BipSave yt-dlp personal downloader (Appendix P). Do not merge into main/Play, do not add ads, do not copy Snaptube.

Preconditions:
- Track B only: work in this personal/sideload project (or the `personal` branch of the repo), never in a Track A/Play project. Keep applicationId com.bipsave.app (or com.bipsave.app.personal ONLY if side-by-side installation is explicitly requested).
- This is the personal feature phase right after Phase 5: bump MINOR 0.6.x → 0.7.0 and versionCode + 1; later phases are Phase 6 → 0.8.0 and Phase 7 → 1.0.0.
- Read AI_STUDIO_BUILD_GUIDE.md §0.4, §0.5, §6.5, §8.1 and Appendix P, plus FUNCTIONAL_SPEC.md F0/F9/F10/F11 for general UX expectations. Do not touch any Track A project.
- If your environment or policy does not allow YouTube extraction, STOP, say so honestly and do not fake code/builds. Do not attempt workarounds.

Locked policies:
- BipSave identity/palette/design (Premium, Natural, Modern); permanent ad-free; persistent local profile; Vault independent; no new dangerous permissions.
- Public/permitted content only. No DRM/paid/private/members-only/login/cookie/PO-token/anti-bot bypass. If a video requires sign-in/bot verification, show an honest error.
- YouTube ToS/copyright apply; personal use only; never redistribute downloaded media. No secrets/keystores/tokens in repo/APK.
- GPL-3.0-or-later compliance for this personal build: include licence notices/source link; never publish to Play/store.

Tasks:
1. Add pinned dependencies io.github.junkfood02.youtubedl-android:library and :ffmpeg (verify latest stable; do not add aria2c unless necessary), arm64-v8a ABI filter, extractNativeLibs per library README, and no broad storage permissions. Keep all yt-dlp code in a dedicated personal package behind an interface/factory (in a shared repo, a personal-only source set so Track A/main never imports it).
2. Build the Personal downloader screen (Tools card + optional share import): URL intake (http/https only), metadata, Video (default best up to 1080p; 720p; best available) / Audio (original; MP3 via FFmpeg if available) / optional subtitles, confirmation, progress, cancel, retry, foreground service dataSync notification, app-private temp dir, publish final file via MediaStore (API 29+) or SAF tree (API 26+), honest errors.
3. Security: fixed option allowlist only (no flags from inputs); include --ignore-config and --no-playlist; forbid --exec/--config/--plugin/--cookies/--username/--password/--proxy/--update and arbitrary -o paths; fixed output template inside the private work dir; sanitize display names; bounded retries; no cookie/login bypass.
4. Engine updater: show yt-dlp version; "Check for engine update" via YoutubeDL.updateYoutubeDL(context, UpdateChannel.STABLE) off the main thread; handle DONE/ALREADY_UP_TO_DATE/error; never update during a download; optional consented periodic WorkManager check default off/notify-only; no custom URLs/channels.
5. About/Settings: Personal build label, GPL-3.0 source location, licences (yt-dlp, youtubedl-android, FFmpeg/Python/QuickJS), engine version, update control, and the notice "Download only content you have the right to save." Keep English default + Bengali (bn) strings.
6. CI (GitHub Actions): adapt .github/workflows/personal-build.yml and personal-update-check.yml from Appendix P; root APK BipSave-v<versionName>-personal-arm64-debug.apk; verify package/version/ABI/SHA-256; compute real hashes (no placeholders).
7. Versioning: bump versionName to 0.7.0 (or bump PATCH if this is a re-run after a fix) and increase versionCode by exactly 1 per guide §0.5; add a CHANGELOG entry including yt-dlp engine + youtubedl-android versions; copy the arm64 APK to the project root as BipSave-v0.7.0-personal-arm64-debug.apk (or the bumped version) and verify package/version/ABI/SHA-256.
8. Tests: run unit/UI tests you can; list P-01..P-14 results with the exact device evidence required; do not mark PASS without real-device execution; keep TESTING_CHECKLIST.md untouched for main.

Before coding, state your plan and files. After coding, report: changed files, dependency/licence diff, permissions/manifest diff, engine/update behavior, root APK path/size/SHA-256 (or exact workspace limitation + Gradle output path), P-check results, and anything unverified. Then stop. Do not start any unrelated phase or add features.
```

**P.7.2 Personal engine/dependency update + version bump + root APK** — run whenever the update-check opens an issue, a library security fix lands, or YouTube breaks and the engine needs a rebuild.

```text
PERSONAL BUILD — Engine/dependency update and versioned APK (Appendix P; Track B only).
- Confirm you are in the Track B personal/sideload project (or on its `personal` branch); do NOT touch Track A/main or any Play-ready project.
- Current versionName [X.Y.Z], versionCode [N], pinned youtubedlAndroid [PIN], current in-app yt-dlp engine [ENGINE].
- Target: update pinned youtubedl-android to [NEW] if a newer stable exists; otherwise keep the pin and rebuild only if a real engine/dependency change is needed. Bump PATCH to [X.Y.(Z+1)] and versionCode to [N+1] (never reuse a code). If this adds a new personal feature, MINOR is allowed; otherwise PATCH only.
- Update CHANGELOG.md (date, version, versionCode, youtubedl-android version, bundled yt-dlp version, ABI, tests, SHA-256) and any version display that uses BuildConfig.
- Rebuild the personal debug APK (arm64-v8a), copy it to the project root as BipSave-v[X.Y.(Z+1)]-personal-arm64-debug.apk, and verify applicationId/versionName/versionCode/ABI/SHA-256. Report path, size and hash; if the environment cannot produce it, state the exact limitation and the standard Gradle output path.
- Re-run the ad-free, permission and option-injection checks from Appendix P §P.2–§P.6; run the engine-update smoke check and list which P checks still need real-device verification.
- Do not add ads, cookies, login/DRM/bot bypass, custom update URLs, analytics, secrets, or any main-branch dependency changes. Do not upload to Play or any store.
Then stop.
```

### P.8 Distribution, licence and safety checklist

- [ ] `main` unchanged and Play-ready: no yt-dlp/youtubedl-android deps, no YouTube UI, ad-free audit clean, main guide version/keystore rules intact.
- [ ] Personal build stays GPL-3.0-or-later compliant: complete corresponding source of the exact APK (including your modifications and build scripts) + LICENSE + third-party notices; if you give the APK to anyone, give them the source too; no Play/store upload; no extra restrictions.
- [ ] Signing continuity: back up the personal keystore + passwords offline (never in repo/APK); use the same key for every personal update; losing it means uninstall/reinstall (data loss).
- [ ] Engine updates only from the built-in STABLE channel or reviewed CI builds; no third-party binaries, mod APKs, proxies, cookies, accounts or bot-check bypass.
- [ ] Content rules: public content you own or have permission for; no DRM/paid/private/members-only content; never redistribute downloads; keep the in-app notice visible.
- [ ] Store rule: this build never goes to Google Play or any other store; if you later want public distribution, remove this module and return to the main guide's lawful Play scope.
- [ ] At every personal build: verify SHA-256, package/version/ABI, root APK exists (or limitation recorded), CHANGELOG updated, P-tests tracked separately, and install over the previous version to confirm data/signing continuity.

**Bottom line:** the best path for the personal build is **yt-dlp (youtubedl-android + FFmpeg)** with frequent fixes via the in-app STABLE engine updater, app/library updates via the daily upstream check + GitHub Actions personal builds, and strict sideload-only/GPL-3.0 isolation. Expect occasional YouTube breakage anyway — no tool is 100% problem-free.

---

*End of AI_STUDIO_BUILD_GUIDE.md*
