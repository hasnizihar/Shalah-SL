package com.example

import com.example.core.update.UpdatePolicyEvaluator
import com.example.core.update.VersionManifestParser
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.RemoteVersionManifest
import com.example.domain.model.UpdatePrefs
import com.example.domain.usecase.DailyScheduleValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class DailyScheduleValidatorAndUpdateTest {

    private val validator = DailyScheduleValidator()

    private val sampleSha = "a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0"
    private val otherSha = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"

    private fun validDay(
        slug: String = "colombo",
        date: String = "2026-12-08",
        year: Int = 2026,
        month: Int = 12,
        fajr: String = "05:00",
        sunrise: String = "06:12",
        dhuhr: String = "12:08",
        asr: String = "15:25",
        maghrib: String = "18:02",
        isha: String = "19:15",
    ) = DailyPrayerTimes(
        slug = slug,
        date = date,
        year = year,
        month = month,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
    )

    // --- DailyScheduleValidator ---

    @Test
    fun `daily schedule validator accepts ordered row and rejects malformed or out-of-order rows`() {
        val good = validDay()
        val blankSlug = validDay(slug = "   ")
        val badDate = validDay(date = "2026-13-40")
        val mismatchedMonth = validDay(date = "2026-11-08", month = 12)
        val unparseableTime = validDay(asr = "invalid")
        val sunriseAfterDhuhr = validDay(sunrise = "12:30", dhuhr = "12:08")
        val equalMaghribIsha = validDay(maghrib = "18:05", isha = "18:05")

        assertTrue(validator.isValid(good))
        assertFalse(validator.isValid(blankSlug))
        assertFalse(validator.isValid(badDate))
        assertFalse(validator.isValid(mismatchedMonth))
        assertFalse(validator.isValid(unparseableTime))
        assertFalse(validator.isValid(sunriseAfterDhuhr))
        assertFalse(validator.isValid(equalMaghribIsha))

        val filtered = validator.filterValid(
            listOf(good, good, blankSlug, badDate, mismatchedMonth, unparseableTime, sunriseAfterDhuhr, equalMaghribIsha),
        )
        assertEquals(1, filtered.size)
        assertEquals("2026-12-08", filtered.first().date)
    }

    // --- VersionManifestParser ---

    @Test
    fun `manifest parser parses valid manifest and ignores unknown fields`() {
        val json = """
            {
              "latestVersionName": "1.1.0",
              "latestVersionCode": 2,
              "releaseDate": "2026-12-08",
              "releaseNotes": [
                "Exclude Sunrise from obligatory next prayer.",
                "Verified in-app APK updater."
              ],
              "apkUrl": "https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk",
              "apkSha256": "${sampleSha.uppercase()}",
              "minSupportedVersionCode": 1,
              "mandatory": false,
              "extraFutureField": {"ignored": true}
            }
        """.trimIndent()

        val parsed = VersionManifestParser.parse(json, requireChecksum = true).getOrThrow()
        assertEquals("1.1.0", parsed.latestVersionName)
        assertEquals(2, parsed.latestVersionCode)
        assertEquals("2026-12-08", parsed.releaseDate)
        assertEquals(2, parsed.releaseNotes.size)
        assertEquals(sampleSha, parsed.apkSha256)
        assertEquals(1, parsed.minSupportedVersionCode)
        assertFalse(parsed.mandatory)
    }

    @Test
    fun `manifest parser rejects missing version, insecure HTTP url, unapproved host, and malformed SHA-256`() {
        val approvedUrl = "https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"
        val missingName = """{"latestVersionCode":2,"apkUrl":"$approvedUrl","apkSha256":"$sampleSha"}"""
        val badCode = """{"latestVersionName":"1.1.0","latestVersionCode":0,"apkUrl":"$approvedUrl","apkSha256":"$sampleSha"}"""
        val httpUrl = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"http://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk","apkSha256":"$sampleSha"}"""
        val unapprovedHost = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"https://example.com/SalahSL-v1.1.0.apk","apkSha256":"$sampleSha"}"""
        val badSha = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"$approvedUrl","apkSha256":"not-a-sha256"}"""
        val blankSha = """{"latestVersionName":"1.0.0","latestVersionCode":1,"apkUrl":"https://github.com/hasnizihar/Shalah-SL/releases/download/v1.0.0/SalahSL-v1.0.0.apk","apkSha256":""}"""

        assertTrue(VersionManifestParser.parse(missingName).isFailure)
        assertTrue(VersionManifestParser.parse(badCode).isFailure)
        assertTrue(VersionManifestParser.parse(httpUrl).isFailure)
        assertTrue(VersionManifestParser.parse(unapprovedHost).isFailure)
        assertTrue(VersionManifestParser.parse(badSha).isFailure)
        assertTrue(VersionManifestParser.parse(blankSha, requireChecksum = true).isFailure)
        assertTrue(VersionManifestParser.parse(blankSha, requireChecksum = false).isSuccess)
    }

    // --- UpdatePolicyEvaluator ---

    @Test
    fun `policy evaluator enforces version comparison, mandatory floor, 24h throttle, dismissal, and notification dedup`() {
        val optionalManifest = RemoteVersionManifest(
            latestVersionName = "1.1.0",
            latestVersionCode = 2,
            releaseDate = "2026-12-08",
            releaseNotes = listOf("Reliability fixes"),
            apkUrl = "https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk",
            apkSha256 = sampleSha,
            minSupportedVersionCode = 1,
            mandatory = false,
        )
        val floorMandatoryManifest = optionalManifest.copy(minSupportedVersionCode = 2)
        val flagMandatoryManifest = optionalManifest.copy(mandatory = true)

        assertTrue(UpdatePolicyEvaluator.isUpdateAvailable(1, optionalManifest))
        assertFalse(UpdatePolicyEvaluator.isUpdateAvailable(2, optionalManifest))
        assertFalse(UpdatePolicyEvaluator.isUpdateAvailable(3, optionalManifest))

        assertFalse(UpdatePolicyEvaluator.isMandatoryUpdate(1, optionalManifest))
        assertTrue(UpdatePolicyEvaluator.isMandatoryUpdate(1, floorMandatoryManifest))
        assertTrue(UpdatePolicyEvaluator.isMandatoryUpdate(1, flagMandatoryManifest))
        assertFalse(UpdatePolicyEvaluator.isMandatoryUpdate(2, flagMandatoryManifest))

        // 24h launch throttle
        val dayMs = UpdatePolicyEvaluator.AUTO_CHECK_THROTTLE_MS
        assertTrue(UpdatePolicyEvaluator.shouldRunAutoCheck(0L, 1_000L))
        assertFalse(UpdatePolicyEvaluator.shouldRunAutoCheck(1_000L, 1_000L + dayMs - 1L))
        assertTrue(UpdatePolicyEvaluator.shouldRunAutoCheck(1_000L, 1_000L + dayMs))
        assertTrue(UpdatePolicyEvaluator.shouldRunAutoCheck(50_000L, 10_000L)) // clock moved backward

        // Dismissal & manual check rules
        val dismissedV2 = UpdatePrefs(dismissedVersionCode = 2, notifiedVersionCode = 2)
        assertFalse(UpdatePolicyEvaluator.shouldShowUpdatePrompt(1, optionalManifest, dismissedV2, manual = false))
        assertTrue(UpdatePolicyEvaluator.shouldShowUpdatePrompt(1, optionalManifest, dismissedV2, manual = true))
        assertTrue(UpdatePolicyEvaluator.shouldShowUpdatePrompt(1, floorMandatoryManifest, dismissedV2, manual = false))

        val v3Manifest = optionalManifest.copy(latestVersionName = "1.2.0", latestVersionCode = 3)
        assertTrue(UpdatePolicyEvaluator.shouldShowUpdatePrompt(1, v3Manifest, dismissedV2, manual = false))

        // System notification dedup per versionCode
        assertFalse(UpdatePolicyEvaluator.shouldPostSystemNotification(1, optionalManifest, dismissedV2))
        assertTrue(UpdatePolicyEvaluator.shouldPostSystemNotification(1, v3Manifest, dismissedV2))
        assertFalse(UpdatePolicyEvaluator.shouldPostSystemNotification(2, optionalManifest, UpdatePrefs()))
    }

    @Test
    fun `sha256 stream verification and signing certificate matching enforce strict integrity`() {
        val payload = "SalahSL verified APK stream".toByteArray(StandardCharsets.UTF_8)
        val expected = UpdatePolicyEvaluator.computeSha256Hex(payload)
        val fromStream = UpdatePolicyEvaluator.computeSha256Hex(ByteArrayInputStream(payload))

        assertTrue(UpdatePolicyEvaluator.isValidSha256Hex(expected))
        assertTrue(UpdatePolicyEvaluator.verifyChecksum(fromStream, expected.uppercase()))
        assertFalse(UpdatePolicyEvaluator.verifyChecksum(fromStream, otherSha))
        assertFalse(UpdatePolicyEvaluator.verifyChecksum(fromStream, "short"))

        assertTrue(
            UpdatePolicyEvaluator.verifyCertificateDigests(
                installedDigests = setOf(sampleSha.uppercase()),
                archiveDigests = setOf(sampleSha),
            ),
        )
        assertFalse(
            UpdatePolicyEvaluator.verifyCertificateDigests(
                installedDigests = setOf(sampleSha),
                archiveDigests = setOf(otherSha),
            ),
        )
        assertFalse(
            UpdatePolicyEvaluator.verifyCertificateDigests(
                installedDigests = emptySet(),
                archiveDigests = setOf(sampleSha),
            ),
        )
    }
}
