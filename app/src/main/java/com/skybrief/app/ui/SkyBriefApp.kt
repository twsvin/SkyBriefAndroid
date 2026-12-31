package com.skybrief.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skybrief.app.BuildConfig
import com.skybrief.app.data.map.MapTileRepository
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.location.DeviceLocationProvider
import com.skybrief.app.ui.map.RadarMapScreen
import com.skybrief.app.ui.map.RadarMapViewModel
import com.skybrief.app.ui.weather.AnimatedWeatherBackground
import com.skybrief.app.ui.weather.WeatherScreen
import com.skybrief.app.ui.weather.WeatherViewModel
import com.skybrief.app.update.AppReleaseInfo
import com.skybrief.app.update.AppUpdateRepository
import com.skybrief.app.update.AppUpdateViewModel
import com.skybrief.app.update.AppVersionComparator
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

private enum class WeatherAppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    WEATHER("天氣", Icons.Filled.Cloud, Icons.Outlined.Cloud),
    MAP("氣象圖", Icons.Filled.Map, Icons.Outlined.Map),
}

@Composable
fun SkyBriefApp() {
    val httpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val context = LocalContext.current
    val appContext = context.applicationContext
    val weatherRepository = remember(httpClient) { WeatherRepository(httpClient) }
    val updateRepository = remember(httpClient) { AppUpdateRepository(httpClient) }
    val mapTileRepository = remember(appContext) { MapTileRepository(appContext) }
    val locationProvider = remember(appContext, httpClient) {
        DeviceLocationProvider(appContext, httpClient)
    }

    val weatherViewModel: WeatherViewModel = viewModel(
        factory = WeatherViewModel.factory(
            repository = weatherRepository,
            locationProvider = locationProvider,
            onLocalWeatherLoaded = { report ->
                DynamicWeatherIconManager.recordHongKongWeather(
                    context = appContext,
                    report = report,
                    applyIconImmediately = false,
                )
            },
        ),
    )

    val radarMapViewModel: RadarMapViewModel = viewModel(
        factory = RadarMapViewModel.factory(mapTileRepository),
    )

    val updateViewModel: AppUpdateViewModel = viewModel(
        factory = AppUpdateViewModel.factory(
            updateChecker = updateRepository,
            currentVersionName = BuildConfig.VERSION_NAME,
        ),
    )

    // Silent automatic update check once per app launch
    LaunchedEffect(Unit) {
        updateViewModel.checkSilentlyOnStartup()
    }

    val weatherState by weatherViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val activeAtmosphere = weatherState.activeAtmosphere
    var skyScrollOffsetPx by remember { mutableFloatStateOf(0f) }
    var activeTab by rememberSaveable { mutableStateOf(WeatherAppTab.WEATHER) }

    // Keep Radar Map synced with the user's latest GPS coordinates
    val gpsCity = remember(weatherState.savedCities, weatherState.selectedCity) {
        weatherState.selectedCity.takeIf { it.isCurrentGps }
            ?: weatherState.savedCities.firstOrNull { it.isCurrentGps }
            ?: locationProvider.loadLastSavedGpsCity()
    }
    LaunchedEffect(gpsCity?.latitude, gpsCity?.longitude) {
        radarMapViewModel.updateUserLocation(gpsCity?.latitude, gpsCity?.longitude)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (activeTab == WeatherAppTab.WEATHER) {
            // Full-screen Living Sky volumetric cloud engine behind Weather tab
            AnimatedWeatherBackground(
                atmosphere = activeAtmosphere,
                scrollOffsetProvider = { skyScrollOffsetPx },
            )
            WeatherScreen(
                viewModel = weatherViewModel,
                atmosphere = activeAtmosphere,
                updateState = updateState,
                onCheckUpdate = updateViewModel::checkManually,
                onScrollOffsetChanged = { offset -> skyScrollOffsetPx = offset },
            )
        } else {
            RadarMapScreen(
                viewModel = radarMapViewModel,
                atmosphere = activeAtmosphere,
            )
        }

        // Floating Translucent Glass 2-Tab Navigation Bar (天氣 / 氣象圖)
        FloatingWeatherNavBar(
            activeTab = activeTab,
            accentColor = activeAtmosphere.accent,
            onAccent = activeAtmosphere.onAccent,
            onSelectTab = { activeTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }

    val pendingRelease = updateState.pendingDialogRelease
    if (pendingRelease != null) {
        AppUpdateAvailableDialog(
            currentVersion = AppVersionComparator.formatDisplayVersion(updateState.currentVersionName),
            release = pendingRelease,
            onUpdateNow = {
                openDownloadUrl(context, pendingRelease.downloadUrl)
                updateViewModel.dismissUpdateDialogForSession()
            },
            onLater = updateViewModel::dismissUpdateDialogForSession,
        )
    }
}

@Composable
private fun FloatingWeatherNavBar(
    activeTab: WeatherAppTab,
    accentColor: Color,
    onAccent: Color,
    onSelectTab: (WeatherAppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color(0xFF0A1224).copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeatherAppTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) accentColor else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectTab(tab) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) onAccent else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) onAccent else Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUpdateAvailableDialog(
    currentVersion: String,
    release: AppReleaseInfo,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(
                text = "發現新版本 ${release.displayVersion}",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "目前版本：$currentVersion → 最新版本：${release.displayVersion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = release.releaseNotes.ifBlank { "包含最新天氣體驗優化與錯誤修復。" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onUpdateNow) {
                Text("立即更新")
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text("稍後")
            }
        },
    )
}

private fun openDownloadUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "無法開啟瀏覽器下載連結", Toast.LENGTH_SHORT).show()
    }
}
