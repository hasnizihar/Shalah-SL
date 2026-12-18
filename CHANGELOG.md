# Changelog

All notable changes to **SalahSL** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.2.1] - 2026-12-17

### Changed
- **Widget Robustness & My Salah Cleanup:** Fixed home screen widget metadata references to ensure reliable loading and refreshing, and removed the duplicate prayer timetable list from My Salah.

## [1.2.0] - 2026-12-17

### Added
- **Daily Muhasabah & Salah Streak (`My Salah`):** Private on-device prayer tracking for all 5 obligatory prayers (`On Time (Jamath)`, `Late (Qaza)`, `Missed`), active/best streak hero card with a daily progress ring, Weekly dot-matrix overview, Monthly Salah calendar heatmap, per-prayer breakdown, and optional Post-Isha Muhasabah reminder in Settings.

### Changed
- **Unified Minimalist Home Screen Widget:** Consolidated Next Salah countdown, 5-prayer strip, active streak, monthly streak count, and monthly completion progress bar into a single borderless dark-emerald widget; removed the separate streak widget and its duplicate Settings pin button.
- **Bottom-Sheet Prayer Status Picker:** Replaced inline expandable selector chips on both **Today** and **My Salah** with a rising Material 3 `ModalBottomSheet` vertical list (`On Time (Jamath)`, `Late (Qaza)`, `Missed`, `Clear Mark`), rendering a compact **Jamath** badge on prayer rows when marked On Time.
- **Gregorian-Only Calendar & My Salah Polish:** Completely removed the Hijri calendar system from Today, Monthly, share cards, widgets, Settings, and preferences; refined the **Today** shortcut pill sizing on My Salah; and removed the `"Begin Your Daily Muhasabah"` prompt card.

## [1.1.2] - 2026-12-15

### Fixed
- **In-App Update Installer Hijack Fix:** Switched in-app APK installation from generic `ACTION_VIEW` intents to Android's native `PackageInstaller` Session API (with a system-installer-pinned `ACTION_INSTALL_PACKAGE` fallback). Prevents third-party apps such as SHAREit or file managers from intercepting verified update APKs and opening corrupted temporary files instead of Android's system update dialog.

## [1.1.1] - 2026-12-14

### Changed
- **Athan Notification Sound Style:** Replaced **Short Chime** with **Athan** (`Default | Athan | Silent`), backed by a dedicated Android notification channel and bundled Athan audio resource. Existing users who previously selected Short Chime are safely migrated to Default, and the obsolete Short Chime channel is removed automatically.

### Fixed
- **Manual Location Offline Schedule Sync:** Fixed `"prayer time location was not found"` when tapping **Sync All 12 Months** after manually selecting an ACJU region. The location catalog now atomically replaces legacy seeded fallback slugs with canonical live ACJU slugs, automatically migrates saved legacy slugs, and retries once with a fresh catalog lookup if an API slug changes.
- **Home Screen Widget AM/PM Display:** Updated the 5-prayer widget strip in 12-hour mode to display clear lowercase `am` / `pm` suffixes (e.g., `5:02 am`, `12:08 pm`) instead of `a` / `p`, with condensed auto-sizing typography to prevent clipping on compact home screen grids.

## [1.1.0] - 2026-12-08

### Added
- **In-App APK Update System:** Checks `version.json` on GitHub (`main`) on a 24-hour launch throttle plus on-demand manual checks in **Settings → App Updates**.
- **New-Version Notifications & Sheet:** Dedicated `salahsl_app_updates` notification channel and dark-emerald `UpdateAvailableSheet` modal showing installed vs latest version, release notes, live download progress, and `Remind me later` dismissal (or required mode for mandatory updates).
- **Dual APK Verification:** Validates SHA-256 checksum, package ID, monotonic `versionCode`, and installed signing certificate before handing the APK to Android's package installer via `FileProvider`.
- **Current Prayer Window Indicator:** Today's schedule distinguishes active prayer (`Now`), upcoming obligatory prayer (`Next`), `Sunrise` (`Fajr ends`), and passed prayers, alongside cached vs synced freshness metadata.
- **Schedule Row Validation:** Added `DailyScheduleValidator` to verify non-blank slugs, matching calendar dates, parseable timestamps, and strict chronological order before persisting to Room.

### Changed
- **Mandatory-Only Next Prayer:** Excluded `Sunrise` from obligatory next-prayer selection on both Today hero countdown and Home Screen Widget while keeping it displayed in the timetable.
- **On-Demand GPS Permission:** Removed the automatic first-launch GPS permission prompt; location permission is now requested only when explicitly initiated by the user.
- **5 Obligatory Prayer Alerts:** Restricted notification chips and `AlarmManager` rolling scheduling (capped at 50 alarms) to `Fajr`, `Dhuhr`, `Asr`, `Maghrib`, and `Isha`.
- **Release Pipeline Hardening:** Removed automatic `main`-branch publishing and debug-keystore fallback from `.github/workflows/release.yml`. Releases require explicit `v*` tags or manual dispatch with permanent `upload` keystore secrets, and automatically update `version.json`.
- **Upgraded Documentation:** Refreshed `README.md` with architecture diagrams, update security details, ACJU zone coverage, and permanent signing setup instructions.

### Fixed
- Fixed off-by-one rolling schedule date retrieval (`0 until daysCount` instead of `0..daysCount`).
- Immediately cancel and reschedule rolling prayer alarms when switching ACJU zones manually or via GPS (including offline).
- Awaited Home Screen Widget updates synchronously inside broadcast receivers' `goAsync()` coroutines (`PrayerRescheduleReceiver` and `PrayerAlarmReceiver`).
- Dynamic `BuildConfig.VERSION_NAME` sent in API `User-Agent` header.

## [1.0.0] - 2026-12-07

### Added
- **Today Screen:** Live `Asia/Colombo` clock, ambient emerald hero countdown with prayer-window progress bar, merged location/GPS selector, unified 6-prayer schedule card, Hijri date display, copy schedule, and square PNG share card generator.
- **Monthly Screen:** Zero-horizontal-scroll monthly timetable, optional `+ Sunrise` toggle, Friday Jumu'ah highlight, floating *Jump to Today* button, tap-row daily summary bottom sheet, and official ACJU PDF links.
- **Perpetual Multi-Year Schedules:** Annual ACJU prayer data projects seamlessly across past and future years (including leap-year Feb 29 handling) across Today, Monthly, offline sync, notifications, and the home screen widget.
- **Offline 12-Month Sync:** Full annual timetable caching with Room and DataStore preferences.
- **GPS District Detection:** Multi-stage foreground Fused + native `LocationManager` detection resolving all 13 official Sri Lankan ACJU zones, plus searchable manual region picker.
- **Local Prayer Alerts:** Rolling 10-day on-device `AlarmManager` notifications with per-prayer toggles, pre-alert offsets (`0`, `5`, `15`, `30` min), sound styles, exact-alarm settings prompt, and automatic restoration on reboot, time change, timezone change, and app update.
- **Home Screen Widget:** Glanceable next-prayer countdown and 5-prayer strip widget with one-tap pinning support.
- **Minimalist Settings & Versioning:** Clean tonal settings cards, Hijri `±1d` moon-sighting offset, API health indicator, and dynamic app version footer (`v1.0.0`).
- **Release & CI Automation:** Custom dark-emerald adaptive launcher icon, hardened ProGuard/R8 rules, MIT license, and GitHub Actions CI + APK release workflows.
