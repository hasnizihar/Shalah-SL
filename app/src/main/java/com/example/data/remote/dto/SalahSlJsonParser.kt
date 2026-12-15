package com.example.data.remote.dto

import com.example.domain.model.AcjuLocation
import com.example.domain.model.ApiHealthStatus
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.LocationResolution
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

sealed class SalahSlApiError(val code: String, val message: String) {
    data class LocationOutsideSriLanka(val detail: String) :
        SalahSlApiError("LOCATION_OUTSIDE_SRI_LANKA", detail)

    data class AcjuLocationUnresolved(val detail: String) :
        SalahSlApiError("ACJU_LOCATION_UNRESOLVED", detail)

    data class DataNotAvailable(val detail: String) :
        SalahSlApiError("DATA_NOT_AVAILABLE", detail)

    data class RateLimitExceeded(val detail: String) :
        SalahSlApiError("RATE_LIMIT_EXCEEDED", detail)

    data class NetworkError(val detail: String) :
        SalahSlApiError("NETWORK_ERROR", detail)

    data class UnexpectedError(val httpCode: Int, val detail: String) :
        SalahSlApiError("HTTP_$httpCode", detail)
}

sealed class ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>()
    data class Failure(val error: SalahSlApiError) : ApiResult<Nothing>()
}

data class ParsedSchedulePayload(
    val days: List<DailyPrayerTimes>,
    val sourcePdfUrl: String?,
)

object SalahSlJsonParser {

    fun parseError(httpCode: Int, rawErrorBody: String?): SalahSlApiError {
        var code = ""
        var message = ""
        if (!rawErrorBody.isNullOrBlank()) {
            runCatching {
                val root = JSONObject(rawErrorBody)
                val errObj = root.optJSONObject("error") ?: root
                code = errObj.optString("code", "").trim()
                message = errObj.optString("message", "").trim()
            }
        }
        return when {
            httpCode == 429 || code.equals("RATE_LIMIT_EXCEEDED", ignoreCase = true) ->
                SalahSlApiError.RateLimitExceeded(message.ifBlank { "Rate limit reached. Using cached schedules." })

            code.equals("LOCATION_OUTSIDE_SRI_LANKA", ignoreCase = true) ->
                SalahSlApiError.LocationOutsideSriLanka(message.ifBlank { "Coordinates are outside Sri Lanka." })

            code.equals("ACJU_LOCATION_UNRESOLVED", ignoreCase = true) ->
                SalahSlApiError.AcjuLocationUnresolved(message.ifBlank { "Unable to resolve coordinates to an ACJU region." })

            code.equals("DATA_NOT_AVAILABLE", ignoreCase = true) ->
                SalahSlApiError.DataNotAvailable(message.ifBlank { "Prayer schedule is not published yet for this period." })

            httpCode == 400 && message.contains("outside", ignoreCase = true) ->
                SalahSlApiError.LocationOutsideSriLanka(message)

            httpCode == 404 ->
                SalahSlApiError.DataNotAvailable(message.ifBlank { "Requested schedule is currently unavailable." })

            else ->
                SalahSlApiError.UnexpectedError(httpCode, message.ifBlank { "Server returned HTTP $httpCode" })
        }
    }

    fun parseHealth(rawJson: String, checkedAtMs: Long = System.currentTimeMillis()): ApiHealthStatus {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val statusStr = data.optString("status", root.optString("status", "ok"))
        val isOk = statusStr.equals("ok", ignoreCase = true) ||
            statusStr.equals("healthy", ignoreCase = true) ||
            statusStr.equals("operational", ignoreCase = true) ||
            root.optBoolean("ok", true)

        val years = mutableListOf<Int>()
        val yearsArr = data.optJSONArray("available_years")
            ?: data.optJSONArray("availableYears")
            ?: root.optJSONArray("available_years")
            ?: root.optJSONObject("meta")?.optJSONArray("available_years")
        if (yearsArr != null) {
            for (i in 0 until yearsArr.length()) {
                val y = yearsArr.optInt(i, -1)
                if (y > 2000) years.add(y)
            }
        }
        return ApiHealthStatus(
            isOperational = isOk,
            availableYears = years.distinct().sorted(),
            checkedAtMs = checkedAtMs,
            detail = if (isOk) "Operational" else statusStr.ifBlank { "Degraded" },
        )
    }

    fun parseLocations(rawJson: String, fetchedAtMs: Long = System.currentTimeMillis()): List<AcjuLocation> {
        val trimmed = rawJson.trim()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            val dataObj = root.optJSONObject("data")
            root.optJSONArray("data")
                ?: dataObj?.optJSONArray("locations")
                ?: dataObj?.optJSONArray("regions")
                ?: dataObj?.optJSONArray("items")
                ?: root.optJSONArray("locations")
                ?: JSONArray()
        }

        val result = mutableListOf<AcjuLocation>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val slug = (
                optCleanString(item, "slug", "location_slug", "acju_slug", "id")
                    ?: ""
                ).lowercase().trim()
            val name = (
                optCleanString(item, "name", "label", "title")
                    ?: slug
                ).trim()
            if (slug.isEmpty()) continue

            val districts = extractStringList(item, "districts", "district")
            val cities = extractStringList(item, "cities", "zones", "areas", "towns")
            result.add(
                AcjuLocation(
                    slug = slug,
                    name = com.example.domain.model.normalizeLocationTitle(name.ifBlank { slug }),
                    districts = districts.map { com.example.domain.model.normalizeLocationTitle(it) }.ifEmpty {
                        listOf(com.example.domain.model.normalizeLocationTitle(name.ifBlank { slug }))
                    },
                    cities = cities,
                    fetchedAt = fetchedAtMs,
                ),
            )
        }
        return result.distinctBy { it.slug }
    }

    fun parseLocationResolution(rawJson: String): LocationResolution? {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val resolved = data.optJSONObject("resolved")
            ?: data.optJSONObject("resolution")
            ?: root.optJSONObject("resolved")
            ?: data

        val acjuLocObj = resolved.optJSONObject("acju_location")
            ?: resolved.optJSONObject("acjuLocation")
            ?: resolved.optJSONObject("location")
            ?: resolved.optJSONObject("zone")
            ?: data.optJSONObject("acju_location")
            ?: data.optJSONObject("acjuLocation")
            ?: data.optJSONObject("location")
            ?: data.optJSONObject("region")
            ?: root.optJSONObject("location")

        val slug = (
            optCleanString(acjuLocObj, "slug", "location_slug", "acju_slug", "id")
                ?: optCleanString(resolved, "acju_location", "acjuLocation", "slug", "location_slug", "acju_slug", "region_slug")
                ?: optCleanString(data, "acju_location", "acjuLocation", "slug", "location_slug", "acju_slug", "region_slug")
                ?: optCleanString(root, "slug", "location_slug")
            )?.lowercase()?.trim().orEmpty()

        if (slug.isEmpty()) return null

        val knownRegion = com.example.domain.model.DefaultAcjuRegions.all.firstOrNull {
            it.slug.equals(slug, ignoreCase = true)
        }
        val name = (
            optCleanString(acjuLocObj, "name", "label", "title")
                ?: optCleanString(resolved, "location_name", "locationName", "name")
                ?: optCleanString(data, "location_name", "locationName", "name")
                ?: knownRegion?.name
                ?: slug.replaceFirstChar { it.uppercase() }
            ).trim()

        val admin = resolved.optJSONObject("administrative")
            ?: resolved.optJSONObject("admin")
            ?: data.optJSONObject("administrative")
            ?: data.optJSONObject("admin")
            ?: resolved

        val district = optCleanString(admin, "district", "district_name", "districtName")
            ?: optCleanString(resolved, "district", "district_name", "districtName")
            ?: optCleanString(data, "district", "district_name", "districtName")
            ?: optCleanString(acjuLocObj, "district")

        val dsDivision = optCleanString(admin, "ds_division", "dsDivision", "divisional_secretariat", "division")
            ?: optCleanString(resolved, "ds_division", "dsDivision", "divisional_secretariat", "division")
            ?: optCleanString(data, "ds_division", "dsDivision", "divisional_secretariat", "division")

        return LocationResolution(
            slug = slug,
            locationName = com.example.domain.model.normalizeLocationTitle(name),
            district = district?.let { com.example.domain.model.normalizeLocationTitle(it) },
            dsDivision = dsDivision?.let { com.example.domain.model.normalizeLocationTitle(it) },
        )
    }

    private fun optCleanString(obj: JSONObject?, vararg keys: String): String? {
        if (obj == null) return null
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val raw = obj.opt(key)
            val candidate = when (raw) {
                is String -> raw.trim()
                is JSONObject -> optCleanString(raw, "name", "label", "slug", "title")
                else -> null
            }
            if (!candidate.isNullOrBlank() &&
                !candidate.equals("null", ignoreCase = true) &&
                !candidate.startsWith("{") &&
                !candidate.startsWith("[")
            ) {
                return candidate
            }
        }
        return null
    }

    fun parseSchedulePayload(rawJson: String, fallbackSlug: String): ParsedSchedulePayload {
        val root = JSONObject(rawJson)
        val data = root.optJSONObject("data") ?: root
        val meta = root.optJSONObject("meta")

        val slug = data.optJSONObject("location")?.optString("slug", "")
            ?.takeIf { it.isNotBlank() }
            ?: data.optString("slug", "").takeIf { it.isNotBlank() }
            ?: fallbackSlug

        val sourcePdfUrl = extractSourcePdfUrl(meta)
            ?: extractSourcePdfUrl(data.optJSONObject("meta"))
            ?: extractSourcePdfUrl(data)

        val daysList = mutableListOf<DailyPrayerTimes>()

        val daysArray = data.optJSONArray("days")
            ?: data.optJSONArray("schedule")
            ?: data.optJSONArray("items")
            ?: data.optJSONArray("prayer_times")
            ?: root.optJSONArray("days")

        if (daysArray != null) {
            for (i in 0 until daysArray.length()) {
                val dayObj = daysArray.optJSONObject(i) ?: continue
                parseSingleDay(dayObj, slug)?.let { daysList.add(it) }
            }
        } else {
            // Single-day response (e.g. /today or /:slug/:date)
            parseSingleDay(data, slug)?.let { daysList.add(it) }
        }

        return ParsedSchedulePayload(
            days = daysList.sortedBy { it.date },
            sourcePdfUrl = sourcePdfUrl,
        )
    }

    private fun parseSingleDay(dayObj: JSONObject, slug: String): DailyPrayerTimes? {
        val dateStr = dayObj.optString("date", "").trim()
        val parsedDate = runCatching { LocalDate.parse(dateStr.take(10)) }.getOrNull() ?: return null
        val normalizedDate = parsedDate.toString()

        val timesObj = dayObj.optJSONObject("prayer_times")
            ?: dayObj.optJSONObject("prayerTimes")
            ?: dayObj.optJSONObject("timings")
            ?: dayObj.optJSONObject("times")
            ?: dayObj

        val fajr = timesObj.optString("fajr", "").trim()
        val sunrise = timesObj.optString("sunrise", "").trim()
        val dhuhr = timesObj.optString("dhuhr", "").ifBlank { timesObj.optString("luhr", "") }.trim()
        val asr = timesObj.optString("asr", "").trim()
        val maghrib = timesObj.optString("maghrib", "").trim()
        val isha = timesObj.optString("isha", "").trim()

        if (fajr.isEmpty() || dhuhr.isEmpty() || maghrib.isEmpty()) return null

        return DailyPrayerTimes(
            slug = slug,
            date = normalizedDate,
            year = parsedDate.year,
            month = parsedDate.monthValue,
            fajr = fajr,
            sunrise = sunrise.ifBlank { "--:--" },
            dhuhr = dhuhr,
            asr = asr.ifBlank { "--:--" },
            maghrib = maghrib,
            isha = isha.ifBlank { "--:--" },
        )
    }

    private fun extractSourcePdfUrl(container: JSONObject?): String? {
        if (container == null) return null
        val source = container.optJSONObject("source")
        val document = source?.optJSONObject("document") ?: container.optJSONObject("document")
        val candidates = listOf(
            document?.optString("file_url", ""),
            document?.optString("fileUrl", ""),
            document?.optString("url", ""),
            source?.optString("file_url", ""),
            source?.optString("pdf_url", ""),
            container.optString("source_pdf_url", ""),
            container.optString("pdf_url", ""),
        )
        return candidates.firstOrNull { !it.isNullOrBlank() && it != "null" && it.startsWith("http") }
    }

    private fun extractStringList(obj: JSONObject, vararg keys: String): List<String> {
        val out = mutableListOf<String>()
        for (key in keys) {
            val arr = obj.optJSONArray(key)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty() && v != "null") out.add(v)
                }
            } else {
                val str = obj.optString(key, "").trim()
                if (str.isNotEmpty() && str != "null" && !str.startsWith("[") && !str.startsWith("{")) {
                    out.addAll(str.split(",").map { it.trim() }.filter { it.isNotEmpty() })
                }
            }
        }
        return out.distinct()
    }
}
