package com.example.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.BuildConfig
import com.example.core.common.PrayerFormatter
import com.example.core.notifications.PrayerNotificationScheduler
import com.example.core.time.ColomboTimeEngine
import com.example.core.update.ApkDownloadOutcome
import com.example.core.update.AppUpdateManager
import com.example.core.update.AppUpdateNotifier
import com.example.core.update.UpdateCheckCoordinator
import com.example.core.update.UpdatePolicyEvaluator
import com.example.data.local.UserPreferencesStore
import com.example.data.remote.dto.ApiResult
import com.example.data.remote.dto.SalahSlApiError
import com.example.data.repository.PrayerRepository
import com.example.domain.model.AcjuLocation
import com.example.domain.model.ApiHealthStatus
import com.example.domain.model.AppUpdateStatus
import com.example.domain.model.AppUpdateUiState
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DefaultAcjuRegions
import com.example.domain.model.GpsFailure
import com.example.domain.model.MonthSyncMetadata
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.OfflineStorageSummary
import com.example.domain.model.PrayerSlot
import com.example.domain.model.PrayerWindowProgress
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.domain.model.YearSyncResult
import com.example.feature.location.DeviceLocationOutcome
import com.example.feature.location.LocationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime

data class TodayUiState(
    val nowColombo: ZonedDateTime,
    val todayDate: LocalDate,
    val userPrefs: UserPrefs,
    val todaySchedule: DailyPrayerTimes?,
    val tomorrowSchedule: DailyPrayerTimes?,
    val nextPrayer: NextPrayerStatus?,
    val currentPrayer: PrayerSlot? = null,
    val prayerProgress: PrayerWindowProgress? = null,
    val currentMonthMeta: MonthSyncMetadata?,
    val isSyncing: Boolean,
    val isGpsDetecting: Boolean,
    val isOfflineCachedMode: Boolean,
    val gpsFailure: GpsFailure?,
    val scheduleError: String?,
    val isDataNotAvailable: Boolean,
)

data class MonthlyUiState(
    val selectedYear: Int,
    val selectedMonth: Int,
    val todayDate: LocalDate,
    val userPrefs: UserPrefs,
    val days: List<DailyPrayerTimes>,
    val metadata: MonthSyncMetadata?,
    val isLoading: Boolean,
    val errorMessage: String?,
    val isDataNotAvailable: Boolean,
    val availableYears: List<Int>,
)

data class SettingsUiState(
    val userPrefs: UserPrefs,
    val offlineSummary: OfflineStorageSummary?,
    val isSyncingFullYear: Boolean,
    val lastYearSyncResult: YearSyncResult?,
    val apiHealth: ApiHealthStatus?,
    val isCheckingHealth: Boolean,
    val canScheduleExactAlarms: Boolean,
    val hasNotificationPermission: Boolean,
    val scheduledAlarmsCount: Int?,
    val testAlertFeedback: String?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SalahSlViewModel(
    private val repository: PrayerRepository,
    private val prefsStore: UserPreferencesStore,
    private val timeEngine: ColomboTimeEngine,
    val formatter: PrayerFormatter,
    private val notificationScheduler: PrayerNotificationScheduler,
    private val locationHelper: LocationHelper,
    private val appUpdateManager: AppUpdateManager? = null,
    private val appUpdateNotifier: AppUpdateNotifier? = null,
    private val installedVersionName: String = BuildConfig.VERSION_NAME,
    private val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val onWidgetRefresh: () -> Unit = {},
) : ViewModel() {

    private val _nowColombo = MutableStateFlow(timeEngine.getSriLankaNow())
    val nowColombo: StateFlow<ZonedDateTime> = _nowColombo.asStateFlow()

    private val _isPrefsLoaded = MutableStateFlow(false)
    val isPrefsLoaded: StateFlow<Boolean> = _isPrefsLoaded.asStateFlow()

    val userPrefs: StateFlow<UserPrefs> = repository.userPrefs
        .onEach { _isPrefsLoaded.value = true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPrefs(),
        )

    val locations: StateFlow<List<AcjuLocation>> = repository.observeLocations().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DefaultAcjuRegions.all,
    )

    // Today transient state
    private val _isTodaySyncing = MutableStateFlow(false)
    private val _isGpsDetecting = MutableStateFlow(false)
    private val _isOfflineMode = MutableStateFlow(false)
    private val _gpsFailure = MutableStateFlow<GpsFailure?>(null)
    private val _gpsFeedbackMessage = MutableStateFlow<String?>(null)
    val gpsFeedbackMessage: StateFlow<String?> = _gpsFeedbackMessage.asStateFlow()
    private val _todayError = MutableStateFlow<String?>(null)
    private val _todayDataNotAvailable = MutableStateFlow(false)

    // Monthly state
    private val initialToday = timeEngine.todayDate()
    private val _monthlyYearMonth = MutableStateFlow(initialToday.year to initialToday.monthValue)
    private val _isMonthlyLoading = MutableStateFlow(false)
    private val _monthlyError = MutableStateFlow<String?>(null)
    private val _monthlyDataNotAvailable = MutableStateFlow(false)

    // Settings state
    private val _isSyncingFullYear = MutableStateFlow(false)
    private val _lastYearSyncResult = MutableStateFlow<YearSyncResult?>(null)
    private val _apiHealth = MutableStateFlow<ApiHealthStatus?>(null)
    private val _isCheckingHealth = MutableStateFlow(false)
    private val _canScheduleExactAlarms = MutableStateFlow(notificationScheduler.canScheduleExactAlarms())
    private val _hasNotificationPermission = MutableStateFlow(notificationScheduler.hasNotificationPermission())
    private val _scheduledAlarmsCount = MutableStateFlow<Int?>(null)
    private val _testAlertFeedback = MutableStateFlow<String?>(null)

    // In-app update state
    private val _appUpdateUiState = MutableStateFlow(
        AppUpdateUiState(
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
        ),
    )
    val appUpdateUiState: StateFlow<AppUpdateUiState> = _appUpdateUiState.asStateFlow()

    private val _pendingInstallApkPath = MutableStateFlow<String?>(null)
    val pendingInstallApkPath: StateFlow<String?> = _pendingInstallApkPath.asStateFlow()

    private var updateDownloadJob: Job? = null

    private val updateCheckCoordinator: UpdateCheckCoordinator? by lazy {
        val manager = appUpdateManager ?: return@lazy null
        UpdateCheckCoordinator(
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            nowMsProvider = nowMsProvider,
            readPrefs = { prefsStore.getUpdatePrefsOnce() },
            recordSuccessfulCheck = { checkedAtMs, versionName, versionCode ->
                prefsStore.recordUpdateCheck(
                    checkedAtMs = checkedAtMs,
                    latestVersionName = versionName,
                    latestVersionCode = versionCode,
                )
            },
            recordNotifiedVersion = { versionCode ->
                prefsStore.setNotifiedUpdateVersionCode(versionCode)
            },
            fetchManifest = { manager.fetchManifest() },
            postNotification = { currentVersionName, manifest, mandatory ->
                appUpdateNotifier?.notifyUpdateAvailable(
                    installedVersionName = currentVersionName,
                    manifest = manifest,
                    mandatory = mandatory,
                ) == true
            },
            dismissNotification = { appUpdateNotifier?.dismissNotification() },
        )
    }

    private val todayDateFlow: StateFlow<LocalDate> = _nowColombo
        .map { it.toLocalDate() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialToday)

    private val todayScheduleFlow: StateFlow<DailyPrayerTimes?> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        todayDateFlow,
    ) { slug, date -> slug to timeEngine.dateStr(date) }
        .flatMapLatest { (slug, dateStr) -> repository.observeDay(slug, dateStr) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val tomorrowScheduleFlow: StateFlow<DailyPrayerTimes?> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        todayDateFlow,
    ) { slug, date -> slug to timeEngine.dateStr(date.plusDays(1)) }
        .flatMapLatest { (slug, tomorrowStr) -> repository.observeDay(slug, tomorrowStr) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val currentMonthMetaFlow: StateFlow<MonthSyncMetadata?> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        todayDateFlow,
    ) { slug, date -> Triple(slug, date.year, date.monthValue) }
        .flatMapLatest { (slug, y, m) -> repository.observeMonthMetadata(slug, y, m) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val todaySyncFlags = combine(
        _isTodaySyncing,
        _isGpsDetecting,
        _isOfflineMode,
        _gpsFailure,
        _todayError,
    ) { syncing, gps, offline, gpsFail, err ->
        TodayFlags(syncing, gps, offline, gpsFail, err)
    }

    val todayUiState: StateFlow<TodayUiState> = combine(
        _nowColombo,
        userPrefs,
        todayScheduleFlow,
        tomorrowScheduleFlow,
        currentMonthMetaFlow,
    ) { now, prefs, todaySched, tomorrowSched, meta ->
        val next = timeEngine.resolveNextPrayer(todaySched, tomorrowSched, now)
        val current = timeEngine.resolveCurrentPrayer(todaySched, now)
        val progress = timeEngine.computePrayerWindowProgress(todaySched, tomorrowSched, next, now)
        TodayCore(now, prefs, todaySched, tomorrowSched, next, current, progress, meta)
    }.combine(todaySyncFlags) { core, flags ->
        TodayUiState(
            nowColombo = core.now,
            todayDate = core.now.toLocalDate(),
            userPrefs = core.prefs,
            todaySchedule = core.todaySched,
            tomorrowSchedule = core.tomorrowSched,
            nextPrayer = core.next,
            currentPrayer = core.current,
            prayerProgress = core.progress,
            currentMonthMeta = core.meta,
            isSyncing = flags.isSyncing,
            isGpsDetecting = flags.isGpsDetecting,
            isOfflineCachedMode = flags.isOffline,
            gpsFailure = flags.gpsFailure,
            scheduleError = flags.error,
            isDataNotAvailable = _todayDataNotAvailable.value,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState(
            nowColombo = _nowColombo.value,
            todayDate = initialToday,
            userPrefs = userPrefs.value,
            todaySchedule = null,
            tomorrowSchedule = null,
            nextPrayer = null,
            currentPrayer = null,
            prayerProgress = null,
            currentMonthMeta = null,
            isSyncing = true,
            isGpsDetecting = false,
            isOfflineCachedMode = false,
            gpsFailure = null,
            scheduleError = null,
            isDataNotAvailable = false,
        ),
    )

    private val monthlyDaysFlow: StateFlow<List<DailyPrayerTimes>> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        _monthlyYearMonth,
    ) { slug, (year, month) -> Triple(slug, year, month) }
        .flatMapLatest { (slug, y, m) -> repository.observeMonth(slug, y, m) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val monthlyMetaFlow: StateFlow<MonthSyncMetadata?> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        _monthlyYearMonth,
    ) { slug, (year, month) -> Triple(slug, year, month) }
        .flatMapLatest { (slug, y, m) -> repository.observeMonthMetadata(slug, y, m) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val monthlyUiState: StateFlow<MonthlyUiState> = combine(
        _monthlyYearMonth,
        todayDateFlow,
        userPrefs,
        monthlyDaysFlow,
        monthlyMetaFlow,
    ) { (year, month), today, prefs, days, meta ->
        MonthlyCore(year, month, today, prefs, days, meta)
    }.combine(
        combine(_isMonthlyLoading, _monthlyError, _monthlyDataNotAvailable, _apiHealth) { l, e, d, h ->
            MonthlyFlags(l, e, d, h?.availableYears.orEmpty())
        },
    ) { core, flags ->
        val perpetualWindow = ((core.today.year - 2)..(core.today.year + 5)).toList()
        val years = (perpetualWindow + flags.availableYears + core.year).distinct().sorted()
        MonthlyUiState(
            selectedYear = core.year,
            selectedMonth = core.month,
            todayDate = core.today,
            userPrefs = core.prefs,
            days = core.days,
            metadata = core.meta,
            isLoading = flags.isLoading,
            errorMessage = flags.error,
            isDataNotAvailable = flags.dataNotAvailable,
            availableYears = years,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MonthlyUiState(
            selectedYear = initialToday.year,
            selectedMonth = initialToday.monthValue,
            todayDate = initialToday,
            userPrefs = userPrefs.value,
            days = emptyList(),
            metadata = null,
            isLoading = false,
            errorMessage = null,
            isDataNotAvailable = false,
            availableYears = listOf(initialToday.year),
        ),
    )

    private val offlineSummaryFlow: StateFlow<OfflineStorageSummary?> = combine(
        userPrefs.map { it.slug }.distinctUntilChanged(),
        todayDateFlow.map { it.year }.distinctUntilChanged(),
    ) { slug, year -> slug to year }
        .flatMapLatest { (slug, year) -> repository.observeOfflineStorageSummary(slug, year) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settingsUiState: StateFlow<SettingsUiState> = combine(
        userPrefs,
        offlineSummaryFlow,
        _isSyncingFullYear,
        _lastYearSyncResult,
        _apiHealth,
    ) { prefs, summary, syncingYear, yearResult, health ->
        SettingsCore(prefs, summary, syncingYear, yearResult, health)
    }.combine(
        combine(
            _isCheckingHealth,
            _canScheduleExactAlarms,
            _hasNotificationPermission,
            _scheduledAlarmsCount,
            _testAlertFeedback,
        ) { checking, exact, notifPerm, count, testMsg ->
            SettingsFlags(checking, exact, notifPerm, count, testMsg)
        },
    ) { core, flags ->
        SettingsUiState(
            userPrefs = core.prefs,
            offlineSummary = core.summary,
            isSyncingFullYear = core.syncingYear,
            lastYearSyncResult = core.yearResult,
            apiHealth = core.health,
            isCheckingHealth = flags.checkingHealth,
            canScheduleExactAlarms = flags.canExact,
            hasNotificationPermission = flags.hasNotifPerm,
            scheduledAlarmsCount = flags.scheduledCount,
            testAlertFeedback = flags.testFeedback,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            userPrefs = userPrefs.value,
            offlineSummary = null,
            isSyncingFullYear = false,
            lastYearSyncResult = null,
            apiHealth = null,
            isCheckingHealth = false,
            canScheduleExactAlarms = notificationScheduler.canScheduleExactAlarms(),
            hasNotificationPermission = notificationScheduler.hasNotificationPermission(),
            scheduledAlarmsCount = null,
            testAlertFeedback = null,
        ),
    )

    init {
        startColomboClockTicker()
        bootstrapData()
        observeSlugOrDateChangesForSync()
        observeUpdatePreferences()
        scheduleStartupUpdateCheck()
    }

    private fun startColomboClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = timeEngine.getSriLankaNow()
                _nowColombo.value = now
                delay(1_000L)
            }
        }
    }

    private fun bootstrapData() {
        viewModelScope.launch {
            repository.ensureSeededLocations()
            repository.syncLocationsIfStale()
        }
        viewModelScope.launch {
            refreshApiHealth()
        }
    }

    private fun observeSlugOrDateChangesForSync() {
        viewModelScope.launch {
            combine(
                userPrefs.map { it.slug }.distinctUntilChanged(),
                todayDateFlow,
            ) { slug, date -> slug to date }
                .collect { (slug, date) ->
                    syncCurrentSchedule(slug, date, force = false)
                }
        }

        // Automatically ensure tomorrow's real Fajr is fetched when post-Isha triggers TomorrowUnavailable
        viewModelScope.launch {
            todayUiState
                .map { Triple(it.userPrefs.slug, it.todayDate, it.nextPrayer is NextPrayerStatus.TomorrowUnavailable) }
                .distinctUntilChanged()
                .collect { (slug, today, needsTomorrow) ->
                    if (needsTomorrow) {
                        repository.ensureTomorrowSchedule(slug, today.plusDays(1))
                    }
                }
        }
    }

    fun onAppForeground() {
        refreshSystemNotificationCapabilities()
        onWidgetRefresh()
        // Auto-recover if the user just granted permission or turned on location in Settings
        val currentFailure = _gpsFailure.value
        val shouldRetryGps = (currentFailure == GpsFailure.PermissionDenied && locationHelper.hasAnyLocationPermission()) ||
            (currentFailure == GpsFailure.LocationServicesDisabled && locationHelper.isLocationEnabled())
        if (shouldRetryGps && !_isGpsDetecting.value) {
            detectLocationWithGps()
        }
        viewModelScope.launch {
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
        }
    }

    fun refreshSystemNotificationCapabilities() {
        _canScheduleExactAlarms.value = notificationScheduler.canScheduleExactAlarms()
        _hasNotificationPermission.value = notificationScheduler.hasNotificationPermission()
    }

    fun refreshToday(force: Boolean = true) {
        val slug = userPrefs.value.slug
        val today = todayDateFlow.value
        viewModelScope.launch {
            syncCurrentSchedule(slug, today, force = force)
        }
    }

    private suspend fun syncCurrentSchedule(slug: String, date: LocalDate, force: Boolean) {
        _isTodaySyncing.value = true
        _todayError.value = null
        _todayDataNotAvailable.value = false

        when (val res = repository.syncMonthIfNeeded(slug, date.year, date.monthValue, force = force)) {
            is ApiResult.Success -> {
                _isOfflineMode.value = false
                repository.prefetchNextMonthIfNeeded(slug)
                // Always verify tomorrow is available (crucial near month boundary / post-Isha)
                repository.ensureTomorrowSchedule(slug, date.plusDays(1))
                val count = notificationScheduler.rescheduleRollingNotifications()
                _scheduledAlarmsCount.value = count
                onWidgetRefresh()
            }
            is ApiResult.Failure -> {
                when (val err = res.error) {
                    is SalahSlApiError.DataNotAvailable -> {
                        _todayDataNotAvailable.value = true
                        _todayError.value = err.message
                    }
                    is SalahSlApiError.NetworkError -> {
                        _isOfflineMode.value = true
                    }
                    is SalahSlApiError.RateLimitExceeded -> {
                        _isOfflineMode.value = true
                    }
                    else -> {
                        _todayError.value = err.message
                    }
                }
            }
        }
        _isTodaySyncing.value = false
    }

    fun markInitialGpsPrompted() {
        viewModelScope.launch { prefsStore.markInitialGpsPrompted() }
    }

    fun onGpsPermissionDenied() {
        _gpsFailure.value = GpsFailure.PermissionDenied
        markInitialGpsPrompted()
    }

    fun detectLocationWithGps() {
        if (_isGpsDetecting.value) return
        viewModelScope.launch {
            _isGpsDetecting.value = true
            _gpsFailure.value = null
            prefsStore.markInitialGpsPrompted()

            when (val outcome = locationHelper.fetchCoarseCoordinates()) {
                is DeviceLocationOutcome.Failed -> {
                    _gpsFailure.value = outcome.failure
                }
                is DeviceLocationOutcome.Coordinates -> {
                    when (val resolved = repository.resolveGpsCoordinates(outcome.lat, outcome.lng)) {
                        is ApiResult.Success -> {
                            val r = resolved.value
                            prefsStore.setSelectedLocation(
                                slug = r.slug,
                                locationName = r.locationName,
                                district = r.district,
                                dsDivision = r.dsDivision,
                                isGpsResolved = true,
                            )
                            _gpsFailure.value = null
                            val badge = r.badgeLabel?.let { " · $it" }.orEmpty()
                            _gpsFeedbackMessage.value = "Location detected: ${r.locationName}$badge"
                            val count = notificationScheduler.rescheduleRollingNotifications()
                            _scheduledAlarmsCount.value = count
                            onWidgetRefresh()
                            val (y, m) = _monthlyYearMonth.value
                            syncMonthlyTable(r.slug, y, m, force = false)
                        }
                        is ApiResult.Failure -> {
                            _gpsFailure.value = when (val err = resolved.error) {
                                is SalahSlApiError.LocationOutsideSriLanka -> GpsFailure.OutsideSriLanka
                                is SalahSlApiError.AcjuLocationUnresolved -> GpsFailure.AcjuZoneUnresolved
                                is SalahSlApiError.NetworkError -> GpsFailure.NetworkUnavailable
                                is SalahSlApiError.RateLimitExceeded -> GpsFailure.ServiceError(err.message)
                                else -> GpsFailure.ServiceError(err.message)
                            }
                        }
                    }
                }
            }
            _isGpsDetecting.value = false
        }
    }

    fun consumeGpsFeedbackMessage() {
        _gpsFeedbackMessage.value = null
    }

    fun dismissGpsFailure() {
        _gpsFailure.value = null
    }

    fun selectLocation(location: AcjuLocation) {
        viewModelScope.launch {
            _gpsFailure.value = null
            _lastYearSyncResult.value = null
            val resolved = repository.resolveLocationForSelection(location)
            prefsStore.setSelectedLocation(
                slug = resolved.slug,
                locationName = resolved.name,
                district = resolved.districts.firstOrNull(),
                dsDivision = null,
                isGpsResolved = false,
            )
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
            onWidgetRefresh()
            // Also refresh currently viewed monthly table if different month
            val (y, m) = _monthlyYearMonth.value
            syncMonthlyTable(resolved.slug, y, m, force = false)
        }
    }

    fun setTimeFormat(format: TimeFormat) {
        viewModelScope.launch {
            prefsStore.setTimeFormat(format)
            notificationScheduler.rescheduleRollingNotifications()
            onWidgetRefresh()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsStore.setThemeMode(mode) }
    }

    fun setShowHijriDate(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setShowHijriDate(enabled)
            onWidgetRefresh()
        }
    }

    fun setHijriOffsetDays(offsetDays: Int) {
        viewModelScope.launch {
            prefsStore.setHijriOffsetDays(offsetDays)
            onWidgetRefresh()
        }
    }

    // Monthly actions
    fun selectMonth(year: Int, month: Int) {
        val clampedMonth = month.coerceIn(1, 12)
        _monthlyYearMonth.value = year to clampedMonth
        viewModelScope.launch {
            syncMonthlyTable(userPrefs.value.slug, year, clampedMonth, force = false)
        }
    }

    fun stepMonth(delta: Int) {
        val (y, m) = _monthlyYearMonth.value
        val target = LocalDate.of(y, m, 1).plusMonths(delta.toLong())
        selectMonth(target.year, target.monthValue)
    }

    fun jumpToCurrentMonth() {
        val today = todayDateFlow.value
        selectMonth(today.year, today.monthValue)
    }

    fun retryMonthlySync() {
        val (y, m) = _monthlyYearMonth.value
        viewModelScope.launch {
            syncMonthlyTable(userPrefs.value.slug, y, m, force = true)
        }
    }

    fun ensureCurrentMonthLoadedForTab() {
        val (y, m) = _monthlyYearMonth.value
        viewModelScope.launch {
            syncMonthlyTable(userPrefs.value.slug, y, m, force = false)
        }
    }

    private suspend fun syncMonthlyTable(slug: String, year: Int, month: Int, force: Boolean) {
        _isMonthlyLoading.value = true
        _monthlyError.value = null
        _monthlyDataNotAvailable.value = false
        when (val res = repository.syncMonthIfNeeded(slug, year, month, force = force)) {
            is ApiResult.Success -> Unit
            is ApiResult.Failure -> {
                when (val err = res.error) {
                    is SalahSlApiError.DataNotAvailable -> {
                        _monthlyDataNotAvailable.value = true
                        _monthlyError.value = err.message
                    }
                    is SalahSlApiError.NetworkError -> {
                        _monthlyError.value = "Offline — showing cached days if available."
                    }
                    else -> {
                        _monthlyError.value = err.message
                    }
                }
            }
        }
        _isMonthlyLoading.value = false
    }

    // Settings & Notifications actions
    fun setNotificationsMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.updateNotificationPrefs { it.copy(masterEnabled = enabled) }
            refreshSystemNotificationCapabilities()
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
        }
    }

    fun togglePrayerAlertSlot(slot: PrayerSlot, enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.updateNotificationPrefs { prefs ->
                val updated = if (enabled) prefs.enabledSlots + slot else prefs.enabledSlots - slot
                prefs.copy(enabledSlots = updated)
            }
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
        }
    }

    fun setPreAlertMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsStore.updateNotificationPrefs { it.copy(preAlertMinutes = minutes) }
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
        }
    }

    fun setNotificationSoundStyle(style: NotificationSoundStyle) {
        viewModelScope.launch {
            prefsStore.updateNotificationPrefs { it.copy(soundStyle = style) }
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
        }
    }

    fun sendTestNotification() {
        val prefs = userPrefs.value
        val sent = notificationScheduler.sendTestNotification(
            locationName = prefs.locationName,
            soundStyle = prefs.notificationPrefs.soundStyle,
            preAlertMinutes = prefs.notificationPrefs.preAlertMinutes,
        )
        _testAlertFeedback.value = if (sent) {
            "Test alert sent to your notification shade."
        } else {
            "Notification permission is required to preview alerts."
        }
        viewModelScope.launch {
            delay(3_500L)
            _testAlertFeedback.value = null
        }
    }

    fun syncFullYearOffline(year: Int = todayDateFlow.value.year) {
        if (_isSyncingFullYear.value) return
        viewModelScope.launch {
            _isSyncingFullYear.value = true
            _lastYearSyncResult.value = null
            val activeSlug = prefsStore.getUserPrefsOnce().slug
            val result = repository.syncFullYear(activeSlug, year)
            _lastYearSyncResult.value = result
            val count = notificationScheduler.rescheduleRollingNotifications()
            _scheduledAlarmsCount.value = count
            onWidgetRefresh()
            _isSyncingFullYear.value = false
        }
    }

    fun refreshApiHealth() {
        viewModelScope.launch {
            _isCheckingHealth.value = true
            _apiHealth.value = repository.checkApiHealth()
            _isCheckingHealth.value = false
        }
    }

    // App update actions (strictly isolated so failures never affect prayer times)
    private fun observeUpdatePreferences() {
        viewModelScope.launch {
            runCatching {
                prefsStore.updatePrefsFlow.collect { prefs ->
                    _appUpdateUiState.update { current ->
                        current.copy(
                            lastCheckedAtMs = prefs.lastCheckedAtMs,
                            latestKnownVersionName = prefs.cachedLatestVersionName
                                ?: current.latestKnownVersionName,
                        )
                    }
                }
            }
        }
    }

    private fun scheduleStartupUpdateCheck() {
        if (appUpdateManager == null) return
        viewModelScope.launch {
            delay(1_200L)
            runCatching { checkForUpdatesInternal(manual = false) }
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (appUpdateManager == null) return
        viewModelScope.launch {
            runCatching { checkForUpdatesInternal(manual = manual) }
        }
    }

    private suspend fun checkForUpdatesInternal(manual: Boolean) {
        updateCheckCoordinator?.runCheck(manual = manual, uiState = _appUpdateUiState)
    }

    fun openUpdateSheet() {
        appUpdateNotifier?.dismissNotification()
        val state = _appUpdateUiState.value
        val activeManifest = state.activeManifest
        if (activeManifest != null &&
            UpdatePolicyEvaluator.validateInstallableUpdateManifest(
                manifest = activeManifest,
                installedVersionCode = installedVersionCode,
            ) == null
        ) {
            _appUpdateUiState.update { it.copy(showUpdateSheet = true) }
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun dismissUpdateSheet(rememberDismissal: Boolean = false) {
        val state = _appUpdateUiState.value
        if (!state.canDismissSheet) return
        _appUpdateUiState.update { it.copy(showUpdateSheet = false) }
        if (rememberDismissal && !state.isMandatory) {
            val code = state.activeManifest?.latestVersionCode ?: return
            viewModelScope.launch {
                prefsStore.setDismissedUpdateVersionCode(code)
            }
        }
    }

    fun startUpdateDownload() {
        val manager = appUpdateManager ?: return
        val manifest = _appUpdateUiState.value.activeManifest ?: return
        if (updateDownloadJob?.isActive == true) return

        val validationError = UpdatePolicyEvaluator.validateInstallableUpdateManifest(
            manifest = manifest,
            installedVersionCode = installedVersionCode,
        )
        if (validationError != null) {
            _appUpdateUiState.update {
                it.copy(
                    status = AppUpdateStatus.Error(validationError, manifest = null),
                    showUpdateSheet = false,
                )
            }
            return
        }

        updateDownloadJob = viewModelScope.launch {
            _appUpdateUiState.update {
                it.copy(
                    status = AppUpdateStatus.Downloading(
                        manifest = manifest,
                        progress = null,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                    ),
                    showUpdateSheet = true,
                )
            }

            try {
                val outcome = manager.downloadAndVerifyApk(
                    manifest = manifest,
                    onProgress = { downloaded, total ->
                        val fraction = if (total > 0L) {
                            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                        _appUpdateUiState.update {
                            it.copy(
                                status = AppUpdateStatus.Downloading(
                                    manifest = manifest,
                                    progress = fraction,
                                    downloadedBytes = downloaded,
                                    totalBytes = total,
                                ),
                            )
                        }
                    },
                    onVerifying = {
                        _appUpdateUiState.update {
                            it.copy(status = AppUpdateStatus.Verifying(manifest))
                        }
                    },
                )

                when (outcome) {
                    is ApkDownloadOutcome.Verified -> {
                        val apkPath = outcome.apkFile.absolutePath
                        if (manager.canRequestPackageInstalls()) {
                            _appUpdateUiState.update {
                                it.copy(status = AppUpdateStatus.ReadyToInstall(manifest, apkPath))
                            }
                            _pendingInstallApkPath.value = apkPath
                        } else {
                            _appUpdateUiState.update {
                                it.copy(status = AppUpdateStatus.PermissionRequired(manifest, apkPath))
                            }
                        }
                    }

                    is ApkDownloadOutcome.Failed -> {
                        _appUpdateUiState.update {
                            it.copy(status = AppUpdateStatus.Error(outcome.userMessage, manifest))
                        }
                    }
                }
            } catch (_: CancellationException) {
                val mandatory = UpdatePolicyEvaluator.isMandatoryUpdate(installedVersionCode, manifest)
                _appUpdateUiState.update {
                    it.copy(status = AppUpdateStatus.Available(manifest, mandatory))
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        val manifest = _appUpdateUiState.value.activeManifest ?: return
        val mandatory = UpdatePolicyEvaluator.isMandatoryUpdate(installedVersionCode, manifest)
        _appUpdateUiState.update {
            it.copy(status = AppUpdateStatus.Available(manifest, mandatory))
        }
    }

    fun onUnknownSourcesPermissionReturned() {
        val manager = appUpdateManager ?: return
        val status = _appUpdateUiState.value.status as? AppUpdateStatus.PermissionRequired ?: return
        val file = File(status.apkPath)
        if (!file.exists()) {
            val mandatory = UpdatePolicyEvaluator.isMandatoryUpdate(installedVersionCode, status.manifest)
            _appUpdateUiState.update {
                it.copy(status = AppUpdateStatus.Available(status.manifest, mandatory))
            }
            return
        }
        if (manager.canRequestPackageInstalls()) {
            reverifyAndTriggerInstall(manager, status.manifest, file)
        }
    }

    fun requestInstallVerifiedApk() {
        val manager = appUpdateManager ?: return
        val status = _appUpdateUiState.value.status as? AppUpdateStatus.ReadyToInstall ?: return
        val file = File(status.apkPath)
        if (!file.exists()) {
            startUpdateDownload()
            return
        }
        if (!manager.canRequestPackageInstalls()) {
            _appUpdateUiState.update {
                it.copy(status = AppUpdateStatus.PermissionRequired(status.manifest, status.apkPath))
            }
            return
        }
        reverifyAndTriggerInstall(manager, status.manifest, file)
    }

    private fun reverifyAndTriggerInstall(
        manager: AppUpdateManager,
        manifest: com.example.domain.model.RemoteVersionManifest,
        apkFile: File,
    ) {
        if (updateDownloadJob?.isActive == true) return
        updateDownloadJob = viewModelScope.launch {
            _appUpdateUiState.update { it.copy(status = AppUpdateStatus.Verifying(manifest)) }
            when (val outcome = manager.verifyCachedApk(apkFile, manifest)) {
                is ApkDownloadOutcome.Verified -> {
                    val verifiedPath = outcome.apkFile.absolutePath
                    _appUpdateUiState.update {
                        it.copy(status = AppUpdateStatus.ReadyToInstall(manifest, verifiedPath))
                    }
                    _pendingInstallApkPath.value = verifiedPath
                }
                is ApkDownloadOutcome.Failed -> {
                    _appUpdateUiState.update {
                        it.copy(status = AppUpdateStatus.Error(outcome.userMessage, manifest))
                    }
                }
            }
        }
    }

    fun consumePendingInstallApkPath() {
        _pendingInstallApkPath.value = null
    }

    fun onInstallLaunchFailed(message: String) {
        val manifest = _appUpdateUiState.value.activeManifest
        _appUpdateUiState.update {
            it.copy(status = AppUpdateStatus.Error(message, manifest))
        }
    }

    private data class TodayCore(
        val now: ZonedDateTime,
        val prefs: UserPrefs,
        val todaySched: DailyPrayerTimes?,
        val tomorrowSched: DailyPrayerTimes?,
        val next: NextPrayerStatus?,
        val current: PrayerSlot?,
        val progress: PrayerWindowProgress?,
        val meta: MonthSyncMetadata?,
    )

    private data class TodayFlags(
        val isSyncing: Boolean,
        val isGpsDetecting: Boolean,
        val isOffline: Boolean,
        val gpsFailure: GpsFailure?,
        val error: String?,
    )

    private data class MonthlyCore(
        val year: Int,
        val month: Int,
        val today: LocalDate,
        val prefs: UserPrefs,
        val days: List<DailyPrayerTimes>,
        val meta: MonthSyncMetadata?,
    )

    private data class MonthlyFlags(
        val isLoading: Boolean,
        val error: String?,
        val dataNotAvailable: Boolean,
        val availableYears: List<Int>,
    )

    private data class SettingsCore(
        val prefs: UserPrefs,
        val summary: OfflineStorageSummary?,
        val syncingYear: Boolean,
        val yearResult: YearSyncResult?,
        val health: ApiHealthStatus?,
    )

    private data class SettingsFlags(
        val checkingHealth: Boolean,
        val canExact: Boolean,
        val hasNotifPerm: Boolean,
        val scheduledCount: Int?,
        val testFeedback: String?,
    )

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SalahSlViewModel(
                repository = container.repository,
                prefsStore = container.prefsStore,
                timeEngine = container.timeEngine,
                formatter = container.formatter,
                notificationScheduler = container.notificationScheduler,
                locationHelper = container.locationHelper,
                appUpdateManager = container.appUpdateManager,
                appUpdateNotifier = container.appUpdateNotifier,
                installedVersionName = BuildConfig.VERSION_NAME,
                installedVersionCode = BuildConfig.VERSION_CODE,
                onWidgetRefresh = {
                    com.example.feature.widget.SalahSlWidgetUpdater.updateAllAsync(container.appContext)
                },
            ) as T
        }
    }
}
