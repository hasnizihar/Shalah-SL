package com.example.domain.usecase

import com.example.data.remote.dto.SalahSlApiError
import com.example.domain.model.AcjuLocation
import com.example.domain.model.DefaultAcjuRegions

/**
 * Pure JVM resolver that maps any manual, legacy, or offline-seeded location slug (or district/name)
 * onto the canonical [AcjuLocation] published by the live SalahSL API catalog.
 *
 * Example: seeded slug `"batticaloa"` resolves to API slug `"batticaloa-ampara"`, preventing
 * HTTP 404 "prayer time location was not found" errors during offline schedule downloads.
 */
object LocationSlugResolver {

    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

    fun resolve(
        requestedSlug: String,
        locationName: String? = null,
        district: String? = null,
        catalog: List<AcjuLocation>,
    ): AcjuLocation? {
        if (catalog.isEmpty()) return null
        val trimmedSlug = requestedSlug.trim()
        if (trimmedSlug.isEmpty()) return null

        // 1. Exact case-insensitive slug match
        catalog.firstOrNull { it.slug.equals(trimmedSlug, ignoreCase = true) }?.let { return it }

        // 2. Normalized alphanumeric token sequence equality (e.g. "nuwara_eliya" == "nuwara-eliya")
        val normalizedSlug = normalizeKey(trimmedSlug)
        catalog.firstOrNull { normalizeKey(it.slug) == normalizedSlug }?.let { return it }

        // 3. Compound slug token match (e.g. "batticaloa" matches "batticaloa-ampara" or vice versa)
        val slugTokens = tokenize(trimmedSlug)
        if (slugTokens.isNotEmpty()) {
            catalog.firstOrNull { candidate ->
                val candidateTokens = tokenize(candidate.slug)
                slugTokens.all { it in candidateTokens } || candidateTokens.all { it in slugTokens }
            }?.let { return it }
        }

        // 4. Match against display name / raw name
        val searchKeys = buildSearchKeys(trimmedSlug, locationName, district)
        catalog.firstOrNull { candidate ->
            val candidateNameKey = normalizeKey(candidate.name)
            candidateNameKey.isNotEmpty() && candidateNameKey in searchKeys
        }?.let { return it }

        // 5. Match against districts (including fallback districts from DefaultAcjuRegions for seeded slugs)
        val seededFallback = DefaultAcjuRegions.all.firstOrNull {
            it.slug.equals(trimmedSlug, ignoreCase = true) ||
                normalizeKey(it.slug) == normalizedSlug
        }
        val districtSearchKeys = buildSet {
            addAll(searchKeys)
            seededFallback?.districts?.forEach { add(normalizeKey(it)) }
            seededFallback?.name?.let { add(normalizeKey(it)) }
        }.filter { it.isNotEmpty() }.toSet()

        catalog.firstOrNull { candidate ->
            candidate.districts.any { normalizeKey(it) in districtSearchKeys } ||
                tokenize(candidate.slug).any { it in districtSearchKeys } ||
                tokenize(candidate.name).any { it in districtSearchKeys }
        }?.let { return it }

        // 6. Match against cities list
        catalog.firstOrNull { candidate ->
            candidate.cities.any { normalizeKey(it) in districtSearchKeys }
        }?.let { return it }

        return null
    }

    fun isLocationNotFoundError(error: SalahSlApiError): Boolean {
        return when (error) {
            is SalahSlApiError.DataNotAvailable -> true
            is SalahSlApiError.AcjuLocationUnresolved -> true
            is SalahSlApiError.UnexpectedError -> {
                val msg = error.message.lowercase()
                msg.contains("location") && (msg.contains("not found") || msg.contains("invalid") || msg.contains("unknown"))
            }
            else -> false
        }
    }

    fun isExplicitLocationNotFoundMessage(message: String?): Boolean {
        val msg = message?.lowercase().orEmpty()
        return msg.contains("location") && (msg.contains("not found") || msg.contains("unknown"))
    }

    private fun buildSearchKeys(
        slug: String,
        locationName: String?,
        district: String?,
    ): Set<String> = buildSet {
        add(normalizeKey(slug))
        tokenize(slug).forEach { add(it) }
        locationName?.takeIf { it.isNotBlank() }?.let {
            add(normalizeKey(it))
            tokenize(it).forEach { token -> add(token) }
        }
        district?.takeIf { it.isNotBlank() }?.let {
            add(normalizeKey(it))
            tokenize(it).forEach { token -> add(token) }
        }
    }.filter { it.isNotEmpty() }.toSet()

    private fun normalizeKey(raw: String): String =
        tokenize(raw).joinToString("-")

    private fun tokenize(raw: String): List<String> =
        raw.trim().lowercase().split(TOKEN_SPLIT_REGEX).filter { it.isNotBlank() }
}
