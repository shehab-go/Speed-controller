# Changelog

All notable changes to **Speed Control VPN** are documented in this file.  
This project adheres to [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
