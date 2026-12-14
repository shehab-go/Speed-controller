# Privacy Policy for Speed Control VPN

**Effective Date:** November 17, 2026  
**Last Updated:** November 17, 2026  
**Application:** Speed Control VPN  
**Package Name:** `com.shehabgo.speedinternet`  
**Developer:** ShehabGo  

---

## 1. Introduction & Overview
ShehabGo ("we", "our", or "us") provides **Speed Control VPN**, an Android utility designed to help users manage their internet bandwidth, avoid data overage, and optimize mobile network performance.

We believe your privacy is fundamental. **Speed Control VPN operates 100% locally on your Android device.** We do not route your traffic through external servers, we do not log your online activities, and we do not sell or share any user data.

---

## 2. Compliance with Google Play VpnService Policy
Google Play requires apps utilizing Android's `VpnService` to document their usage and adhere to strict privacy safeguards:

1. **Purpose of VpnService:**
   Speed Control VPN uses Android's `android.net.VpnService` solely to establish a local, on-device virtual network interface (`tun0`). This allows our native traffic-shaping engine (powered by lwIP and Token Bucket rate pacing) to control upload and download data rates on a per-device and per-application basis.
2. **No Remote Proxy or VPN Servers:**
   The VPN tunnel is strictly local to your device. Packets sent by your apps are inspected and paced on-device, then dispatched directly to their authentic remote destinations via your default physical network (Wi-Fi or Mobile Data). We do not operate or route your traffic through any remote VPN proxy or intermediate servers.
3. **No Traffic Manipulation or Monetization:**
   Speed Control VPN never injects advertisements, redirects DNS requests to fraudulent servers, or tampers with packet payloads for financial gain.

---

## 3. Information We Collect and Process
* **Personal Data:** None. We do not require registration, accounts, names, phone numbers, or email addresses to use the app.
* **Browsing History & URLs:** None. We do not record the websites you visit, the content you access, or the services you use.
* **DNS Queries:** None. DNS requests are resolved normally by your network provider or custom DNS configuration and are never logged or altered.
* **Traffic Metrics:** Live download speed, live upload speed, session data consumption, and active flow counts are processed purely in device RAM (volatile memory) to power the real-time speedometer. These counters are reset upon session stop and never transmitted off your device.
* **Optional Built-In Speed Test:** Only when you explicitly tap **"Test Speed"**, the app performs a brief, data-capped HTTPS throughput check (Ping, Download, Upload) against Cloudflare's public speed-test endpoint (`speed.cloudflare.com`) to display your real-time speed on the gauge. No personal identifiers, accounts, or browsing history are sent.
* **App Preferences:** Your chosen speed caps, per-app limits, network profiles, and theme preferences are saved locally on your device via Android Jetpack DataStore.

---

## 4. Android Permissions & Justifications
Speed Control VPN requests only the minimum permissions necessary for its core bandwidth-shaping functionality:

* **`android.permission.BIND_VPN_SERVICE`:**  
  *Justification:* Mandatory system permission to create the local TUN interface for on-device bandwidth control.
* **`android.permission.FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`:**  
  *Justification:* Required under Android 14+ to maintain a stable, non-interrupted local shaping engine and display a real-time notification with live throughput and an instant stop control.
* **`android.permission.POST_NOTIFICATIONS`:**  
  *Justification:* Allows the app to display the ongoing foreground service notification showing current bandwidth limits and quick-toggle controls.
* **`android.permission.ACCESS_NETWORK_STATE`:**  
  *Justification:* Detects transitions between Wi-Fi and Mobile Data to automatically switch active speed profiles if enabled by the user.
* **`android.permission.INTERNET`:**  
  *Justification:* Used by Android socket APIs within the native engine to forward routed packets to their authentic internet destinations.

---

## 5. Third-Party Libraries & Tracking
* **Zero Advertising SDKs:** Speed Control VPN contains no ad networks (no AdMob, no Unity Ads, no Facebook Audience Network).
* **Zero Telemetry / Analytics SDKs:** Speed Control VPN contains no behavioral trackers (no Google Analytics for Firebase, no Flurry, no AppsFlyer).
* **Open Source Components:** The native packet-handling engine uses standard, audited open-source networking components (lwIP TCP/IP stack) compiled directly into the app binary with no external telemetry.

---

## 6. Data Security
Because all traffic analysis and speed limiting occur strictly in local memory on your device, your traffic never leaves your control. Any data processed by the local VPN engine is ephemeral and destroyed when connections close or when the VPN service is stopped.

---

## 7. Children's Privacy
Speed Control VPN does not knowingly collect or solicit any personal information from children under the age of 13. Since the app collects no personal information whatsoever, it is safe for all age groups.

---

## 8. Changes to This Privacy Policy
We may periodically update this Privacy Policy to reflect technical enhancements or regulatory updates. Any changes will be published with an updated "Last Updated" date. Continued use of the app signifies your acceptance of any revisions.

---

## 9. Contact Us
If you have questions, feedback, or concerns regarding this Privacy Policy or the security of Speed Control VPN, please contact:

* **Developer:** ShehabGo
* **Email:** shehabadal9999@gmail.com
* **Application:** Speed Control VPN (`com.shehabgo.speedinternet`)
