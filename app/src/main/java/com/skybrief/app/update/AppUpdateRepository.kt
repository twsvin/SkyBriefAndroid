package com.skybrief.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

interface UpdateChecker {
    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult
}

class AppUpdateRepository(
    private val httpClient: OkHttpClient,
    private val latestReleaseUrl: String = GITHUB_LATEST_RELEASE_URL,
) : UpdateChecker {

    override suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(latestReleaseUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SkyBriefAndroid/$currentVersionName")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Error
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext UpdateCheckResult.Error
                    }
                    evaluateReleaseJson(body, currentVersionName)
                }
            }.getOrElse {
                UpdateCheckResult.Error
            }
        }

    companion object {
        const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/twsvin/SkyBriefAndroid/releases/latest"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        internal fun parseReleaseJson(jsonBody: String): AppReleaseInfo? {
            val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(jsonBody) }.getOrNull()
                ?: return null
            val tag = dto.tagName.trim()
            if (tag.isEmpty() || AppVersionComparator.parseSegments(tag) == null) return null

            val apkAsset = dto.assets.firstOrNull { asset ->
                asset.name.trim().endsWith(".apk", ignoreCase = true) &&
                    asset.browserDownloadUrl.isNotBlank()
            }
            val downloadUrl = apkAsset?.browserDownloadUrl?.trim()
                ?: dto.htmlUrl.trim()
            if (downloadUrl.isBlank()) return null

            val notes = dto.body.trim().ifBlank { dto.name.trim() }
            return AppReleaseInfo(
                tagName = tag,
                displayVersion = AppVersionComparator.formatDisplayVersion(tag),
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                isApkDirectDownload = apkAsset != null,
            )
        }

        internal fun evaluateReleaseJson(
            jsonBody: String,
            currentVersionName: String,
        ): UpdateCheckResult {
            val release = parseReleaseJson(jsonBody) ?: return UpdateCheckResult.Error
            return if (AppVersionComparator.isNewerVersion(release.tagName, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        }
    }
}
