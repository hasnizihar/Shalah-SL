# SalahSL v1.1.1

Release focused on custom Athan prayer alerts, manual-location offline sync reliability, and Home Screen Widget readability.

## What's New
- **Athan Notification Sound Style:** Replaced **Short Chime** with **Athan** in **Settings → Notifications** (`Default | Athan | Silent`), backed by a dedicated Android notification channel playing the bundled Athan recording (testable via **Send Test Alert**).

## What's Fixed
- **Offline 12-Month Sync for Manually Selected Locations:** Fixed the `"prayer time location was not found"` error when downloading full-year offline schedules after picking a Sri Lankan region manually. Legacy fallback slugs are now automatically reconciled with live ACJU zone slugs and stored consistently across daily schedules, monthly views, and offline sync.
- **Home Screen Widget `am` / `pm` Formatting:** Replaced compact `a` / `p` suffixes in the 5-prayer widget strip with clear `am` / `pm` labels (for example, `5:02 am` and `12:08 pm` in 12-hour mode), paired with condensed auto-sizing typography so every prayer pill stays legible on a single line.
