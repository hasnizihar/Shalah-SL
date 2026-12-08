package com.example.core.update

import com.example.domain.model.RemoteVersionManifest
import com.squareup.moshi.JsonReader
import okio.Buffer
import java.util.Locale

/**
 * Pure JVM strict parser for the remote GitHub `version.json` update manifest using Moshi [JsonReader].
 * Rejects malformed fields, invalid minimum supported versions, unapproved URLs, and oversized notes.
 */
object VersionManifestParser {

    fun parse(
        rawJson: String,
        requireChecksum: Boolean = false,
        restrictToApprovedRepoUrl: Boolean = true,
    ): Result<RemoteVersionManifest> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Empty version manifest." }
        require(trimmed.toByteArray(Charsets.UTF_8).size <= UpdatePolicyEvaluator.MAX_MANIFEST_SIZE_BYTES) {
            "Version manifest exceeds maximum allowed size."
        }

        val buffer = Buffer().writeUtf8(trimmed)
        val reader = JsonReader.of(buffer)
        reader.isLenient = false

        var latestVersionName: String? = null
        var latestVersionCode: Int? = null
        var releaseDate = ""
        val releaseNotes = mutableListOf<String>()
        var apkUrl: String? = null
        var apkSha256 = ""
        var minSupportedVersionCode: Int? = null
        var mandatory = false

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "latestVersionName" -> latestVersionName = readOptionalString(reader)
                "latestVersionCode" -> latestVersionCode = readOptionalInt(reader)
                "releaseDate" -> releaseDate = readOptionalString(reader).orEmpty()
                "releaseNotes" -> readNotesArray(reader, releaseNotes)
                "apkUrl" -> apkUrl = readOptionalString(reader)
                "apkSha256" -> apkSha256 = readOptionalString(reader).orEmpty().lowercase(Locale.ROOT)
                "minSupportedVersionCode" -> {
                    val value = readOptionalInt(reader)
                    if (value != null) {
                        require(value > 0) {
                            "Manifest minSupportedVersionCode must be a positive integer."
                        }
                        minSupportedVersionCode = value
                    }
                }
                "mandatory" -> mandatory = readOptionalBoolean(reader) ?: false
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        require(reader.peek() == JsonReader.Token.END_DOCUMENT) {
            "Unexpected trailing content in version manifest."
        }

        val validName = latestVersionName?.trim().takeIf { !it.isNullOrEmpty() }
            ?: throw IllegalArgumentException("Manifest missing latestVersionName.")
        require(UpdatePolicyEvaluator.isValidVersionName(validName)) {
            "Manifest latestVersionName is malformed."
        }
        val validCode = latestVersionCode?.takeIf { it > 0 }
            ?: throw IllegalArgumentException("Manifest has invalid latestVersionCode.")

        val resolvedMinSupported = minSupportedVersionCode ?: 1
        require(resolvedMinSupported in 1..validCode) {
            "Manifest minSupportedVersionCode cannot exceed latestVersionCode."
        }

        val trimmedDate = releaseDate.trim()
        require(UpdatePolicyEvaluator.isValidReleaseDate(trimmedDate)) {
            "Manifest releaseDate must use YYYY-MM-DD format."
        }

        val validUrl = apkUrl?.trim().takeIf { !it.isNullOrEmpty() }
            ?: throw IllegalArgumentException("Manifest missing apkUrl.")
        if (restrictToApprovedRepoUrl) {
            require(UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl(validUrl)) {
                "Manifest apkUrl must point to an approved SalahSL GitHub Release APK."
            }
        } else {
            require(UpdatePolicyEvaluator.isValidHttpsUrl(validUrl)) {
                "Manifest apkUrl must be a valid HTTPS URL."
            }
        }

        if (apkSha256.isNotEmpty()) {
            require(UpdatePolicyEvaluator.isValidSha256Hex(apkSha256)) {
                "Manifest apkSha256 must be a valid 64-character hex digest."
            }
        } else if (requireChecksum) {
            throw IllegalArgumentException("Manifest missing apkSha256 checksum.")
        }

        RemoteVersionManifest(
            latestVersionName = validName,
            latestVersionCode = validCode,
            releaseDate = trimmedDate,
            releaseNotes = releaseNotes.toList(),
            apkUrl = validUrl,
            apkSha256 = apkSha256,
            minSupportedVersionCode = resolvedMinSupported,
            mandatory = mandatory,
        )
    }

    private fun readOptionalString(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.STRING -> reader.nextString().trim()
            else -> throw IllegalArgumentException("Expected string value in manifest.")
        }
    }

    private fun readOptionalInt(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.NUMBER -> reader.nextInt()
            else -> throw IllegalArgumentException("Expected integer value in manifest.")
        }
    }

    private fun readOptionalBoolean(reader: JsonReader): Boolean? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.BOOLEAN -> reader.nextBoolean()
            else -> throw IllegalArgumentException("Expected boolean value in manifest.")
        }
    }

    private fun readNotesArray(reader: JsonReader, target: MutableList<String>) {
        when (reader.peek()) {
            JsonReader.Token.NULL -> reader.nextNull<Unit>()
            JsonReader.Token.BEGIN_ARRAY -> {
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() != JsonReader.Token.STRING) {
                        throw IllegalArgumentException("Manifest releaseNotes entries must be strings.")
                    }
                    val line = reader.nextString().trim()
                    if (line.isNotEmpty()) {
                        require(target.size < UpdatePolicyEvaluator.MAX_RELEASE_NOTES_COUNT) {
                            "Manifest releaseNotes exceeds maximum of ${UpdatePolicyEvaluator.MAX_RELEASE_NOTES_COUNT} items."
                        }
                        require(line.length <= UpdatePolicyEvaluator.MAX_RELEASE_NOTE_LENGTH) {
                            "Manifest releaseNotes item exceeds ${UpdatePolicyEvaluator.MAX_RELEASE_NOTE_LENGTH} characters."
                        }
                        target.add(line)
                    }
                }
                reader.endArray()
            }
            else -> throw IllegalArgumentException("Manifest releaseNotes must be an array of strings.")
        }
    }
}
