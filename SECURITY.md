# Security Policy

## Local-Only Threat Model

**Speed Control VPN** is architected as a **100% on-device local VPN bandwidth shaper**:
- No remote VPN servers, proxy endpoints, or telemetry backends exist in this codebase.
- All packet inspection, Token Bucket pacing, and per-app UID checks happen strictly inside device memory (`tun0` ↔ `libspeedvpn.so`).
- Upstream sockets are protected via `VpnService.protect(fd)` and routed directly through the user's physical network (Wi-Fi or Mobile Data).

---

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.x` (`main`) | Yes |

---

## Reporting a Vulnerability

If you discover a security issue — such as a memory safety issue in `app/src/main/cpp/vpn_engine.cpp`, a JNI boundary bug, a `VpnService` routing leak, or an unexpected permission escalation — **please do not open a public GitHub issue.**

Instead, please report it responsibly via one of the following private channels:
1. **GitHub Private Vulnerability Reporting** (Security tab → *Report a vulnerability* on this repository).
2. **Email:** `shehabadal9999@gmail.com` with the subject `[SECURITY] Speed Controller`.

### What to Include
- Description of the vulnerability and potential impact.
- Android version, device/emulator model, and steps to reproduce.
- Relevant logs or minimal proof-of-concept (please omit sensitive personal data).

We aim to acknowledge reports within **48 hours** and coordinate a verified fix and release before public disclosure.
