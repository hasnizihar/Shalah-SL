# SalahSL Prayer Times Mobile App Implementation Plan

Detailed engineering and product plan for building a cross-platform mobile application (iOS & Android) backed by the production SalahSL REST API (`https://salahsl.vercel.app`) and following the [SalahSL UI/UX Theme Specification](./UI_UX_THEME.md).

---

## 1. Product Goals & User Experience

Build a lightweight, offline-resilient Sri Lanka Prayer Times mobile app that works instantaneously on launch—even on slow cellular connections or offline in rural areas—while automatically keeping location and schedules synced with the API.

### Core User Features
1. **Automatic & Manual Sri Lanka Location Setup:**
   - One-tap GPS detection mapping device coordinates (`lat`, `lng`) to the exact ACJU region + District / DS division.
   - Searchable bottom-sheet picker across all **13 regions** (searchable by district name, city/zone, or slug).
2. **Daily View (Home Screen):**
   - Current date (`Asia/Colombo`), live Sri Lanka time, and upcoming prayer focal banner with live countdown.
   - Exact tomorrow Fajr fetch/lookup after Isha (`Today's prayers complete · Tomorrow`).
   - All 6 ACJU timings (`Fajr`, `Sunrise`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`) with `12h` / `24h` preference.
   - One-tap **Copy day times** and native **Share** sheet (`Share.share`) for WhatsApp/messaging.
3. **Monthly Table View:**
   - Full-month scrollable timetable for any available month/year, highlighting `Today` and subtly tinting `Fri` (Jumu'ah).
   - Direct link to open/download the ACJU monthly source PDF.
4. **Offline Caching & Local Prayer Notifications (Mobile-Only Value):**
   - Cache monthly timetables locally so opening the app offline shows today's and tomorrow's times with zero network dependency.
   - Configurable local notifications (Adhan alert, silent notification, or 10/15/30 min pre-prayer reminder) scheduled from cached ACJU times.
5. **Home Screen & Lock Screen Widgets (Phase 2/3):**
   - Compact Today widget displaying next prayer + remaining time and full 5-prayer strip.

---

## 2. Recommended Tech Stack

| Layer | Choice | Rationale |
| --- | --- | --- |
| **Framework** | **React Native + Expo SDK (TypeScript)** | Shares TypeScript types, `Asia/Colombo` calculation logic, formatting utilities (`formatTimeDisplay`, `getNextPrayer`, `formatDailyPrayerTimesText`), and color tokens from the existing [web codebase](../acju-prayer-times-docs/lib/prayer-times.ts); native builds via EAS for iOS & Android. |
| **Navigation** | **Expo Router** (file-based tabs) | Clean 3-tab shell (`Today`, `Monthly`, `Settings`) + modal sheet for Location Selector. |
| **Styling / UI** | **NativeWind v4** or typed `StyleSheet` tokens | Maps 1:1 with tokens documented in [UI_UX_THEME.md](./UI_UX_THEME.md) (`light` & `dark` automatic system theme + manual override). |
| **Local Storage / Cache** | **react-native-mmkv** (or **expo-sqlite**) + **AsyncStorage** fallback | Synchronous fast reads on startup (<5ms) so today's times render before the first frame completes. |
| **Geolocation** | **expo-location** | Coarse/balanced accuracy (`Accuracy.Balanced`) is plenty for district/DS division resolution and saves battery. |
| **Notifications** | **expo-notifications** | Local scheduled notifications (no push server or user account required). |
| **Clipboard & Share** | **expo-clipboard** + React Native `Share` | Native copy toast & system share sheet. |
| **Testing** | **Jest** + **React Native Testing Library** + **Maestro** (E2E) | Shares pure-function test coverage with backend date/timezone rules. |

*(Note: If your team prefers **Flutter**, keep the exact same API contract, offline-first cache schema, `Asia/Colombo` math, and token hex palette from Section 6 of `UI_UX_THEME.md`.)*

---

## 3. API Integration Contract

**Production Base URL:** `https://salahsl.vercel.app` (defined in [openapi.yaml](../openapi.yaml)).

### Endpoint Usage Matrix

| Mobile Need | Endpoint | Rate Limit | Cache Header | Usage Strategy |
| --- | --- | --- | --- | --- |
| System health / years check | `GET /api/v1/health` | `300/min` | `no-store` | Check `available_years` periodically to discover when new year schedules (e.g., `2027`) go live. |
| Region list | `GET /api/v1/locations` | `300/min` | `max-age=86400` | Fetch once on install & refresh every 7 days; cache locally for offline district search. |
| GPS to region | `GET /api/v1/locations/resolve?lat=&lng=` | `100/min` | `no-store` | Resolve device GPS to `data.resolved.acju_location.slug` + district/DS label. |
| Today's schedule (by GPS) | `GET /api/v1/prayer-times/today?lat=&lng=` | `100/min` | `max-age=300` | Optional combined first-launch GPS shortcut. |
| Today's schedule (by slug) | `GET /api/v1/prayer-times/today?location=` | `100/min` | `max-age=300` | Quick single-day sync fallback if monthly cache misses. |
| Single date (tomorrow Fajr) | `GET /api/v1/prayer-times/:slug/:date` | `30/min` | `max-age=86400` | Fallback if current month's cache does not cover tomorrow (e.g., month boundary). |
| **Primary Sync (Month)** | `GET /api/v1/prayer-times/:slug/:year/:month` | **`30/min`** | **`max-age=604800`** | **Core offline cache payload:** 1 request fetches all 28–31 days + `meta.source.document.file_url`. |
| Date range batch | `GET /api/v1/prayer-times/:slug?from=&to=` | `30/min` | `max-age=86400` | Optional 1-request full-year sync (`from=2026-01-01&to=2026-12-31`, max `366` days per API validation). |

### Error Handling Rules

| HTTP | `error.code` | Mobile Behavior |
| --- | --- | --- |
| `400` | `LOCATION_OUTSIDE_SRI_LANKA` | Inform user GPS is outside Sri Lanka; offer manual Sri Lankan region picker and keep previously cached Sri Lankan region usable if travelling abroad. |
| `404` | `ACJU_LOCATION_UNRESOLVED` | Coordinates inside bounding area couldn't resolve (e.g. offshore/lagoon); prompt manual zone selection. |
| `404` | `DATA_NOT_AVAILABLE` | Show friendly year-boundary notice (e.g., if `2027` schedules aren't published yet); allow browsing cached past months and offer manual retry. |
| `429` | `RATE_LIMIT_EXCEEDED` | Respect rate limit: fall back to cached monthly data silently and apply exponential backoff (skip background sync for 60s). |

---

## 4. Offline-First Caching & Sync Architecture

Because `/prayer-times/:slug/:year/:month` has a `30 req/min` limit and monthly schedules are static once published (`Cache-Control: max-age=604800`):

1. **Primary Sync Pattern (Monthly + Next Month):**
   - When the user picks or detects a `slug`, fetch **this month** (`/prayer-times/:slug/:YYYY/:MM`) and—if within the last 5 days of the month or post-Isha on the last day—prefetch **next month** cleanly.
   - Optionally offer **"Download full year offline"** (`GET /api/v1/prayer-times/:slug?from=2026-01-01&to=2026-12-31` — takes **1 single API call** instead of 12!).
2. **Local Storage Schema:**
   ```ts
   interface CachedLocationPrefs {
     slug: string;
     locationName: string;
     resolution?: { district: string; ds_division: string | null } | null;
     timeFormat: '12h' | '24h';
     updatedAt: number;
   }

   // Keyed by `${slug}:${year}-${month}`
   interface CachedMonthSchedule {
     slug: string;
     year: number;
     month: number;
     days: Array<{
       date: string; // YYYY-MM-DD
       prayer_times: { fajr: string; sunrise: string; dhuhr: string; asr: string; maghrib: string; isha: string };
     }>;
     sourcePdfUrl: string | null;
     fetchedAt: number;
   }
   ```
3. **Instant Launch Computation:**
   - Read `days` for today (`getColomboNow().dateStr`) and tomorrow (`getTomorrowDateStr(...)`) synchronously from local cache.
   - Recompute upcoming prayer (`getNextPrayer`) and live countdown every second on-device—**zero loading spinner** on warm opens and full functionality offline.
   - Refresh in the background only if the cached month is older than 7 days (`fetchedAt`) or missing.

---

## 5. Timezone Handling (`Asia/Colombo`)

- Every ACJU timestamp in the API represents Sri Lanka Standard Time (`Asia/Colombo`, `UTC+05:30`, no Daylight Saving Time).
- Compute `now` strictly in `Asia/Colombo` (`UTC + 5h 30m`, fixed offset `+330` minutes so it never breaks across JS engines/Hermes!).
  > **Important Hermes/React Native detail:** Android/iOS Hermes JS engines sometimes behave inconsistently with `Intl.DateTimeFormat(..., { timeZone: 'Asia/Colombo' })` unless Intl polyfills or explicit UTC+330ms math are used. Because Sri Lanka has **no DST** and stays permanently at **`UTC+05:30`**, using explicit `new Date(Date.now() + 330 * 60_000)` and reading `getUTCFullYear()`, `getUTCMonth()`, `getUTCDate()`, `getUTCHours()`, `getUTCMinutes()`, `getUTCSeconds()` is 100% deterministic offline on every iOS and Android device!
- Wait at midnight rollover (`00:00:00` SLT): update today's active date index cleanly when crossing midnight.

---

## 6. Screen Architecture & Navigation

```text
App Root (_layout.tsx)
├── Bottom Tabs
│   ├── Today (index.tsx)           -> Daily focal banner, live countdown, 6 cards, Copy/Share, GPS/location trigger
│   ├── Monthly (monthly.tsx)       -> Month/Year selector, sticky Date timetable, Today & Fri styling, PDF viewer link
│   └── Settings (settings.tsx)     -> 12h/24h format, theme (System/Dark/Light), Notifications config, Offline cache manager, Source & About
└── Modal / Bottom Sheet
    └── LocationPickerModal         -> "Use GPS" + searchable list of 13 regions by district
```

### Key Screen Details
1. **Today Tab (`index.tsx`):**
   - Header: Region name + District badge (tap opens `LocationPickerModal`) + current SLT date & clock.
   - Hero Banner: Upcoming prayer + exact time + live countdown (automatically pulls tomorrow's Fajr after Isha from local cache/API).
   - Quick Action Strip: `[ Copy times ]` `[ Share ]` `[ 12h | 24h ]`.
   - 6 Prayer Rows/Cards: Same visual state rules as web (`Next` highlighted in emerald, `Passed` muted, `Sunrise` dashed muted).
2. **Monthly Tab (`monthly.tsx`):**
   - Month dropdown + `<` / `>` controls + `"Current month"` shortcut.
   - Performant `FlashList` / `FlatList` with sticky top column header (`Date | Day | Fajr | Sunrise | Dhuhr | Asr | Maghrib | Isha`) — avoids rendering heavy multi-row DOM tables unnecessarily on mobile.
   - Auto-scrolls to today's row when opened on the current month.
   - `"Open Monthly PDF"` opens `sourcePdfUrl` in in-app browser (`expo-web-browser`).
3. **Settings Tab (`settings.tsx`):**
   - **Time Format:** `12-hour` vs `24-hour`.
   - **Appearance:** `System`, `Dark` (`#000000`), `Light` (`#F5F5F5`).
   - **Prayer Alerts:** Master toggle + per-prayer toggle (`Fajr`, `Sunrise` optional reminder, `Dhuhr`, `Asr`, `Maghrib`, `Isha`) + pre-alert offset (`At prayer time`, `5 min before`, `15 min before`) + sound style (`Default`, `Silent`, `Short Adhan chime`).
   - **Offline Data:** Shows cached region/year & `"Sync Full Year (2026)"` button (`1` API range request).
   - **Attribution & Links:** `All Ceylon Jamiyyathul Ulama` link + API status indicator (`/api/v1/health`).

---

## 7. Local Notification Scheduling Engine

- **iOS Platform Constraint:** iOS caps pending local notifications at **64 notifications per app** (`UNUserNotificationCenter`).
- **Rolling Window Strategy:** Schedule only the next **7 to 10 days** (`7 days × 5 prayers = 35 notifications`, safely under the 64 cap!) from cached monthly data:
  1. Clear all previously scheduled SalahSL notifications cleanly before rescheduling (`cancelAllScheduledNotificationsAsync()`).
  2. Iterate `dayOffset = 0..9` from `Asia/Colombo` today.
  3. For each enabled prayer (`fajr`, optionally `sunrise`, `dhuhr`, `asr`, `maghrib`, `isha`), compute exact trigger timestamp (`SLT date + time - preOffsetMinutes`, converted to device UTC epoch).
  4. Skip timestamps in the past; schedule future triggers via `expo-notifications`.
  5. Re-run `reschedulePrayerNotifications()` automatically whenever:
     - App comes to foreground (`AppState` `'active'`).
     - User changes location, notification settings, or refreshes offline data.
     - Optional background fetch (`expo-background-fetch` once daily) refreshes the rolling 10-day queue even if the user hasn't opened the app in days.
- **Android Channels:** Create distinct notification channels (`prayer-adhan`, `prayer-reminder`) so Android users can customize sound/DND behavior per channel natively.

---

## 8. Phased Implementation Roadmap

### Phase 1 — Core App & Parity with Web (Weeks 1–2)
- Scaffold Expo TypeScript app (`npx create-expo-app@latest`), configure theme tokens from `UI_UX_THEME.md`, Expo Router tabs, and `Asia/Colombo` UTC+330 clock/prayer utilities.
- Implement API client + MMKV/AsyncStorage cache (`locations` + monthly + date-range).
- Build `Today` screen (next-prayer banner, live countdown, post-Isha tomorrow Fajr resolution, 6 prayer cards, Copy & Share buttons).
- Build `LocationPickerModal` (GPS via `expo-location` + searchable 13-zone list with outside-SL fallback notice).
- Build `Monthly` screen (sticky column headers, `Today` auto-scroll/highlight, month stepper, PDF link).

### Phase 2 — Offline Sync & Prayer Notifications (Week 3)
- Add 1-request full-year offline sync (`from`..`to` query) and network status banner (`Offline · using cached schedule`).
- Implement `Settings` screen (12h/24h, theme override, per-prayer notification rules).
- Build & test rolling 10-day local notification scheduler (`reschedulePrayerNotifications`) across timezone boundaries and app restarts.

### Phase 3 — Widgets, Polish & App Store Release (Week 4)
- **Widgets:** iOS WidgetKit (`App Group` shared UserDefaults synced on cache update) + Android Glance/AppWidget displaying next prayer + today's strip.
- **Store & QA Compliance:**
  - Verify privacy disclosures (GPS used solely client-side/API coordinate lookup without persistent user tracking; no personal data stored on servers).
  - Verify `DATA_NOT_AVAILABLE` year-rollover handling (test mocking `2027-01-01`).
  - Run unit tests (timezone math, countdown, rolling notification count <= 64, copy formatting) + Maestro flows on iOS Simulator & Android Emulator.
  - Submit EAS production builds to Apple App Store & Google Play Console.

---

## 9. Shared Module Structure (Recommended Layout)

```text
salahsl-mobile/
├── app/
│   ├── _layout.tsx
│   ├── (tabs)/
│   │   ├── index.tsx           # Daily prayer times + countdown + Copy/Share
│   │   ├── monthly.tsx         # Monthly table view + PDF link
│   │   └── settings.tsx        # Format, theme, notifications, offline sync
│   └── location-picker.tsx     # Modal: GPS detect + searchable 13 ACJU zones
├── src/
│   ├── api/client.ts           # Typed fetch wrapper matching openapi.yaml + rate-limit guards
│   ├── lib/
│   │   ├── colomboTime.ts      # Deterministic UTC+05:30 date/clock/countdown helpers
│   │   ├── formatter.ts        # 12h/24h format + plain-text share/copy builder
│   │   └── notifications.ts    # Rolling 10-day local notification scheduler
│   ├── storage/cache.ts        # MMKV/AsyncStorage offline monthly & preference store
│   └── theme/tokens.ts         # Light/Dark hex tokens synced with docs/UI_UX_THEME.md
└── __tests__/
    ├── colomboTime.test.ts
    └── notifications.test.ts
```
