package com.example

import com.example.core.time.ColomboTimeEngine
import com.example.data.remote.dto.SalahSlApiError
import com.example.data.remote.dto.SalahSlJsonParser
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.usecase.YearSyncValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class YearSyncValidatorAndParserTest {

    private val validator = YearSyncValidator(ColomboTimeEngine())

    @Test
    fun `year validator detects incomplete months instead of blindly trusting HTTP 200`() {
        // Generate full February 2026 (28 days) and partial January 2026 (only 20 days)
        val janPartial = (1..20).map { d ->
            val date = LocalDate.of(2026, 1, d)
            DailyPrayerTimes("colombo", date.toString(), 2026, 1, "05:05", "06:22", "12:18", "15:39", "18:10", "19:22")
        }
        val febFull = (1..28).map { d ->
            val date = LocalDate.of(2026, 2, d)
            DailyPrayerTimes("colombo", date.toString(), 2026, 2, "05:06", "06:21", "12:24", "15:44", "18:22", "19:33")
        }

        val report = validator.validateYearPayload(
            slug = "colombo",
            year = 2026,
            days = janPartial + febFull,
            sourcePdfUrl = null,
            syncedAtMs = 1_700_000_000_000L,
        )

        assertEquals(listOf(2), report.completeMonths)
        assertTrue(1 in report.incompleteMonths)
        assertEquals(11, report.incompleteMonths.size)
        assertEquals(48, report.totalUniqueDays)
        assertEquals(12, report.missingPdfMonths.size)
    }

    @Test
    fun `json parser extracts typed API errors accurately`() {
        val outsideErr = SalahSlJsonParser.parseError(
            400,
            """{"error":{"code":"LOCATION_OUTSIDE_SRI_LANKA","message":"Coordinates outside Sri Lanka"}}""",
        )
        assertTrue(outsideErr is SalahSlApiError.LocationOutsideSriLanka)

        val unresolvedErr = SalahSlJsonParser.parseError(
            404,
            """{"error":{"code":"ACJU_LOCATION_UNRESOLVED","message":"Offshore coordinate"}}""",
        )
        assertTrue(unresolvedErr is SalahSlApiError.AcjuLocationUnresolved)

        val notAvailErr = SalahSlJsonParser.parseError(
            404,
            """{"error":{"code":"DATA_NOT_AVAILABLE","message":"2027 not published"}}""",
        )
        assertTrue(notAvailErr is SalahSlApiError.DataNotAvailable)

        val rateErr = SalahSlJsonParser.parseError(
            429,
            """{"error":{"code":"RATE_LIMIT_EXCEEDED","message":"Too many requests"}}""",
        )
        assertTrue(rateErr is SalahSlApiError.RateLimitExceeded)
    }

    @Test
    fun `json parser parses GPS resolution monthly payload and health response`() {
        val resolveJson = """
            {
              "data": {
                "resolved": {
                  "acju_location": { "slug": "kandy", "name": "Kandy" },
                  "district": "Kandy",
                  "ds_division": "Akurana"
                }
              }
            }
        """.trimIndent()
        val resolved = SalahSlJsonParser.parseLocationResolution(resolveJson)
        assertNotNull(resolved)
        assertEquals("kandy", resolved?.slug)
        assertEquals("Kandy", resolved?.locationName)
        assertEquals("Akurana, Kandy", resolved?.badgeLabel)

        val monthJson = """
            {
              "data": {
                "slug": "colombo",
                "days": [
                  {
                    "date": "2026-12-06",
                    "prayer_times": {
                      "fajr": "04:55",
                      "sunrise": "06:10",
                      "dhuhr": "12:04",
                      "asr": "15:23",
                      "maghrib": "17:58",
                      "isha": "19:11"
                    }
                  }
                ]
              },
              "meta": {
                "source": {
                  "document": {
                    "file_url": "https://salahsl.vercel.app/pdfs/colombo-2026-12.pdf"
                  }
                }
              }
            }
        """.trimIndent()
        val payload = SalahSlJsonParser.parseSchedulePayload(monthJson, "colombo")
        assertEquals(1, payload.days.size)
        assertEquals("04:55", payload.days.first().fajr)
        assertEquals("https://salahsl.vercel.app/pdfs/colombo-2026-12.pdf", payload.sourcePdfUrl)

        val healthJson = """{"status":"ok","available_years":[2025,2026]}"""
        val health = SalahSlJsonParser.parseHealth(healthJson)
        assertTrue(health.isOperational)
        assertEquals(listOf(2025, 2026), health.availableYears)
        assertFalse(health.availableYears.isEmpty())
    }

    @Test
    fun `json parser handles alternate location resolution shapes and null values safely`() {
        val stringSlugJson = """
            {
              "data": {
                "resolved": {
                  "acju_location": "galle",
                  "administrative": {
                    "district": "Galle",
                    "ds_division": null
                  }
                }
              }
            }
        """.trimIndent()
        val parsed1 = SalahSlJsonParser.parseLocationResolution(stringSlugJson)
        assertNotNull(parsed1)
        assertEquals("galle", parsed1?.slug)
        assertEquals("Galle", parsed1?.locationName)
        assertEquals("Galle", parsed1?.district)
        assertEquals(null, parsed1?.dsDivision)

        val todayByCoordsJson = """
            {
              "data": {
                "location": { "slug": "batticaloa", "name": "Batticaloa" },
                "district": "Ampara",
                "dsDivision": "Kalmunai",
                "date": "2026-12-06",
                "prayer_times": {
                  "fajr": "04:50", "sunrise": "06:05", "dhuhr": "12:00",
                  "asr": "15:20", "maghrib": "17:55", "isha": "19:08"
                }
              }
            }
        """.trimIndent()
        val parsed2 = SalahSlJsonParser.parseLocationResolution(todayByCoordsJson)
        assertNotNull(parsed2)
        assertEquals("batticaloa", parsed2?.slug)
        assertEquals("Batticaloa", parsed2?.locationName)
        assertEquals("Kalmunai, Ampara", parsed2?.badgeLabel)
    }
}
