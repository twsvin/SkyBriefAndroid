package com.skybrief.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.data.repository.NewsRepository
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.ui.news.NewsScreen
import com.skybrief.app.ui.news.NewsViewModel
import com.skybrief.app.ui.weather.AnimatedWeatherBackground
import com.skybrief.app.ui.weather.WeatherScreen
import com.skybrief.app.ui.weather.WeatherViewModel
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    WEATHER("天氣", Icons.Filled.Cloud, Icons.Outlined.Cloud),
    NEWS("新聞", Icons.Filled.Newspaper, Icons.Outlined.Newspaper),
}

@Composable
fun SkyBriefApp() {
    val httpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val weatherRepository = remember(httpClient) { WeatherRepository(httpClient) }
    val newsRepository = remember(httpClient) { NewsRepository(httpClient) }
    val locationProvider = remember(appContext, httpClient) {
        com.skybrief.app.location.DeviceLocationProvider(appContext, httpClient)
    }

    val weatherViewModel: WeatherViewModel = viewModel(
        factory = WeatherViewModel.factory(
            repository = weatherRepository,
            locationProvider = locationProvider,
            onLocalWeatherLoaded = { report ->
                com.skybrief.app.launcher.DynamicWeatherIconManager.recordHongKongWeather(
                    context = appContext,
                    report = report,
                    applyIconImmediately = false,
                )
            },
        ),
    )
    val newsViewModel: NewsViewModel = viewModel(
        factory = NewsViewModel.factory(newsRepository),
    )

    val weatherState by weatherViewModel.uiState.collectAsStateWithLifecycle()
    val activeThemeType = weatherState.report?.current?.condition?.themeType ?: WeatherThemeType.CLEAR_DAY

    var activeTab by rememberSaveable { mutableStateOf(AppTab.WEATHER) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Living Edge-to-Edge Atmospheric Sky Background behind the whole app
        AnimatedWeatherBackground(themeType = activeThemeType)

        when (activeTab) {
            AppTab.WEATHER -> WeatherScreen(viewModel = weatherViewModel)
            AppTab.NEWS -> NewsScreen(viewModel = newsViewModel)
        }

        // Floating Translucent Glass Pill Navigation Bar
        FloatingGlassNavBar(
            activeTab = activeTab,
            onSelectTab = { activeTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }
}

@Composable
private fun FloatingGlassNavBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color(0xFF0F172A).copy(alpha = 0.48f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) Color.White else Color.Transparent,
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
                            tint = if (selected) Color(0xFF0F172A) else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color(0xFF0F172A) else Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}
