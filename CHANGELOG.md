# Changelog

All notable changes to **Speed Control VPN** are documented in this file.  
This project adheres to [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [1.2.1-alpha.6] - 2026-12-18

### Added (22 Global Languages, On-Device Smart Intelligence, Per-Network Data Budget Guard & Quick Settings Tile Upgrade)
- **22 Global Languages & Searchable Borderless Language Picker (`Models.kt`, `LocaleHelper.kt`, `LanguagePickerBottomSheet.kt`, `SettingsScreen`, `OnboardingScreen`, `locales_config.xml`, `build.gradle.kts`):** Expanded native app localization from 2 to 22 languages (`ar`, `en`, `es`, `pt-BR`, `fr`, `de`, `tr`, `ru`, `hi`, `id`, `ur`, `fa`, `bn`, `it`, `vi`, `fil`, `ms`, `th`, `pl`, `ja`, `ko`, `zh-CN`) with full 460/460 key parity, Android 13+ Per-App Language support, automatic system locale detection, RTL/BiDi safety (`ar`, `ur`, `fa`), and a searchable borderless bottom-sheet picker.
- **On-Device Smart Intelligence & Customizable Smart Modes (`SmartConsumptionAnalyzer`, `SmartScenarios`, `DailyUsageStore`, `DashboardScreen`, `SettingsScreen`):** Zero-cloud, zero-idle-battery consumption detector (screen-off drain, upload spikes, dominant drainer, 7-day moving-average anomaly spike, post-speed-test recommendations), 7-day top apps card with real app names, one-tap Smart Modes strip (`Auto` · `Smart Saver` · `Gaming Ping` · `Night Mode`) with persistent personal baseline backup/restore when returning to `Auto`, and Settings customization for each mode's target apps.
- **Per-Network Daily Data Budget Guard (`DataBudgetPolicy`, `DailyUsageStore`, `SpeedControlVpnService`, `ProfilesScreen`, `DashboardScreen`):** Embedded a compact, borderless Daily Data Guard directly inside both **Wi-Fi** and **Mobile Data** cards (`Off · 250 MB · 500 MB · 1 GB · 2 GB · 5 GB`) with independent per-transport daily tracking, automatic smooth stepdown (`80% → 1 Mbps`, `100% → 300 Kbps`), and a transport-aware live banner on the Dashboard.
- **Quick Settings Tile Upgrade (`SpeedTileService`, `AndroidManifest.xml`, `SettingsScreen`):** Live cold-start state/limit display with BiDi LTR isolate formatting, lock-screen unlock prompt, FGS fallback, one-tap Android 13+ `requestAddTileService` integration, and a 3-step guide dialog on Android 7–12.
- **Unit Tests:** Added `SpeedTileFormatterTest`, `SmartConsumptionAnalyzerTest`, `SmartScenariosHistoryBudgetTest`, and expanded `LocaleHelperTest` for all 22 languages.

---

## [1.2.1-alpha.5] - 2026-12-18

### Added (In-App Updates, Smart In-App Review & Quick-Start Notification)
- **Google Play In-App Updates (`app-update-ktx:2.1.0`, `UpdateDecisionPolicy`, `InAppUpdateController`, `SettingsScreen`, `release.yml`):** Hybrid priority/staleness policy (`4–5` Immediate, `2–3` Flexible with 24h dismissal cooldown reset on newer `versionCode`, `0–1` quiet until 3 days with 72h cooldown) using the modern `ActivityResultLauncher<IntentSenderRequest>` API. Protects users during `Onboarding`, Quick Settings Tile launches, and `0 (Cut)` mode; fails silently on sideloaded builds; integrates top-floating `AppTopAlertHost` restart banner; adds manual **Check for Updates** row in Settings; exposes `in_app_update_priority` (`0..5`, default `2`) in `.github/workflows/release.yml` via `r0adkll/upload-google-play@v1`. Upgraded transitive `androidx.fragment` from `1.1.0` to `1.8.8` for `ActivityResult` lint compliance.
- **Smart In-App Review (`review-ktx:2.0.2`, `ReviewEligibilityPolicy`, `InAppReviewController`, `SpeedAppScaffold`, `DashboardViewModel`, `SettingsScreen`):** Policy-compliant native review prompt (zero review gating) triggered after natural happy moments (successful VPN session `>= 60s` or `>= 256 KB`, or completed speed test) with `1.5–2s` delay. Requires `>= 2` days install age, `>= 3` launches, `>= 2` successful VPN sessions (or `1` session + `1` speed test), `>= 7` days since last VPN error, and `60`-day cooldown (max `3` prompts, preserved across settings reset). Added independent **Rate the App** (`market://` with web fallback) and **Contact Support** (`shehabadal9999@gmail.com`) rows in Settings.
- **Optional Quick-Start Standby Notification (`StandbyNotificationManager`, `StandbyNotificationReceiver`, `SpeedControlVpnService`, `SpeedInternetApplication`, `SettingsScreen`):** Opt-in (default OFF) silent `IMPORTANCE_LOW` notification (`ID 1002`, dedicated channel `speed_control_standby_shortcut`) shown only while Speed Control is inactive — zero background `ForegroundService` and zero idle battery drain. Displays the saved speed limit in the app's language, offers trampoline-free one-tap **Start** (direct `getForegroundService` when VPN consent is already granted; falls back to `MainActivity` otherwise) and **Hide** action, swaps cleanly with the active VPN notification (`ID 1001`) with no duplicates, requests `POST_NOTIFICATIONS` on Android 13+, and restores after reboot/update via `RECEIVE_BOOT_COMPLETED`.
- **Unit Tests:** Added `UpdateDecisionPolicyTest` (9 tests), `ReviewEligibilityPolicyTest` (10 tests), and `StandbyNotificationPolicyTest` (2 tests) — 62/62 unit tests passing.

---

## [1.2.1-alpha.4] - 2026-12-17

### Fixed (First-Launch System Language & Multi-Locale Support)
- **Reliable System Locale Resolution (`LocaleHelper.kt` & `MainActivity.kt`):** Replaced `Resources.getSystem().configuration[0]` with full ordered `LocaleListCompat` walking against the Activity/Context configuration, preserving regional Arabic/English tags and matching secondary Arabic locales on multi-language devices (e.g., `[fr-MA, ar-MA]`, `[ku-IQ, ar-IQ]`). Keyed `remember(preferences.appLanguage, baseConfiguration)` and synced `window.decorView.layoutDirection` via `TextUtils.getLayoutDirectionFromLocale()`.
- **Android 13+ Per-App Locale Integration (`locales_config.xml` & `SpeedPreferencesRepository.kt`):** Declared `android:localeConfig="@xml/locales_config"` (`en`, `ar`) in `AndroidManifest.xml` and added two-way `LocaleManager.applicationLocales` sync on API 33+.
- **Removed 80+ Unused Library Locales (`build.gradle.kts`):** Configured `androidResources { localeFilters += listOf("en", "ar") }` so Android never matches empty third-party library tables ahead of Arabic (and shrinks APK/AAB size).
- **Clean Fresh-Install Backup Rules (`backup_rules.xml`, `data_extraction_rules.xml`):** Excluded local DataStore preferences from Auto Backup so fresh reinstalls always follow the device's current system language.
- **Localized VPN Notification Channel & Onboarding Quick Language Toggle:** Kept the VPN foreground notification channel name/description synced with app language, and added a 1-tap `العربية / English` quick toggle pill on the Onboarding screen.
- **Borderless Design System Polish:** Removed all extraneous borders (`BorderStroke`, `.border()`, `OutlinedButton`, `OutlinedTextField`, and `Switch` unchecked borders) across every screen so the entire UI adheres strictly to soft-elevated borderless surfaces.
- **Calm WCAG-Verified Dark Mode:** Replaced neon `#FF7738` (`2.64:1`) with calm burnt ember `#CC4E18` + warm white `#FFF9F6` (`4.50:1` WCAG AA) for primary buttons/pills, converted wide selected rows (`AppsScreen` & `QuickSpeedPickerSheet`) to dark tonal ember surfaces (`#2B1E18` + `#FF9560` accents, `7.35:1`–`14.7:1` WCAG AAA), fixed invisible unselected `DsChip`s on dark cards, and replaced dark-mode white shadow halos with deep black ambient shadows.
- **Arabic RTL Typography & Heading Polish:** Made `speedGaugeTypography(isRtl)` zero out `letterSpacing` in Arabic RTL (preventing Skia/OEM font premature line breaks and ligature splits), applied `LineBreak.Heading` / `LineBreak.Paragraph`, and shortened overly long Arabic titles (`الشبكات`, `التبديل التلقائي`, `تحكّم بسرعة الإنترنت`).
- **Seamless Edge-to-Edge Scrolling Behind Bottom Navigation (`SpeedAppScaffold`, `SettingsScreen`, `DashboardScreen`, `ProfilesScreen`, `AppsScreen`):** Moved `Scaffold` `contentPadding` inside each screen's scroll viewport (`verticalScroll` / `LazyColumn`) and removed the opaque circular backdrop behind the raised central power orb so content scrolls cleanly all the way down to the bottom bar hairline without an 18 dp mid-air clip band.
- **Unified Progressive `300 Kbps → 100 Mbps` Interactive Slider Everywhere (`TactileSpeedStepper`, `ProfilesScreen`, `AppsScreen`):** Extracted a shared interactive `SpeedTierStepperControls` combining `−`/`+` buttons with a draggable RTL-aware Material 3 `Slider` across all 26/27 multi-scale tiers (`300K–900K` by `+100K`, `1M–10M` by `+1M`, `20M–100M` by `+10M`, plus `∞`) and wired it into Dashboard, Wi-Fi & Mobile Data network cards, Per-App speed picker, and Category Batch controls; fixed IEEE-754 float truncation (`0.7 Mbps` -> exact `87,500 B/s` = `700 Kbps`).
- **Top-Floating Overlay Alerts (`AppTopAlert.kt`, `SpeedAppScaffold`, all 4 screens):** Replaced the raw bottom Material `SnackbarHost` and inline scroll-embedded `ErrorActionBanner` / `DsToastAlert` blocks with a borderless, soft-elevated top-floating alert overlay (`AppTopAlertHost`) below the system status bar featuring spring slide-down transitions, swipe-up-to-dismiss, WCAG-compliant Light & Dark styling, TalkBack live regions, and a sticky floating top action bar for pending VPN routing changes in `AppsScreen`.
- **Built-In "Test Speed" on the Speedometer Gauge (`SpeedTestEngine.kt`, `DashboardScreen`, `SpeedGaugeComponents`, `SpeedControlVpnService`):** Replaced the redundant "Tap to Start" pill beneath the gauge with an adaptive, data-friendly **Test Speed (`اختبر السرعة`)** engine measuring Ping, Download (`<= 8 MB`), and Upload (`<= 2.5 MB`) live on the `0–100 Mbps` gauge and top metric cards; routes cleanly through `tun0` when VPN is active (verifying active limits like `300 Kbps` live inside the app) and measures raw ISP speed when idle.
- **Unified Top Utility Header (`SpeedGaugeTopHeader`):** Standardized all 4 primary screens (`Dashboard`, `Apps`, `Networks`, `Settings`) to a symmetrical `46dp` centered top bar with identical top padding for zero-jump tab switching.
- **Dual-Script Typography System (`IBM Plex Sans Arabic` + `Manrope`):** Bundled 4 static weights (`Regular`, `Medium`, `SemiBold`, `Bold` — SIL OFL 1.1) of `IBM Plex Sans Arabic` for Arabic RTL alongside `Manrope` for English LTR, refined the dual-script type scale (`titleMedium 17sp`, generous Arabic line heights, optically balanced `12sp` labels), and removed hardcoded `fontSize` overrides in `SpeedGaugeComponents`.
- **Native Engine Thermal, CPU & Battery Overhaul (`vpn_engine.cpp`, `SpeedControlVpnService.kt`, `SpeedGaugeComponents.kt`, `DashboardViewModel.kt`):** Added speed-adaptive pacing (`512–1500 B` for `<= 1 Mbps` preserving `300 Kbps` precision; scaling up to `12 KB` at high speeds to cut `epoll` wakeups from ~1,000 Hz to ~50 Hz), true idle deep sleep (`epoll_wait(-1)` when zero TCP/UDP/TIME_WAIT sessions exist), `LinearByteQueue` zero-copy TX buffer replacing `std::deque<uint8_t>`, reusable `scratch_tcp`/`scratch_udp` buffers, batched `tcp_output`, short-TTL UID lookup cache, screen-off `statsJob` suspension (`ACTION_SCREEN_OFF`/`ON`), cached `PendingIntent`s/`localizedContext` with unchanged-notification deduplication, pre-measured gauge tick layouts outside `Canvas`, and unified 1 Hz Dashboard timer sync.
- **Event-Driven GPU Motion & Micro-Interactions (`Motion.kt`, `SpeedAppScaffold`, `SpeedGaugeComponents`, `TactileSpeedStepper`, `DsComponents`, `AppsScreen`, `ProfilesScreen`, `OnboardingScreen`):** Added centralized `MotionTokens` and GPU-only `Modifier.tactilePressScale` respecting system Reduced Motion with zero infinite idle animations, RTL-aware directional `NavHost` tab transitions, spring bottom-nav icon pop & pill expansion, power orb tactile press + one-shot connect shockwave ring, `LazyColumn` `animateItem()` + animated speed badges, smooth profile card expansion, and GPU pager parallax + morphing onboarding indicators.
- **UI Polish, App Branding & Support Contact:** Promoted "Test Speed" to a centered solid tangerine hero CTA with a buttonless active network caption, replaced harsh solid-orange customized app rows in Light Mode with calm `primaryContainer` tint, renamed app to **المتحكم بالسرعة** / **Speed Controller**, and updated support email to `shehabadal9999@gmail.com`.
- **Unit Tests:** Added `LocaleHelperTest`, `SpeedStepperTiersTest`, and `SpeedTestEngineTest` covering multi-locale fallback, progressive speed tiers, exact byte-rate rounding, and adaptive speed-test sizing.

---

## [1.2.0] - 2026-12-13

### Fixed (Precision Bandwidth Shaping Accuracy)
- **Eliminated `TokenBucket::refill()` Clock-Rewind Double-Minting Bug (`vpn_engine.cpp` & `TokenBucketLimiter.kt`):** Added a strict monotonic guard (`if (now_ns <= last_refill_ns_) return;`) and replaced stale loop-cached timestamps with fresh `monotonic_ns()` reads across all TCP/UDP event handlers and re-wake loops. Eliminates multi-connection speed overshoot (e.g., `300 Kbps` spiking to `370–400 Kbps` and `150 Kbps` upload spiking to `449 Kbps` under parallel streams).
- **Strict Wire-Rate Accounting (IP+TCP / IP+UDP Headers):** Accounts for actual IPv4/IPv6 + TCP/UDP framing headers so real-world speed tests (`fast.com`) stay strictly at or just below the configured ceiling (e.g., `290 Kbps` at a `300 Kbps` limit, `3.8 Mbps` at `4 Mbps`) while matching mobile carrier data billing.
- **Adaptive Pacing Quantum & Tight Burst Capacity:** Replaced 1-byte wakeup spin-looping with an adaptive `512–1500 B` (~25 ms cadence at low speeds) pacing threshold and tightened burst capacity from `100 ms` (`4096 B` floor) to `40 ms` (`1500 B` floor) with bounded startup tokens (`<= 1500 B`).
- **Round-Robin Multi-Flow Fairness:** Added a rotating `tcp_rr_cursor` and per-turn byte quantum across parallel TCP sessions to smooth out sawtooth delivery and keep loaded latency flat.
- **Regression Test:** Added `TokenBucketLimiterTest.outOfOrderClockNeverRewindsOrDoubleMintsTokens()`.

---

## [1.1.0] - 2026-12-13

### Changed (Closed Testing UX Overhaul)
- **Dashboard Clarity:** Labeled central Start/Stop power orb (`Start` / `Stop`, `تشغيل` / `إيقاف`) with higher idle contrast, made the speedometer gauge itself tappable to start/stop (`Tap to Start`), added 1-tap quick speed chips (`1M Saver`, `4M Balanced`, `∞ Open`) plus inline `Custom` action inside the speed card, and added a `Start Now` snackbar action when adjusting speed while idle.
- **Apps Screen Simplification:** Removed duplicate `All` filter bars on Android 10+ by moving advanced VPN scope (`All / Selected / Exclude`) and offline system-app toggle into an Advanced Filtering sheet; hid raw `com.*` package names in favor of clear human-readable status lines; sorted customized/blocked and internet-using apps first; streamlined the per-app quick speed picker from 8 to 5 distinct tiers + manual custom input.
- **Networks Tab (formerly Profiles):** Renamed tab from `Profiles` (`الملفات`) to `Networks` (`الشبكات`) for immediate clarity, displayed Wi-Fi & Mobile Data cards at all times (auto-enabling switch on speed selection), and unified speed chips across both cards.
- **Settings & RTL Polish:** Replaced `SingleChoiceSegmentedButtonRow` with a custom RTL-symmetrical `DsSegmentedPillRow` (fixing Arabic right-edge border clipping), simplified technical wording into everyday user language, and shortened onboarding copy.

---

## [1.0.0] - 2026-12-11

### Added
- **Local `lwIP` Native Bandwidth Engine (`libspeedvpn.so`):** 100% on-device `android.net.VpnService` (`tun0`) traffic shaper using C++ `epoll`, embedded `lwIP` TCP/IP stack, and Token Bucket rate pacing with zero remote servers.
- **Speed Gauge Utility UI (Jetpack Compose · Material 3):**
  - Live non-linear `0–100 Mbps` speedometer gauge with split Download/Upload metrics.
  - Raised central `ConcentricPowerOrb` (`70dp`) in bottom navigation for single-tap Start/Stop control.
  - **27-tier multi-scale `TactileSpeedStepper`** (`300K–900K` by `+100K`, `1M–10M` by `+1M`, `20M–100M` by `+10M`, and `∞ Unlimited`) with animated RTL-safe scale bar.
  - Unified `SpeedSparklineCard` displaying live traffic curve, active flow count, and session totals.
- **Per-App Speed Control & Full Block (Android 10+):** Per-application speed limits, category batch controls, and complete internet blocking via UID connection ownership resolution.
- **Automatic Network Profiles (`Wi-Fi ↔ 4G/5G`):** Reactive switching between Wi-Fi and Mobile Data limits using `NetworkMonitor`, plus Android Quick Settings `TileService`.
- **Smart Video Streaming Data Saver & Metered VPN:** QUIC/UDP burst shaping for video platforms (YouTube, TikTok) and Android 10+ metered VPN signaling.
- **Full Bilingual Localization (English LTR & Arabic RTL):** Runtime language switching synchronized across all screens, `ModalBottomSheet`s, `AlertDialog`s, foreground notifications, and Quick Settings tiles.
- **Light, Dark & System Themes** with Signature Tangerine launcher icon and adaptive assets.
- **Google Play Store Assets & Documentation:** Editorial Spotlight visual showcase (EN & AR), Feature Graphics, privacy policy, and automated GitHub Actions CI/CD workflows.

### Fixed
- Resolved offline detection in `NetworkMonitor.computeTransport()` so disconnecting all networks transitions cleanly to `NetworkTransport.NONE`.
- Hardened `SpeedControlVpnService.onRevoke()` and `onDestroy()` cleanup against VPN preemption race conditions.
- Added landscape horizontal `WindowInsets.safeDrawing` padding in `SpeedAppScaffold` and merged TalkBack semantics for all toggle rows.
