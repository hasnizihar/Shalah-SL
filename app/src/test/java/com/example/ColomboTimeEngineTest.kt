package com.example

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ColomboTimeEngineTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")

    private fun sampleDay(date: String, fajr: String = "05:00"): DailyPrayerTimes = DailyPrayerTimes(
        slug = "colombo",
        date = date,
        year = LocalDate.parse(date).year,
        month = LocalDate.parse(date).monthValue,
        fajr = fajr,
        sunrise = "06:12",
        dhuhr = "12:08",
        asr = "15:25",
        maghrib = "18:02",
        isha = "19:15",
    )

    @Test
    fun `sriLankaNow stays in Asia Colombo regardless of UTC or foreign clock zone`() {
        // 2026-12-06T19:00:00Z = 2026-12-07T00:30:00+05:30 in Asia/Colombo (already next day!)
        val fixedInstant = Instant.parse("2026-12-06T19:00:00Z")
        val engine = ColomboTimeEngine(Clock.fixed(fixedInstant, ZoneId.of("America/Los_Angeles")))

        val nowSlt = engine.getSriLankaNow()
        assertEquals(colomboZone, nowSlt.zone)
        assertEquals(LocalDate.of(2026, 12, 7), nowSlt.toLocalDate())
        assertEquals(0, nowSlt.hour)
        assertEquals(30, nowSlt.minute)
    }

    @Test
    fun `midnight rollover transitions date cleanly at 00_00_00 SLT`() {
        val beforeMidnight = ZonedDateTime.of(2026, 12, 6, 23, 59, 59, 0, colomboZone).toInstant()
        val afterMidnight = ZonedDateTime.of(2026, 12, 7, 0, 0, 1, 0, colomboZone).toInstant()

        val engineBefore = ColomboTimeEngine(Clock.fixed(beforeMidnight, ZoneId.of("UTC")))
        val engineAfter = ColomboTimeEngine(Clock.fixed(afterMidnight, ZoneId.of("UTC")))

        assertEquals("2026-12-06", engineBefore.todayDateStr())
        assertEquals("2026-12-07", engineAfter.todayDateStr())
    }

    @Test
    fun `resolveNextPrayer returns upcoming today prayer and exact remaining seconds`() {
        val now = ZonedDateTime.of(2026, 12, 6, 11, 58, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val today = sampleDay("2026-12-06")

        val status = engine.resolveNextPrayer(today, null, now)
        assertTrue(status is NextPrayerStatus.UpcomingToday)
        val upcoming = status as NextPrayerStatus.UpcomingToday
        assertEquals(PrayerSlot.DHUHR, upcoming.slot)
        assertEquals(600L, upcoming.remainingSeconds) // 10 minutes = 600s
    }

    @Test
    fun `post Isha resolves tomorrow real Fajr and never reuses today Fajr`() {
        val now = ZonedDateTime.of(2026, 12, 6, 20, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val today = sampleDay("2026-12-06", fajr = "05:00")
        val tomorrow = sampleDay("2026-12-07", fajr = "05:02")

        val statusWithTomorrow = engine.resolveNextPrayer(today, tomorrow, now)
        assertTrue(statusWithTomorrow is NextPrayerStatus.TomorrowFajr)
        val nextFajr = statusWithTomorrow as NextPrayerStatus.TomorrowFajr
        assertEquals("05:02", nextFajr.rawFajrTime)
        assertEquals(LocalDate.of(2026, 12, 7), nextFajr.tomorrowDate)
        assertEquals(9 * 3600L + 2 * 60L, nextFajr.remainingSeconds)

        // When tomorrow is unavailable, must NOT reuse today's Fajr
        val statusWithoutTomorrow = engine.resolveNextPrayer(today, null, now)
        assertTrue(statusWithoutTomorrow is NextPrayerStatus.TomorrowUnavailable)
    }

    @Test
    fun `formatter formats 12h 24h countdown and plain text copy cleanly`() {
        val engine = ColomboTimeEngine()
        val formatter = PrayerFormatter(engine)

        assertEquals("6:02 PM", formatter.formatTime("18:02", TimeFormat.H12))
        assertEquals("18:02", formatter.formatTime("18:02", TimeFormat.H24))
        assertEquals("02:05:09", formatter.formatCountdown(2 * 3600L + 5 * 60L + 9L))

        val copyText = formatter.formatDailyPrayerTimesText(
            locationName = "Colombo",
            districtBadge = "Dehiwala, Colombo",
            schedule = sampleDay("2026-12-06"),
            format = TimeFormat.H12,
        )
        assertTrue(copyText.contains("SalahSL · Colombo (Dehiwala, Colombo)"))
        assertTrue(copyText.contains("5:00 AM"))
        assertTrue(copyText.contains("6:02 PM"))
        assertTrue(copyText.contains("All Ceylon Jamiyyathul Ulama"))
    }

    @Test
    fun `normalizeLocationTitle fixes hyphenated district casing and table formatter drops AM PM`() {
        assertEquals(
            "Batticaloa–Ampara",
            com.example.domain.model.normalizeLocationTitle("Batticaloa-ampara"),
        )
        assertEquals(
            "Nuwara Eliya",
            com.example.domain.model.normalizeLocationTitle("nuwara eliya"),
        )

        val engine = ColomboTimeEngine()
        val formatter = PrayerFormatter(engine)
        assertEquals("5:00", formatter.formatTableTimeNoSuffix("05:00", PrayerSlot.FAJR, TimeFormat.H12))
        assertEquals("12:08", formatter.formatTableTimeNoSuffix("12:08", PrayerSlot.DHUHR, TimeFormat.H12))
        assertEquals("3:25", formatter.formatTableTimeNoSuffix("15:25", PrayerSlot.ASR, TimeFormat.H12))
        assertEquals("15:25", formatter.formatTableTimeNoSuffix("15:25", PrayerSlot.ASR, TimeFormat.H24))

        val hijri0 = formatter.formatHijriDate(LocalDate.of(2026, 12, 7), offsetDays = 0)
        val hijriPlus = formatter.formatHijriDate(LocalDate.of(2026, 12, 7), offsetDays = 1)
        assertTrue(hijri0.isNotBlank())
        assertTrue(hijri0 != hijriPlus)

        val midDay = ZonedDateTime.of(2026, 12, 6, 9, 10, 0, 0, colomboZone)
        val today = sampleDay("2026-12-06")
        val next = engine.resolveNextPrayer(today, null, midDay)
        val progress = engine.computePrayerWindowProgress(today, null, next, midDay)
        assertEquals("Sunrise", progress?.previousLabel)
        assertEquals("Dhuhr", progress?.nextLabel)
        assertTrue((progress?.progress ?: 0f) in 0.45f..0.55f)
    }

    @Test
    fun `sunrise is excluded from next prayer between Fajr and Sunrise while Fajr is current`() {
        val today = sampleDay("2026-12-06") // fajr 05:00, sunrise 06:12, dhuhr 12:08
        val duringFajr = ZonedDateTime.of(2026, 12, 6, 5, 30, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(duringFajr.toInstant(), colomboZone))

        val next = engine.resolveNextPrayer(today, null, duringFajr)
        assertTrue(next is NextPrayerStatus.UpcomingToday)
        assertEquals(PrayerSlot.DHUHR, (next as NextPrayerStatus.UpcomingToday).slot)

        assertEquals(PrayerSlot.FAJR, engine.resolveCurrentPrayer(today, duringFajr))

        val progress = engine.computePrayerWindowProgress(today, null, next, duringFajr)
        assertEquals("Fajr", progress?.previousLabel)
        assertEquals("Dhuhr", progress?.nextLabel)
        assertTrue((progress?.progress ?: 0f) in 0.05f..0.15f)
    }

    @Test
    fun `resolveCurrentPrayer returns null after Sunrise before Dhuhr and tracks each obligatory window`() {
        val today = sampleDay("2026-12-06")
        val engine = ColomboTimeEngine()

        val beforeFajr = ZonedDateTime.of(2026, 12, 6, 4, 30, 0, 0, colomboZone)
        val atSunrise = ZonedDateTime.of(2026, 12, 6, 6, 12, 0, 0, colomboZone)
        val duringDuha = ZonedDateTime.of(2026, 12, 6, 8, 45, 0, 0, colomboZone)
        val duringDhuhr = ZonedDateTime.of(2026, 12, 6, 13, 0, 0, 0, colomboZone)
        val duringAsr = ZonedDateTime.of(2026, 12, 6, 16, 0, 0, 0, colomboZone)
        val duringMaghrib = ZonedDateTime.of(2026, 12, 6, 18, 30, 0, 0, colomboZone)
        val duringIsha = ZonedDateTime.of(2026, 12, 6, 21, 0, 0, 0, colomboZone)

        assertNull(engine.resolveCurrentPrayer(today, beforeFajr))
        assertNull(engine.resolveCurrentPrayer(today, atSunrise))
        assertNull(engine.resolveCurrentPrayer(today, duringDuha))
        assertEquals(PrayerSlot.DHUHR, engine.resolveCurrentPrayer(today, duringDhuhr))
        assertEquals(PrayerSlot.ASR, engine.resolveCurrentPrayer(today, duringAsr))
        assertEquals(PrayerSlot.MAGHRIB, engine.resolveCurrentPrayer(today, duringMaghrib))
        assertEquals(PrayerSlot.ISHA, engine.resolveCurrentPrayer(today, duringIsha))
    }
}
