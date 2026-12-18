package com.example

import androidx.compose.ui.test.assertContentDescriptionContains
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
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.GpsFailure
import com.example.domain.model.MonthSyncMetadata
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.OfflineStorageSummary
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.domain.usecase.PrayerStreakSummary
import com.example.domain.usecase.TrackerAnalyticsEngine
import com.example.feature.SettingsUiState
import com.example.feature.TodayUiState
import com.example.feature.TrackerReportTab
import com.example.feature.TrackerUiState
import com.example.feature.location.LocationPickerSheet
import com.example.feature.settings.SettingsScreen
import com.example.feature.today.TodayScreen
import com.example.feature.tracker.TrackerScreen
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
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalahSlUiFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val colomboZone = ZoneId.of("Asia/Colombo")

    private fun buildTodayState(
        now: ZonedDateTime = ZonedDateTime.of(2026, 12, 6, 11, 0, 0, 0, colomboZone),
        gpsFailure: GpsFailure? = null,
        timeFormat: TimeFormat = TimeFormat.H12,
        slotStates: Map<PrayerSlot, DerivedPrayerSlotState> = mapOf(
            PrayerSlot.FAJR to DerivedPrayerSlotState.UNLOGGED,
            PrayerSlot.DHUHR to DerivedPrayerSlotState.UPCOMING,
            PrayerSlot.ASR to DerivedPrayerSlotState.UPCOMING,
            PrayerSlot.MAGHRIB to DerivedPrayerSlotState.UPCOMING,
            PrayerSlot.ISHA to DerivedPrayerSlotState.UPCOMING,
        ),
        streakSummary: PrayerStreakSummary = PrayerStreakSummary(
            currentStreakDays = 0,
            bestStreakDays = 0,
            todayPrayedCount = 0,
            todayLoggedCount = 0,
            todayOnTimeCount = 0,
            todayHasExplicitMissed = false,
            trackingStartDate = null,
        ),
    ): Pair<TodayUiState, ColomboTimeEngine> {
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
        val analytics = TrackerAnalyticsEngine(engine)
        val allowedBySlot = PrayerSlot.obligatoryEntries.associateWith { slot ->
            analytics.allowedStatusesForSlot(now.toLocalDate(), slot, today, now)
        }
        val state = TodayUiState(
            nowColombo = now,
            todayDate = now.toLocalDate(),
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
            todaySlotStates = slotStates,
            todayAllowedStatuses = allowedBySlot,
            streakSummary = streakSummary,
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

        composeRule.onNodeWithTag("live_colombo_clock").assertDoesNotExist()
        composeRule.onNodeWithTag("location_selector_button").assertIsDisplayed()
        composeRule.onNodeWithText("Dehiwala, Colombo").assertDoesNotExist()
        composeRule.onNodeWithTag("next_prayer_hero_card").assertIsDisplayed()
        composeRule.onNodeWithText("NEXT SALAH").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_countdown_text").assertTextContains("01:04:00")
        composeRule.onNodeWithTag("prayer_card_fajr").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("prayer_log_chip_fajr").assertTextContains("Prayed?")
        composeRule.onNodeWithTag("prayer_card_sunrise").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Shuruq · Fajr ends").assertIsDisplayed()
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
            userPrefs = UserPrefs(
                slug = "colombo",
                locationName = "Colombo District, Gampaha District, Kalutara District",
            ),
            offlineSummary = OfflineStorageSummary(
                "colombo",
                2026,
                12,
                365,
                System.currentTimeMillis() - 60_000L,
            ),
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

        composeRule.onNodeWithTag("offline_location_name_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("offline_sync_age_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync_full_year_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_widget_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_streak_widget_button").assertDoesNotExist()
        composeRule.onNodeWithTag("app_updates_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("check_updates_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("app_version_note").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()

        assertTrue(syncTriggered)
        assertTrue(pinTriggered)
        assertTrue(checkUpdatesTriggered)
    }

    @Test
    fun `today quick selector logs passed prayer explicitly and blocks upcoming prayer`() {
        val (state, engine) = buildTodayState()
        var loggedSlot: PrayerSlot? = null
        var loggedStatus: PrayerLogStatus? = null

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TodayScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onCopyDayTimes = {},
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                    onSetPrayerLogStatus = { slot, status ->
                        loggedSlot = slot
                        loggedStatus = status
                    },
                )
            }
        }
        composeRule.waitForIdle()

        // Upcoming Dhuhr at 11:00 cannot open bottom sheet
        composeRule.onNodeWithTag("prayer_card_dhuhr").performScrollTo().performClick()
        composeRule.onNodeWithTag("prayer_sheet_dhuhr_on_time").assertDoesNotExist()

        // Passed Fajr opens bottom sheet with On Time (Jamath) and selects ON_TIME
        composeRule.onNodeWithTag("prayer_card_fajr").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prayer_sheet_fajr_on_time")
            .assertIsDisplayed()
            .assertTextContains("On Time (Jamath)")
        composeRule.onNodeWithTag("prayer_sheet_fajr_on_time").performClick()
        composeRule.waitForIdle()

        assertEquals(PrayerSlot.FAJR, loggedSlot)
        assertEquals(PrayerLogStatus.ON_TIME, loggedStatus)
    }

    @Test
    fun `active fajr window restricts late qaza and missed while allowing on time`() {
        val activeFajrNow = ZonedDateTime.of(2026, 12, 6, 5, 30, 0, 0, colomboZone)
        val (state, engine) = buildTodayState(
            now = activeFajrNow,
            slotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.UNLOGGED,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.ASR to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.ISHA to DerivedPrayerSlotState.UPCOMING,
            ),
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.LIGHT) {
                TodayScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onCopyDayTimes = {},
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("prayer_card_fajr").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("prayer_sheet_fajr_on_time")
            .assertIsDisplayed()
            .assertTextContains("On Time (Jamath)")
        composeRule.onNodeWithTag("prayer_sheet_fajr_late").assertDoesNotExist()
        composeRule.onNodeWithTag("prayer_sheet_fajr_missed").assertDoesNotExist()
        composeRule.onNodeWithTag("prayer_sheet_window_open_note_fajr").assertIsDisplayed()
    }

    @Test
    fun `post isha does not show alhamdulillah unless all five prayers are prayed`() {
        val postIshaNow = ZonedDateTime.of(2026, 12, 6, 20, 30, 0, 0, colomboZone)
        val (state, engine) = buildTodayState(
            now = postIshaNow,
            slotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ASR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ISHA to DerivedPrayerSlotState.MISSED,
            ),
            streakSummary = PrayerStreakSummary(
                currentStreakDays = 0,
                bestStreakDays = 5,
                todayPrayedCount = 4,
                todayLoggedCount = 5,
                todayOnTimeCount = 4,
                todayHasExplicitMissed = true,
                trackingStartDate = LocalDate.of(2026, 12, 1),
            ),
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TodayScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onCopyDayTimes = {},
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Isha has begun · Next is tomorrow's Fajr").assertIsDisplayed()
        composeRule.onNodeWithText("Today · 4/5 prayers prayed").assertIsDisplayed()
        composeRule.onNodeWithText("All 5 recorded · Missed noted (tap below for Qaza)").assertIsDisplayed()
        composeRule.onNodeWithText("Alhamdulillah", substring = true).assertDoesNotExist()
    }

    @Test
    fun `post isha shows alhamdulillah and qaza badge when all five prayers are prayed`() {
        val postIshaNow = ZonedDateTime.of(2026, 12, 6, 20, 30, 0, 0, colomboZone)
        val (state, engine) = buildTodayState(
            now = postIshaNow,
            slotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ASR to DerivedPrayerSlotState.LATE,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ISHA to DerivedPrayerSlotState.ON_TIME,
            ),
            streakSummary = PrayerStreakSummary(
                currentStreakDays = 4,
                bestStreakDays = 4,
                todayPrayedCount = 5,
                todayLoggedCount = 5,
                todayOnTimeCount = 4,
                todayHasExplicitMissed = false,
                trackingStartDate = LocalDate.of(2026, 12, 1),
            ),
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TodayScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    timeEngine = engine,
                    onOpenLocationPicker = {},
                    onRequestGpsDetect = {},
                    onDismissGpsFailure = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                    onCopyDayTimes = {},
                    onShareDayTimes = {},
                    onRetrySync = {},
                    onBrowseMonthlyArchive = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Alhamdulillah · Today's Salah complete").assertIsDisplayed()
        composeRule.onNodeWithText("Alhamdulillah · 5/5 prayers prayed").assertIsDisplayed()
        composeRule.onNodeWithTag("prayer_log_chip_fajr").performScrollTo().assertTextContains("Jamath")
        composeRule.onNodeWithTag("prayer_log_chip_asr").performScrollTo().assertTextContains("Qaza")
    }

    @Test
    fun `tracker screen renders streak hero weekly matrix and daily muhasabah labels`() {
        val now = ZonedDateTime.of(2026, 12, 6, 13, 0, 0, 0, colomboZone)
        val today = now.toLocalDate()
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val analytics = TrackerAnalyticsEngine(engine)
        val entries = (1L..3L).flatMap { d ->
            PrayerSlot.obligatoryEntries.map { slot ->
                PrayerLogEntry(today.minusDays(d).toString(), slot, PrayerLogStatus.ON_TIME)
            }
        }
        val state = TrackerUiState(
            todayDate = today,
            selectedDate = today,
            selectedDateSchedule = null,
            selectedDateSlotStates = PrayerSlot.obligatoryEntries.associateWith {
                if (it == PrayerSlot.FAJR || it == PrayerSlot.DHUHR) {
                    DerivedPrayerSlotState.UNLOGGED
                } else {
                    DerivedPrayerSlotState.UPCOMING
                }
            },
            streaks = analytics.computeStreaks(entries, now),
            weeklyReport = analytics.buildWeeklyReport(today, entries, null, now),
            monthlyReport = analytics.buildMonthlyReport(YearMonth.from(today), entries, null, now),
            selectedReportTab = TrackerReportTab.WEEKLY,
            userPrefs = UserPrefs(),
            hasAnyLogs = true,
            canStepSelectedDateNext = false,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TrackerScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    onSetPrayerLogStatus = { _, _, _ -> },
                    onSelectDate = {},
                    onStepDate = {},
                    onJumpToToday = {},
                    onStepWeek = {},
                    onStepMonth = {},
                    onSelectReportTab = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Daily Muhasabah").assertIsDisplayed()
        composeRule.onNodeWithTag("tracker_streak_hero_card").assertIsDisplayed()
        composeRule.onNodeWithText("SALAH STREAK").assertIsDisplayed()
        composeRule.onNodeWithTag("tracker_current_streak_text").assertTextContains("3 days")
        composeRule.onNodeWithTag("tracker_report_tab_weekly").performScrollTo().assertTextContains("Weekly")
        composeRule.onNodeWithTag("tracker_report_tab_monthly").performScrollTo().assertTextContains("Monthly")
        composeRule.onNodeWithTag("weekly_matrix_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WEEKLY SALAH OVERVIEW").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PRAYED").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ON TIME").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("RECORDED").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `tracker logger enforces active prayer window and surfaces missing today timetable safely`() {
        val activeFajrNow = ZonedDateTime.of(2026, 12, 6, 5, 30, 0, 0, colomboZone)
        val today = activeFajrNow.toLocalDate()
        val engine = ColomboTimeEngine(Clock.fixed(activeFajrNow.toInstant(), colomboZone))
        val analytics = TrackerAnalyticsEngine(engine)
        val schedule = DailyPrayerTimes(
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
        val state = TrackerUiState(
            todayDate = today,
            selectedDate = today,
            selectedDateSchedule = schedule,
            selectedDateSlotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.UNLOGGED,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.ASR to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.UPCOMING,
                PrayerSlot.ISHA to DerivedPrayerSlotState.UPCOMING,
            ),
            selectedDateAllowedStatuses = PrayerSlot.obligatoryEntries.associateWith { slot ->
                analytics.allowedStatusesForSlot(today, slot, schedule, activeFajrNow)
            },
            streaks = analytics.computeStreaks(emptyList(), activeFajrNow),
            weeklyReport = analytics.buildWeeklyReport(today, emptyList(), schedule, activeFajrNow),
            monthlyReport = analytics.buildMonthlyReport(YearMonth.from(today), emptyList(), schedule, activeFajrNow),
            selectedReportTab = TrackerReportTab.WEEKLY,
            userPrefs = UserPrefs(),
            hasAnyLogs = false,
            canStepSelectedDateNext = false,
            isMissingSelectedTodaySchedule = false,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.LIGHT) {
                TrackerScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    onSetPrayerLogStatus = { _, _, _ -> },
                    onSelectDate = {},
                    onStepDate = {},
                    onJumpToToday = {},
                    onStepWeek = {},
                    onStepMonth = {},
                    onSelectReportTab = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tracker_empty_state_card").assertDoesNotExist()
        composeRule.onNodeWithText("Begin Your Daily Muhasabah").assertDoesNotExist()
        composeRule.onNodeWithTag("tracker_row_fajr").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("prayer_sheet_fajr_on_time")
            .assertIsDisplayed()
            .assertTextContains("On Time (Jamath)")
        composeRule.onNodeWithTag("prayer_sheet_fajr_late").assertDoesNotExist()
        composeRule.onNodeWithTag("prayer_sheet_fajr_missed").assertDoesNotExist()
        composeRule.onNodeWithTag("prayer_sheet_window_open_note_fajr").assertIsDisplayed()
    }

    @Test
    fun `tracker monthly calendar distinguishes before you started from unmarked and guards alhamdulillah`() {
        val postIshaNow = ZonedDateTime.of(2026, 12, 6, 20, 30, 0, 0, colomboZone)
        val today = postIshaNow.toLocalDate()
        val engine = ColomboTimeEngine(Clock.fixed(postIshaNow.toInstant(), colomboZone))
        val analytics = TrackerAnalyticsEngine(engine)
        val trackingStart = LocalDate.of(2026, 12, 4)
        val entries = listOf(
            PrayerLogEntry("2026-12-06", PrayerSlot.FAJR, PrayerLogStatus.ON_TIME),
            PrayerLogEntry("2026-12-06", PrayerSlot.DHUHR, PrayerLogStatus.ON_TIME),
            PrayerLogEntry("2026-12-06", PrayerSlot.ASR, PrayerLogStatus.LATE),
            PrayerLogEntry("2026-12-06", PrayerSlot.MAGHRIB, PrayerLogStatus.ON_TIME),
            PrayerLogEntry("2026-12-06", PrayerSlot.ISHA, PrayerLogStatus.MISSED),
        )
        var selectedHeatmapDate: LocalDate? = null

        val state = TrackerUiState(
            todayDate = today,
            selectedDate = today,
            selectedDateSchedule = null,
            selectedDateSlotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ASR to DerivedPrayerSlotState.LATE,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ISHA to DerivedPrayerSlotState.MISSED,
            ),
            selectedDateAllowedStatuses = emptyMap(),
            streaks = analytics.computeStreaks(entries, postIshaNow, trackingStart),
            weeklyReport = analytics.buildWeeklyReport(today, entries, null, postIshaNow, trackingStart),
            monthlyReport = analytics.buildMonthlyReport(YearMonth.from(today), entries, null, postIshaNow, trackingStart),
            selectedReportTab = TrackerReportTab.MONTHLY,
            userPrefs = UserPrefs(),
            hasAnyLogs = true,
            canStepSelectedDateNext = false,
            isMissingSelectedTodaySchedule = true,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TrackerScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    onSetPrayerLogStatus = { _, _, _ -> },
                    onSelectDate = { selectedHeatmapDate = it },
                    onStepDate = {},
                    onJumpToToday = {},
                    onStepWeek = {},
                    onStepMonth = {},
                    onSelectReportTab = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Alhamdulillah", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("All 5 recorded today · Missed noted (tap below if made up as Qaza)")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("tracker_missing_schedule_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SALAH CALENDAR").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Before You Started").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("BY PRAYER").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("heatmap_day_2026-12-02")
            .performScrollTo()
            .assertContentDescriptionContains("Before You Started", substring = true)
            .performClick()
        composeRule.onNodeWithTag("heatmap_day_2026-12-05")
            .performScrollTo()
            .assertContentDescriptionContains("Unmarked", substring = true)
        assertEquals(LocalDate.of(2026, 12, 2), selectedHeatmapDate)
    }

    @Test
    fun `settings clear prayer history prompts confirmation dialog and invokes callback`() {
        var cleared = false
        var reminderToggled = false
        val settingsState = SettingsUiState(
            userPrefs = UserPrefs(
                notificationPrefs = NotificationPrefs(
                    masterEnabled = true,
                    postIshaReminderEnabled = true,
                    postIshaReminderDelayMinutes = 30,
                ),
            ),
            offlineSummary = null,
            isSyncingFullYear = false,
            lastYearSyncResult = null,
            apiHealth = null,
            isCheckingHealth = false,
            canScheduleExactAlarms = true,
            hasNotificationPermission = true,
            scheduledAlarmsCount = 0,
            testAlertFeedback = null,
            postIshaPreviewTime = "7:45 PM",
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
                    onSyncFullYear = {},
                    onRefreshHealth = {},
                    onOpenAcjuWeb = {},
                    onTogglePostIshaReminder = { reminderToggled = !it },
                    onClearPrayerHistory = { cleared = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("ADHAN & PRAYER ALERTS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Prayer Notifications").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("At Prayer Time").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Default Tone").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Adhan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("POST-ISHA MUHASABAH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("OFFLINE TIMETABLE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PRIVACY & LOCAL DATA").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("post_isha_delay_30").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_isha_reminder_switch").performScrollTo().performClick()
        assertTrue(reminderToggled)

        composeRule.onNodeWithTag("clear_prayer_history_button").performScrollTo().assertTextContains("Clear Salah History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear Salah History?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_prayer_history_button").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)
    }

    @Test
    fun `settings screen and weekly matrix render in light theme with talkback descriptions`() {
        val now = ZonedDateTime.of(2026, 12, 6, 13, 0, 0, 0, colomboZone)
        val today = now.toLocalDate()
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val analytics = TrackerAnalyticsEngine(engine)
        val trackerState = TrackerUiState(
            todayDate = today,
            selectedDate = today,
            selectedDateSchedule = null,
            selectedDateSlotStates = PrayerSlot.obligatoryEntries.associateWith { DerivedPrayerSlotState.UNLOGGED },
            streaks = analytics.computeStreaks(emptyList(), now),
            weeklyReport = analytics.buildWeeklyReport(today, emptyList(), null, now, LocalDate.of(2026, 12, 4)),
            monthlyReport = analytics.buildMonthlyReport(YearMonth.from(today), emptyList(), null, now, LocalDate.of(2026, 12, 4)),
            selectedReportTab = TrackerReportTab.WEEKLY,
            userPrefs = UserPrefs(themeMode = ThemeMode.LIGHT),
            hasAnyLogs = false,
            canStepSelectedDateNext = false,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.LIGHT) {
                TrackerScreen(
                    state = trackerState,
                    formatter = PrayerFormatter(engine),
                    onSetPrayerLogStatus = { _, _, _ -> },
                    onSelectDate = {},
                    onStepDate = {},
                    onJumpToToday = {},
                    onStepWeek = {},
                    onStepMonth = {},
                    onSelectReportTab = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("weekly_day_col_2026-12-02")
            .performScrollTo()
            .assertContentDescriptionContains("Before You Started", substring = true)
        composeRule.onNodeWithTag("tracker_row_fajr")
            .performScrollTo()
            .assertContentDescriptionContains("Fajr", substring = true)
    }

    @Test
    fun `tracker screen hero card updates streak and day progress when viewing past days`() {
        val now = ZonedDateTime.of(2026, 12, 6, 20, 0, 0, 0, colomboZone)
        val today = now.toLocalDate()
        val pastDate = LocalDate.of(2026, 12, 4)
        val engine = ColomboTimeEngine(Clock.fixed(now.toInstant(), colomboZone))
        val analytics = TrackerAnalyticsEngine(engine)
        val entries = buildList {
            // Dec 3 & Dec 4 completed (2-day past streak), Dec 5 empty, Today (Dec 6) 1/5
            PrayerSlot.obligatoryEntries.forEach { slot ->
                add(PrayerLogEntry("2026-12-03", slot, PrayerLogStatus.ON_TIME))
                add(
                    PrayerLogEntry(
                        "2026-12-04",
                        slot,
                        if (slot == PrayerSlot.FAJR) PrayerLogStatus.LATE else PrayerLogStatus.ON_TIME,
                    ),
                )
            }
            add(PrayerLogEntry("2026-12-06", PrayerSlot.FAJR, PrayerLogStatus.ON_TIME))
        }
        val state = TrackerUiState(
            todayDate = today,
            selectedDate = pastDate,
            selectedDateSchedule = null,
            selectedDateSlotStates = mapOf(
                PrayerSlot.FAJR to DerivedPrayerSlotState.LATE,
                PrayerSlot.DHUHR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ASR to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.MAGHRIB to DerivedPrayerSlotState.ON_TIME,
                PrayerSlot.ISHA to DerivedPrayerSlotState.ON_TIME,
            ),
            streaks = analytics.computeStreaks(entries, now),
            selectedDaySummary = analytics.computeSelectedDaySummary(pastDate, entries, now),
            weeklyReport = analytics.buildWeeklyReport(pastDate, entries, null, now),
            monthlyReport = analytics.buildMonthlyReport(YearMonth.from(pastDate), entries, null, now),
            selectedReportTab = TrackerReportTab.WEEKLY,
            userPrefs = UserPrefs(),
            hasAnyLogs = true,
            canStepSelectedDateNext = true,
        )

        composeRule.setContent {
            SalahSlTheme(themeMode = ThemeMode.DARK) {
                TrackerScreen(
                    state = state,
                    formatter = PrayerFormatter(engine),
                    onSetPrayerLogStatus = { _, _, _ -> },
                    onSelectDate = {},
                    onStepDate = {},
                    onJumpToToday = {},
                    onStepWeek = {},
                    onStepMonth = {},
                    onSelectReportTab = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tracker_today_shortcut").assertIsDisplayed()
        composeRule.onNodeWithTag("tracker_date_prev").assertIsDisplayed()
        composeRule.onNodeWithTag("tracker_date_next").assertIsDisplayed()
        composeRule.onNodeWithTag("weekly_prev_button").assertDoesNotExist()
        composeRule.onNodeWithTag("weekly_next_button").assertDoesNotExist()
        composeRule.onNodeWithTag("tracker_current_streak_text").assertTextContains("2 days")
        composeRule.onNodeWithText("4 on time · 4 Dec 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Alhamdulillah · All 5 daily prayers marked (4 Dec 2026)").assertIsDisplayed()
        composeRule.onNodeWithText("5/5").assertIsDisplayed()
    }
}
