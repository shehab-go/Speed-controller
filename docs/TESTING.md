# Testing & Verification Guide

Speed Control VPN combines automated JVM unit tests, Jetpack Compose instrumentation tests, and real-network verification on Android devices/emulators.

---

## 1. Automated Unit Tests (`app/src/test/`)

Run all JVM unit tests locally:

```bash
./gradlew testDebugUnitTest
```

### Coverage
- **`TokenBucketLimiterTest.kt`:** Verifies token refill math, burst handling, rate pacing accuracy, zero-limit (unlimited) passthrough, and boundary conditions.
- **`SpeedModelsAndEncodingTest.kt`:** Verifies speed unit formatting (`Kbps` / `Mbps` / `Unlimited`), per-app rule serialization, and DataStore encoding/decoding invariants.

---

## 2. Instrumented & Compose UI Tests (`app/src/androidTest/`)

Run on a connected device or running emulator:

```bash
./gradlew connectedDebugAndroidTest
```

- **`SpeedScreensUiTest.kt`:** Verifies navigation between Dashboard, Apps, Profiles, and Settings, stepper interactions, and core UI state rendering.

---

## 3. Real-Device & Non-Happy-Path Verification Matrix

Before releases, the following end-to-end engineering scenarios are verified on an Android emulator/device:

| Suite | Scenarios Verified |
| --- | --- |
| **Real TCP Throttling** | Streaming real HTTP traffic through `tun0` at `1 Mbps`, `4 Mbps`, and `Unlimited` and verifying measured throughput matches target caps within tolerance. |
| **Network Transitions & Offline** | Switching Wi-Fi ↔ Mobile Data (Auto-Switch profile trigger), toggling Airplane Mode (`NetworkTransport.NONE`), and recovering cleanly without stuck indicators. |
| **VPN Lifecycle & Revocation** | Rapid Start/Stop stress cycles, revoking VPN permission via a competing VPN (`onRevoke()`), and verifying clean UI/service state recovery. |
| **Configuration & Theme Changes** | Portrait ↔ Landscape rotation (horizontal `WindowInsets`), Light ↔ Dark mode switching, and live runtime switching between English (`LTR`) and Arabic (`RTL`) across sheets, dialogs, and notifications. |
| **Accessibility & Scale** | `200%` system font scale layout inspection, merged switch semantics for TalkBack, and `48dp` touch target compliance. |

---

## 4. Static Analysis (Android Lint)

Run Android Lint checks locally (also executed automatically in GitHub Actions CI):

```bash
./gradlew lintDebug
```
