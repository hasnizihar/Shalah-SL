package com.example

import com.example.core.update.ApkSizeLimitException
import com.example.core.update.AppUpdateInstallReceiver
import com.example.core.update.AppUpdateManager
import com.example.core.update.InterruptedDownloadException
import com.example.core.update.UpdateCheckCoordinator
import com.example.core.update.UpdateHttpExecutor
import com.example.core.update.UpdatePolicyEvaluator
import com.example.core.update.UpdateSecurityException
import com.example.core.update.VersionManifestParser
import com.example.domain.model.ApkVerificationResult
import com.example.domain.model.AppUpdateStatus
import com.example.domain.model.AppUpdateUiState
import com.example.domain.model.RemoteVersionManifest
import com.example.domain.model.UpdatePrefs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Okio
import okio.buffer
import okio.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class UpdateHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val shaA = "a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0"
    private val shaB = "1111111111111111111111111111111111111111111111111111111111111111"
    private val shaC = "2222222222222222222222222222222222222222222222222222222222222222"
    private val approvedV110Url =
        "https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"

    private fun validManifest(
        versionName: String = "1.1.0",
        versionCode: Int = 2,
        apkUrl: String = approvedV110Url,
        apkSha256: String = shaA,
        minSupportedVersionCode: Int = 1,
        mandatory: Boolean = false,
        releaseNotes: List<String> = listOf("Verified update delivery."),
        releaseDate: String = "2026-12-08",
    ) = RemoteVersionManifest(
        latestVersionName = versionName,
        latestVersionCode = versionCode,
        releaseDate = releaseDate,
        releaseNotes = releaseNotes,
        apkUrl = apkUrl,
        apkSha256 = apkSha256,
        minSupportedVersionCode = minSupportedVersionCode,
        mandatory = mandatory,
    )

    // --- 1. Manifest field, checksum, URL & release-note validation ---

    @Test
    fun `manifest parser rejects invalid minSupportedVersionCode, bad versionName, bad date, trailing JSON, and note limits`() {
        val zeroMin = """{"latestVersionName":"1.1.0","latestVersionCode":2,"minSupportedVersionCode":0,"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val negMin = """{"latestVersionName":"1.1.0","latestVersionCode":2,"minSupportedVersionCode":-3,"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val highMin = """{"latestVersionName":"1.1.0","latestVersionCode":2,"minSupportedVersionCode":5,"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val badVerName = """{"latestVersionName":"1.1/../../evil","latestVersionCode":2,"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val badDate = """{"latestVersionName":"1.1.0","latestVersionCode":2,"releaseDate":"2026-02-31","apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val nonStringNote = """{"latestVersionName":"1.1.0","latestVersionCode":2,"releaseNotes":[123],"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val tooManyNotes = (1..13).joinToString(",") { "\"Note $it\"" }
        val overCountNotes = """{"latestVersionName":"1.1.0","latestVersionCode":2,"releaseNotes":[$tooManyNotes],"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val longLine = "x".repeat(UpdatePolicyEvaluator.MAX_RELEASE_NOTE_LENGTH + 1)
        val overLenNote = """{"latestVersionName":"1.1.0","latestVersionCode":2,"releaseNotes":["$longLine"],"apkUrl":"$approvedV110Url","apkSha256":"$shaA"}"""
        val trailingGarbage = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"$approvedV110Url","apkSha256":"$shaA"} {"extra":1}"""
        val shortSha = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"$approvedV110Url","apkSha256":"${shaA.dropLast(1)}"}"""
        val nonHexSha = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"$approvedV110Url","apkSha256":"${shaA.dropLast(1)}z"}"""
        val missingSha = """{"latestVersionName":"1.1.0","latestVersionCode":2,"apkUrl":"$approvedV110Url"}"""

        assertTrue(VersionManifestParser.parse(zeroMin).isFailure)
        assertTrue(VersionManifestParser.parse(negMin).isFailure)
        assertTrue(VersionManifestParser.parse(highMin).isFailure)
        assertTrue(VersionManifestParser.parse(badVerName).isFailure)
        assertTrue(VersionManifestParser.parse(badDate).isFailure)
        assertTrue(VersionManifestParser.parse(nonStringNote).isFailure)
        assertTrue(VersionManifestParser.parse(overCountNotes).isFailure)
        assertTrue(VersionManifestParser.parse(overLenNote).isFailure)
        assertTrue(VersionManifestParser.parse(trailingGarbage).isFailure)
        assertTrue(VersionManifestParser.parse(shortSha).isFailure)
        assertTrue(VersionManifestParser.parse(nonHexSha).isFailure)
        assertTrue(VersionManifestParser.parse(missingSha, requireChecksum = true).isFailure)
    }

    @Test
    fun `manifest parser accepts live repository version json`() {
        val repoManifest = File("../version.json").takeIf { it.exists() }
            ?: File("version.json").takeIf { it.exists() }
        assertNotNull("Expected repository version.json to exist", repoManifest)
        val parsed = VersionManifestParser.parse(
            rawJson = repoManifest!!.readText(StandardCharsets.UTF_8),
            requireChecksum = false,
            restrictToApprovedRepoUrl = true,
        ).getOrThrow()
        assertTrue(parsed.latestVersionName.isNotBlank())
        assertTrue(parsed.latestVersionCode >= 1)
        assertTrue(parsed.minSupportedVersionCode in 1..parsed.latestVersionCode)
        assertTrue(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl(parsed.apkUrl))
        if (parsed.latestVersionCode > 1) {
            assertTrue(parsed.apkSha256.matches(Regex("^[0-9a-f]{64}$")))
        }
    }

    @Test
    fun `approved release URL and redirect host rules reject traversal, credentials, wrong repo, and HTTP`() {
        assertTrue(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl(approvedV110Url))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("http://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://github.com/other/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/../../evil.apk"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://user:pass@github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://github.com:8443/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.zip"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl("https://github.com/hasnizihar/Shalah-SL/releases/download/v1.1.0/SalahSL-v1.1.0.apk?x=1"))

        assertTrue(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("https://objects.githubusercontent.com/github-production-release-asset-2e65be/123?token=abc"))
        assertTrue(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("https://release-assets.githubusercontent.com/github-production-release-asset/456?sig=xyz"))
        assertTrue(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("https://github-releases.githubusercontent.com/asset/789"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("http://objects.githubusercontent.com/asset/123"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("https://evil.objects.githubusercontent.com.attacker.com/asset"))
        assertFalse(UpdatePolicyEvaluator.isValidApprovedAssetRedirectUrl("https://cdn.example.com/SalahSL-v1.1.0.apk"))
    }

    @Test
    fun `release tag matches Gradle versionName strictly`() {
        assertTrue(UpdatePolicyEvaluator.doesTagMatchVersionName("v1.1.0", "1.1.0"))
        assertTrue(UpdatePolicyEvaluator.doesTagMatchVersionName("v1.2.3-rc.1", "1.2.3-rc.1"))
        assertFalse(UpdatePolicyEvaluator.doesTagMatchVersionName("v1.1.0", "1.2.0"))
        assertFalse(UpdatePolicyEvaluator.doesTagMatchVersionName("1.1.0", "1.1.0"))
        assertFalse(UpdatePolicyEvaluator.doesTagMatchVersionName("v1.1.0; rm -rf /", "1.1.0"))
    }

    // --- 2. APK metadata, version codes, single-signer rotation & multi-signer equality ---

    @Test
    fun `archive metadata verification rejects wrong package ID, downgrade, mismatched versionCode, and invalid signatures`() {
        assertEquals(
            ApkVerificationResult.PackageMismatch,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.attacker.fake",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA),
                archiveDigests = setOf(shaA),
                requireExactSignerSet = false,
            ),
        )
        assertEquals(
            ApkVerificationResult.VersionDowngrade,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 1L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA),
                archiveDigests = setOf(shaA),
                requireExactSignerSet = false,
            ),
        )
        assertEquals(
            ApkVerificationResult.VersionMismatch,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 99L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA),
                archiveDigests = setOf(shaA),
                requireExactSignerSet = false,
            ),
        )
        assertEquals(
            ApkVerificationResult.SignatureMismatch,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA),
                archiveDigests = setOf(shaB),
                requireExactSignerSet = false,
            ),
        )
        // Multi-signer exact equality enforced (subset or extra signer MUST fail)
        assertEquals(
            ApkVerificationResult.SignatureMismatch,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA, shaB),
                archiveDigests = setOf(shaA),
                requireExactSignerSet = true,
            ),
        )
        assertEquals(
            ApkVerificationResult.SignatureMismatch,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA, shaB),
                archiveDigests = setOf(shaA, shaB, shaC),
                requireExactSignerSet = true,
            ),
        )
        assertEquals(
            ApkVerificationResult.Valid,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA, shaB),
                archiveDigests = setOf(shaB.uppercase(), shaA),
                requireExactSignerSet = true,
            ),
        )
        // Single-signer Android v3 key rotation lineage keeps overlap support
        assertEquals(
            ApkVerificationResult.Valid,
            UpdatePolicyEvaluator.verifyArchiveMetadata(
                archivePackageName = "com.aistudio.salahsl.kxmqvr",
                expectedPackageName = "com.aistudio.salahsl.kxmqvr",
                archiveVersionCode = 2L,
                expectedVersionCode = 2,
                installedDigests = setOf(shaA),
                archiveDigests = setOf(shaA, shaB),
                requireExactSignerSet = false,
            ),
        )
        // Malformed digest in set rejected even if another matches
        assertFalse(
            UpdatePolicyEvaluator.verifyCertificateDigests(
                installedDigests = setOf(shaA, "not-valid"),
                archiveDigests = setOf(shaA),
                requireExactSetMatch = false,
            ),
        )
    }

    // --- 3. HTTPS redirects, downgrade rejection, APK size limit & interrupted download ---

    @Test
    fun `http executor allows approved GitHub asset redirect and blocks HTTP downgrade and unapproved hosts`() {
        val approvedClient = clientWithHandler { req ->
            when (req.url.toString()) {
                approvedV110Url -> redirectResponse(
                    req,
                    302,
                    "https://objects.githubusercontent.com/github-production-release-asset/salahsl.apk?sig=1",
                )
                "https://objects.githubusercontent.com/github-production-release-asset/salahsl.apk?sig=1" ->
                    okResponse(req, "APK-BYTES".toByteArray())
                else -> error("Unexpected URL: ${req.url}")
            }
        }
        UpdateHttpExecutor.executeWithValidatedRedirects(
            client = approvedClient,
            initialRequest = Request.Builder().url(approvedV110Url).build(),
            isAllowedRedirect = UpdatePolicyEvaluator::isValidApprovedAssetRedirectUrl,
        ).use { resp ->
            assertEquals(200, resp.code)
            assertEquals("APK-BYTES", resp.body!!.string())
        }

        val downgradeClient = clientWithHandler { req ->
            redirectResponse(req, 302, "http://objects.githubusercontent.com/salahsl.apk")
        }
        try {
            UpdateHttpExecutor.executeWithValidatedRedirects(
                client = downgradeClient,
                initialRequest = Request.Builder().url(approvedV110Url).build(),
                isAllowedRedirect = UpdatePolicyEvaluator::isValidApprovedAssetRedirectUrl,
            )
            fail("Expected HTTPS-to-HTTP redirect to be blocked")
        } catch (e: UpdateSecurityException) {
            assertTrue(e.message!!.contains("HTTP", ignoreCase = true))
        }

        val evilRedirectClient = clientWithHandler { req ->
            redirectResponse(req, 302, "https://downloads.evil.example/salahsl.apk")
        }
        try {
            UpdateHttpExecutor.executeWithValidatedRedirects(
                client = evilRedirectClient,
                initialRequest = Request.Builder().url(approvedV110Url).build(),
                isAllowedRedirect = UpdatePolicyEvaluator::isValidApprovedAssetRedirectUrl,
            )
            fail("Expected unapproved redirect host to be blocked")
        } catch (e: UpdateSecurityException) {
            assertTrue(e.message!!.contains("unapproved", ignoreCase = true))
        }

        val loopClient = clientWithHandler { req ->
            redirectResponse(req, 302, "https://release-assets.githubusercontent.com/loop")
        }
        try {
            UpdateHttpExecutor.executeWithValidatedRedirects(
                client = loopClient,
                initialRequest = Request.Builder().url(approvedV110Url).build(),
                isAllowedRedirect = UpdatePolicyEvaluator::isValidApprovedAssetRedirectUrl,
                maxRedirects = 3,
            )
            fail("Expected redirect loop to be blocked")
        } catch (e: UpdateSecurityException) {
            assertTrue(e.message!!.contains("Too many redirects", ignoreCase = true))
        }
    }

    @Test
    fun `streamResponseToFile enforces declared and chunked size limits and deletes temp file on interruption`() {
        val maxBytes = 1024L
        val declaredTooLarge = tempFolder.newFile("declared.tmp")
        try {
            UpdateHttpExecutor.streamResponseToFile(
                body = customBody(ByteArray(2048), declaredLength = 2048L),
                tempFile = declaredTooLarge,
                maxApkBytes = maxBytes,
            )
            fail("Expected declared oversized APK to fail")
        } catch (_: ApkSizeLimitException) {
            assertTrue(true)
        }

        val chunkedTooLarge = File(tempFolder.root, "chunked.tmp")
        try {
            UpdateHttpExecutor.streamResponseToFile(
                body = customBody(ByteArray(2048), declaredLength = -1L),
                tempFile = chunkedTooLarge,
                maxApkBytes = maxBytes,
            )
            fail("Expected chunked oversized APK to fail")
        } catch (_: ApkSizeLimitException) {
            assertFalse("Temp file must be deleted when chunked limit exceeded", chunkedTooLarge.exists())
        }

        val zeroDeclared = File(tempFolder.root, "zero.tmp")
        try {
            UpdateHttpExecutor.streamResponseToFile(
                body = customBody(ByteArray(0), declaredLength = 0L),
                tempFile = zeroDeclared,
                maxApkBytes = maxBytes,
            )
            fail("Expected zero Content-Length to fail")
        } catch (_: IOException) {
            assertFalse(zeroDeclared.exists())
        }

        val truncatedFile = File(tempFolder.root, "truncated.tmp")
        try {
            UpdateHttpExecutor.streamResponseToFile(
                body = customBody(ByteArray(400), declaredLength = 800L),
                tempFile = truncatedFile,
                maxApkBytes = maxBytes,
            )
            fail("Expected truncated download to fail")
        } catch (_: InterruptedDownloadException) {
            assertFalse("Temp file must be deleted on truncated download", truncatedFile.exists())
        }

        val failingStreamFile = File(tempFolder.root, "failing.tmp")
        val failingBody = object : ResponseBody() {
            override fun contentType() = "application/vnd.android.package-archive".toMediaType()
            override fun contentLength() = -1L
            override fun source(): BufferedSource = object : InputStream() {
                private var count = 0
                override fun read(): Int {
                    if (count++ >= 64) throw IOException("connection reset")
                    return 0x41
                }
            }.source().buffer()
        }
        try {
            UpdateHttpExecutor.streamResponseToFile(
                body = failingBody,
                tempFile = failingStreamFile,
                maxApkBytes = maxBytes,
            )
            fail("Expected mid-stream IOException")
        } catch (_: IOException) {
            assertFalse("Temp file must be deleted on IO interruption", failingStreamFile.exists())
        }
    }

    @Test
    fun `canonical path confinement blocks directory escape and sha256 handles zero-byte read chunks`() {
        val updatesDir = tempFolder.newFolder("updates")
        val safeName = UpdatePolicyEvaluator.sanitizeVersionForFilename("../../1.1.0..evil")
        assertFalse(safeName.contains(".."))
        assertFalse(safeName.contains('/'))
        val safeFile = File(updatesDir, "salahsl-v$safeName.apk")
        val escapedFile = File(updatesDir, "../outside.apk")
        assertTrue(UpdatePolicyEvaluator.isSafeFileInsideDirectory(updatesDir, safeFile))
        assertFalse(UpdatePolicyEvaluator.isSafeFileInsideDirectory(updatesDir, escapedFile))

        // InputStream that legitimately returns 0 before returning the rest of the payload
        val payload = "SalahSL-EOF-test".toByteArray(StandardCharsets.UTF_8)
        val choppyStream = object : InputStream() {
            private var pos = 0
            private var returnedZero = false
            override fun read(): Int = if (pos < payload.size) payload[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= payload.size) return -1
                if (pos == 4 && !returnedZero) {
                    returnedZero = true
                    return 0
                }
                val count = minOf(4, payload.size - pos, len)
                System.arraycopy(payload, pos, b, off, count)
                pos += count
                return count
            }
        }
        assertEquals(
            UpdatePolicyEvaluator.computeSha256Hex(payload),
            UpdatePolicyEvaluator.computeSha256Hex(choppyStream),
        )
    }

    // --- 4. Coordinator: invalid checksums, mandatory non-trapping, concurrency & notifications ---

    @Test
    fun `blank checksum on newer mandatory manifest is rejected without advancing timestamp, showing sheet, or notifying`() = runTest {
        var recordedChecks = 0
        var postedNotifications = 0
        var dismissedNotifications = 0
        val brokenMandatory = validManifest(apkSha256 = "", mandatory = true)

        val coordinator = UpdateCheckCoordinator(
            installedVersionName = "1.0.0",
            installedVersionCode = 1,
            nowMsProvider = { 10_000L },
            readPrefs = { UpdatePrefs(lastCheckedAtMs = 0L) },
            recordSuccessfulCheck = { _, _, _ -> recordedChecks++ },
            recordNotifiedVersion = { fail("Must not record notified version for invalid manifest") },
            fetchManifest = { Result.success(brokenMandatory) },
            postNotification = { _, _, _ -> postedNotifications++; true },
            dismissNotification = { dismissedNotifications++ },
        )

        val uiState = MutableStateFlow(AppUpdateUiState("1.0.0", 1))

        // Auto check: silently ignores, does not bump lastCheckedAtMs, does not open sheet or notify
        assertFalse(coordinator.runCheck(manual = false, uiState = uiState))
        assertEquals(0, recordedChecks)
        assertEquals(0, postedNotifications)
        assertEquals(1, dismissedNotifications)
        assertFalse(uiState.value.showUpdateSheet)
        assertFalse(uiState.value.isMandatory)
        assertEquals(AppUpdateStatus.Idle, uiState.value.status)

        // Manual check: exposes Error with manifest = null so mandatory flag cannot trap user
        assertFalse(coordinator.runCheck(manual = true, uiState = uiState))
        assertEquals(0, recordedChecks)
        assertEquals(0, postedNotifications)
        assertFalse(uiState.value.showUpdateSheet)
        assertFalse(uiState.value.isMandatory)
        assertTrue(uiState.value.canDismissSheet)
        val err = uiState.value.status as AppUpdateStatus.Error
        assertNull(err.manifest)
        assertTrue(err.message.contains("SHA-256", ignoreCase = true))
    }

    @Test
    fun `mandatory update allows temporary sheet dismissal if download or verification errors`() {
        val mandatoryManifest = validManifest(mandatory = true)
        val availableState = AppUpdateUiState(
            installedVersionName = "1.0.0",
            installedVersionCode = 1,
            status = AppUpdateStatus.Available(mandatoryManifest, mandatory = true),
            showUpdateSheet = true,
        )
        assertFalse(availableState.canDismissSheet)

        val errorState = availableState.copy(
            status = AppUpdateStatus.Error("Download failed", mandatoryManifest),
        )
        assertTrue(errorState.isMandatory)
        assertTrue(errorState.canDismissSheet)
    }

    @Test
    fun `simultaneous automatic and manual update checks run only a single network request`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val fetchCount = AtomicInteger(0)

        val coordinator = UpdateCheckCoordinator(
            installedVersionName = "1.0.0",
            installedVersionCode = 1,
            nowMsProvider = { 50_000L },
            readPrefs = { UpdatePrefs() },
            recordSuccessfulCheck = { _, _, _ -> },
            recordNotifiedVersion = { },
            fetchManifest = {
                fetchCount.incrementAndGet()
                started.complete(Unit)
                gate.await()
                Result.success(validManifest())
            },
            postNotification = { _, _, _ -> false },
            dismissNotification = { },
        )

        val uiState = MutableStateFlow(AppUpdateUiState("1.0.0", 1))
        val autoJob = async { coordinator.runCheck(manual = false, uiState = uiState) }
        started.await()
        assertTrue(coordinator.isCheckInFlight)

        val manualResult = coordinator.runCheck(manual = true, uiState = uiState)
        assertFalse("Concurrent manual check must be skipped while auto check is in flight", manualResult)

        gate.complete(Unit)
        assertTrue(autoJob.await())
        assertFalse(coordinator.isCheckInFlight)
        assertEquals(1, fetchCount.get())
    }

    @Test
    fun `notification dedup, permission denied retry, 24h throttle, and dismissal persistence behave properly`() = runTest {
        var prefs = UpdatePrefs()
        var now = 1_000_000L
        var allowNotify = false
        var fetchCalls = 0
        var notifyCalls = 0

        val coordinator = UpdateCheckCoordinator(
            installedVersionName = "1.0.0",
            installedVersionCode = 1,
            nowMsProvider = { now },
            readPrefs = { prefs },
            recordSuccessfulCheck = { ts, name, code ->
                prefs = prefs.copy(
                    lastCheckedAtMs = ts,
                    cachedLatestVersionName = name,
                    cachedLatestVersionCode = code,
                )
            },
            recordNotifiedVersion = { code -> prefs = prefs.copy(notifiedVersionCode = code) },
            fetchManifest = {
                fetchCalls++
                Result.success(validManifest())
            },
            postNotification = { _, _, _ ->
                notifyCalls++
                allowNotify
            },
            dismissNotification = { },
        )
        val uiState = MutableStateFlow(AppUpdateUiState("1.0.0", 1))

        // First auto check with notification permission denied -> notifiedVersionCode stays 0
        assertTrue(coordinator.runCheck(manual = false, uiState = uiState))
        assertEquals(1, fetchCalls)
        assertEquals(1, notifyCalls)
        assertEquals(0, prefs.notifiedVersionCode)
        assertTrue(uiState.value.showUpdateSheet)

        // Within 24h window -> auto check throttled
        now += UpdatePolicyEvaluator.AUTO_CHECK_THROTTLE_MS - 1_000L
        assertFalse(coordinator.runCheck(manual = false, uiState = uiState))
        assertEquals(1, fetchCalls)

        // User dismissed v2; after 24h with notification permission granted -> no sheet, posts notification once
        prefs = prefs.copy(dismissedVersionCode = 2)
        uiState.value = uiState.value.copy(showUpdateSheet = false)
        allowNotify = true
        now += 2_000L
        assertTrue(coordinator.runCheck(manual = false, uiState = uiState))
        assertEquals(2, fetchCalls)
        assertEquals(2, notifyCalls)
        assertEquals(2, prefs.notifiedVersionCode)
        assertFalse(uiState.value.showUpdateSheet)

        // Next 24h check -> notification already posted for v2, skipped
        now += UpdatePolicyEvaluator.AUTO_CHECK_THROTTLE_MS + 1L
        assertTrue(coordinator.runCheck(manual = false, uiState = uiState))
        assertEquals(3, fetchCalls)
        assertEquals(2, notifyCalls)

        // Manual check still re-opens sheet despite dismissal
        assertTrue(coordinator.runCheck(manual = true, uiState = uiState))
        assertTrue(uiState.value.showUpdateSheet)
    }

    @Test
    fun `manifest version regression below installed reports up to date without prompting downgrade`() = runTest {
        val olderManifest = validManifest(versionName = "1.0.0", versionCode = 1, apkSha256 = "")
        val coordinator = UpdateCheckCoordinator(
            installedVersionName = "1.1.0",
            installedVersionCode = 2,
            nowMsProvider = { 5_000L },
            readPrefs = { UpdatePrefs() },
            recordSuccessfulCheck = { _, _, _ -> },
            recordNotifiedVersion = { fail("Must not notify for older version") },
            fetchManifest = { Result.success(olderManifest) },
            postNotification = { _, _, _ -> fail("Must not notify for older version"); false },
            dismissNotification = { },
        )
        val uiState = MutableStateFlow(AppUpdateUiState("1.1.0", 2))
        assertTrue(coordinator.runCheck(manual = true, uiState = uiState))
        assertEquals(AppUpdateStatus.UpToDate, uiState.value.status)
        assertFalse(uiState.value.showUpdateSheet)
    }

    @Test
    fun `system installer selector prioritizes genuine Android package installers and ignores empty lists`() {
        assertNull(AppUpdateManager.selectPreferredSystemInstallerPackage(emptyList()))
        assertEquals(
            "com.google.android.packageinstaller",
            AppUpdateManager.selectPreferredSystemInstallerPackage(
                listOf("com.vendor.files", "com.google.android.packageinstaller"),
            ),
        )
        assertEquals(
            "com.miui.packageinstaller",
            AppUpdateManager.selectPreferredSystemInstallerPackage(
                listOf("com.miui.securitycenter", "com.miui.packageinstaller"),
            ),
        )
        assertEquals(
            "com.custom.packageinstaller",
            AppUpdateManager.selectPreferredSystemInstallerPackage(
                listOf("com.custom.browser", "com.custom.packageinstaller"),
            ),
        )
        assertTrue(
            AppUpdateInstallReceiver.mapFailureStatusMessage(6, null).contains("storage", ignoreCase = true),
        )
        assertTrue(
            AppUpdateInstallReceiver.mapFailureStatusMessage(5, null).contains("signature", ignoreCase = true),
        )
    }

    // --- Helpers ---

    private fun clientWithHandler(handler: (Request) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .followRedirects(true) // Intentionally enabled to verify UpdateHttpExecutor overrides it!
            .followSslRedirects(true)
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
    }

    private fun redirectResponse(request: Request, code: Int, location: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Redirect")
            .header("Location", location)
            .body(ByteArray(0).toResponseBody(null))
            .build()
    }

    private fun okResponse(request: Request, bytes: ByteArray): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(bytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
            .build()
    }

    private fun customBody(bytes: ByteArray, declaredLength: Long): ResponseBody {
        return object : ResponseBody() {
            override fun contentType() = "application/vnd.android.package-archive".toMediaType()
            override fun contentLength() = declaredLength
            override fun source(): BufferedSource = Buffer().write(bytes)
        }
    }
}
