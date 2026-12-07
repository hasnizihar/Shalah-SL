package com.example.data.repository

import com.example.core.time.ColomboTimeEngine
import com.example.data.local.UserPreferencesStore
import com.example.data.local.dao.SalahSlDao
import com.example.data.local.entities.AcjuLocationEntity
import com.example.data.local.entities.DailyPrayerTimesEntity
import com.example.data.local.entities.MonthSyncMetadataEntity
import com.example.data.remote.api.SalahSlApiService
import com.example.data.remote.dto.ApiResult
import com.example.data.remote.dto.ParsedSchedulePayload
import com.example.data.remote.dto.SalahSlApiError
import com.example.data.remote.dto.SalahSlJsonParser
import com.example.domain.model.AcjuLocation
import com.example.domain.model.ApiHealthStatus
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DefaultAcjuRegions
import com.example.domain.model.LocationResolution
import com.example.domain.model.MonthSyncMetadata
import com.example.domain.model.OfflineStorageSummary
import com.example.domain.model.UserPrefs
import com.example.domain.model.YearSyncResult
import com.example.domain.usecase.YearSyncValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate

class PrayerRepository(
    private val api: SalahSlApiService,
    private val dao: SalahSlDao,
    private val prefsStore: UserPreferencesStore,
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val yearValidator: YearSyncValidator = YearSyncValidator(timeEngine),
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) {
    val userPrefs: Flow<UserPrefs> = prefsStore.userPrefsFlow

    fun observeLocations(): Flow<List<AcjuLocation>> = dao.observeLocations().map { entities ->
        if (entities.isEmpty()) DefaultAcjuRegions.all else entities.map { it.toDomain() }
    }

    fun observeDay(slug: String, date: String): Flow<DailyPrayerTimes?> =
        dao.observeDay(slug, date).map { it?.toDomain() }

    fun observeMonth(slug: String, year: Int, month: Int): Flow<List<DailyPrayerTimes>> =
        dao.observeMonth(slug, year, month).map { list -> list.map { it.toDomain() } }

    fun observeMonthMetadata(slug: String, year: Int, month: Int): Flow<MonthSyncMetadata?> =
        dao.observeMonthMetadata(slug, year, month).map { it?.toDomain() }

    fun observeOfflineStorageSummary(slug: String, year: Int): Flow<OfflineStorageSummary> {
        return combine(
            dao.observeYearMetadata(slug, year),
            dao.observeCachedDayCountForYear(slug, year),
        ) { metas, totalDays ->
            OfflineStorageSummary(
                slug = slug,
                year = year,
                completeMonthsCount = metas.count { it.isComplete },
                totalCachedDays = totalDays,
                lastSyncedAtMs = metas.maxOfOrNull { it.lastSyncedAt },
            )
        }
    }

    suspend fun getRollingSchedules(slug: String, startDate: LocalDate, daysCount: Int = 10): List<DailyPrayerTimes> {
        val fromStr = timeEngine.dateStr(startDate)
        val toStr = timeEngine.dateStr(startDate.plusDays(daysCount.toLong()))
        return dao.getDateRangeOnce(slug, fromStr, toStr).map { it.toDomain() }
    }

    suspend fun ensureSeededLocations() = withContext(Dispatchers.IO) {
        if (dao.getLocationsOnce().isEmpty()) {
            dao.upsertLocations(DefaultAcjuRegions.all.map { AcjuLocationEntity.fromDomain(it) })
        }
    }

    suspend fun syncLocationsIfStale(force: Boolean = false): ApiResult<List<AcjuLocation>> =
        withContext(Dispatchers.IO) {
            ensureSeededLocations()
            val existing = dao.getLocationsOnce()
            val newestFetch = existing.maxOfOrNull { it.fetchedAt } ?: 0L
            val now = nowMsProvider()
            if (!force && existing.isNotEmpty() && newestFetch > 0L && (now - newestFetch) < SEVEN_DAYS_MS) {
                return@withContext ApiResult.Success(existing.map { it.toDomain() })
            }
            if (!force && isRateLimited(now)) {
                return@withContext ApiResult.Success(existing.map { it.toDomain() })
            }

            when (val res = safeApiCall { api.getLocations() }) {
                is ApiResult.Success -> {
                    val parsed = runCatching { SalahSlJsonParser.parseLocations(res.value, now) }
                        .getOrDefault(emptyList())
                    if (parsed.isNotEmpty()) {
                        dao.upsertLocations(parsed.map { AcjuLocationEntity.fromDomain(it) })
                        ApiResult.Success(parsed)
                    } else {
                        ApiResult.Success(existing.map { it.toDomain() })
                    }
                }
                is ApiResult.Failure -> res
            }
        }

    suspend fun resolveGpsCoordinates(lat: Double, lng: Double): ApiResult<LocationResolution> =
        withContext(Dispatchers.IO) {
            when (val res = safeApiCall { api.resolveLocation(lat, lng) }) {
                is ApiResult.Success -> {
                    val parsed = runCatching { SalahSlJsonParser.parseLocationResolution(res.value) }.getOrNull()
                    if (parsed != null) {
                        return@withContext ApiResult.Success(parsed)
                    }
                    // Fallback to combined today-by-coords endpoint in case response schema differs
                    resolveViaTodayByCoordsFallback(lat, lng) ?: ApiResult.Failure(
                        SalahSlApiError.AcjuLocationUnresolved("Could not resolve coordinates to an ACJU zone."),
                    )
                }
                is ApiResult.Failure -> {
                    when (res.error) {
                        is SalahSlApiError.LocationOutsideSriLanka,
                        is SalahSlApiError.AcjuLocationUnresolved,
                        is SalahSlApiError.NetworkError,
                        is SalahSlApiError.RateLimitExceeded,
                        -> res
                        else -> resolveViaTodayByCoordsFallback(lat, lng) ?: res
                    }
                }
            }
        }

    private suspend fun resolveViaTodayByCoordsFallback(lat: Double, lng: Double): ApiResult<LocationResolution>? {
        return when (val todayRes = safeApiCall { api.getTodayByCoords(lat, lng) }) {
            is ApiResult.Success -> {
                val parsed = runCatching { SalahSlJsonParser.parseLocationResolution(todayRes.value) }.getOrNull()
                if (parsed != null) {
                    // opportunistically cache today's schedule if included in the response
                    runCatching {
                        val payload = SalahSlJsonParser.parseSchedulePayload(todayRes.value, parsed.slug)
                        if (payload.days.isNotEmpty()) {
                            dao.upsertDailySchedules(payload.days.map { DailyPrayerTimesEntity.fromDomain(it) })
                        }
                    }
                    ApiResult.Success(parsed)
                } else {
                    null
                }
            }
            is ApiResult.Failure -> {
                when (todayRes.error) {
                    is SalahSlApiError.LocationOutsideSriLanka,
                    is SalahSlApiError.AcjuLocationUnresolved,
                    is SalahSlApiError.NetworkError,
                    -> todayRes
                    else -> null
                }
            }
        }
    }

    suspend fun syncMonthIfNeeded(
        slug: String,
        year: Int,
        month: Int,
        force: Boolean = false,
    ): ApiResult<MonthSyncMetadata?> = withContext(Dispatchers.IO) {
        val now = nowMsProvider()
        val existingMeta = dao.getMonthMetadataOnce(slug, year, month)
        val isFreshAndComplete = existingMeta != null &&
            existingMeta.isComplete &&
            (now - existingMeta.lastSyncedAt) < SEVEN_DAYS_MS

        if (!force && isFreshAndComplete) {
            return@withContext ApiResult.Success(existingMeta.toDomain())
        }
        if (!force && isRateLimited(now)) {
            return@withContext ApiResult.Failure(
                SalahSlApiError.RateLimitExceeded("Backing off after rate limit. Showing cached schedules."),
            )
        }

        when (val res = safeApiCall { api.getMonthlyPrayerTimes(slug, year, month) }) {
            is ApiResult.Success -> {
                val payload = runCatching {
                    SalahSlJsonParser.parseSchedulePayload(res.value, slug)
                }.getOrElse {
                    return@withContext ApiResult.Failure(
                        SalahSlApiError.UnexpectedError(200, "Failed to parse monthly schedule response."),
                    )
                }
                val savedMeta = persistMonthPayload(slug, year, month, payload, now, existingMeta?.sourcePdfUrl)
                ApiResult.Success(savedMeta)
            }
            is ApiResult.Failure -> {
                // Single-day fallback if this is the current month and cache is completely empty
                val today = timeEngine.todayDate()
                if (existingMeta == null && year == today.year && month == today.monthValue &&
                    res.error !is SalahSlApiError.RateLimitExceeded &&
                    res.error !is SalahSlApiError.DataNotAvailable
                ) {
                    syncTodaySingleDayFallback(slug, now)
                }
                res
            }
        }
    }

    suspend fun prefetchNextMonthIfNeeded(slug: String) = withContext(Dispatchers.IO) {
        val nowZdt = timeEngine.getSriLankaNow()
        if (!timeEngine.isWithinLastDaysOfMonth(nowZdt, thresholdDays = 5)) return@withContext
        val nextMonthDate = nowZdt.toLocalDate().plusMonths(1).withDayOfMonth(1)
        syncMonthIfNeeded(slug, nextMonthDate.year, nextMonthDate.monthValue, force = false)
    }

    suspend fun ensureTomorrowSchedule(slug: String, tomorrowDate: LocalDate): ApiResult<DailyPrayerTimes?> =
        withContext(Dispatchers.IO) {
            val tomorrowStr = timeEngine.dateStr(tomorrowDate)
            val cached = dao.getDayOnce(slug, tomorrowStr)?.toDomain()
            if (cached != null) return@withContext ApiResult.Success(cached)

            // Try syncing tomorrow's month first (handles month boundary cleanly)
            val monthRes = syncMonthIfNeeded(slug, tomorrowDate.year, tomorrowDate.monthValue, force = false)
            val afterMonth = dao.getDayOnce(slug, tomorrowStr)?.toDomain()
            if (afterMonth != null) return@withContext ApiResult.Success(afterMonth)

            // Fallback to single-date endpoint GET /api/v1/prayer-times/:slug/:date
            if (monthRes is ApiResult.Failure && monthRes.error is SalahSlApiError.RateLimitExceeded) {
                return@withContext monthRes
            }
            when (val dateRes = safeApiCall { api.getPrayerTimesForDate(slug, tomorrowStr) }) {
                is ApiResult.Success -> {
                    val payload = runCatching {
                        SalahSlJsonParser.parseSchedulePayload(dateRes.value, slug)
                    }.getOrNull()
                    val day = payload?.days?.firstOrNull { it.date == tomorrowStr }
                    if (day != null) {
                        dao.upsertDailySchedules(listOf(DailyPrayerTimesEntity.fromDomain(day)))
                    }
                    ApiResult.Success(day)
                }
                is ApiResult.Failure -> dateRes
            }
        }

    /**
     * Performs a validated full-year offline sync:
     * 1. Attempts single-request range sync (?from=YYYY-01-01&to=YYYY-12-31).
     * 2. Validates every month's actual day count against expected calendar days.
     * 3. Backfills any incomplete/missing months individually while obeying 429 rate-limit backoff.
     */
    suspend fun syncFullYear(slug: String, year: Int): YearSyncResult = withContext(Dispatchers.IO) {
        val now = nowMsProvider()
        if (isRateLimited(now)) {
            return@withContext YearSyncResult(
                year = year,
                totalDaysSaved = 0,
                completeMonths = 0,
                incompleteMonths = (1..12).toList(),
                usedMonthlyBackfill = false,
                rateLimited = true,
                errorMessage = "Rate limit cooldown active. Please wait a moment and try again.",
            )
        }

        val fromStr = "$year-01-01"
        val toStr = "$year-12-31"
        val existingMetaMap = (1..12).mapNotNull { m ->
            dao.getMonthMetadataOnce(slug, year, m)?.toDomain()?.let { m to it }
        }.toMap()

        var allDays = mutableMapOf<String, DailyPrayerTimes>()
        var rangePdfUrl: String? = null
        var rateLimited = false
        var errorMessage: String? = null

        when (val rangeRes = safeApiCall { api.getPrayerTimesRange(slug, fromStr, toStr) }) {
            is ApiResult.Success -> {
                val parsed = runCatching {
                    SalahSlJsonParser.parseSchedulePayload(rangeRes.value, slug)
                }.getOrNull()
                if (parsed != null) {
                    rangePdfUrl = parsed.sourcePdfUrl
                    parsed.days.forEach { allDays[it.date] = it }
                }
            }
            is ApiResult.Failure -> {
                if (rangeRes.error is SalahSlApiError.RateLimitExceeded) {
                    return@withContext YearSyncResult(
                        year = year,
                        totalDaysSaved = 0,
                        completeMonths = existingMetaMap.values.count { it.isComplete },
                        incompleteMonths = (1..12).filter { existingMetaMap[it]?.isComplete != true },
                        usedMonthlyBackfill = false,
                        rateLimited = true,
                        errorMessage = rangeRes.error.message,
                    )
                }
                if (rangeRes.error is SalahSlApiError.DataNotAvailable) {
                    errorMessage = rangeRes.error.message
                }
            }
        }

        // Persist range days first if any arrived
        if (allDays.isNotEmpty()) {
            dao.upsertDailySchedules(allDays.values.map { DailyPrayerTimesEntity.fromDomain(it) })
        }

        var report = yearValidator.validateYearPayload(
            slug = slug,
            year = year,
            days = allDays.values.toList(),
            sourcePdfUrl = rangePdfUrl,
            syncedAtMs = now,
            existingMetadataByMonth = existingMetaMap,
        )
        if (report.monthMetadata.isNotEmpty()) {
            dao.upsertAllMonthMetadata(report.monthMetadata.map { MonthSyncMetadataEntity.fromDomain(it) })
        }

        // Backfill incomplete months cleanly (respecting rate limits)
        var usedBackfill = false
        if (report.incompleteMonths.isNotEmpty() && errorMessage == null) {
            usedBackfill = true
            for (month in report.incompleteMonths) {
                if (isRateLimited(nowMsProvider())) {
                    rateLimited = true
                    break
                }
                when (val monthRes = safeApiCall { api.getMonthlyPrayerTimes(slug, year, month) }) {
                    is ApiResult.Success -> {
                        val payload = runCatching {
                            SalahSlJsonParser.parseSchedulePayload(monthRes.value, slug)
                        }.getOrNull()
                        if (payload != null && payload.days.isNotEmpty()) {
                            payload.days.forEach { allDays[it.date] = it }
                            persistMonthPayload(
                                slug = slug,
                                year = year,
                                month = month,
                                payload = payload,
                                syncedAtMs = nowMsProvider(),
                                fallbackPdfUrl = existingMetaMap[month]?.sourcePdfUrl,
                            )
                        }
                    }
                    is ApiResult.Failure -> {
                        if (monthRes.error is SalahSlApiError.RateLimitExceeded) {
                            rateLimited = true
                            errorMessage = monthRes.error.message
                            break
                        }
                        if (monthRes.error is SalahSlApiError.NetworkError) {
                            errorMessage = monthRes.error.message
                            break
                        }
                    }
                }
            }
            // Re-validate final coverage after backfill
            val updatedMetaMap = (1..12).mapNotNull { m ->
                dao.getMonthMetadataOnce(slug, year, m)?.toDomain()?.let { m to it }
            }.toMap()
            report = yearValidator.validateYearPayload(
                slug = slug,
                year = year,
                days = allDays.values.toList(),
                sourcePdfUrl = rangePdfUrl,
                syncedAtMs = nowMsProvider(),
                existingMetadataByMonth = updatedMetaMap,
            )
        }

        YearSyncResult(
            year = year,
            totalDaysSaved = report.totalUniqueDays,
            completeMonths = report.completeMonths.size,
            incompleteMonths = report.incompleteMonths,
            usedMonthlyBackfill = usedBackfill,
            rateLimited = rateLimited,
            errorMessage = errorMessage,
        )
    }

    suspend fun checkApiHealth(): ApiHealthStatus = withContext(Dispatchers.IO) {
        val now = nowMsProvider()
        when (val res = safeApiCall { api.getHealth() }) {
            is ApiResult.Success -> {
                runCatching { SalahSlJsonParser.parseHealth(res.value, now) }
                    .getOrElse {
                        ApiHealthStatus(
                            isOperational = true,
                            availableYears = listOf(timeEngine.todayDate().year),
                            checkedAtMs = now,
                            detail = "Operational",
                        )
                    }
            }
            is ApiResult.Failure -> ApiHealthStatus(
                isOperational = false,
                availableYears = emptyList(),
                checkedAtMs = now,
                detail = res.error.message,
            )
        }
    }

    private suspend fun syncTodaySingleDayFallback(slug: String, nowMs: Long) {
        val res = safeApiCall { api.getTodayBySlug(slug) }
        if (res is ApiResult.Success) {
            val payload = runCatching { SalahSlJsonParser.parseSchedulePayload(res.value, slug) }.getOrNull()
            if (payload != null && payload.days.isNotEmpty()) {
                dao.upsertDailySchedules(payload.days.map { DailyPrayerTimesEntity.fromDomain(it) })
            }
        }
    }

    private suspend fun persistMonthPayload(
        slug: String,
        year: Int,
        month: Int,
        payload: ParsedSchedulePayload,
        syncedAtMs: Long,
        fallbackPdfUrl: String?,
    ): MonthSyncMetadata {
        val filtered = payload.days.filter { it.year == year && it.month == month }.distinctBy { it.date }
        if (filtered.isNotEmpty()) {
            dao.upsertDailySchedules(filtered.map { DailyPrayerTimesEntity.fromDomain(it) })
        }
        val expected = timeEngine.expectedDaysInMonth(year, month)
        val meta = MonthSyncMetadata(
            slug = slug,
            year = year,
            month = month,
            sourcePdfUrl = payload.sourcePdfUrl ?: fallbackPdfUrl,
            dayCount = filtered.size,
            expectedDays = expected,
            isComplete = filtered.size >= expected,
            lastSyncedAt = syncedAtMs,
        )
        dao.upsertMonthMetadata(MonthSyncMetadataEntity.fromDomain(meta))
        return meta
    }

    private suspend fun isRateLimited(nowMs: Long): Boolean {
        val until = prefsStore.getUserPrefsOnce().rateLimitBackoffUntilMs
        return until > nowMs
    }

    private suspend fun safeApiCall(block: suspend () -> Response<ResponseBody>): ApiResult<String> {
        return try {
            val response = block()
            if (response.isSuccessful) {
                val body = response.body()?.string().orEmpty()
                ApiResult.Success(body)
            } else {
                val errBody = response.errorBody()?.string()
                val parsedError = SalahSlJsonParser.parseError(response.code(), errBody)
                if (parsedError is SalahSlApiError.RateLimitExceeded) {
                    prefsStore.setRateLimitBackoffUntil(nowMsProvider() + RATE_LIMIT_BACKOFF_MS)
                }
                ApiResult.Failure(parsedError)
            }
        } catch (e: IOException) {
            ApiResult.Failure(SalahSlApiError.NetworkError("No internet connection. Using cached schedule."))
        } catch (e: Exception) {
            ApiResult.Failure(SalahSlApiError.UnexpectedError(-1, e.message ?: "Unexpected error"))
        }
    }

    companion object {
        const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
        const val RATE_LIMIT_BACKOFF_MS = 60_000L
    }
}
