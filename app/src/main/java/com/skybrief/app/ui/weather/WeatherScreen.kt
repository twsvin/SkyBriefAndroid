package com.skybrief.app.ui.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.skybrief.app.data.model.AirQuality
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.CurrentWeather
import com.skybrief.app.data.model.DailyForecast
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.WeatherMetricsHelper
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.widget.HkWeatherWidgetProvider
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDesktopSheet by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.locateAndLoadGpsWeather(userInitiated = false)
        }
    }

    // Auto-locate on app start (or prompt system GPS permission once)
    LaunchedEffect(Unit) {
        if (viewModel.hasLocationPermission()) {
            viewModel.locateAndLoadGpsWeather(userInitiated = false)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(state.locationStatusMessage) {
        val msg = state.locationStatusMessage
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearLocationStatusMessage()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Minimal Floating Transparent Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = if (state.selectedCity.isCurrentGps) Icons.Default.MyLocation else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = state.selectedCity.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.28f),
                                offset = Offset(0f, 3f),
                                blurRadius = 10f,
                            ),
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.selectedCity.displaySubtitle.isNotBlank()) {
                        Text(
                            text = if (state.isLocating) "正在精準 GPS 定位..." else state.selectedCity.displaySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(
                    onClick = {
                        if (viewModel.hasLocationPermission()) {
                            viewModel.locateAndLoadGpsWeather(userInitiated = true)
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                    },
                ) {
                    if (state.isLocating) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "GPS 定位目前地區",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                GlassIconButton(onClick = { showDesktopSheet = true }) {
                    Icon(
                        imageVector = Icons.Default.Widgets,
                        contentDescription = "桌面圖示與小工具",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                GlassIconButton(onClick = viewModel::openSearchDialog) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "搜尋城市",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                GlassIconButton(onClick = viewModel::refresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新整理",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Translucent City Pills Floating Directly Over the Sky
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.savedCities, key = { "${it.isCurrentGps}_${it.name}_${it.latitude}_${it.longitude}" }) { city ->
                val selected = city == state.selectedCity
                Surface(
                    onClick = { viewModel.selectCity(city) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.13f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) Color.White.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.20f),
                    ),
                ) {
                    Text(
                        text = if (city.isCurrentGps) "📍 ${city.name}" else city.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.report == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "正在取得 ${state.selectedCity.name} 完整氣象數據...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                }

                state.errorMessage != null && state.report == null -> {
                    WeatherErrorView(
                        message = state.errorMessage ?: "無法載入天氣資料",
                        onRetry = viewModel::refresh,
                    )
                }

                state.report != null -> {
                    ImmersiveWeatherContent(
                        report = state.report!!,
                        inlineError = state.errorMessage,
                        onRetry = viewModel::refresh,
                    )
                }
            }
        }
    }

    if (showDesktopSheet) {
        DesktopDisplaySheet(
            onDismiss = { showDesktopSheet = false },
        )
    }

    if (state.isSearchDialogOpen) {
        CitySearchDialog(
            query = state.searchQuery,
            isSearching = state.isSearchingCities,
            results = state.searchResults,
            errorMessage = state.searchError,
            onQueryChange = viewModel::onSearchQueryChange,
            onSelectCity = viewModel::pickSearchedCity,
            onDismiss = viewModel::closeSearchDialog,
        )
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun ImmersiveWeatherContent(
    report: WeatherReport,
    inlineError: String?,
    onRetry: () -> Unit,
) {
    val weekMin = report.daily.minOfOrNull { it.minTempC } ?: report.current.todayMinC
    val weekMax = report.daily.maxOfOrNull { it.maxTempC } ?: report.current.todayMaxC

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (inlineError != null) {
            item {
                GlassPanel(cornerRadius = 18.dp, contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = inlineError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFECACA),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) {
                            Text("重試", color = Color.White)
                        }
                    }
                }
            }
        }

        // 1. Open-Sky Hero Temperature Stage (No enclosing box!)
        item {
            OpenSkyHeroStage(
                current = report.current,
                airQuality = report.airQuality,
            )
        }

        // 2. 24-Hour Trend Curve & Strip
        if (report.hourly.isNotEmpty()) {
            item {
                HourlyGlassSection(hourly = report.hourly)
            }
        }

        // 3. Sunrise & Sunset Solar Arc
        item {
            SunriseSunsetGlassSection(current = report.current)
        }

        // 4. 7-Day Forecast
        if (report.daily.isNotEmpty()) {
            item {
                DailyGlassSection(
                    daily = report.daily,
                    weekMin = weekMin,
                    weekMax = weekMax,
                )
            }
        }

        // 5. Barometer (Pressure) & Wind Direction Compass
        item {
            BarometerAndWindGlassSection(current = report.current)
        }

        // 6. Air Quality (AQI / PM2.5 / PM10)
        if (report.airQuality != null) {
            item {
                AirQualityGlassSection(airQuality = report.airQuality)
            }
        }

        // 7. Comprehensive Atmospheric Metrics (UV, Humidity/Dew Point, Visibility, Cloud Cover, Precipitation)
        item {
            AtmosphereDetailsGlassSection(current = report.current)
        }

        item {
            Text(
                text = "晴報 SkyBrief v${com.skybrief.app.BuildConfig.VERSION_NAME} · 資料來源：Open-Meteo\n更新時間：${report.updatedAtLabel}（${report.timezone}）",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun OpenSkyHeroStage(
    current: CurrentWeather,
    airQuality: AirQuality?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = current.condition.emoji,
            fontSize = 42.sp,
        )
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "${current.temperatureC.roundToInt()}",
                style = TextStyle(
                    fontSize = 86.sp,
                    fontWeight = FontWeight.ExtraLight,
                    color = Color.White,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.24f),
                        offset = Offset(0f, 6f),
                        blurRadius = 20f,
                    ),
                ),
            )
            Text(
                text = "°",
                style = TextStyle(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White,
                ),
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        Text(
            text = "${current.condition.label} · 體感 ${current.apparentTemperatureC.roundToInt()}°",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.95f),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "最高 ${current.todayMaxC.roundToInt()}°  ·  最低 ${current.todayMinC.roundToInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.82f),
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Airy Quick Summary Capsule floating in open air
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "💧 ${current.relativeHumidity}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
                Text(text = "|", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                Text(
                    text = "🧭 ${current.pressureMslHpa.roundToInt()} hPa",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
                if (airQuality != null) {
                    Text(text = "|", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                    Text(
                        text = "🌿 AQI ${airQuality.usAqi} ${airQuality.levelLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyGlassSection(hourly: List<HourlyForecast>) {
    GlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "⏱️ 未來 24 小時趨勢",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
            )
            Text(
                text = "逐小時氣溫與降雨",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.70f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        HourlyTemperatureCurve(
            temperatures = hourly.map { it.temperatureC },
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(hourly, key = { it.timeIso }) { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.width(48.dp),
                ) {
                    Text(
                        text = item.hourLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    Text(text = item.condition.emoji, fontSize = 20.sp)
                    Text(
                        text = "${item.temperatureC.roundToInt()}°",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = if (item.precipitationProbability > 0) "${item.precipitationProbability}%" else " ",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFBAE6FD),
                    )
                }
            }
        }
    }
}

@Composable
private fun SunriseSunsetGlassSection(current: CurrentWeather) {
    GlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🌅 日出日落軌跡",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
            )
            Text(
                text = "日照 ${current.daylightDurationLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        SunArcCanvas(progress = current.sunProgress)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "日出",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                )
                Text(
                    text = current.sunriseTimeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Text(
                text = current.solarStatusLabel,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "日落",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                )
                Text(
                    text = current.sunsetTimeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun DailyGlassSection(
    daily: List<DailyForecast>,
    weekMin: Double,
    weekMax: Double,
) {
    val span = (weekMax - weekMin).coerceAtLeast(1.0)

    GlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "📅 未來 7 天預報",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
            )
            Text(
                text = "最低 / 最高溫",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.70f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        daily.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.dayLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.width(44.dp),
                )
                Text(
                    text = item.condition.emoji,
                    fontSize = 20.sp,
                    modifier = Modifier.width(32.dp),
                )
                Text(
                    text = if (item.precipitationProbabilityMax >= 15) {
                        "💧${item.precipitationProbabilityMax}%"
                    } else {
                        ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFBAE6FD),
                    modifier = Modifier.width(48.dp),
                )
                Text(
                    text = "${item.minTempC.roundToInt()}°",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.74f),
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                TemperatureRangeBar(
                    startFraction = ((item.minTempC - weekMin) / span).toFloat().coerceIn(0f, 1f),
                    endFraction = ((item.maxTempC - weekMin) / span).toFloat().coerceIn(0f, 1f),
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${item.maxTempC.roundToInt()}°",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp),
                )
            }
            if (index < daily.lastIndex) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            }
        }
    }
}

@Composable
private fun BarometerAndWindGlassSection(current: CurrentWeather) {
    GlassPanel {
        // Barometer Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "🧭 氣壓（海平面 / 地表）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.90f),
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${current.pressureMslHpa.roundToInt()}",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "hPa",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Text(
                    text = WeatherMetricsHelper.pressureStatusLabel(current.pressureMslHpa),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = "地表氣壓 ${current.surfacePressureHpa.roundToInt()} hPa",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            BarometerGaugeCanvas(pressureHpa = current.pressureMslHpa)
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 14.dp),
            color = Color.White.copy(alpha = 0.16f),
        )

        // Wind & Compass Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "💨 風速、陣風與風向",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.90f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${current.windSpeedKmh.roundToInt()}",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "km/h",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = current.windDirectionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = "陣風 ${current.windGustsKmh.roundToInt()} km/h",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = "風向角 ${current.windDirectionDeg}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
            WindCompassCanvas(degrees = current.windDirectionDeg)
        }
    }
}

@Composable
private fun AirQualityGlassSection(airQuality: AirQuality) {
    GlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🌿 空氣質素（US AQI）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.22f),
            ) {
                Text(
                    text = "${airQuality.usAqi} · ${airQuality.levelLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        GradientScaleBar(
            fraction = (airQuality.usAqi / 200f).coerceIn(0f, 1f),
            colors = listOf(
                Color(0xFF34D399),
                Color(0xFFFACC15),
                Color(0xFFFB923C),
                Color(0xFFF87171),
                Color(0xFFA855F7),
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "PM2.5：${String.format(Locale.US, "%.1f", airQuality.pm25)} µg/m³",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
            )
            Text(
                text = "PM10：${String.format(Locale.US, "%.1f", airQuality.pm10)} µg/m³",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
private fun AtmosphereDetailsGlassSection(current: CurrentWeather) {
    GlassPanel {
        Text(
            text = "📊 詳細大氣數據",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.90f),
        )
        Spacer(modifier = Modifier.height(12.dp))

        // UV Scale
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "☀️ 紫外線指數（即時 / 今日最高）",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.80f),
            )
            Text(
                text = "${String.format(Locale.US, "%.1f", current.uvIndexNow)} / ${String.format(Locale.US, "%.1f", current.uvIndexMaxToday)}（${WeatherMetricsHelper.uvLevelLabel(current.uvIndexMaxToday)}）",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        GradientScaleBar(
            fraction = (current.uvIndexMaxToday / 11.0).toFloat().coerceIn(0f, 1f),
            colors = listOf(
                Color(0xFF4ADE80),
                Color(0xFFFACC15),
                Color(0xFFFB923C),
                Color(0xFFEF4444),
                Color(0xFFA855F7),
            ),
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = Color.White.copy(alpha = 0.16f),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AtmosphereStatItem(
                label = "💧 濕度 / 露點",
                value = "${current.relativeHumidity}% · 露點 ${current.dewPointC.roundToInt()}°",
                modifier = Modifier.weight(1f),
            )
            AtmosphereStatItem(
                label = "👁️ 能見度",
                value = "${String.format(Locale.US, "%.1f", current.visibilityKm)} km",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AtmosphereStatItem(
                label = "☁️ 雲量覆蓋",
                value = "${current.cloudCoverPercent}%",
                modifier = Modifier.weight(1f),
            )
            AtmosphereStatItem(
                label = "☔ 目前 / 今日累計雨量",
                value = "${String.format(Locale.US, "%.1f", current.precipitationMm)} / ${String.format(Locale.US, "%.1f", current.todayPrecipitationSumMm)} mm",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AtmosphereStatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
private fun TemperatureRangeBar(
    startFraction: Float,
    endFraction: Float,
    modifier: Modifier = Modifier,
) {
    val safeStart = startFraction.coerceIn(0f, 0.88f)
    val safeWidth = (endFraction - safeStart).coerceIn(0.14f, 1f - safeStart)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f)),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (safeStart > 0f) {
                Spacer(modifier = Modifier.weight(safeStart))
            }
            Box(
                modifier = Modifier
                    .weight(safeWidth)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF7DD3FC), Color(0xFFFDBA74)),
                        ),
                    ),
            )
            val remaining = (1f - safeStart - safeWidth).coerceAtLeast(0f)
            if (remaining > 0.001f) {
                Spacer(modifier = Modifier.weight(remaining))
            }
        }
    }
}

@Composable
private fun WeatherErrorView(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "☁️", fontSize = 44.sp)
                Text(
                    text = "無法載入天氣資訊",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0F172A),
                    ),
                ) {
                    Text("重新嘗試", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun CitySearchDialog(
    query: String,
    isSearching: Boolean,
    results: List<CityLocation>,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onSelectCity: (CityLocation) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("搜尋全球城市") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("輸入城市名稱（例：Osaka、高雄、Paris）") },
                    singleLine = true,
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "清除")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isSearching) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (results.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    ) {
                        items(results, key = { "${it.name}_${it.latitude}_${it.longitude}" }) { city ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCity(city) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                            ) {
                                Text(
                                    text = city.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (city.displaySubtitle.isNotBlank()) {
                                    Text(
                                        text = city.displaySubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                            )
                        }
                    }
                } else if (!isSearching && query.trim().length < 2) {
                    Text(
                        text = "輸入至少 2 個字元即可開始搜尋",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DesktopDisplaySheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val snapshot = remember { DynamicWeatherIconManager.getLastSnapshot(context) }
    var dynamicEnabled by remember {
        mutableStateOf(DynamicWeatherIconManager.isDynamicIconEnabled(context))
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "桌面天氣顯示設定",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Option 1: One-tap Pin Live HK Weather Widget (never disappears on launcher!)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "🌟 香港即時天氣桌面小工具（推薦）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "直接喺主畫面顯示香港實時氣溫、天氣圖示、濕度與氣壓，每 30 分鐘自動更新，絕不會因切換圖示而從桌面消失。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val mgr = AppWidgetManager.getInstance(context)
                            val provider = ComponentName(context, HkWeatherWidgetProvider::class.java)
                            if (mgr.isRequestPinAppWidgetSupported) {
                                mgr.requestPinAppWidget(provider, null, null)
                                onDismiss()
                            } else {
                                Toast.makeText(
                                    context,
                                    "請長按手機桌面空白處 → 新增小工具 → 揀「晴報 SkyBrief」",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("一鍵加入香港天氣小工具到桌面")
                    }
                }
            }

            // Option 2: Dynamic Launcher App Icon toggle
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "動態 App 桌面圖示",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (snapshot != null) {
                                    "目前香港天氣：${DynamicWeatherIconManager.themeDisplayLabel(snapshot.themeType)}（${snapshot.temperatureC}°）"
                                } else {
                                    "根據香港實時天氣自動切換 7 款圖示"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = dynamicEnabled,
                            onCheckedChange = { checked ->
                                dynamicEnabled = checked
                                DynamicWeatherIconManager.setDynamicIconEnabled(context, checked)
                                Toast.makeText(
                                    context,
                                    if (checked) "已啟用：離開 App 後自動同步香港天氣圖示" else "已關閉：離開 App 後恢復預設圖示",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                    Text(
                        text = "提示：部分品牌手機切換動態 App 圖示後，新圖示會移至「應用程式抽屜（App Drawer）」並需 1–3 秒刷新。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

