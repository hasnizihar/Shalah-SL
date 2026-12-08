package com.example

import android.app.Application
import com.example.core.common.PrayerFormatter
import com.example.core.notifications.PrayerNotificationPlanner
import com.example.core.notifications.PrayerNotificationScheduler
import com.example.core.time.ColomboTimeEngine
import com.example.core.update.AppUpdateManager
import com.example.core.update.AppUpdateNotifier
import com.example.data.local.UserPreferencesStore
import com.example.data.local.database.SalahSlDatabase
import com.example.data.remote.api.SalahSlApiService
import com.example.data.repository.PrayerRepository
import com.example.domain.usecase.DailyScheduleValidator
import com.example.domain.usecase.YearSyncValidator
import com.example.feature.location.LocationHelper

class AppContainer(application: Application) {
    val appContext = application.applicationContext
    val timeEngine = ColomboTimeEngine()
    val formatter = PrayerFormatter(timeEngine)
    val database = SalahSlDatabase.getInstance(application)
    val prefsStore = UserPreferencesStore(application)
    val apiService = SalahSlApiService.create()
    val scheduleValidator = DailyScheduleValidator(timeEngine)
    val yearSyncValidator = YearSyncValidator(timeEngine, scheduleValidator)
    val repository = PrayerRepository(
        api = apiService,
        dao = database.salahSlDao(),
        prefsStore = prefsStore,
        timeEngine = timeEngine,
        scheduleValidator = scheduleValidator,
        yearValidator = yearSyncValidator,
    )
    val notificationPlanner = PrayerNotificationPlanner(timeEngine, formatter)
    val notificationScheduler = PrayerNotificationScheduler(
        context = application,
        repository = repository,
        prefsStore = prefsStore,
        timeEngine = timeEngine,
        planner = notificationPlanner,
    )
    val appUpdateNotifier = AppUpdateNotifier(application)
    val appUpdateManager = AppUpdateManager(application)
    val locationHelper = LocationHelper(application)
}

class SalahSlApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationScheduler.ensureChannelsCreated()
        container.notificationScheduler.scheduleNextMidnightRollover()
        container.appUpdateNotifier.ensureChannelCreated()
        container.appUpdateManager.cleanupOldApks()
    }
}
