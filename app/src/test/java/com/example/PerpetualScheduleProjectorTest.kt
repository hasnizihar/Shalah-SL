package com.example

import com.example.domain.model.DailyPrayerTimes
import com.example.domain.usecase.PerpetualScheduleProjector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate

class PerpetualScheduleProjectorTest {

    private fun sampleFeb2026(): List<DailyPrayerTimes> = (1..28).map { day ->
        val date = LocalDate.of(2026, 2, day)
        val minute = (10 + day % 15).toString().padStart(2, '0')
        DailyPrayerTimes(
            slug = "colombo",
            date = date.toString(),
            year = 2026,
            month = 2,
            fajr = "05:$minute",
            sunrise = "06:$minute",
            dhuhr = "12:24",
            asr = "15:44",
            maghrib = "18:22",
            isha = "19:33",
        )
    }

    @Test
    fun `cached 2026 schedule repeats accurately for 2027 and 2030`() {
        val feb2026 = sampleFeb2026()

        val feb2027 = PerpetualScheduleProjector.projectMonthForYear(feb2026, targetYear = 2027, month = 2)
        assertEquals(28, feb2027.size)
        assertEquals("2027-02-01", feb2027.first().date)
        assertEquals(2027, feb2027.first().year)
        assertEquals(feb2026.first().fajr, feb2027.first().fajr)

        val dayIn2030 = PerpetualScheduleProjector.resolveDayForDate(feb2026, LocalDate.of(2030, 2, 15))
        assertNotNull(dayIn2030)
        assertEquals("2030-02-15", dayIn2030?.date)
        assertEquals(2030, dayIn2030?.year)
        assertEquals(feb2026[14].fajr, dayIn2030?.fajr)
    }

    @Test
    fun `leap year February 29 falls back cleanly to February 28 times`() {
        val feb2026 = sampleFeb2026()

        val feb2028 = PerpetualScheduleProjector.projectMonthForYear(feb2026, targetYear = 2028, month = 2)
        assertEquals(29, feb2028.size)
        val feb28 = feb2028[27]
        val feb29 = feb2028[28]
        assertEquals("2028-02-28", feb28.date)
        assertEquals("2028-02-29", feb29.date)
        assertEquals(2028, feb29.year)
        assertEquals(feb28.fajr, feb29.fajr)
        assertEquals(feb28.maghrib, feb29.maghrib)
    }

    @Test
    fun `non leap year trims Feb 29 when source cache came from leap year`() {
        val feb2024 = (1..29).map { day ->
            val date = LocalDate.of(2024, 2, day)
            DailyPrayerTimes("colombo", date.toString(), 2024, 2, "05:06", "06:21", "12:24", "15:44", "18:22", "19:33")
        }

        val feb2027 = PerpetualScheduleProjector.projectMonthForYear(feb2024, targetYear = 2027, month = 2)
        assertEquals(28, feb2027.size)
        assertEquals("2027-02-28", feb2027.last().date)
    }
}
