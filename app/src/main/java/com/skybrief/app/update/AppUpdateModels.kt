package com.skybrief.app.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@Serializable
data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AppReleaseInfo(
    val tagName: String,
    val displayVersion: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val isApkDirectDownload: Boolean,
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data object Error : UpdateCheckResult
}

object AppVersionComparator {
    /**
     * Normalizes a version string by stripping any leading 'v'/'V' and whitespace.
     */
    fun normalize(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").trim()
    }

    /**
     * Parses numeric dot-separated version segments (e.g. "v1.10.2-beta" -> [1, 10, 2]).
     * Returns null if the string does not start with valid numeric segments.
     */
    fun parseSegments(raw: String): List<Int>? {
        val cleaned = normalize(raw)
        if (cleaned.isEmpty()) return null
        val core = cleaned.substringBefore('-').substringBefore('+').trim()
        if (core.isEmpty()) return null
        val parts = core.split('.')
        val numbers = parts.map { part ->
            part.toIntOrNull() ?: return null
        }
        return if (numbers.isEmpty()) null else numbers
    }

    /**
     * Compares two version strings numerically segment-by-segment.
     * Returns positive if [a] > [b], negative if [a] < [b], 0 if equal, or null if either is unparseable.
     */
    fun compare(a: String, b: String): Int? {
        val segA = parseSegments(a) ?: return null
        val segB = parseSegments(b) ?: return null
        val maxLen = maxOf(segA.size, segB.size)
        for (i in 0 until maxLen) {
            val va = segA.getOrElse(i) { 0 }
            val vb = segB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    /**
     * Returns true strictly when [remoteTag] is numerically greater than [currentVersion].
     * Safely returns false for equal, older, or malformed version strings.
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val cmp = compare(remoteTag, currentVersion) ?: return false
        return cmp > 0
    }

    fun formatDisplayVersion(raw: String): String {
        val normalized = normalize(raw)
        return if (normalized.isNotEmpty()) "v$normalized" else raw.trim()
    }
}
