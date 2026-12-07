# SalahSL UI/UX Theme Specification

This document defines the visual design system, color tokens, typography, component patterns, and interaction standards used in the SalahSL Prayer Times application (`https://salahsl.vercel.app/`), so web and mobile implementations remain visually and behaviorally consistent.

---

## 1. Design Philosophy

- **Utility-first clarity:** Prayer times are checked quickly throughout the day—at dawn before Fajr, before leaving work for Asr, or right before Maghrib. Hierarchy puts the **upcoming prayer, its time, and remaining countdown** first.
- **Quiet surfaces, selective color:** Base surfaces use pure dark neutrals (`#000000` / `#0A0A0A` in dark mode) and crisp neutral grays (`#F5F5F5` / `#F2F2F2` in light mode). Color is reserved for meaning only:
  - **Emerald:** Active/upcoming prayer, GPS resolution confirmation, `Today` row highlight, and copy confirmation.
  - **Amber:** Non-blocking location or permission notices.
  - **Red:** Down status indicators and error states.
- **Tabular precision:** All clock times, countdowns, and timetable cells use monospace tabular numerals (`tabular-nums`) so digits align vertically in monthly tables and live countdowns never jitter horizontally.
- **Minimal repetition:** Source attribution (`All Ceylon Jamiyyathul Ulama`) is displayed cleanly once in the page footer rather than repeated on every card or notice.

---

## 2. Color System & Tokens

Web tokens are defined in [global.css](file:///d:/INDEX/other%20works/ShalahSL/acju-prayer-times-docs/app/global.css) and Fumadocs defaults (`default-colors.css`).

### Surface & Neutral Tokens

| Token | Light Mode (`hsl` / `hex`) | Dark Mode (`hsl` / `hex`) | Usage |
| --- | --- | --- | --- |
| `--fd-background` | `hsl(0, 0%, 96%)` (`#F5F5F5`) | `0 0% 0%` (`#000000`) | Page canvas background |
| `--fd-foreground` | `hsl(0, 0%, 3.9%)` (`#0A0A0A`) | `0 0% 96%` (`#F5F5F5`) | Primary headings, active prayer times |
| `--fd-card` | `hsl(0, 0%, 94.7%)` (`#F2F2F2`) | `0 0% 4%` (`#0A0A0A`) | Prayer cards, buttons, selector triggers, sticky table cells |
| `--fd-card-foreground` | `hsl(0, 0%, 3.9%)` (`#0A0A0A`) | `0 0% 96%` (`#F5F5F5`) | Text inside cards |
| `--fd-secondary` | `hsl(0, 0%, 93.1%)` (`#EDEDED`) | `0 0% 7%` (`#121212`) | Hover states, table headers, secondary buttons |
| `--fd-muted` | `hsl(0, 0%, 96.1%)` (`#F5F5F5`) | `0 0% 4%` (`#0A0A0A`) | Segmented tab rails, non-obligatory Sunrise card tint |
| `--fd-muted-foreground` | `hsl(0, 0%, 45.1%)` (`#737373`) | `240 5% 65%` (`#A1A1AA`) | Subtitles, passed prayers, secondary metadata |
| `--fd-popover` | `hsl(0, 0%, 98%)` (`#FAFAFA`) | `0 0% 4%` (`#0A0A0A`) | Location picker dropdown / bottom sheet surface |
| `--fd-border` | `hsla(0, 0%, 80%, 50%)` (`rgba(204,204,204,0.5)`) | `0 0% 13%` (`#212121`) | 1px structural borders and table row dividers |
| `--fd-primary` | `hsl(0, 0%, 9%)` (`#171717`) | `0 0% 96%` (`#F5F5F5`) | Primary action buttons (`Browse monthly archive`) |
| `--fd-primary-foreground` | `hsl(0, 0%, 98%)` (`#FAFAFA`) | `0 0% 0%` (`#000000`) | Text on primary CTA buttons |
| `--fd-ring` | `hsl(0, 0%, 63.9%)` (`#A3A3A3`) | `0 0% 20%` (`#333333`) | Keyboard focus rings |

### Semantic Accent & Status Tokens

| Role | Light Mode | Dark Mode | Usage |
| --- | --- | --- | --- |
| **Active / Next Accent** | `#047857` (emerald-700 text), `#10B981` dot | `#34D399` (emerald-400 text), `#10B981` dot | Next prayer countdown, `Next` badge, GPS icon & badge |
| **Active Banner Fill** | `rgba(16, 185, 129, 0.06)` border `rgba(16, 185, 129, 0.35)` | `rgba(16, 185, 129, 0.06)` border `rgba(16, 185, 129, 0.35)` | Upcoming prayer focal card |
| **Active Prayer Card** | `rgba(16, 185, 129, 0.08)` border `rgba(16, 185, 129, 0.50)` | `rgba(16, 185, 129, 0.08)` border `rgba(16, 185, 129, 0.50)` | Current upcoming slot inside 6-card grid |
| **Today Table Sticky Cell** | `#ECFDF5` (opaque light emerald) | `#07261D` (opaque dark emerald) | Prevents horizontal scroll bleed-through under `Today` column |
| **Notice / Warning** | `rgba(245, 158, 11, 0.10)` border `rgba(245, 158, 11, 0.30)` | `rgba(245, 158, 11, 0.10)` border `rgba(245, 158, 11, 0.30)` | GPS denied / out-of-Sri-Lanka inline prompt |
| **Operational / Error** | `#22C55E` / `#EF4444` | `#22C55E` / `#EF4444` | Status dots and error indicators |

---

## 3. Typography

Configured in [layout.tsx](file:///d:/INDEX/other%20works/ShalahSL/acju-prayer-times-docs/app/layout.tsx) and [global.css](file:///d:/INDEX/other%20works/ShalahSL/acju-prayer-times-docs/app/global.css):

- **UI Sans (`--font-sans`):** `Inter` (loaded with Latin subset). On native mobile, pair with system UI Sans (`SF Pro` on iOS, `Roboto` on Android) or bundled `Inter`.
- **Numeric / Code Monospace (`--font-mono`):** `Geist Mono` with `font-variant-numeric: tabular-nums` (`tabular-nums`) for all prayer times, live Sri Lanka clock, countdowns, and table dates.

### Type Scale

| Element | Size & Weight | Style |
| --- | --- | --- |
| Page Title (`Sri Lanka Prayer Times`) | `24px`–`30px` (`text-2xl sm:text-3xl`), `font-semibold`, tight tracking | Sentence case, left-aligned |
| Next Prayer Name & Countdown | `24px`–`30px` (`text-2xl sm:text-3xl`), `font-semibold` | Banner countdown in mono `tabular-nums` |
| Daily Card Prayer Time | `20px`–`24px` (`text-xl sm:text-2xl`), `font-mono tabular-nums font-semibold` | High contrast when upcoming, muted when passed |
| Daily Card Label & Controls | `14px`–`16px` (`text-sm`–`text-base`), `font-medium` / `font-semibold` | Plain labels (`Fajr`, `Sunrise`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`) |
| Subtitles, Attribution & Badges | `11px`–`12px` (`text-[11px]`–`text-xs`) | Muted gray (`--fd-muted-foreground`) |

---

## 4. Layout, Geometry & Component Patterns

- **Container Width & Spacing:** Max content width `1024px` (`max-w-5xl`), centered with `16px` mobile / `24px` desktop horizontal padding (`px-4 sm:px-6`) and `24px` (`space-y-6`) vertical rhythm between primary sections.
- **Border Radius:**
  - Feature banners, daily prayer cards, monthly table wrapper: `12px` (`rounded-xl`).
  - Inputs, buttons, dropdowns, view tabs, copy button: `8px` (`rounded-lg`).
  - Pills (`Selected`, `Today`, `Next`, `GPS resolved`): `9999px` (`rounded-full`).
- **6-Slot Daily Schedule Differentiation:**
  - **Upcoming slot:** Emerald border (`emerald-500/50`), subtle `8%` emerald tint, `Next` badge, emerald time digits.
  - **Passed slot:** Muted title and time (`--fd-muted-foreground`) for instant chronological scanning.
  - **Non-obligatory milestone (`Sunrise`):** Dashed border (`border-dashed`), muted surface (`bg-fd-muted/40`), subtitle `Fajr window ends` so users clearly distinguish Sunrise from the five daily prayers.
  - **Post-Isha transition:** Once `Asia/Colombo` time reaches Isha, the focal banner automatically fetches and displays **tomorrow's real Fajr time** from `/api/v1/prayer-times/:slug/:tomorrowDate` (`Today's prayers complete · Tomorrow (<date>)`), or shows a clean status message if tomorrow's schedule is unavailable—never reusing today's Fajr time as tomorrow's.
- **Monthly Table Behavior:**
  - Horizontal scroll container (`max-h-[680px]`) with both sticky header (`top: 0`) and sticky left `Date` column (`left: 0`, opaque background).
  - Current date row highlighted in emerald with an inline `Today` pill.
  - Friday rows (`weekday === 'Fri'`) get a subtle muted row wash (`bg-fd-muted/35`) and slightly stronger weekday label (`font-medium`) for Jumu'ah visibility.
  - Includes `@media print` CSS hiding header, tabs, and action buttons for clean paper/PDF printing.
- **Daily Share / Copy Action:**
  - **Copy day times** button (both in Daily view and per-row in the Monthly Table, hidden during print via `.no-print`) formats location, full date, and all 6 timings using the active `12h` or `24h` toggle into plain text, switching cleanly to `Copied` / checkmark feedback for `2000ms` with `aria-live="polite"`.

---

## 5. Responsive, Accessibility & Empty State Rules

- **Breakpoints:**
  - Mobile (`390px`): Controls stack vertically (`Location` dropdown above `Use my location` full-width button); 1-column daily cards; horizontal-scroll monthly table keeping `Date` pinned.
  - Tablet (`>= 640px`): Inline location trigger + GPS button; 2-column daily prayer grid.
  - Desktop (`>= 1024px`): 3x2 daily prayer grid; full-width monthly table without horizontal scrolling.
- **Keyboard & Screen Reader Support:**
  - Location selector supports `aria-expanded`, `aria-haspopup="listbox"`, `role="option"`, `aria-selected`, and `Escape` dismissal.
  - View switcher uses `role="tablist"` and `role="tab"` (`aria-selected`); format switcher uses `aria-pressed`.
- **Failure States:**
  - Permission denied / outside Sri Lanka / unresolved GPS never blocks usage—displays dismissible amber banner prompting zone selection while keeping existing timings visible.
  - Missing daily data (`404 DATA_NOT_AVAILABLE`, e.g., before a new year's schedules are published) offers a direct action button to browse the monthly archive.

---

## 6. Mobile Design Token Export (JSON Reference)

Ready for React Native / Expo (`StyleSheet` / NativeWind) or Flutter `ThemeData`:

```json
{
  "palette": {
    "light": {
      "background": "#F5F5F5",
      "card": "#F2F2F2",
      "secondary": "#EDEDED",
      "popover": "#FAFAFA",
      "foreground": "#0A0A0A",
      "mutedForeground": "#737373",
      "border": "#D4D4D4",
      "accent": "#047857",
      "accentFill": "rgba(16, 185, 129, 0.08)",
      "accentBorder": "rgba(16, 185, 129, 0.45)",
      "stickyTodayBg": "#ECFDF5"
    },
    "dark": {
      "background": "#000000",
      "card": "#0A0A0A",
      "secondary": "#121212",
      "popover": "#0A0A0A",
      "foreground": "#F5F5F5",
      "mutedForeground": "#A1A1AA",
      "border": "#212121",
      "accent": "#34D399",
      "accentFill": "rgba(16, 185, 129, 0.08)",
      "accentBorder": "rgba(16, 185, 129, 0.45)",
      "stickyTodayBg": "#07261D"
    },
    "semantic": {
      "indicatorDot": "#10B981",
      "warningBorder": "rgba(245, 158, 11, 0.30)",
      "warningFill": "rgba(245, 158, 11, 0.10)",
      "success": "#22C55E",
      "error": "#EF4444"
    }
  },
  "radius": {
    "sm": 6,
    "md": 8,
    "lg": 12,
    "full": 9999
  },
  "spacing": {
    "screenPadding": 16,
    "cardPaddingX": 20,
    "cardPaddingY": 16,
    "gap": 12,
    "sectionGap": 24
  }
}
```
