# SalahSL — Sri Lanka Prayer Times

An offline-first, minimalist Android prayer times app for Sri Lanka built with **Kotlin** and **Jetpack Compose**, powered by official **ACJU (All Ceylon Jamiyyathul Ulama)** timetables.

![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-10B981?style=flat-square)
![Version](https://img.shields.io/badge/Release-v1.0.0-10B981?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-0F1412?style=flat-square)

---

## Features

- **Perpetual Annual ACJU Timetable:** Official ACJU calendar-day schedules repeat automatically across every year—including leap-year Feb 29 handling—with zero year lock-in.
- **Fixed Sri Lanka Time (`Asia/Colombo`):** Live countdowns and prayer timestamps stay anchored to Sri Lanka Standard Time (SLT), even while traveling abroad.
- **GPS District Matching:** On-demand foreground location detection maps your coordinates to the correct Sri Lankan ACJU zone across all 13 zones, with fast manual city/district search.
- **Minimalist Dark-Emerald UI:** OLED-friendly dark-emerald tonal hierarchy, tabular monospace numerals, light/system theme support, and optional Hijri calendar date with `±1d` moon-sighting offset.
- **Zero-Scroll Monthly Timetable:** Clean 5-prayer monthly table (with optional `+ Sunrise` toggle), Friday Jumu'ah highlights, floating *Jump to Today* pill, daily summary bottom sheet, and official ACJU PDF links.
- **12-Month Offline Sync:** Download all 12 months once into local Room storage for reliable offline access.
- **Local Prayer Alerts:** Rolling 10-day on-device scheduling via `AlarmManager` (with exact-alarm support, inexact fallback, pre-alert offsets, custom sound styles, and reboot/timezone restoration).
- **Home Screen Widget & Share Cards:** Glanceable 5-prayer Android widget and zero-permission square PNG share cards.

---

## Download & Install

1. Open the **[Releases](../../releases)** page and download the latest `SalahSL-v1.0.0*.apk`.
2. Open the APK on your Android device (Android 7.0 / API 24 or newer) and allow installation from your browser or file manager.

---

## Building from Source

### Prerequisites
- Android Studio Ladybug+ or JDK 21 + Android SDK (Compile SDK 36, Min SDK 24)

### Commands

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

### Automated GitHub Releases

Pushing a semantic version tag (e.g., `v1.0.0`) or manually triggering the **Release APK** workflow from the **Actions** tab automatically:
1. Runs the unit test suite.
2. Builds the APK (automatically signing a release APK when repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` are configured, or packaging an installable fallback APK if secrets are not yet set).
3. Publishes a GitHub Release with SHA-256 checksums and release notes.

---

## Data Source & Privacy

- Prayer schedules are sourced from the official **All Ceylon Jamiyyathul Ulama (ACJU)** timetables via [salahsl.vercel.app](https://salahsl.vercel.app).
- **Account-free & privacy-first:** No accounts, no background location tracking, and no third-party analytics.

---

## License

Licensed under the [MIT License](LICENSE).
