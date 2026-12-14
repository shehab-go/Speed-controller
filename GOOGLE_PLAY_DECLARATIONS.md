# Google Play Console Submission Guide & Declarations
## Speed Control VPN (`com.shehabgo.speedinternet`)

This document contains the exact answers, selections, and text to use when submitting **Speed Control VPN** in the **Google Play Console**.

---

### Section 1: VPN Service Declaration (إعلان خدمة VPN)
Navigate to: **App content** -> **VPN Service**

#### Question 1: What is the primary purpose of your app that requires VpnService?
* **Select:** `Network management / Bandwidth optimization` (or `Data saver / device management`)

#### Question 2: Describe how your app uses VpnService (Provide a clear explanation for reviewers)
* **Copy and paste this text:**
```text
Speed Control VPN is a local bandwidth management and data saving utility. It uses Android's VpnService exclusively to create an on-device local virtual network interface (TUN). 

Using an embedded native lwIP TCP/IP stack and Token Bucket rate-pacing algorithm, the app throttles upload and download speeds locally according to the user's selected speed limits (e.g. 300 Kbps, 1 Mbps, 4 Mbps). 

Important security and privacy notes:
1. 100% On-Device: No remote VPN proxy or external servers are involved. Packets are rate-shaped locally on the phone and dispatched directly to their authentic remote destinations.
2. Zero Logging: No URLs, IPs, personal information, or packet contents are collected, stored, or transmitted.
3. User In Control: The app presents a clear, prominent disclosure before requesting VPN permissions, and provides a continuous foreground notification with real-time throughput metrics and an instant stop control.
```

#### Question 3: Does your app connect to a remote VPN server?
* **Select:** `No (Local VPN only)`

#### Question 4: Does the app collect, log, or share user traffic?
* **Select:** `No`

#### Question 5: Does the app manipulate traffic for advertising or monetization?
* **Select:** `No`

#### Question 6: Video Demonstration Link (رابط فيديو توضيحي)
* Google Play reviewers require a link to a short (30-60 second) YouTube unlisted video showing:
  1. Opening the app on a fresh install.
  2. Tapping the "Start Speed Control" button.
  3. The **Prominent Disclosure dialog** appearing *before* the system VPN dialog.
  4. Accepting the disclosure, then accepting the Android system VPN dialog.
  5. The VPN connecting with the persistent notification showing live speeds.
  6. Opening a browser (fast.com) demonstrating the speed limit in action.
  7. Tapping "Stop Control" to disconnect.

---

### Section 2: Foreground Service (FGS) Declaration (Android 14+)
Navigate to: **App content** -> **Foreground Service permissions** -> **specialUse**

#### FGS Subtype:
* **Value:** `local_vpn_bandwidth_control` (must match `AndroidManifest.xml`)

#### Justification for using `specialUse` FGS:
* **Copy and paste this text:**
```text
The app runs a continuous local network traffic-shaping engine that must remain active in the background while the user browses the web or uses other applications. 

The foreground service maintains the local TUN file descriptor and operates the native epoll loop that paces TCP and UDP datagrams to enforce the user's requested bandwidth caps. 

A persistent foreground service notification is required by policy to inform the user of active traffic shaping, display real-time download and upload speeds, and provide an immediate one-tap stop action.
```

---

### Section 3: Data Safety (أمان البيانات)
Navigate to: **App content** -> **Data safety**

* **Does your app collect or share any of the required user data types?**  
  *Select:* **No** (The app collects zero personal data, zero device IDs, zero location, and zero traffic data).
* **Is all of the user data collected by your app encrypted in transit?**  
  *Select:* **Yes** (or N/A: no data collected).
* **Do you provide a way for users to request that their data is deleted?**  
  *Select:* **Yes** (or N/A: no data collected).

---

### Section 4: Privacy Policy URL (رابط سياسة الخصوصية)
Navigate to: **App content** -> **Privacy policy**

* Host the provided `privacy_policy.html` on your domain or GitHub Pages (e.g. `https://yourusername.github.io/speedinternet-privacy/` or `https://shehabgo.com/privacy-policy`).
* Paste the public URL into the field.

---

### Section 5: Pre-Submit Production Checklist (قائمة التحقق التنفيذية قبل الإرسال)

#### 1. Release Upload Keystore & Signed AAB
1. Generate a private upload keystore outside version control (never commit `*.jks` or `keystore.properties`):
   ```powershell
   keytool -genkey -v -keystore upload-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Create `keystore.properties` in the project root (already ignored by `.gitignore`):
   ```properties
   storeFile=upload-keystore.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=upload
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Build the optimized, R8-shrunk Android App Bundle with full NDK debug symbols:
   ```powershell
   .\gradlew.bat bundleRelease
   ```
4. Verify the output bundle at `app/build/outputs/bundle/release/app-release.aab` (Google Play automatically ingests the embedded `BUNDLE-METADATA/com.android.tools.build.debugsymbols` for `libspeedvpn.so`).

#### 2. Privacy Policy Hosting & Contact Email
- [ ] Publish `privacy_policy.html` on a permanent **HTTPS** URL (GitHub Pages / Cloudflare Pages / custom domain) returning HTTP `200 OK` without login or redirect walls.
- [ ] Verify that `shehabadal9999@gmail.com` (referenced in `privacy_policy.html` and in-app policy text) is active and monitored.
- [ ] Paste the exact HTTPS URL in **Play Console -> App content -> Privacy policy** and **Store settings -> Store listing contact details**.

#### 3. Reviewer Demonstration Video (Mandatory for `VpnService` + `FGS specialUse`)
- [ ] Record a 30–60 second screen capture on a fresh install showing:
  1. Launching **Speed Control VPN**.
  2. Tapping **Start Speed Control**.
  3. The **Prominent Disclosure dialog** appearing *before* the Android system VPN prompt.
  4. Tapping **Allow & Continue**, then tapping **OK** on the Android VPN dialog.
  5. Status changing to **Speed Control Active**, the system VPN key icon, and the persistent notification showing limits + stop action.
  6. Opening `fast.com` in Chrome to confirm the bandwidth cap works.
  7. Tapping **Stop Control** to disconnect cleanly.
- [ ] Upload to YouTube as **Unlisted** (not Private) and paste the link in both the **VPN Service** and **Foreground Service (`specialUse`)** declaration forms.

#### 4. Testing & Rollout Strategy
- [ ] Test the signed **Release** build (with R8 enabled) on a physical device: start/stop VPN 10x rapidly, switch Wi-Fi ↔ Cellular, verify per-app speed cap works (confirms JNI `protectSocket` & `resolveConnectionUid` survive R8).
- [ ] If publishing from a personal Play Console account created after Nov 2023, complete **Closed Testing** (minimum 12 opted-in testers continuously for 14 days) before applying for Production access.
- [ ] Launch to Production using **Staged Rollout** (`10%` -> `50%` -> `100%`) while monitoring **Android Vitals** (crash rate `< 1.09%`, ANR rate `< 0.47%`).
