<div align="center">

# SalahSL

**Official Sri Lanka Prayer Times for Android**

*Minimalist · Offline-First · Account-Free · Powered by ACJU Timetables*

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024)-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/hasnizihar/Shalah-SL/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-0F766E?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![CI](https://img.shields.io/github/actions/workflow/status/hasnizihar/Shalah-SL/ci.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/hasnizihar/Shalah-SL/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/hasnizihar/Shalah-SL?style=for-the-badge&color=10B981&label=v1.2.1)](https://github.com/hasnizihar/Shalah-SL/releases)
[![License](https://img.shields.io/badge/License-MIT-0F1412?style=for-the-badge)](LICENSE)

[Download APK](https://github.com/hasnizihar/Shalah-SL/releases) · [Changelog](CHANGELOG.md) · [v1.2.1 Release Notes](docs/RELEASE_NOTES_v1.2.1.md) · [Architecture](#architecture) · [Update Security](#in-app-update-security-model) · [Build Guide](#building-from-source)

</div>

---

## Why SalahSL?

**SalahSL** is a focused, English-only Android prayer-times companion crafted specifically for **Sri Lanka**. Rather than approximating times with generic astronomical formulas or bloating the experience with accounts, ads, and trackers, SalahSL caches official **All Ceylon Jamiyyathul Ulama (ACJU)** timetables locally on your device and anchors every countdown to **Sri Lanka Standard Time (`Asia/Colombo`)**.

---

## Feature Highlights

| Area | What You Get |
| :--- | :--- |
| **Today Screen** | Live `Asia/Colombo` clock, ambient dark-emerald hero countdown strictly tracking the **5 obligatory prayers** (`Fajr`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`), active prayer **`Now`** pill, `Sunrise` (`Fajr ends`) reference row, elapsed-window progress bar, and post-Isha rollover to tomorrow's real Fajr. |
| **Monthly Timetable** | Zero-horizontal-scroll monthly grid with optional **`+ Sunrise`** toggle, Friday Jumu'ah highlights, floating *Jump to Today* pill, tap-row daily summary sheet, and official ACJU PDF source links. |
| **Perpetual Annual Sync** | Official ACJU day-of-year timetables project seamlessly across past and future years (including leap-year Feb 29 handling). Download all 12 months once into Room for full offline reliability. |
| **Reliable Local Alerts** | Rolling 10-day on-device `AlarmManager` scheduling for the **5 obligatory prayers** (up to 50 pending alarms), pre-alert offsets (`0`, `5`, `15`, `30` min), sound styles (*Default*, *Short Chime*, *Silent*), instant rescheduling on zone change, and automatic recovery across reboots, clock changes, timezone changes, and app updates. |
| **On-Demand GPS & Manual Picker** | Zero automatic permission prompts on first launch. Request foreground GPS only when you tap detect, or search any Sri Lankan district/city manually across all **13 official ACJU zones**. |
| **Verified In-App Updates** | Checks `version.json` every 24 hours (plus manual **Settings → App Updates**), notifies via a dedicated channel, streams the release APK with free-space checks, verifies **both SHA-256 checksum and signing certificate**, and launches Android's package installer. |
| **Daily Muhasabah (`My Salah`)** | Private on-device tracker for all 5 obligatory prayers via a rising bottom-sheet picker (`On Time (Jamath)` with a **Jamath** row badge, `Late (Qaza)`, `Missed`), streak hero card with completion ring, Weekly dot-matrix & Monthly calendar heatmaps, and optional Post-Isha reminders. |
| **Widget & Share Cards** | Unified minimalist home screen widget combining Next Salah countdown, borderless 5-prayer strip, active & monthly streak counts, and monthly progress bar (one-tap pin supported on Android 8+), plus zero-permission square PNG share cards and plain-text copy. |
| **Gregorian Dates & Themes** | Clean Gregorian dates, `12h`/`24h` time format toggle, and adaptive OLED dark, light, or system themes using tabular monospace numerals. |

---

## Official ACJU Zone Coverage (All 13 Zones)

SalahSL covers every district in Sri Lanka mapped to the official ACJU regional timetable zones:

| Zone | Covered Districts / Major Cities |
| :--- | :--- |
| `colombo` | Colombo, Dehiwala, Mount Lavinia, Gampaha, Kalutara, Negombo |
| `kandy` | Kandy, Matale, Nuwara Eliya, Peradeniya, Gampola |
| `galle` | Galle, Matara, Hambantota, Weligama |
| `batticaloa` | Batticaloa, Kattankudy, Ampara, Kalmunai, Sainthamaruthu |
| `trincomalee` | Trincomalee, Kinniya, Mutur |
| `jaffna` | Jaffna, Kilinochchi, Mullaitivu, Mannar, Vavuniya |
| `kurunegala` | Kurunegala, Puttalam, Chilaw, Kuliyapitiya |
| `anuradhapura` | Anuradhapura, Polonnaruwa |
| `badulla` | Badulla, Monaragala, Bandarawela |
| `ratnapura` | Ratnapura, Kegalle, Balangoda, Mawanella |
| `mannar` / `vavuniya` / `puttalam` | Seeded fallback + live sync from ACJU zone registry |

---

## Architecture

SalahSL uses a clean, modular **MVVM + Offline-First Repository** architecture with Jetpack Compose, Room, DataStore, and zero background cloud dependencies.

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                        Jetpack Compose UI Layer                         │
│   TodayScreen · MonthlyScreen · SettingsScreen · UpdateAvailableSheet   │
│                     Home Screen Widget (RemoteViews)                    │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ StateFlow<UiState>
┌───────────────────────────────────▼─────────────────────────────────────┐
│                             SalahSlViewModel                            │
│   1s Asia/Colombo Ticker · Zone Switching · 24h Update Check Throttle   │
└──────────────┬───────────────────────────────────────┬──────────────────┘
               │                                       │
┌──────────────▼──────────────────┐     ┌──────────────▼──────────────────┐
│        PrayerRepository         │     │        AppUpdateManager         │
│  · DailyScheduleValidator       │     │  · Moshi VersionManifestParser  │
│  · YearSyncValidator            │     │  · UpdatePolicyEvaluator        │
│  · PerpetualScheduleProjector   │     │  · StatFs Free-Space Guard      │
│  · 429 Rate-Limit Backoff       │     │  · ApkSignatureVerifier         │
└───────┬────────────────┬────────┘     └───────┬────────────────┬────────┘
        │                │                      │                │
┌───────▼──────┐  ┌──────▼───────┐      ┌───────▼──────┐  ┌──────▼────────┐
│ Room + Prefs │  │  ACJU REST   │      │ version.json │  │ FileProvider  │
│  DataStore   │  │     API      │      │ (GitHub Raw) │  │  → Installer  │
└──────────────┘  └──────────────┘      └──────────────┘  └───────────────┘
        │
┌───────▼─────────────────────────────────────────────────────────────────┐
│             On-Device Notification & Receiver Subsystem                 │
│   PrayerNotificationPlanner (5 obligatory prayers, max 50 alarms)       │
│   PrayerNotificationScheduler · PrayerAlarmReceiver · RescheduleReceiver│
└─────────────────────────────────────────────────────────────────────────┘
```

---

## In-App Update Security Model

Because SalahSL is distributed directly via GitHub Releases, every update is strictly verified before Android's package installer is ever invoked:

```text
version.json (HTTPS) ─▶ Moshi Strict Parser ─▶ Version & Mandatory Policy
                                                          │
   Delete immediately ◀── Any Check Fails ◀───────────────▼
                                          Stream APK to cache/updates/
                                          (StatFs headroom check + cancel)
                                                          │
                                                          ▼
                                            1. SHA-256 digest == manifest
                                            2. packageName == installed
                                            3. versionCode >= manifest
                                            4. Signing cert == installed app
                                                          │
                                                          ▼
                                       FileProvider URI → System Installer
                                        (User approves installation via OS)
```

- **Fail-safe isolation:** Network errors or malformed manifests during background checks fail silently and **never** interrupt prayer schedules or alarms.
- **No silent installs:** Android always presents the native system confirmation sheet. On Android 8+, SalahSL guides the user through *"Install unknown apps"* permission only when required.
- **Mandatory support:** Setting `"mandatory": true` or raising `"minSupportedVersionCode"` in `version.json` displays a non-dismissible update sheet for critical fixes.

---

## Download & Install

1. Open the **[GitHub Releases](https://github.com/hasnizihar/Shalah-SL/releases)** page.
2. Download the latest `SalahSL-v*.apk` (Android 7.0 / API 24 or newer).
3. *(Optional)* Verify integrity locally:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
4. Open the APK on your device and approve installation. Subsequent releases can be updated directly inside **Settings → App Updates**.

---

## Building from Source

### Prerequisites

- **JDK 21** (required by AGP 9.1 and Robolectric SDK 36)
- **Android SDK** (`compileSdk 36.1`, `targetSdk 36`, `minSdk 24`)
- Android Studio Ladybug+ (optional, CLI works out of the box)

### Common Commands

```bash
# Run full unit test suite (pure JVM + Robolectric)
./gradlew :app:testDebugUnitTest

# Run pure JVM logic tests only (fast, no Android SDK download)
./gradlew :app:testDebugUnitTest \
  --tests "com.example.ColomboTimeEngineTest" \
  --tests "com.example.PrayerNotificationPlannerTest" \
  --tests "com.example.PerpetualScheduleProjectorTest" \
  --tests "com.example.DailyScheduleValidatorAndUpdateTest"

# Build debug APK
./gradlew :app:assembleDebug
```

---

## Release Signing & Publishing (Maintainers)

Automated releases in [`.github/workflows/release.yml`](.github/workflows/release.yml) run **only** on explicit semantic version tags (`v*`) or manual **workflow_dispatch**—never on routine `main` pushes.

> **Important:** `app/build.gradle.kts` requires **`keyAlias = "upload"`**. Use the **same permanent keystore** for every release so Android allows in-place upgrades and SalahSL's signing-certificate check passes automatically.

### 1. Generate a Permanent Upload Keystore (Once)

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias upload
```

Store `my-upload-key.jks` securely offline—**never commit it to git**.

### 2. Configure GitHub Repository Secrets

Encode the keystore to Base64:

```bash
base64 -w 0 my-upload-key.jks   # Linux
base64 -i my-upload-key.jks     # macOS
```

Add these secrets under **Settings → Secrets and variables → Actions**:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded contents of `my-upload-key.jks` (must contain alias `upload`) |
| `STORE_PASSWORD` | Keystore store password |
| `KEY_PASSWORD` | Private key password for alias `upload` |

### 3. Publish a Release

```bash
git tag v1.2.1
git push origin v1.2.1
```

The workflow will validate the keystore & `upload` alias, run `:app:testDebugUnitTest`, build the signed `:app:assembleRelease` APK, generate `SHA256SUMS.txt`, publish the GitHub Release, and automatically commit the updated `version.json` manifest to `main`.

> **Note on Google Play:** If you later package a Google Play variant, omit `REQUEST_INSTALL_PACKAGES` from `AndroidManifest.xml` and replace the direct APK updater with Play In-App Updates.

---

## Tech Stack

- **UI:** Jetpack Compose, Material Design 3, adaptive `NavigationBar` / `NavigationRail`, Edge-to-Edge insets
- **Persistence:** Room (SQLite) for annual timetables + Jetpack DataStore (Preferences)
- **Networking & Parsing:** Retrofit 2, OkHttp 4, Moshi (`JsonReader`)
- **Concurrency:** Kotlin Coroutines & `StateFlow` / `Flow`
- **Scheduling & System:** `AlarmManager` (exact + inexact fallback), `BroadcastReceiver`, `AppWidgetProvider`, `FileProvider`, `FusedLocationProviderClient` + `LocationManager`
- **Testing:** JUnit 4, Coroutines Test, Robolectric, Compose UI Testing

---

## Data Source & Privacy

- **Official Timetable Source:** All Ceylon Jamiyyathul Ulama (**ACJU**) Sri Lanka via [salahsl.vercel.app](https://salahsl.vercel.app).
- **Zero accounts & zero tracking:** No login, no analytics SDKs, no ads, and no background location polling.
- **Least-privilege location:** Foreground GPS coordinates are sent strictly when you tap the detect button to resolve your ACJU district zone.

---

## License

Released under the [MIT License](LICENSE).
