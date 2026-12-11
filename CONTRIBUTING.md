# Contributing to Speed Control VPN

Thank you for your interest in contributing to **Speed Control VPN**! Contributions that improve native engine performance, Compose UI polish, accessibility, localization, or test coverage are very welcome.

---

## Development Setup

1. Fork and clone the repository:
   ```bash
   git clone https://github.com/<your-username>/Speed-controller.git
   cd Speed-controller
   ```
2. Open in **Android Studio** (Meerkat / Narwhal or newer) with **JDK 17**.
3. Ensure **Android NDK `30.0.16248370`** and **CMake `3.22.1`** are installed via *SDK Manager → SDK Tools*.
4. Verify your local environment builds and passes unit tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug lintDebug
   ```

---

## Engineering Guidelines

- **Unidirectional Data Flow (UDF):** Keep low-level composables stateless; hoist state to screen-level root composables and expose immutable `@Immutable`/`@Stable` UI state classes via `StateFlow`.
- **Material 3 Tokens:** Use `MaterialTheme.colorScheme`, `MaterialTheme.typography`, and `MaterialTheme.shapes` — avoid hardcoding raw hex colors or fixed dimensions inside leaf components.
- **Bilingual & RTL Parity:** Any user-facing string added to `app/src/main/res/values/strings.xml` must also include an Arabic translation in `app/src/main/res/values-ar/strings.xml`, and layouts must mirror cleanly in RTL.
- **Accessibility:** Maintain minimum `48×48dp` interactive touch targets, meaningful `contentDescription` / merged semantics, and clean layout up to `200%` font scale.
- **Zero External Tracking:** Do not introduce analytics, ad networks, or remote telemetry SDKs.
- **Never Commit Secrets:** Do not commit keystores (`*.jks`, `*.keystore`, `key-store`), `keystore.properties`, or `local.properties`.

---

## Submitting a Pull Request

1. Create a focused feature or fix branch from `main` (e.g., `fix/vpn-revoke-cleanup` or `feat/per-app-search`).
2. Write or update unit tests in `app/src/test/` when changing pacing logic, models, or repositories.
3. Run `./gradlew testDebugUnitTest assembleDebug lintDebug` locally before pushing.
4. Open a Pull Request filling out the checklist in `.github/PULL_REQUEST_TEMPLATE.md` (include light/dark or RTL screenshots for UI changes).
