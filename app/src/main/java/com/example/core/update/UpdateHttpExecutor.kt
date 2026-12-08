package com.example.core.update

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

class UpdateSecurityException(message: String) : IOException(message)

class ApkSizeLimitException(message: String) : IOException(message)

class InterruptedDownloadException(message: String) : IOException(message)

/**
 * Pure JVM HTTPS-only HTTP helper used by [AppUpdateManager] to enforce:
 * - No automatic HTTP/HTTPS redirects by OkHttp (`followRedirects = false`, `followSslRedirects = false`)
 * - Strict manual redirect hop validation against an allowlist and HTTPS-only checks
 * - Bounded manifest reads
 * - Bounded APK file streaming (including chunked responses) with truncation detection
 */
object UpdateHttpExecutor {

    private const val STREAM_BUFFER_BYTES = 16 * 1024
    private const val PROGRESS_STEP_BYTES = 64L * 1024L
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

    fun enforceNoAutoRedirects(client: OkHttpClient): OkHttpClient {
        return if (!client.followRedirects && !client.followSslRedirects) {
            client
        } else {
            client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }
    }

    fun executeWithValidatedRedirects(
        client: OkHttpClient,
        initialRequest: Request,
        isAllowedRedirect: (String) -> Boolean,
        maxRedirects: Int = UpdatePolicyEvaluator.MAX_REDIRECTS,
        onCallCreated: (Call) -> Unit = {},
    ): Response {
        val safeClient = enforceNoAutoRedirects(client)
        var currentRequest = initialRequest
        if (!currentRequest.url.isHttps) {
            throw UpdateSecurityException("Insecure HTTP URL blocked for your security.")
        }

        var redirectsFollowed = 0
        while (true) {
            val call = safeClient.newCall(currentRequest)
            onCallCreated(call)
            val response = call.execute()
            if (response.code !in REDIRECT_CODES) {
                return response
            }

            val location = response.header("Location")?.trim()
            response.close()

            if (location.isNullOrEmpty()) {
                throw UpdateSecurityException("Update server returned an invalid redirect response.")
            }
            if (redirectsFollowed >= maxRedirects) {
                throw UpdateSecurityException("Too many redirects while contacting the update server.")
            }

            val resolved = currentRequest.url.resolve(location)
                ?: throw UpdateSecurityException("Update server returned a malformed redirect URL.")
            if (!resolved.isHttps) {
                throw UpdateSecurityException("Insecure HTTP redirect blocked for your security.")
            }
            if (!isAllowedRedirect(resolved.toString())) {
                throw UpdateSecurityException("Redirect to unapproved download host blocked for your security.")
            }

            val nextBuilder = Request.Builder().url(resolved)
            currentRequest.header("User-Agent")?.let { nextBuilder.header("User-Agent", it) }
            currentRequest.header("Accept")?.let { nextBuilder.header("Accept", it) }
            currentRequest = nextBuilder.build()
            redirectsFollowed++
        }
    }

    fun readBoundedUtf8Body(
        body: ResponseBody,
        maxBytes: Int = UpdatePolicyEvaluator.MAX_MANIFEST_SIZE_BYTES,
    ): String {
        val declared = body.contentLength()
        if (declared > maxBytes.toLong()) {
            throw IOException("Update manifest exceeds the maximum allowed size.")
        }
        if (declared < -1L) {
            throw IOException("Update server returned an invalid manifest size.")
        }

        val buffer = ByteArray(4 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) {
                    throw IOException("Update manifest exceeds the maximum allowed size.")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    fun streamResponseToFile(
        body: ResponseBody,
        tempFile: File,
        maxApkBytes: Long = UpdatePolicyEvaluator.MAX_APK_SIZE_BYTES,
        checkActive: () -> Unit = {},
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Long {
        val contentLength = body.contentLength()
        if (!UpdatePolicyEvaluator.isValidContentLength(contentLength, maxApkBytes)) {
            if (contentLength > maxApkBytes) {
                val limitMb = (maxApkBytes / (1024L * 1024L)).coerceAtLeast(1L)
                throw ApkSizeLimitException(
                    "Update APK exceeds the ${limitMb} MB safety limit. Download blocked.",
                )
            }
            throw IOException("Update server returned an unexpected file size.")
        }

        onProgress(0L, contentLength)
        var downloaded = 0L
        var lastReported = 0L
        val buffer = ByteArray(STREAM_BUFFER_BYTES)

        try {
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    while (true) {
                        checkActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (read == 0) continue

                        val nextTotal = downloaded + read.toLong()
                        if (nextTotal > maxApkBytes) {
                            val limitMb = (maxApkBytes / (1024L * 1024L)).coerceAtLeast(1L)
                            throw ApkSizeLimitException(
                                "Update download exceeded the ${limitMb} MB safety limit and was aborted.",
                            )
                        }
                        if (contentLength > 0L && nextTotal > contentLength) {
                            throw InterruptedDownloadException(
                                "Update download size did not match server header and was discarded.",
                            )
                        }

                        output.write(buffer, 0, read)
                        downloaded = nextTotal
                        if (downloaded - lastReported >= PROGRESS_STEP_BYTES) {
                            lastReported = downloaded
                            onProgress(downloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                throw InterruptedDownloadException("Downloaded update file was empty.")
            }
            if (contentLength > 0L && downloaded != contentLength) {
                throw InterruptedDownloadException(
                    "Download was interrupted before completing. Please try again.",
                )
            }

            onProgress(downloaded, contentLength)
            return downloaded
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }
}
