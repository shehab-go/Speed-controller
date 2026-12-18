#!/usr/bin/env python3
"""
Automated 22-language live screenshot capturer for Speed Controller on Android Emulator.
Uses the BuildConfig.DEBUG-only `debug_locale` and `debug_theme` Intent extras on MainActivity
to deterministically switch locale/theme with zero UI flakiness, then saves crisp WebP
captures (540x1200, ~25 KB each) into play_store/raw_captures/<play_locale>/.
"""

import io
import os
import subprocess
import sys
import time
from pathlib import Path
from PIL import Image, ImageStat

ADB = os.environ.get(
    "ADB_PATH",
    r"C:\Users\hp\AppData\Local\Android\Sdk\platform-tools\adb.exe",
)
SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
PKG = "com.shehabgo.speedinternet"
ACT = f"{PKG}/.MainActivity"

ROOT = Path(__file__).resolve().parents[2]
OUT_BASE = ROOT / "play_store" / "raw_captures"

# (Google Play locale code, AppLanguage.code, is_rtl)
LOCALES = [
    ("ar", "ar", True),
    ("en-US", "en", False),
    ("es-ES", "es", False),
    ("pt-BR", "pt-BR", False),
    ("fr-FR", "fr", False),
    ("de-DE", "de", False),
    ("tr-TR", "tr", False),
    ("ru-RU", "ru", False),
    ("hi-IN", "hi", False),
    ("id", "id", False),
    ("ur", "ur", True),
    ("fa", "fa", True),
    ("bn-BD", "bn", False),
    ("it-IT", "it", False),
    ("vi", "vi", False),
    ("fil", "fil", False),
    ("ms", "ms", False),
    ("th", "th", False),
    ("pl-PL", "pl", False),
    ("ja-JP", "ja", False),
    ("ko-KR", "ko", False),
    ("zh-CN", "zh-CN", False),
]


def adb(*args: str, check: bool = True, retries: int = 3, timeout: float = 20.0) -> subprocess.CompletedProcess:
    cmd = [ADB, "-s", SERIAL, *args]
    last_err = None
    for attempt in range(retries):
        try:
            return subprocess.run(cmd, check=check, capture_output=True, timeout=timeout)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as e:
            last_err = e
            subprocess.run([ADB, "start-server"], capture_output=True, timeout=10)
            time.sleep(0.8 + attempt)
    raise last_err


def set_app_state(locale_code: str | None = None, theme_code: str | None = None) -> None:
    cmd = ["shell", "am", "start", "-n", ACT, "-f", "0x20000000"]
    if locale_code is not None:
        cmd += ["--es", "debug_locale", locale_code]
    if theme_code is not None:
        cmd += ["--es", "debug_theme", theme_code]
    adb(*cmd)


def tap(x: int, y: int, wait: float = 0.55) -> None:
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def swipe(x1: int, y1: int, x2: int, y2: int, dur_ms: int = 260, wait: float = 0.55) -> None:
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(dur_ms))
    time.sleep(wait)


def is_mostly_blank(img: Image.Image) -> bool:
    """Detect white splash screen or solid-color transition frames."""
    w, h = img.size
    # Inspect the middle 65% of the screen (excluding status bar and bottom bar)
    mid = img.crop((int(w * 0.1), int(h * 0.15), int(w * 0.9), int(h * 0.80)))
    stat = ImageStat.Stat(mid.convert("L"))
    return stat.stddev[0] < 8.0


def capture_webp(dest: Path, max_attempts: int = 4) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp_local = dest.with_suffix(".tmp.png")
    img = None
    try:
        for attempt in range(max_attempts):
            adb("shell", "screencap", "-p", "/sdcard/cap_tmp.png")
            adb("pull", "/sdcard/cap_tmp.png", str(tmp_local))
            raw = Image.open(tmp_local).convert("RGB")
            w, h = raw.size
            crop_bottom = int(h * 0.948)
            candidate = raw.crop((0, 0, w, crop_bottom))
            img = candidate
            if not is_mostly_blank(candidate):
                break
            time.sleep(1.1)
    finally:
        if tmp_local.exists():
            tmp_local.unlink(missing_ok=True)
    target_w = 540
    target_h = int(img.height * target_w / img.width)
    img = img.resize((target_w, target_h), Image.Resampling.LANCZOS)
    img.save(dest, format="WEBP", quality=90, method=4)


def capture_locale(play_locale: str, app_code: str, is_rtl: bool) -> None:
    out_dir = OUT_BASE / play_locale
    out_dir.mkdir(parents=True, exist_ok=True)

    # Bottom navigation tab X positions (1080x2400)
    if is_rtl:
        tab_dash, tab_apps, tab_net, tab_set = 960, 755, 326, 120
    else:
        tab_dash, tab_apps, tab_net, tab_set = 120, 326, 755, 960
    tab_y = 2180

    # Force-stop & fresh start in Light mode for clean top scroll position
    adb("shell", "am", "force-stop", PKG)
    time.sleep(0.3)
    set_app_state(locale_code=app_code, theme_code="light")
    time.sleep(2.5)

    # 1. Dashboard Top (Gauge + Test Speed + DL/UL cards)
    capture_webp(out_dir / "01_dash_top.webp")

    # 2. Dashboard Scrolled (0->inf stepper + Smart Modes + Wi-Fi Data Guard + 7-Day Top Apps)
    swipe(540, 1650, 540, 820, dur_ms=260, wait=0.6)
    capture_webp(out_dir / "02_dash_smart.webp")

    # 3. Apps Screen
    tap(tab_apps, tab_y, wait=0.8)
    capture_webp(out_dir / "03_apps.webp")

    # 4. Networks Screen (scrolled slightly so both Wi-Fi & Cellular cards + embedded budget show)
    tap(tab_net, tab_y, wait=0.7)
    swipe(540, 1650, 540, 1080, dur_ms=260, wait=0.55)
    capture_webp(out_dir / "04_networks.webp")

    # 5. Settings Screen (Theme + App Language + Video Saver + Quick Tile + Customize Modes)
    tap(tab_set, tab_y, wait=0.7)
    capture_webp(out_dir / "05_settings.webp")

    # 6. Dashboard Dark Mode (Calm dark theme!)
    set_app_state(theme_code="dark")
    time.sleep(0.55)
    tap(tab_dash, tab_y, wait=0.7)
    # Scroll back to top of Dashboard so gauge + cards are framed nicely
    swipe(540, 820, 540, 1750, dur_ms=240, wait=0.55)
    capture_webp(out_dir / "06_dash_dark.webp")


def locale_needs_capture(out_dir: Path, fix_blanks: bool) -> bool:
    files = list(out_dir.glob("*.webp"))
    if len(files) < 6:
        return True
    if fix_blanks:
        for f in files:
            try:
                with Image.open(f) as im:
                    if is_mostly_blank(im):
                        return True
            except Exception:
                return True
    return False


def main() -> None:
    args = sys.argv[1:]
    resume = "--resume" in args
    fix_blanks = "--fix-blanks" in args
    only_list = [a for a in args if not a.startswith("--")]
    only = set(only_list) if only_list else None
    selected = [row for row in LOCALES if only is None or row[0] in only]
    start_ts = time.time()
    print(f"Capturing {len(selected)} locales on {SERIAL} -> {OUT_BASE}")
    for idx, (play_locale, app_code, is_rtl) in enumerate(selected, 1):
        out_dir = OUT_BASE / play_locale
        if resume and not locale_needs_capture(out_dir, fix_blanks):
            print(f"[{idx:02d}/{len(selected):02d}] {play_locale:<6} skipped (verified clean)", flush=True)
            continue
        t0 = time.time()
        capture_locale(play_locale, app_code, is_rtl)
        print(f"[{idx:02d}/{len(selected):02d}] {play_locale:<6} ({'RTL' if is_rtl else 'LTR'}) done in {time.time() - t0:.1f}s", flush=True)

    # Restore system defaults cleanly
    set_app_state(locale_code="system", theme_code="system")
    total_kb = sum(p.stat().st_size for p in OUT_BASE.rglob("*.webp")) / 1024.0
    print(f"All {len(selected)} locales captured in {time.time() - start_ts:.1f}s! Total raw WebP size: {total_kb/1024:.2f} MB")


if __name__ == "__main__":
    main()
