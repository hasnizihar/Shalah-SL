package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlTheme
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.AcjuLocation
import com.example.domain.model.ApiHealthStatus
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DefaultAcjuRegions
import com.example.domain.model.GpsFailure
import com.example.domain.model.MonthSyncMetadata
import com.example.domain.model.OfflineStorageSummary
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.feature.SettingsUiState
import com.example.feature.TodayUiState
import com.example.feature.location.LocationPickerSheet
import com.example.feature.settings.SettingsScreen
import com.example.feature.today.TodayScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalahSlUiFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val colomboZone = ZoneId.of("Asia/Colombo")

    private fun buildTodayState(
        gpsFailure: GpsFailure? = null,
        timeFormat: TimeFormat = TimeFormat.H12,
    ): Pair<TodayUiState, ColomboTimeEngine> {
        val now = ZonedDateTime.of(2026, 12, 6, 11, 0, 0, 0, colomboZone)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val today = DailyPrayerTimes(
            slug = "colombo",
            date = "2026-12-06",
            year = 2026,
            month = 12,
            fajr = "04:55",
            sunrise = "06:10",
            dhuhr = "12:04",
            asr = "15:23",
            maghrib = "17:58",
            isha = "19:11",
        )
        val state = TodayUiState(
            nowColombo = now,
            todayDate = LocalDate.of(2026, 12, 6),
            userPrefs = UserPrefs(
                slug = "colombo",
                locationName = "Colombo",
                resolvedDistrict = "Colombo",
                resolvedDsDivision = "Dehiwala",
                isGpsResolved = true,
                timeFormat = timeFormat,
            ),
            todaySchedule = today,
            tomorrowSchedule = null,
            nextPrayer = engine.resolveNextPrayer(today, null, now),
            currentMonthMeta = MonthSyncMetadata(
                slug = "colombo",
                year = 2026,
                month = 12,
                sourcePdfUrl = "https://salahsl.vercel.app/pdfs/colombo-2026-12.pdf",
                dayCount = 31,
                expectedDays = 31,
                isComplete = true,
                lastSyncedAt = System.currentTimeMillis() - 60_000L,
            ),
            isSyncing = false,
            isGpsDetecting = false,
            isOfflineCachedMode = false,
            gpsFailure = gpsFailure,
            scheduleError = null,
            isDataNotAvailable = false,
        )
        return state to engine
    }

    @Test
    fun `today screen renders hero countdown 6 prayer cards and handles copy action`() {
        val (state, engine) = buildTodayState()
        val formatter = PrayerFormatter(engine)
        var copiedPayload: String? = null

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TodayScreen(
                    state = state,
                    formatter = formatter,
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onToggleTimeFormat = {},
                    onCopyDayTimes = { copiedPayload = it },
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("next_prayer_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_countdown_text").assertTextContains("01:04:00")
        composeRule.onNodeWithTag("prayer_card_fajr").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("prayer_card_sunrise").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("prayer_card_dhuhr").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("prayer_card_isha").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("copy_times_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val payload = copiedPayload
        assertNotNull(payload)
        assertTrue(payload!!.contains("Colombo (Dehiwala, Colombo)"))
        assertTrue(payload.contains("12:04 PM"))
        composeRule.onNodeWithText("Copied").assertIsDisplayed()
    }

    @Test
    fun `today screen surfaces granular GPS failure notice without blocking timetable`() {
        val (state, engine) = buildTodayState(gpsFailure = GpsFailure.OutsideSriLanka)
        var dismissed = false

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TodayScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = { dismissed = true },
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onToggleTimeFormat = {},
                    onCopyDayTimes = {},
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gps_failure_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Outside Sri Lanka detected").assertIsDisplayed()
        composeRule.onNodeWithTag("next_prayer_hero_card").assertIsDisplayed()
        assertEquals(false, dismissed)
    }

    @Test
    fun `location picker filters 13 Sri Lankan ACJU zones by city and selects region`() {
        var selectedLocation: AcjuLocation? = null

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                LocationPickerSheet(
                    locations = DefaultAcjuRegions.all,
                    selectedSlug = "colombo",
                    isGpsDetecting = false,
                    onSelectLocation = { selectedLocation = it },
                    onUseGps = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("location_search_input").performTextInput("Kattankudy")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("location_option_batticaloa").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals("batticaloa", selectedLocation?.slug)
    }

    @Test
    fun `settings screen renders offline sync widget pin app updates and triggers callbacks`() {
        var syncTriggered = false
        var pinTriggered = false
        var checkUpdatesTriggered = false
        val settingsState = SettingsUiState(
            userPrefs = UserPrefs(slug = "colombo", locationName = "Colombo"),
            offlineSummary = OfflineStorageSummary("colombo", 2026, 12, 365, System.currentTimeMillis()),
            isSyncingFullYear = false,
            lastYearSyncResult = null,
            apiHealth = ApiHealthStatus(true, listOf(2025, 2026), System.currentTimeMillis(), "Operational"),
            isCheckingHealth = false,
            canScheduleExactAlarms = true,
            hasNotificationPermission = true,
            scheduledAlarmsCount = 50,
            testAlertFeedback = null,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                SettingsScreen(
                    state = settingsState,
                    currentYear = 2026,
                    formatter = PrayerFormatter(),
                    onSetTimeFormat = {},
                    onSetThemeMode = {},
                    onToggleMasterNotifications = {},
                    onTogglePrayerSlot = { _, _ -> },
                    onSetPreAlertMinutes = {},
                    onSetSoundStyle = {},
                    onSendTestAlert = {},
                    onOpenExactAlarmSettings = {},
                    onSyncFullYear = { syncTriggered = true },
                    onRefreshHealth = {},
                    onOpenAcjuWeb = {},
                    onCheckForUpdates = { checkUpdatesTriggered = true },
                    canPinWidget = true,
                    onPinWidget = { pinTriggered = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sync_full_year_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_widget_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("app_updates_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("check_updates_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("app_version_note").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()

        assertTrue(syncTriggered)
        assertTrue(pinTriggered)
        assertTrue(checkUpdatesTriggered)
    }
}
