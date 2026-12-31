package com.skybrief.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.location.DeviceLocationProvider
import com.skybrief.app.ui.weather.AnimatedWeatherBackground
import com.skybrief.app.ui.weather.WeatherScreen
import com.skybrief.app.ui.weather.WeatherViewModel
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

@Composable
fun SkyBriefApp() {
    val httpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val appContext = LocalContext.current.applicationContext
    val weatherRepository = remember(httpClient) { WeatherRepository(httpClient) }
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

    val weatherState by weatherViewModel.uiState.collectAsStateWithLifecycle()
    val activeAtmosphere = weatherState.activeAtmosphere
    var skyScrollOffsetPx by remember { mutableFloatStateOf(0f) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen Living Sky volumetric cloud engine behind the entire pure weather app
        AnimatedWeatherBackground(
            atmosphere = activeAtmosphere,
            scrollOffsetProvider = { skyScrollOffsetPx },
        )

        WeatherScreen(
            viewModel = weatherViewModel,
            atmosphere = activeAtmosphere,
            onScrollOffsetChanged = { offset -> skyScrollOffsetPx = offset },
        )
    }
}
