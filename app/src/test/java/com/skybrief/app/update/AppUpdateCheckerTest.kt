package com.skybrief.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateCheckerTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `version comparator handles numeric segments so 1_4 is smaller than 1_10`() {
        assertTrue(AppVersionComparator.isNewerVersion("1.10", "1.4"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.10", "1.4"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.10", "v1.4"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.51", "1.5"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.52", "1.51"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.53", "1.52"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.54", "1.53"))
        assertTrue(AppVersionComparator.isNewerVersion("V2.0", "1.9.9"))
        assertTrue(AppVersionComparator.isNewerVersion("v1.4.1", "1.4"))

        assertFalse(AppVersionComparator.isNewerVersion("1.4", "1.10"))
        assertFalse(AppVersionComparator.isNewerVersion("v1.3", "1.4"))
    }

    @Test
    fun `version comparator handles v prefix, equal versions, and malformed tags safely`() {
        assertEquals(0, AppVersionComparator.compare("v1.4", "1.4"))
        assertEquals(0, AppVersionComparator.compare("V1.4.0", "1.4"))
        assertFalse(AppVersionComparator.isNewerVersion("1.4", "1.4"))
        assertFalse(AppVersionComparator.isNewerVersion("v1.4", "1.4"))
        assertFalse(AppVersionComparator.isNewerVersion("1.4.0", "v1.4"))

        assertFalse(AppVersionComparator.isNewerVersion("", "1.4"))
        assertFalse(AppVersionComparator.isNewerVersion("v", "1.4"))
        assertFalse(AppVersionComparator.isNewerVersion("invalid-tag", "1.4"))
    }

    @Test
    fun `release parser prefers apk asset download url and falls back to html url`() {
        val withApkJson = """
            {
              "tag_name": "v1.10",
              "name": "SkyBrief v1.10",
              "body": "新增雷達圖與耗電優化",
              "html_url": "https://github.com/twsvin/SkyBriefAndroid/releases/tag/v1.10",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/twsvin/SkyBriefAndroid/releases/download/v1.10/checksums.txt"
                },
                {
                  "name": "SkyBrief-v1.10.apk",
                  "browser_download_url": "https://github.com/twsvin/SkyBriefAndroid/releases/download/v1.10/SkyBrief-v1.10.apk"
                }
              ]
            }
        """.trimIndent()

        val resultWithApk = AppUpdateRepository.evaluateReleaseJson(withApkJson, "1.4")
        assertTrue(resultWithApk is UpdateCheckResult.UpdateAvailable)
        val release = (resultWithApk as UpdateCheckResult.UpdateAvailable).release
        assertEquals("v1.10", release.displayVersion)
        assertEquals("新增雷達圖與耗電優化", release.releaseNotes)
        assertEquals(
            "https://github.com/twsvin/SkyBriefAndroid/releases/download/v1.10/SkyBrief-v1.10.apk",
            release.downloadUrl,
        )
        assertTrue(release.isApkDirectDownload)

        val noApkJson = """
            {
              "tag_name": "1.5",
              "name": "v1.5",
              "body": "修正小問題",
              "html_url": "https://github.com/twsvin/SkyBriefAndroid/releases/tag/1.5",
              "assets": []
            }
        """.trimIndent()

        val resultNoApk = AppUpdateRepository.evaluateReleaseJson(noApkJson, "1.4")
        assertTrue(resultNoApk is UpdateCheckResult.UpdateAvailable)
        val fallbackRelease = (resultNoApk as UpdateCheckResult.UpdateAvailable).release
        assertEquals("https://github.com/twsvin/SkyBriefAndroid/releases/tag/1.5", fallbackRelease.downloadUrl)
        assertFalse(fallbackRelease.isApkDirectDownload)
    }

    @Test
    fun `release evaluator returns UpToDate for same version and Error for malformed json`() {
        val sameVersionJson = """
            {
              "tag_name": "v1.4",
              "body": "Current release",
              "html_url": "https://github.com/twsvin/SkyBriefAndroid/releases/tag/v1.4",
              "assets": []
            }
        """.trimIndent()
        assertTrue(AppUpdateRepository.evaluateReleaseJson(sameVersionJson, "1.4") is UpdateCheckResult.UpToDate)
        assertEquals(UpdateCheckResult.Error, AppUpdateRepository.evaluateReleaseJson("{not valid json", "1.4"))
        assertEquals(UpdateCheckResult.Error, AppUpdateRepository.evaluateReleaseJson("{}", "1.4"))
    }

    @Test
    fun `manual check displays up-to-date message when current version is latest`() = runTest {
        val fakeChecker = object : UpdateChecker {
            override suspend fun checkForUpdate(currentVersionName: String) =
                UpdateCheckResult.UpToDate(currentVersionName)
        }
        val vm = AppUpdateViewModel(fakeChecker, currentVersionName = "1.4")

        vm.checkSilentlyOnStartup()
        assertNull(vm.uiState.value.pendingDialogRelease)
        assertNull(vm.uiState.value.manualStatusMessage)

        vm.checkManually()
        assertFalse(vm.uiState.value.isCheckingManually)
        assertFalse(vm.uiState.value.isManualError)
        assertEquals("已是最新版本 v1.4", vm.uiState.value.manualStatusMessage)
        assertNull(vm.uiState.value.pendingDialogRelease)
    }

    @Test
    fun `offline or API failure shows graceful Cantonese error on manual check and stays silent on startup`() = runTest {
        val failingChecker = object : UpdateChecker {
            override suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult {
                throw java.io.IOException("No network")
            }
        }
        val vm = AppUpdateViewModel(failingChecker, currentVersionName = "1.4")

        // Silent startup check must NOT disturb user or crash
        vm.checkSilentlyOnStartup()
        assertNull(vm.uiState.value.pendingDialogRelease)
        assertNull(vm.uiState.value.manualStatusMessage)

        // Manual check must show exact error message and not crash or treat as update
        vm.checkManually()
        assertFalse(vm.uiState.value.isCheckingManually)
        assertTrue(vm.uiState.value.isManualError)
        assertEquals("暫時檢查唔到更新，請遲啲再試", vm.uiState.value.manualStatusMessage)
        assertNull(vm.uiState.value.pendingDialogRelease)
    }

    @Test
    fun `startup check opens dialog for newer release and Later suppresses repeat popup for same version`() = runTest {
        val release = AppReleaseInfo(
            tagName = "v1.10",
            displayVersion = "v1.10",
            releaseNotes = "重大更新",
            downloadUrl = "https://github.com/twsvin/SkyBriefAndroid/releases/download/v1.10/app.apk",
            isApkDirectDownload = true,
        )
        val fakeChecker = object : UpdateChecker {
            override suspend fun checkForUpdate(currentVersionName: String) =
                UpdateCheckResult.UpdateAvailable(release)
        }
        val vm = AppUpdateViewModel(fakeChecker, currentVersionName = "1.4")

        vm.checkSilentlyOnStartup()
        assertNotNull(vm.uiState.value.pendingDialogRelease)
        assertEquals("v1.10", vm.uiState.value.pendingDialogRelease?.displayVersion)

        // User taps "稍後" -> dismissed for this session
        vm.dismissUpdateDialogForSession()
        assertNull(vm.uiState.value.pendingDialogRelease)
        assertEquals("1.10", vm.uiState.value.dismissedSessionTag)

        // Repeated silent startup call does not pop up again
        vm.checkSilentlyOnStartup()
        assertNull(vm.uiState.value.pendingDialogRelease)

        // Manual check still surfaces the available update if user explicitly taps "檢查更新"
        vm.checkManually()
        assertNotNull(vm.uiState.value.pendingDialogRelease)
    }
}
