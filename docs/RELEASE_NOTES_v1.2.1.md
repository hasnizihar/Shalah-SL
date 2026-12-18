# SalahSL v1.2.1

A stability and polish release addressing home screen widget reliability on Android devices and refining the Daily Muhasabah and timetable experience.

## What's Changed
- **Widget Inflation & Compatibility Fix:** Replaced generic non-whitelisted divider views in `widget_salahsl_today.xml` with RemoteViews-compliant elements and verified complete crash-free inflation across Android launchers to eliminate the "Can't load widget" error.
- **My Salah Timetable Deduplication:** Removed the redundant 5-prayer timetable from the My Salah analytics tab, keeping the Today screen as the focused daily prayer schedule.
- **Today Prayer Status Marking:** Prayer rows on the Today screen directly support marking prayer status via the rising bottom-sheet picker.
- **Home Screen Widget Robustness:** Clean metadata provider wiring and full test coverage for RemoteViews inflation.
