# SalahSL v1.1.0

**Release focus:** Prayer-time accuracy, dependable obligatory notifications, offline reliability, and a verified in-app update system.

> Sri Lanka only · English only · Android 7.0+ (API 24+)

## What's New

### Verified In-App Updates & Alerts
- **Remote version manifest:** Checks `version.json` on GitHub once every 24 hours on launch without affecting prayer-time responsiveness or offline viewing.
- **System update notifications:** Posts a clean alert on a dedicated **App Updates** channel when a newer release is available, opening directly into the update sheet.
- **Settings → App Updates:** Shows your installed version, latest release badge, last-checked time, and a one-tap **Check for updates** action.
- **Dual cryptographic verification:** Every downloaded APK is verified against **both** the manifest SHA-256 checksum **and** the installed app's signing certificate (plus matching package ID and monotonic version code) before launching Android's package installer.
- **Graceful error handling:** Handles offline checks, interrupted downloads, insufficient free storage, cancelled installations, and invalid APKs safely—automatically deleting any rejected download.

### Critical Prayer-Time & Reliability Fixes
- **Sunrise excluded from next prayer:** `Sunrise` stays visible in the daily timetable (`Fajr ends`), while the hero countdown and widget strictly track the **5 obligatory prayers** (`Fajr`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`).
- **Active prayer window (`Now`) indicator:** Today's timetable clearly distinguishes passed prayers, the active prayer window (`Now`), `Sunrise` (`Fajr ends`), and the upcoming obligatory prayer (`Next`).
- **On-demand GPS permission:** SalahSL no longer prompts for location permission automatically on first launch—GPS is requested only when you tap the location target button.
- **Rolling schedule range fix:** Fixed an off-by-one range in rolling schedule retrieval (`0 until daysCount`).
- **Pre-cache schedule validation:** Downloaded daily rows are validated for valid ISO dates, parseable times, and strict chronological ordering (`Fajr < Sunrise < Dhuhr < Asr < Maghrib < Isha`) before saving to Room.
- **Zero-migration upgrade:** Room database schema is unchanged for seamless v1.0.0 → v1.1.0 updates.

### Notifications & Widget Hardening
- **5 obligatory prayers only:** Prayer alert chips and alarm scheduling strictly cover `Fajr`, `Dhuhr`, `Asr`, `Maghrib`, and `Isha` (legacy `Sunrise` selections are filtered automatically).
- **Instant alarm rescheduling on zone change:** Switching ACJU regions (manual or GPS, online or offline) immediately cancels old zone alarms and reschedules the rolling 10-day queue.
- **Synchronous widget updates:** Reboot, clock/timezone, package-replace, alarm, and midnight-rollover receivers now await widget rendering inside `goAsync()`.

## Verification

Check the downloaded APK checksum against `SHA256SUMS.txt`:

```bash
sha256sum -c SHA256SUMS.txt
```
