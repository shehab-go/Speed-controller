# Architecture Guide

This document describes the end-to-end architecture of **Speed Control VPN** (`com.shehabgo.speedinternet`), spanning the Jetpack Compose UI layer, Kotlin state/service orchestration, and the native C++ `lwIP` traffic-shaping engine.

---

## 1. High-Level Layering

The codebase is organized by clear separation of concerns across four layers:

```mermaid
flowchart LR
    UI["feature/* & ui/*\nJetpack Compose · Material 3\nStateless Composables"]
    VM["*ViewModel\nStateFlow & Immutable UI State"]
    Core["core/data & core/network\nDataStore · NetworkMonitor\nVpnStateHolder"]
    Sys["SpeedControlVpnService\nSpeedTileService"]
    Cpp["cpp/vpn_engine.cpp\nJNI · epoll · lwIP\nToken Bucket Pacers"]

    UI -->|"Events (Lambdas)"| VM
    VM -->|"Immutable State"| UI
    VM <--> Core
    Core <--> Sys
    Sys <--> Cpp
```

### Presentation Layer (`feature/` & `ui/`)
- **Unidirectional Data Flow (UDF):** Screen root composables collect `StateFlow` via `collectAsStateWithLifecycle()` and pass primitive values, immutable data classes, and event callbacks down to reusable stateless components (`ui/components/`).
- **Zero `ViewModel` Leakage:** Low-level components (`SpeedGaugeComponents`, `TactileSpeedStepper`, `DsComponents`) never hold `ViewModel` references, keeping previews deterministic and recomposition scopes narrow.
- **Adaptive Navigation (`ui/navigation/SpeedAppScaffold.kt`):** Uses custom bottom navigation with a central raised `ConcentricPowerOrb` and respects horizontal + top `WindowInsets.safeDrawing` across portrait and landscape orientations.

### Domain & Persistence Layer (`core/`)
- **`SpeedPreferencesRepository` (`core/data/`):** Persists user speed caps, per-app rules, Wi-Fi/Mobile profiles, video saver toggle, metered VPN flag, theme mode, and app language in Jetpack DataStore Preferences.
- **`InstalledAppsRepository` (`core/data/`):** Queries non-system and user-relevant packages with category classification (`Social`, `Video & Media`, `Games`, `Tools`) for one-tap batch or per-app limiting.
- **`NetworkMonitor` (`core/network/`):** Observes `ConnectivityManager.NetworkCallback` transitions and exposes reactive `NetworkTransport` (`WIFI`, `CELLULAR`, `OTHER`, `NONE`). When all networks drop, `computeTransport()` returns `NetworkTransport.NONE` directly so the UI never displays stale Wi-Fi state offline.
- **`VpnStateHolder` (`core/network/`):** Central `StateFlow` hub bridging `SpeedControlVpnService`, `SpeedTileService`, and all feature `ViewModel`s (connection state, active limits, real-time DL/UL throughput, session totals, active flow count, and sparkline samples).
- **`LocaleHelper` (`core/model/`):** Applies user-selected runtime language (`System` / `Arabic` / `English`) consistently across `MainActivity` (`LocalResources` + `getResources()` override for Compose `ModalBottomSheet` & `AlertDialog`), `SpeedControlVpnService` notifications, and `SpeedTileService`.

---

## 2. Local VPN & Native `lwIP` Engine (`app/src/main/cpp/`)

Speed Control VPN operates **100% locally** with zero remote proxy servers:

1. **TUN Interface Creation (`SpeedControlVpnService.kt`):**
   - Requests Android `VpnService` consent after displaying an in-app prominent disclosure.
   - Opens a local `tun0` file descriptor (`ParcelFileDescriptor`), configures per-app inclusion/exclusion when in `Selected` or `Exclude` mode, and sets the Android 10+ metered flag (`setMetered(true)`) when enabled.
   - Runs as a foreground service (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, subtype `local_vpn_bandwidth_control`) with localized live throughput and `Unlimited` / `Stop` actions.
2. **JNI Bridge (`NativeVpnEngine.kt` ↔ `vpn_engine.cpp`):**
   - Transfers the `tun0` fd into native C++ (`libspeedvpn.so`).
   - Exposes callbacks back into Kotlin for:
     - `protectSocket(fd)` → invokes `VpnService.protect(fd)` so upstream sockets bypass `tun0` cleanly (preventing routing loops).
     - `resolveConnectionUid(...)` → invokes `ConnectivityManager.getConnectionOwnerUid()` on Android 10+ (API 29+) to identify which installed app owns each TCP/UDP flow.
3. **Packet Shaping Pipeline (`vpn_engine.cpp` + `third_party/lwip/`):**
   - An **`epoll` event loop** reads raw IP packets from `tun0` and feeds them into the embedded **lwIP** TCP/IP stack (`third_party/lwip/`).
   - **Token Bucket Rate Pacing:** Enforces smooth byte-per-second caps globally and per-UID (`TokenBucketLimiter` logic mirrored natively in C++). Blocked apps (`0` limit rule) drop flows cleanly without leaking background traffic.
   - **Smart Video Streaming Data Saver:** Throttles high-bandwidth UDP/QUIC streaming bursts so adaptive-bitrate players (YouTube, TikTok) smoothly select lower resolutions instead of stalling.
   - **Telemetry Sampling:** Aggregates live download/upload bytes-per-second, active connection count, and session totals into `VpnStateHolder` at low overhead.

---

## 3. Lifecycle Resilience & Edge-Case Defenses

- **VPN Preemption (`onRevoke()`):** When another VPN app takes over Android's VPN slot, `SpeedControlVpnService.onRevoke()` immediately stops the native engine, releases `tun0`, resets `VpnStateHolder` to `Disconnected`, and stops the foreground service cleanly — avoiding race conditions or stuck "Active" UI states. `onDestroy()` enforces an additional safety reset.
- **Process & Config Changes:** All preferences survive process death in DataStore; active speed caps and per-app rules are hot-reloaded into the running native engine without tearing down the VPN tunnel.
- **R8 / Release Hardening:** JNI callback methods (`protectSocket`, `resolveConnectionUid`, native telemetry hooks) are explicitly preserved across R8 release optimization, and full NDK debug symbols (`debugSymbolLevel = "FULL"`) are embedded in release AABs.
