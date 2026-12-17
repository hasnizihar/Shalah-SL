package com.example

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.data.remote.dto.SalahSlApiError
import com.example.data.remote.dto.SalahSlJsonParser
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.feature.widget.SalahSlWidgetSnapshotBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class YearRolloverAndWidgetLogicTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")

    private val dec31Schedule = DailyPrayerTimes(
        slug = "colombo",
        date = "2026-12-31",
        year = 2026,
        month = 12,
        fajr = "05:06",
        sunrise = "06:22",
        dhuhr = "12:15",
        asr = "15:35",
        maghrib = "18:09",
        isha = "19:22",
    )

    private val jan01Schedule = DailyPrayerTimes(
        slug = "colombo",
        date = "2027-01-01",
        year = 2027,
        month = 1,
        fajr = "05:07",
        sunrise = "06:23",
        dhuhr = "12:16",
        asr = "15:36",
        maghrib = "18:10",
        isha = "19:23",
    )

    @Test
    fun `year rollover to 2027-01-01 handles DATA_NOT_AVAILABLE cleanly without reusing 2026 Fajr`() {
        val postIshaDec31 = ZonedDateTime.of(2026, 12, 31, 21, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(postIshaDec31.toInstant(), colomboZone))

        // 2027-01-01 not published yet -> API returns 404 DATA_NOT_AVAILABLE
        val apiError = SalahSlJsonParser.parseError(
            404,
            """{"error":{"code":"DATA_NOT_AVAILABLE","message":"2027 timetable not published yet"}}""",
        )
        assertTrue(apiError is SalahSlApiError.DataNotAvailable)

        // Next prayer must explicitly report TomorrowUnavailable for 2027-01-01
        val nextMissing = engine.resolveNextPrayer(dec31Schedule, null, postIshaDec31)
        assertTrue(nextMissing is NextPrayerStatus.TomorrowUnavailable)
        assertEquals(LocalDate.of(2027, 1, 1), (nextMissing as NextPrayerStatus.TomorrowUnavailable).tomorrowDate)

        // Once 2027-01-01 is published, next prayer resolves 2027-01-01's exact Fajr (05:07)
        val nextPublished = engine.resolveNextPrayer(dec31Schedule, jan01Schedule, postIshaDec31)
        assertTrue(nextPublished is NextPrayerStatus.TomorrowFajr)
        assertEquals("05:07", (nextPublished as NextPrayerStatus.TomorrowFajr).rawFajrTime)
    }

    @Test
    fun `widget snapshot highlights upcoming prayer mid-day and formats 5-prayer strip`() {
        val now = ZonedDateTime.of(2026, 12, 31, 14, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val builder = SalahSlWidgetSnapshotBuilder(engine, PrayerFormatter(engine))
        val prefs = UserPrefs(
            slug = "colombo",
            locationName = "Colombo",
            resolvedDistrict = "Colombo",
            timeFormat = TimeFormat.H12,
        )

        val snapshot = builder.build(prefs, dec31Schedule, jan01Schedule, now)

        assertEquals("Colombo · Colombo", snapshot.locationLabel)
        assertEquals("NEXT SALAH", snapshot.heroCaption)
        assertEquals("Asr", snapshot.heroPrayerName)
        assertEquals("3:35 PM", snapshot.heroTime)
        assertEquals("in 1h 35m", snapshot.heroRemaining)
        assertEquals(5, snapshot.slots.size)

        val fajrSlot = snapshot.slots.first { it.slot == PrayerSlot.FAJR }
        val asrSlot = snapshot.slots.first { it.slot == PrayerSlot.ASR }
        val ishaSlot = snapshot.slots.first { it.slot == PrayerSlot.ISHA }

        assertTrue(fajrSlot.isPassed)
        assertFalse(fajrSlot.isActive)
        assertTrue(asrSlot.isActive)
        assertFalse(asrSlot.isPassed)
        assertFalse(ishaSlot.isActive)
        assertFalse(ishaSlot.isPassed)
        assertEquals("5:06 am", fajrSlot.formattedTime)
        assertEquals("3:35 pm", asrSlot.formattedTime)
    }

    @Test
    fun `widget snapshot handles post-Isha tomorrow Fajr and empty cache gracefully`() {
        val postIsha = ZonedDateTime.of(2026, 12, 31, 20, 30, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(postIsha.toInstant(), colomboZone))
        val builder = SalahSlWidgetSnapshotBuilder(engine, PrayerFormatter(engine))
        val prefs = UserPrefs(slug = "colombo", locationName = "Colombo", timeFormat = TimeFormat.H24)

        val tomorrowSnap = builder.build(prefs, dec31Schedule, jan01Schedule, postIsha)
        assertEquals("Fajr", tomorrowSnap.heroPrayerName)
        assertEquals("05:07", tomorrowSnap.heroTime)
        assertTrue(tomorrowSnap.heroCaption.contains("TOMORROW"))

        val emptySnap = builder.build(prefs, null, null, postIsha)
        assertEquals("OFFLINE CACHE EMPTY", emptySnap.heroCaption)
        assertEquals("Open SalahSL", emptySnap.heroPrayerName)
    }
}
