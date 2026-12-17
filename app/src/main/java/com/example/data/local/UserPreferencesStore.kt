package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.domain.model.UpdatePrefs
import com.example.domain.model.UserPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.salahSlDataStore: DataStore<Preferences> by preferencesDataStore(name = "salahsl_prefs")

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val SLUG = stringPreferencesKey("selected_slug")
        val LOCATION_NAME = stringPreferencesKey("selected_location_name")
        val RESOLVED_DISTRICT = stringPreferencesKey("resolved_district")
        val RESOLVED_DS_DIVISION = stringPreferencesKey("resolved_ds_division")
        val IS_GPS_RESOLVED = booleanPreferencesKey("is_gps_resolved")
        val TIME_FORMAT = stringPreferencesKey("time_format")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HAS_PROMPTED_INITIAL_GPS = booleanPreferencesKey("has_prompted_initial_gps")
        val NOTIF_MASTER = booleanPreferencesKey("notif_master_enabled")
        val NOTIF_SLOTS = stringSetPreferencesKey("notif_enabled_slots")
        val NOTIF_PRE_ALERT_MIN = intPreferencesKey("notif_pre_alert_minutes")
        val NOTIF_SOUND = stringPreferencesKey("notif_sound_style")
        val POST_ISHA_REMINDER_ENABLED = booleanPreferencesKey("post_isha_reminder_enabled")
        val POST_ISHA_REMINDER_DELAY_MIN = intPreferencesKey("post_isha_reminder_delay_minutes")
        val LAST_POST_ISHA_NOTIFIED_DATE = stringPreferencesKey("last_post_isha_notified_date")
        val RATE_LIMIT_BACKOFF_UNTIL = longPreferencesKey("rate_limit_backoff_until_ms")
        val SCHEDULED_ALARM_CODES = stringSetPreferencesKey("scheduled_alarm_request_codes")
        val SCHEDULED_REMINDER_CODES = stringSetPreferencesKey("scheduled_post_isha_reminder_codes")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val DISMISSED_UPDATE_VERSION_CODE = intPreferencesKey("dismissed_update_version_code")
        val NOTIFIED_UPDATE_VERSION_CODE = intPreferencesKey("notified_update_version_code")
        val CACHED_LATEST_VERSION_NAME = stringPreferencesKey("cached_latest_version_name")
        val CACHED_LATEST_VERSION_CODE = intPreferencesKey("cached_latest_version_code")
    }

    val userPrefsFlow: Flow<UserPrefs> = context.salahSlDataStore.data.map { prefs ->
        val defaultSlots = setOf(
            PrayerSlot.FAJR.key,
            PrayerSlot.DHUHR.key,
            PrayerSlot.ASR.key,
            PrayerSlot.MAGHRIB.key,
            PrayerSlot.ISHA.key,
        )
        val rawSlots = prefs[Keys.NOTIF_SLOTS] ?: defaultSlots
        val enabledSlots = rawSlots
            .mapNotNull { PrayerSlot.fromKey(it) }
            .filter { it.isObligatory }
            .toSet()

        UserPrefs(
            slug = prefs[Keys.SLUG] ?: UserPrefs.DEFAULT_LOCATION_SLUG,
            locationName = prefs[Keys.LOCATION_NAME] ?: UserPrefs.DEFAULT_LOCATION_NAME,
            resolvedDistrict = prefs[Keys.RESOLVED_DISTRICT]?.takeIf { it.isNotBlank() },
            resolvedDsDivision = prefs[Keys.RESOLVED_DS_DIVISION]?.takeIf { it.isNotBlank() },
            isGpsResolved = prefs[Keys.IS_GPS_RESOLVED] ?: false,
            timeFormat = TimeFormat.fromWire(prefs[Keys.TIME_FORMAT]),
            themeMode = ThemeMode.fromWire(prefs[Keys.THEME_MODE]),
            hasPromptedInitialGps = prefs[Keys.HAS_PROMPTED_INITIAL_GPS] ?: false,
            notificationPrefs = NotificationPrefs(
                masterEnabled = prefs[Keys.NOTIF_MASTER] ?: false,
                enabledSlots = enabledSlots,
                preAlertMinutes = prefs[Keys.NOTIF_PRE_ALERT_MIN] ?: 0,
                soundStyle = NotificationSoundStyle.fromWire(prefs[Keys.NOTIF_SOUND]),
                postIshaReminderEnabled = prefs[Keys.POST_ISHA_REMINDER_ENABLED] ?: false,
                postIshaReminderDelayMinutes = NotificationPrefs.normalizePostIshaDelay(
                    prefs[Keys.POST_ISHA_REMINDER_DELAY_MIN] ?: NotificationPrefs.DEFAULT_POST_ISHA_DELAY_MINUTES,
                ),
            ),
            rateLimitBackoffUntilMs = prefs[Keys.RATE_LIMIT_BACKOFF_UNTIL] ?: 0L,
        )
    }

    val updatePrefsFlow: Flow<UpdatePrefs> = context.salahSlDataStore.data.map { prefs ->
        UpdatePrefs(
            lastCheckedAtMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            dismissedVersionCode = prefs[Keys.DISMISSED_UPDATE_VERSION_CODE] ?: 0,
            notifiedVersionCode = prefs[Keys.NOTIFIED_UPDATE_VERSION_CODE] ?: 0,
            cachedLatestVersionName = prefs[Keys.CACHED_LATEST_VERSION_NAME]?.takeIf { it.isNotBlank() },
            cachedLatestVersionCode = prefs[Keys.CACHED_LATEST_VERSION_CODE] ?: 0,
        )
    }

    suspend fun getUserPrefsOnce(): UserPrefs = userPrefsFlow.first()

    suspend fun getUpdatePrefsOnce(): UpdatePrefs = updatePrefsFlow.first()

    suspend fun setSelectedLocation(
        slug: String,
        locationName: String,
        district: String? = null,
        dsDivision: String? = null,
        isGpsResolved: Boolean = false,
    ) {
        context.salahSlDataStore.edit { prefs ->
            prefs[Keys.SLUG] = slug
            prefs[Keys.LOCATION_NAME] = locationName
            if (district != null) prefs[Keys.RESOLVED_DISTRICT] = district else prefs.remove(Keys.RESOLVED_DISTRICT)
            if (dsDivision != null) prefs[Keys.RESOLVED_DS_DIVISION] = dsDivision else prefs.remove(Keys.RESOLVED_DS_DIVISION)
            prefs[Keys.IS_GPS_RESOLVED] = isGpsResolved
        }
    }

    suspend fun setTimeFormat(format: TimeFormat) {
        context.salahSlDataStore.edit { it[Keys.TIME_FORMAT] = format.wireValue }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.salahSlDataStore.edit { it[Keys.THEME_MODE] = mode.wireValue }
    }

    suspend fun markInitialGpsPrompted() {
        context.salahSlDataStore.edit { it[Keys.HAS_PROMPTED_INITIAL_GPS] = true }
    }

    suspend fun updateNotificationPrefs(transform: (NotificationPrefs) -> NotificationPrefs) {
        context.salahSlDataStore.edit { prefs ->
            val current = userPrefsFrom(prefs).notificationPrefs
            val updated = transform(current)
            prefs[Keys.NOTIF_MASTER] = updated.masterEnabled
            prefs[Keys.NOTIF_SLOTS] = updated.enabledSlots
                .filter { it.isObligatory }
                .map { it.key }
                .toSet()
            prefs[Keys.NOTIF_PRE_ALERT_MIN] = updated.preAlertMinutes
            prefs[Keys.NOTIF_SOUND] = updated.soundStyle.wireValue
            prefs[Keys.POST_ISHA_REMINDER_ENABLED] = updated.postIshaReminderEnabled
            prefs[Keys.POST_ISHA_REMINDER_DELAY_MIN] =
                NotificationPrefs.normalizePostIshaDelay(updated.postIshaReminderDelayMinutes)
        }
    }

    suspend fun setRateLimitBackoffUntil(untilMs: Long) {
        context.salahSlDataStore.edit { it[Keys.RATE_LIMIT_BACKOFF_UNTIL] = untilMs }
    }

    suspend fun getScheduledAlarmCodes(): Set<Int> {
        val raw = context.salahSlDataStore.data.first()[Keys.SCHEDULED_ALARM_CODES] ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    suspend fun setScheduledAlarmCodes(codes: Set<Int>) {
        context.salahSlDataStore.edit { prefs ->
            prefs[Keys.SCHEDULED_ALARM_CODES] = codes.map { it.toString() }.toSet()
        }
    }

    suspend fun getScheduledReminderCodes(): Set<Int> {
        val raw = context.salahSlDataStore.data.first()[Keys.SCHEDULED_REMINDER_CODES] ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    suspend fun setScheduledReminderCodes(codes: Set<Int>) {
        context.salahSlDataStore.edit { prefs ->
            prefs[Keys.SCHEDULED_REMINDER_CODES] = codes.map { it.toString() }.toSet()
        }
    }

    suspend fun getLastPostIshaNotifiedDate(): String? {
        return context.salahSlDataStore.data.first()[Keys.LAST_POST_ISHA_NOTIFIED_DATE]
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun markPostIshaNotifiedDate(date: String) {
        context.salahSlDataStore.edit { prefs ->
            prefs[Keys.LAST_POST_ISHA_NOTIFIED_DATE] = date
        }
    }

    suspend fun recordUpdateCheck(
        checkedAtMs: Long,
        latestVersionName: String? = null,
        latestVersionCode: Int? = null,
    ) {
        context.salahSlDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = checkedAtMs
            if (!latestVersionName.isNullOrBlank()) {
                prefs[Keys.CACHED_LATEST_VERSION_NAME] = latestVersionName
            }
            if (latestVersionCode != null && latestVersionCode > 0) {
                prefs[Keys.CACHED_LATEST_VERSION_CODE] = latestVersionCode
            }
        }
    }

    suspend fun setDismissedUpdateVersionCode(versionCode: Int) {
        context.salahSlDataStore.edit { it[Keys.DISMISSED_UPDATE_VERSION_CODE] = versionCode }
    }

    suspend fun setNotifiedUpdateVersionCode(versionCode: Int) {
        context.salahSlDataStore.edit { it[Keys.NOTIFIED_UPDATE_VERSION_CODE] = versionCode }
    }

    private fun userPrefsFrom(prefs: Preferences): UserPrefs {
        val defaultSlots = setOf(
            PrayerSlot.FAJR.key,
            PrayerSlot.DHUHR.key,
            PrayerSlot.ASR.key,
            PrayerSlot.MAGHRIB.key,
            PrayerSlot.ISHA.key,
        )
        val enabledSlots = (prefs[Keys.NOTIF_SLOTS] ?: defaultSlots)
            .mapNotNull { PrayerSlot.fromKey(it) }
            .filter { it.isObligatory }
            .toSet()
        return UserPrefs(
            notificationPrefs = NotificationPrefs(
                masterEnabled = prefs[Keys.NOTIF_MASTER] ?: false,
                enabledSlots = enabledSlots,
                preAlertMinutes = prefs[Keys.NOTIF_PRE_ALERT_MIN] ?: 0,
                soundStyle = NotificationSoundStyle.fromWire(prefs[Keys.NOTIF_SOUND]),
                postIshaReminderEnabled = prefs[Keys.POST_ISHA_REMINDER_ENABLED] ?: false,
                postIshaReminderDelayMinutes = NotificationPrefs.normalizePostIshaDelay(
                    prefs[Keys.POST_ISHA_REMINDER_DELAY_MIN] ?: NotificationPrefs.DEFAULT_POST_ISHA_DELAY_MINUTES,
                ),
            ),
        )
    }
}
