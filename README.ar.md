<div dir="rtl" align="center">

<a href="https://github.com/shehab-go/Speed-controller">
  <img src="store_assets/ar/feature_graphic_ar.png" alt="التحكم بالسرعة — تحكّم بسرعة الإنترنت 100% محلياً على جهازك" width="100%" />
</a>

<br />
<br />

# التحكم بالسرعة — Speed Control VPN

**تطبيق أندرويد مفتوح المصدر للتحكم الدقيق بسرعة الإنترنت وتحديد سرعة لكل تطبيق**
*مبني بـ Kotlin وJetpack Compose (Material 3) مع محرك شبكات أصلي `C++ / lwIP` — محلي 100% بدون خوادم وبدون سجلات.*

<p>
  <a href="https://github.com/shehab-go/Speed-controller/actions/workflows/android-ci.yml"><img src="https://github.com/shehab-go/Speed-controller/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-F26422.svg" alt="Apache 2.0" /></a>
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Native-C%2B%2B%20%7C%20NDK%20%7C%20lwIP-00599C?logo=cplusplus&logoColor=white" alt="C++ lwIP" />
  <img src="https://img.shields.io/badge/Privacy-100%25_On--Device-16A34A" alt="100% On-Device" />
</p>

<p>
  <a href="README.md">English</a> &nbsp;|&nbsp;
  <b>العربية (RTL)</b> &nbsp;|&nbsp;
  <a href="docs/ARCHITECTURE.md">المعمارية</a> &nbsp;|&nbsp;
  <a href="docs/DESIGN_SYSTEM.md">نظام التصميم</a> &nbsp;|&nbsp;
  <a href="docs/TESTING.md">الاختبارات</a> &nbsp;|&nbsp;
  <a href="PRIVACY_POLICY.md">سياسة الخصوصية</a>
</p>

</div>

---

<div dir="rtl">

## نبذة عن المشروع

**Speed Control VPN** أداة أندرويد مفتوحة المصدر تُعنى بالخصوصية أولاً، تتيح للمستخدم تحديد سرعة الإنترنت على مستوى الجهاز بالكامل، أو تخصيص سرعة مستقلة لكل تطبيق على حدة، أو التبديل التلقائي بين سرعات `Wi-Fi` وبيانات الجوال `4G/5G` — دون توجيه أي حزمة بيانات إلى خادم خارجي.

على عكس تطبيقات الـ VPN التقليدية، يعتمد التطبيق على واجهة `android.net.VpnService` محلية بالكامل (`tun0`) متصلة بمحرك أصلي مكتوب بـ **C++** يدمج حزمة **lwIP TCP/IP** وحلقة أحداث **`epoll`** وخوارزمية **Token Bucket** لتشكيل السرعة بدقة عالية على الجهاز مباشرة.

---

## استعراض الميزات

<table>
  <tr>
    <td align="center" width="25%">
      <img src="store_assets/ar/01_hero_live_gauge.png" alt="العداد الحي والتحكم الفوري" />
      <br /><sub><b>العداد الحي والتحكم الفوري</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/ar/02_tactile_stepper.png" alt="التحكم اللمسي متعدد المقياس" />
      <br /><sub><b>تدرّج دقيق من 300K حتى 100M</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/ar/03_per_app_control.png" alt="سرعة مستقلة لكل تطبيق" />
      <br /><sub><b>سرعة مخصّصة وحظر لكل تطبيق</b></sub>
    </td>
    <td align="center" width="25%">
      <img src="store_assets/ar/04_auto_profiles.png" alt="ملفات الشبكات التلقائية" />
      <br /><sub><b>تبديل تلقائي Wi-Fi / 5G</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="store_assets/ar/05_live_sparkline_notif.png" alt="حركة البيانات الحية والإشعار الفوري" />
      <br /><sub><b>منحنى حي وتحكم من الإشعارات</b></sub>
    </td>
    <td align="center" width="33%" colspan="2">
      <img src="store_assets/ar/06_video_saver_custom.png" alt="توفير بيانات الفيديو والحدود المخصصة" width="52%" />
      <br /><sub><b>توفير بيانات الفيديو ونسب الرفع المخصصة</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="store_assets/ar/07_privacy_dark_light.png" alt="الخصوصية المحلية والوضع الداكن" />
      <br /><sub><b>خصوصية 100% · فاتح وداكن</b></sub>
    </td>
  </tr>
</table>

---

## أبرز المميزات الهندسية

- **عداد سرعة حي ومراقبة لحظية:** عداد غير خطي (`0–100 Mbps`)، بطاقة مزدوجة للتنزيل والرفع، منحنى حركة بيانات حي (`Live Traffic`)، وعداد الاتصالات النشطة وإجمالي استهلاك الجلسة.
- **تحكم لمسي ذكي من 27 مرحلة:** يبدأ من `300 → 900 Kbps` (بزيادة `+100K`)، ثم `1 → 10 Mbps` (بزيادة `+1M`)، ثم `20 → 100 Mbps` (بزيادة `+10M`)، وصولاً إلى `∞ مفتوح`.
- **سرعة مستقلة لكل تطبيق (أندرويد 10+):** تحديد هوية التطبيق صاحب كل اتصال عبر `ConnectivityManager.getConnectionOwnerUid` لفرض حد سرعة مخصص أو حظر الإنترنت التام بدون صلاحيات Root.
- **ملفات شبكات تلقائية:** تبديل فوري بين حد سرعة `Wi-Fi` وحد `بيانات الجوال` بمجرد تغيّر الشبكة النشطة.
- **توفير بيانات بث الفيديو (QUIC):** كبح ذكي لدفقات الفيديو العالية في يوتيوب وتيك توك لخفض الدقة تلقائياً ومنع استنزاف الباقة، مع تمييز الشبكة كمحدودة (`Metered`).
- **توطين كامل للغتين العربية والإنجليزية:** تبديل فوري بين العربية (`RTL`) والإنجليزية (`LTR`) في جميع الشاشات، النوافذ المنبثقة، الإشعارات، وبلاطة الإعدادات السريعة (`Quick Settings Tile`).

---

## التشغيل والبناء محلياً

```bash
git clone https://github.com/shehab-go/Speed-controller.git
cd Speed-controller

# تشغيل اختبارات الوحدة
./gradlew testDebugUnitTest

# بناء نسخة التطوير (Kotlin + Compose + C++ lwIP)
./gradlew assembleDebug
```

> للمزيد من التفاصيل التقنية والمعمارية، راجع: **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** و**[docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md)** و**[docs/TESTING.md](docs/TESTING.md)**.

---

## الرخصة والخصوصية

- مرخّص بموجب **Apache License 2.0** — راجع ملف [LICENSE](LICENSE) وإسنادات المكتبات في [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
- التطبيق محلي بالكامل ولا يجمع أي بيانات شخصية أو سجلات تصفح — راجع [PRIVACY_POLICY.md](PRIVACY_POLICY.md) و[SECURITY.md](SECURITY.md).

</div>
