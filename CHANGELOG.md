# Changelog

All notable changes to **SalahSL** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
