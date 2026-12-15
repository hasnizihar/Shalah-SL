package com.example

import com.example.core.common.PrayerFormatter
import com.example.core.notifications.PrayerNotificationScheduler
import com.example.core.time.ColomboTimeEngine
import com.example.data.remote.dto.SalahSlApiError
import com.example.domain.model.AcjuLocation
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.domain.usecase.LocationSlugResolver
import com.example.feature.widget.SalahSlWidgetSnapshotBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime

class ManualLocationSyncAndWidgetTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")

    private val liveCatalog = listOf(
        AcjuLocation(
            slug = "colombo-gampaha-kalutara",
            name = "Colombo, Gampaha & Kalutara",
            districts = listOf("Colombo", "Gampaha", "Kalutara"),
            cities = listOf("Colombo", "Negombo", "Panadura"),
        ),
        AcjuLocation(
            slug = "batticaloa-ampara",
            name = "Batticaloa & Ampara",
            districts = listOf("Batticaloa", "Ampara"),
            cities = listOf("Batticaloa", "Kalmunai", "Akkaraipattu"),
        ),
        AcjuLocation(
            slug = "kandy-matale-nuwara-eliya",
            name = "Kandy, Matale & Nuwara Eliya",
            districts = listOf("Kandy", "Matale", "Nuwara Eliya"),
            cities = listOf("Kandy", "Matale", "Gampola"),
        ),
    )

    private val sampleDay = DailyPrayerTimes(
        slug = "batticaloa-ampara",
        date = "2026-12-14",
        year = 2026,
        month = 12,
        fajr = "05:06",
        sunrise = "06:22",
        dhuhr = "12:15",
        asr = "15:35",
        maghrib = "18:09",
        isha = "19:22",
    )

    @Test
    fun `location slug resolver maps seeded legacy and district inputs to canonical api slugs`() {
        val exact = LocationSlugResolver.resolve(
            requestedSlug = "batticaloa-ampara",
            catalog = liveCatalog,
        )
        assertEquals("batticaloa-ampara", exact?.slug)

        val caseInsensitive = LocationSlugResolver.resolve(
            requestedSlug = "BATTICALOA-AMPARA",
            catalog = liveCatalog,
        )
        assertEquals("batticaloa-ampara", caseInsensitive?.slug)

        val seededBatticaloa = LocationSlugResolver.resolve(
            requestedSlug = "batticaloa",
            locationName = "Batticaloa & Ampara",
            catalog = liveCatalog,
        )
        assertEquals("batticaloa-ampara", seededBatticaloa?.slug)

        val seededKandy = LocationSlugResolver.resolve(
            requestedSlug = "kandy",
            catalog = liveCatalog,
        )
        assertEquals("kandy-matale-nuwara-eliya", seededKandy?.slug)

        val seededColombo = LocationSlugResolver.resolve(
            requestedSlug = "colombo",
            catalog = liveCatalog,
        )
        assertEquals("colombo-gampaha-kalutara", seededColombo?.slug)

        val byDistrict = LocationSlugResolver.resolve(
            requestedSlug = "unknown-slug",
            district = "Ampara",
            catalog = liveCatalog,
        )
        assertEquals("batticaloa-ampara", byDistrict?.slug)

        val byCity = LocationSlugResolver.resolve(
            requestedSlug = "kalmunai",
            catalog = liveCatalog,
        )
        assertEquals("batticaloa-ampara", byCity?.slug)

        assertNull(LocationSlugResolver.resolve(requestedSlug = "", catalog = liveCatalog))
        assertNull(LocationSlugResolver.resolve(requestedSlug = "batticaloa", catalog = emptyList()))
    }

    @Test
    fun `location not found error classifier detects 404 and explicit location errors`() {
        assertTrue(
            LocationSlugResolver.isLocationNotFoundError(
                SalahSlApiError.DataNotAvailable("prayer time location was not found"),
            ),
        )
        assertTrue(
            LocationSlugResolver.isLocationNotFoundError(
                SalahSlApiError.AcjuLocationUnresolved("Unresolved"),
            ),
        )
        assertTrue(
            LocationSlugResolver.isLocationNotFoundError(
                SalahSlApiError.UnexpectedError(400, "Prayer time location was not found"),
            ),
        )
        assertFalse(
            LocationSlugResolver.isLocationNotFoundError(
                SalahSlApiError.NetworkError("Socket timeout"),
            ),
        )
        assertTrue(LocationSlugResolver.isExplicitLocationNotFoundMessage("prayer time location was not found"))
        assertFalse(LocationSlugResolver.isExplicitLocationNotFoundMessage("2027 timetable not published yet"))
    }

    @Test
    fun `widget snapshot formats 5-prayer strip with lowercase am and pm in 12h mode`() {
        val now = ZonedDateTime.of(2026, 12, 14, 14, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val builder = SalahSlWidgetSnapshotBuilder(engine, PrayerFormatter(engine))
        val prefs = UserPrefs(
            slug = "batticaloa-ampara",
            locationName = "Batticaloa & Ampara",
            timeFormat = TimeFormat.H12,
        )

        val snapshot = builder.build(prefs, sampleDay, null, now)
        val bySlot = snapshot.slots.associate { it.slot to it.formattedTime }

        assertEquals("5:06 am", bySlot[PrayerSlot.FAJR])
        assertEquals("12:15 pm", bySlot[PrayerSlot.DHUHR])
        assertEquals("3:35 pm", bySlot[PrayerSlot.ASR])
        assertEquals("6:09 pm", bySlot[PrayerSlot.MAGHRIB])
        assertEquals("7:22 pm", bySlot[PrayerSlot.ISHA])
    }

    @Test
    fun `widget snapshot preserves 24h strip formatting without am or pm`() {
        val now = ZonedDateTime.of(2026, 12, 14, 14, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val builder = SalahSlWidgetSnapshotBuilder(engine, PrayerFormatter(engine))
        val prefs = UserPrefs(
            slug = "batticaloa-ampara",
            locationName = "Batticaloa & Ampara",
            timeFormat = TimeFormat.H24,
        )

        val snapshot = builder.build(prefs, sampleDay, null, now)
        val bySlot = snapshot.slots.associate { it.slot to it.formattedTime }

        assertEquals("05:06", bySlot[PrayerSlot.FAJR])
        assertEquals("12:15", bySlot[PrayerSlot.DHUHR])
        assertEquals("15:35", bySlot[PrayerSlot.ASR])
        assertEquals("18:09", bySlot[PrayerSlot.MAGHRIB])
        assertEquals("19:22", bySlot[PrayerSlot.ISHA])
    }

    @Test
    fun `notification sound styles replace short chime with athan and migrate legacy chime to default`() {
        assertEquals(
            listOf(
                NotificationSoundStyle.DEFAULT,
                NotificationSoundStyle.ATHAN,
                NotificationSoundStyle.SILENT,
            ),
            NotificationSoundStyle.entries,
        )
        assertEquals("Athan", NotificationSoundStyle.ATHAN.label)
        assertEquals(NotificationSoundStyle.ATHAN, NotificationSoundStyle.fromWire("athan"))
        assertEquals(NotificationSoundStyle.SILENT, NotificationSoundStyle.fromWire("silent"))
        assertEquals(NotificationSoundStyle.DEFAULT, NotificationSoundStyle.fromWire("default"))
        // Legacy "chime" wire value migrates safely to DEFAULT
        assertEquals(NotificationSoundStyle.DEFAULT, NotificationSoundStyle.fromWire("chime"))
        assertEquals(NotificationSoundStyle.DEFAULT, NotificationSoundStyle.fromWire(null))

        assertEquals(
            PrayerNotificationScheduler.CHANNEL_PRAYER_ADHAN,
            PrayerNotificationScheduler.channelForSound(NotificationSoundStyle.DEFAULT),
        )
        assertEquals(
            PrayerNotificationScheduler.CHANNEL_PRAYER_ATHAN,
            PrayerNotificationScheduler.channelForSound(NotificationSoundStyle.ATHAN, hasBundledAthan = true),
        )
        assertEquals(
            PrayerNotificationScheduler.CHANNEL_PRAYER_ADHAN,
            PrayerNotificationScheduler.channelForSound(NotificationSoundStyle.ATHAN, hasBundledAthan = false),
        )
        assertEquals(
            PrayerNotificationScheduler.CHANNEL_PRAYER_SILENT,
            PrayerNotificationScheduler.channelForSound(NotificationSoundStyle.SILENT),
        )
        assertNotNull(PrayerNotificationScheduler.LEGACY_CHANNEL_PRAYER_CHIME)
    }
}
