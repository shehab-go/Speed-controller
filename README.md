<div align="center">

<a href="https://github.com/shehab-go/Speed-controller">
  <img src="store_assets/en/feature_graphic_en.png" alt="Speed Control VPN — Control Every Mbps. 100% On-Device." width="100%" />
</a>

<br />
<br />

# Speed Control VPN

**On-Device Android Bandwidth Shaper & Per-App Speed Limiter**
*Powered by Kotlin, Jetpack Compose (Material 3), and a native C++ `lwIP` TCP/IP engine — 100% local, zero servers, zero logs.*

<p>
  <a href="https://github.com/shehab-go/Speed-controller/actions/workflows/android-ci.yml"><img src="https://github.com/shehab-go/Speed-controller/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-F26422.svg" alt="License: Apache 2.0" /></a>
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/Native-C%2B%2B%20%7C%20NDK%20%7C%20lwIP-00599C?logo=cplusplus&logoColor=white" alt="Native C++ lwIP" />
  <img src="https://img.shields.io/badge/Android-API_24%E2%80%9336-3DDC84?logo=android&logoColor=white" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/Privacy-100%25_On--Device-16A34A" alt="100% On-Device Privacy" />
</p>

<p>
  <b>English</b> &nbsp;|&nbsp;
  <a href="README.ar.md">العربية (RTL)</a> &nbsp;|&nbsp;
  <a href="docs/ARCHITECTURE.md">Architecture</a> &nbsp;|&nbsp;
  <a href="docs/DESIGN_SYSTEM.md">Design System</a> &nbsp;|&nbsp;
  <a href="docs/TESTING.md">Testing</a> &nbsp;|&nbsp;
  <a href="PRIVACY_POLICY.md">Privacy Policy</a>
</p>

</div>

---

## Overview

**Speed Control VPN** is a privacy-first Android bandwidth manager that lets users cap internet speed globally, per-application, or automatically by network type (Wi-Fi vs. 4G/5G) without routing a single packet through any remote server.

Unlike typical VPN apps that proxy traffic to external infrastructure, Speed Control VPN runs an embedded native **lwIP TCP/IP stack + `epoll` event loop + Token Bucket rate limiter** directly inside a local `android.net.VpnService` (`tun0`) interface on the device.

---

## Visual Showcase

<table>
  <tr>
    <td align="center" width="25%">
      <img src="store_assets/en/01_hero_live_gauge.png" alt="Live Speedometer & Instant Control" />
      <br /><sub><b>Live Speedometer & Control</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/en/02_tactile_stepper.png" alt="Multi-Scale Tactile Stepper" />
      <br /><sub><b>27-Tier Tactile Stepper</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/en/03_per_app_control.png" alt="Per-App Speed Limits" />
      <br /><sub><b>Per-App Speed & Block</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/en/04_auto_profiles.png" alt="Auto Wi-Fi & 5G Profiles" />
      <br /><sub><b>Auto Wi-Fi / 5G Profiles</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%" colspan="1">
      <img src="store_assets/en/05_live_sparkline_notif.png" alt="Live Traffic Sparkline & Notification" />
      <br /><sub><b>Live Telemetry & 1-Tap Shade</b></sub>
    </td>
    <td align="center" width="33%" colspan="2">
      <img src="store_assets/en/06_video_saver_custom.png" alt="Video Data Saver & Custom Limits" width="52%" />
      <br /><sub><b>Video Streaming Data Saver & Custom Ratios</b></sub>
    </td>
    <td align="center" width="33%" colspan="1">
      <img src="store_assets/en/07_privacy_dark_light.png" alt="100% On-Device Privacy & Dark Mode" />
      <br /><sub><b>Zero Servers · Light & Dark</b></sub>
    </td>
  </tr>
</table>

---

## Key Features

- **Real-Time Speedometer & Live Telemetry** — Non-linear `0–100 Mbps` animated gauge, split Download/Upload metrics, live throughput sparkline, active flow count, and session data totals.
- **27-Tier Multi-Scale Tactile Stepper** — Seamless precision stepping from `300 Kbps → 900 Kbps (+100K)`, `1 Mbps → 10 Mbps (+1M)`, `20 Mbps → 100 Mbps (+10M)`, and `∞ Unlimited`.
- **Per-App Speed Limits & Full Block (Android 10+)** — Assign independent caps or completely block internet access per installed application via UID connection ownership resolution.
- **Automatic Network Profiles (`Wi-Fi ↔ 4G/5G`)** — Automatically switches speed limits when transitioning between Wi-Fi and Mobile Data using `ConnectivityManager.NetworkCallback`.
- **Smart Video Streaming Data Saver** — Intelligently curbs QUIC/UDP bursts (YouTube, TikTok) so players naturally step down video resolution instead of buffering or burning quota, plus Android 10+ metered VPN signaling.
- **System Integration** — Live foreground notification with instant `Unlimited` / `Pause` / `Stop` controls and Android Quick Settings `TileService`.
- **100% Bilingual & Accessible** — Full English (`LTR`) and Arabic (`RTL`) runtime localization across all screens, sheets, dialogs, notifications, and tiles; Light/Dark/System themes; TalkBack semantics and 200% font-scale resilience.

---

## Architecture & Engineering Highlights

Speed Control VPN combines modern **Unidirectional Data Flow (UDF)** in Jetpack Compose with a **low-level native networking engine**:

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose · Material 3)"]
        Screens["Dashboard · Apps · Profiles · Settings"]
        VMs["StateFlow ViewModels (@Immutable UiState)"]
        Screens <--> VMs
    end

    subgraph Core["Domain & Data Layer (Kotlin Coroutines)"]
        Repo["SpeedPreferencesRepository (DataStore)"]
        NetMon["NetworkMonitor (Wi-Fi / Cellular / Offline)"]
        State["VpnStateHolder (Single Source of Truth)"]
        VMs <--> Repo
        VMs <--> State
        NetMon --> State
    end

    subgraph Service["Android System Bridge"]
        VPN["SpeedControlVpnService (tun0 · FGS specialUse)"]
        Tile["SpeedTileService (Quick Settings)"]
        State <--> VPN
        State <--> Tile
    end

    subgraph Native["Native Traffic Shaping Engine (C++ / JNI / NDK)"]
        JNI["NativeVpnEngine (JNI Bridge + Socket Protect + UID Lookup)"]
        Loop["C++ epoll Event Loop + lwIP TCP/IP Stack"]
        Bucket["Per-Global & Per-UID Token Bucket Rate Pacers"]
        VPN <--> JNI <--> Loop <--> Bucket
    end

    Bucket -->|"Protected Direct Sockets (No Remote Proxy)"| Internet(("Physical Network\nWi-Fi / 4G / 5G"))
```

### Why This Architecture Stands Out
1. **Zero-Proxy Local `lwIP` Engine (`vpn_engine.cpp`):** Reads raw IPv4/IPv6 packets from Android's `tun0` file descriptor, terminates TCP/UDP flows locally in user space via `lwIP`, applies nanosecond-precision **Token Bucket** pacing, and forwards directly over `VpnService.protect()`-guarded upstream sockets.
2. **Android 10+ Per-App UID Throttling:** Uses `ConnectivityManager.getConnectionOwnerUid()` bridged over JNI to map live TCP/UDP 4-tuples to exact application UIDs, enforcing per-app caps or instant packet drops (`Block Internet Access`) without root privileges.
3. **Resilient Lifecycle & Edge-Case Handling:**
   - Safe `VpnService.onRevoke()` & `onDestroy()` cleanup preventing zombie UI state when another VPN preempts the tunnel.
   - Accurate `NetworkMonitor` offline detection (`NetworkTransport.NONE`) preventing stale Wi-Fi indicators when connectivity drops.
   - Locale-aware `Context` & `Resources` propagation ensuring Compose `ModalBottomSheet`, `AlertDialog`, foreground notifications, and Quick Settings tiles stay 100% synchronized when switching languages in-app.

> Read the full technical deep dive in **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** and **[docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md)**.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Language & Concurrency** | Kotlin `2.2`, Kotlin Coroutines, `StateFlow` |
| **UI & Design System** | Jetpack Compose (`BOM 2026.02.01`), Material 3, Adaptive Navigation Suite, Custom Canvas Gauge & Sparkline |
| **Architecture & Storage** | UDF / MVVM, Navigation Compose, Jetpack DataStore Preferences |
| **Native Networking** | C/C++17, Android NDK, CMake `3.22.1`, embedded **lwIP** TCP/IP stack, POSIX `epoll`, JNI |
| **Android System APIs** | `VpnService`, Foreground Service (`specialUse`), `TileService`, `ConnectivityManager`, SplashScreen API |
| **Testing** | JUnit 4, `kotlinx-coroutines-test`, Compose UI Test (`junit4`), Android Lint |

---

## Project Structure

```text
Speed-controller/
├── app/src/main/
│   ├── cpp/
│   │   ├── CMakeLists.txt                  # Native build configuration (libspeedvpn.so)
│   │   ├── vpn_engine.cpp                  # epoll loop, lwIP bridge, Token Bucket & QUIC saver
│   │   └── third_party/lwip/               # Embedded lwIP TCP/IP stack (BSD 3-Clause)
│   └── java/com/shehabgo/speedinternet/
│       ├── core/
│       │   ├── data/                       # DataStore preferences & installed apps repository
│       │   ├── model/                      # Immutable models, speed formatter & LocaleHelper
│       │   └── network/                    # SpeedControlVpnService, NativeVpnEngine, NetworkMonitor
│       ├── feature/
│       │   ├── dashboard/                  # Live speedometer, stepper & sparkline telemetry
│       │   ├── apps/                       # Per-app limits, categories, batch & block controls
│       │   ├── profiles/                   # Auto Wi-Fi/Cellular profiles & Quick Settings Tile
│       │   ├── settings/                   # Engine toggles, language/theme & privacy disclosures
│       │   └── onboarding/                 # First-run walkthrough & VPN consent flow
│       └── ui/
│           ├── components/                 # SpeedGauge, TactileSpeedStepper, PowerOrb & pills
│           ├── navigation/                 # Adaptive scaffold & bottom navigation bar
│           └── theme/                      # Speed Gauge Utility M3 color, type & shape tokens
├── docs/                                   # Architecture, Design System & Testing documentation
├── store_assets/                           # Bilingual Play Store showcase visuals & preview gallery
└── .github/workflows/                      # Automated Android CI & tagged Release workflows
```

---

## Getting Started

### Prerequisites
- **Android Studio** (Meerkat / Narwhal or newer)
- **JDK 17**
- **Android SDK** (`compileSdk 37`, `targetSdk 36`, `minSdk 24`)
- **Android NDK** (`30.0.16248370`) & **CMake `3.22.1`** (installable via Android Studio SDK Manager → SDK Tools)

### Build & Run Locally

```bash
# 1. Clone the repository
git clone https://github.com/shehab-go/Speed-controller.git
cd Speed-controller

# 2. Run JVM unit tests (Token Bucket limiter & speed models)
./gradlew testDebugUnitTest

# 3. Build debug APK (compiles Kotlin/Compose + C++ lwIP native library)
./gradlew assembleDebug

# 4. Run Android Lint checks
./gradlew lintDebug
```

> **Release Signing:** Never commit keystores or passwords. Create a local `keystore.properties` (already gitignored) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, then run `./gradlew bundleRelease`. See [GOOGLE_PLAY_DECLARATIONS.md](GOOGLE_PLAY_DECLARATIONS.md) for full Play Console submission guidance.

---

## Privacy & Security

Speed Control VPN is designed from the ground up with **zero external infrastructure**:
- No remote VPN servers, proxies, or relay nodes.
- No analytics, ad SDKs, crash trackers, or browsing logs.
- Full policy available in [PRIVACY_POLICY.md](PRIVACY_POLICY.md) and vulnerability reporting guidelines in [SECURITY.md](SECURITY.md).

---

## Contributing

Contributions, bug reports, and architecture discussions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) and our [Code of Conduct](CODE_OF_CONDUCT.md) before opening an issue or pull request.

---

## License

Copyright © 2026 **ShehabGo**.  
Licensed under the **Apache License, Version 2.0** — see [LICENSE](LICENSE) for full details.  
Third-party open-source attributions (including `lwIP` under BSD 3-Clause) are listed in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
