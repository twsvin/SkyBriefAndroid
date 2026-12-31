package com.skybrief.app.ui.weather

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skybrief.app.BuildConfig
import com.skybrief.app.data.model.AirQuality
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.CurrentWeather
import com.skybrief.app.data.model.DailyForecast
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.WeatherMetricsHelper
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.update.AppUpdateUiState
import com.skybrief.app.update.AppVersionComparator
import com.skybrief.app.widget.HkWeatherWidgetProvider
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    atmosphere: SkyAtmosphere,
    updateState: AppUpdateUiState = AppUpdateUiState(currentVersionName = BuildConfig.VERSION_NAME),
    onCheckUpdate: () -> Unit = {},
    onScrollOffsetChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDesktopSheet by remember { mutableStateOf(false) }
    var cityPendingDelete by remember { mutableStateOf<CityLocation?>(null) }

    val reduceMotion = rememberReduceMotionEnabled()
    val colorAnimDuration = if (reduceMotion) 0 else 650
    val accentColor by animateColorAsState(atmosphere.accent, tween(colorAnimDuration), label = "accent")
    val accentSoft by animateColorAsState(atmosphere.accentSoft, tween(colorAnimDuration), label = "accentSoft")
    val onAccent by animateColorAsState(atmosphere.onAccent, tween(colorAnimDuration), label = "onAccent")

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
        // Floating Transparent Top Header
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
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = state.selectedCity.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.34f),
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
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(
                    accentColor = accentColor,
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
                            color = accentColor,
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
                GlassIconButton(accentColor = accentColor, onClick = { showDesktopSheet = true }) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "設定與關於",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                GlassIconButton(accentColor = accentColor, onClick = viewModel::openSearchDialog) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "搜尋城市",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                GlassIconButton(accentColor = accentColor, onClick = viewModel::refresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新整理",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Translucent City Pills with Dynamic Sky Accent (Long-press non-GPS city to delete)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.savedCities, key = { "${it.isCurrentGps}_${it.name}_${it.latitude}_${it.longitude}" }) { city ->
                val selected = city == state.selectedCity
                val pillShape = RoundedCornerShape(50)
                Surface(
                    shape = pillShape,
                    color = if (selected) accentSoft else Color(0xFF0A1224).copy(alpha = 0.24f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier
                        .clip(pillShape)
                        .combinedClickable(
                            onClick = { viewModel.selectCity(city) },
                            onLongClick = {
                                if (city.isCurrentGps) {
                                    Toast.makeText(context, "目前 GPS 位置無法刪除", Toast.LENGTH_SHORT).show()
                                } else {
                                    cityPendingDelete = city
                                }
                            },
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
                            CircularProgressIndicator(color = accentColor)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "正在取得 ${state.selectedCity.name} 完整氣象數據...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                        }
                    }
                }

                state.errorMessage != null && state.report == null -> {
                    WeatherErrorView(
                        message = state.errorMessage ?: "無法載入天氣資料",
                        accentColor = accentColor,
                        onAccent = onAccent,
                        onRetry = viewModel::refresh,
                    )
                }

                state.report != null -> {
                    ImmersiveWeatherContent(
                        report = state.report!!,
                        scrubbedHourIndex = state.scrubbedHourIndex,
                        scrubbedHour = state.scrubbedHour,
                        accentColor = accentColor,
                        accentSoft = accentSoft,
                        onAccent = onAccent,
                        reduceMotion = reduceMotion,
                        inlineError = state.errorMessage,
                        onScrubToHour = viewModel::scrubToHour,
                        onResetScrub = viewModel::resetScrubToNow,
                        onScrollOffsetChanged = onScrollOffsetChanged,
                        onRetry = viewModel::refresh,
                    )
                }
            }
        }
    }

    if (showDesktopSheet) {
        DesktopDisplaySheet(
            updateState = updateState,
            onCheckUpdate = onCheckUpdate,
            onDismiss = { showDesktopSheet = false },
        )
    }

    val toDelete = cityPendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { cityPendingDelete = null },
            title = { Text("刪除城市", fontWeight = FontWeight.Bold) },
            text = { Text("確定要從城市清單移除「${toDelete.name}」嗎？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val deleted = viewModel.deleteCity(toDelete)
                        if (!deleted) {
                            Toast.makeText(context, "至少需要保留一個城市", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "已刪除「${toDelete.name}」", Toast.LENGTH_SHORT).show()
                        }
                        cityPendingDelete = null
                    },
                ) {
                    Text("刪除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { cityPendingDelete = null }) {
                    Text("取消")
                }
            },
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
    accentColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF0A1224).copy(alpha = 0.28f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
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
    scrubbedHourIndex: Int?,
    scrubbedHour: HourlyForecast?,
    accentColor: Color,
    accentSoft: Color,
    onAccent: Color,
    reduceMotion: Boolean,
    inlineError: String?,
    onScrubToHour: (Int) -> Unit,
    onResetScrub: () -> Unit,
    onScrollOffsetChanged: (Float) -> Unit,
    onRetry: () -> Unit,
) {
    val weekMin = report.daily.minOfOrNull { it.minTempC } ?: report.current.todayMinC
    val weekMax = report.daily.maxOfOrNull { it.maxTempC } ?: report.current.todayMaxC
    val dailyBrief = remember(report) { DailyBriefGenerator.generate(report) }

    val listState = rememberLazyListState()
    val scrollOffset by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex * 260f + listState.firstVisibleItemScrollOffset.toFloat()
        }
    }
    LaunchedEffect(scrollOffset) {
        onScrollOffsetChanged(scrollOffset)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (inlineError != null) {
            item {
                GlassPanel(cornerRadius = 24.dp, contentPadding = 14.dp, accentColor = accentColor) {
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
                            Text("重試", color = accentColor, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 1. 「今日一句」Local Cantonese Smart Briefing Card at top of home screen
        item {
            DailyBriefCard(
                brief = dailyBrief,
                accentColor = accentColor,
                accentSoft = accentSoft,
            )
        }

        // 2. Living Sky Open-Air Hero Temperature Stage (supports Time Scrubber live preview!)
        item {
            OpenSkyHeroStage(
                cityName = report.city.name,
                current = report.current,
                airQuality = report.airQuality,
                scrubbedHour = scrubbedHour,
                accentColor = accentColor,
                accentSoft = accentSoft,
                onAccent = onAccent,
                reduceMotion = reduceMotion,
                onResetScrub = onResetScrub,
            )
        }

        // 3. Interactive 24-Hour Time Scrubber
        if (report.hourly.isNotEmpty()) {
            item {
                HourlyTimeScrubberSection(
                    hourly = report.hourly,
                    sunriseLabel = report.current.sunriseTimeLabel,
                    sunsetLabel = report.current.sunsetTimeLabel,
                    scrubbedHourIndex = scrubbedHourIndex,
                    accentColor = accentColor,
                    accentSoft = accentSoft,
                    onAccent = onAccent,
                    onScrubToHour = onScrubToHour,
                    onResetScrub = onResetScrub,
                )
            }
        }

        // 4. 7-Day Forecast with Sky Ribbon & Aligned Range Bar
        if (report.daily.isNotEmpty()) {
            item {
                DailySkyRibbonSection(
                    daily = report.daily,
                    currentTempC = report.current.temperatureC,
                    weekMin = weekMin,
                    weekMax = weekMax,
                    accentColor = accentColor,
                )
            }
        }

        // 5. Sunrise & Sunset Solar Arc
        item {
            SunriseSunsetGlassSection(
                current = report.current,
                accentColor = accentColor,
            )
        }

        // 6. Barometer (Pressure) & Wind Direction Compass
        item {
            BarometerAndWindGlassSection(
                current = report.current,
                accentColor = accentColor,
            )
        }

        // 7. Air Quality (AQI / PM2.5 / PM10)
        if (report.airQuality != null) {
            item {
                AirQualityGlassSection(
                    airQuality = report.airQuality,
                    accentColor = accentColor,
                )
            }
        }

        // 8. Comprehensive Atmospheric Metrics
        item {
            AtmosphereDetailsGlassSection(
                current = report.current,
                accentColor = accentColor,
            )
        }

        item {
            Text(
                text = "Weather v${BuildConfig.VERSION_NAME} · 資料來源：Open-Meteo\n更新時間：${report.updatedAtLabel}（${report.timezone}）",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DailyBriefCard(
    brief: DailyBrief,
    accentColor: Color,
    accentSoft: Color,
) {
    GlassPanel(
        cornerRadius = 24.dp,
        contentPadding = 16.dp,
        accentColor = accentColor,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "今日一句",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = accentSoft,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = brief.badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = brief.sentence,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.96f),
        )
    }
}

@Composable
private fun OpenSkyHeroStage(
    cityName: String,
    current: CurrentWeather,
    airQuality: AirQuality?,
    scrubbedHour: HourlyForecast?,
    accentColor: Color,
    accentSoft: Color,
    onAccent: Color,
    reduceMotion: Boolean,
    onResetScrub: () -> Unit,
) {
    val isPreview = scrubbedHour != null
    val targetTemp = (scrubbedHour?.temperatureC ?: current.temperatureC).toFloat()
    val animatedTemp by animateFloatAsState(
        targetValue = targetTemp,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else 480,
            easing = FastOutSlowInEasing,
        ),
        label = "heroTempCountUp",
    )
    val displayEmoji = scrubbedHour?.condition?.emoji ?: current.condition.emoji
    val displayCondition = scrubbedHour?.condition?.label ?: current.condition.label

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Preview indicator pill + one-tap "而家" return button when scrubbing
        AnimatedVisibility(
            visible = isPreview,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (scrubbedHour != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF0A1224).copy(alpha = 0.44f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.72f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "預覽 ${scrubbedHour.hourLabel} · $cityName",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                    Surface(
                        onClick = onResetScrub,
                        shape = RoundedCornerShape(50),
                        color = accentColor,
                    ) {
                        Text(
                            text = "而家",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = onAccent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = displayEmoji,
            fontSize = 44.sp,
        )
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "${animatedTemp.roundToInt()}",
                style = TextStyle(
                    fontSize = 94.sp,
                    fontWeight = FontWeight.ExtraLight,
                    color = Color.White,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.34f),
                        offset = Offset(0f, 6f),
                        blurRadius = 22f,
                    ),
                ),
            )
            Text(
                text = "°",
                style = TextStyle(
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light,
                    color = accentColor,
                ),
                modifier = Modifier.padding(top = 14.dp),
            )
        }

        Text(
            text = if (scrubbedHour != null) {
                "$displayCondition · 降雨機率 ${scrubbedHour.precipitationProbability}%"
            } else {
                "$displayCondition · 體感 ${current.apparentTemperatureC.roundToInt()}°"
            },
            style = MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.30f),
                    offset = Offset(0f, 2f),
                    blurRadius = 8f,
                ),
            ),
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (scrubbedHour != null && scrubbedHour.uvIndex > 0.1) {
                "預報時段 UV ${String.format(Locale.US, "%.1f", scrubbedHour.uvIndex)}  ·  今日 ${current.todayMinC.roundToInt()}°–${current.todayMaxC.roundToInt()}°"
            } else {
                "最高 ${current.todayMaxC.roundToInt()}°  ·  最低 ${current.todayMinC.roundToInt()}°"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f),
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Frosted Quick Summary Capsule floating in open sky
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF0A1224).copy(alpha = 0.30f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f)),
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
private fun HourlyTimeScrubberSection(
    hourly: List<HourlyForecast>,
    sunriseLabel: String,
    sunsetLabel: String,
    scrubbedHourIndex: Int?,
    accentColor: Color,
    accentSoft: Color,
    onAccent: Color,
    onScrubToHour: (Int) -> Unit,
    onResetScrub: () -> Unit,
) {
    val activeIndex = (scrubbedHourIndex ?: 0).coerceIn(0, hourly.lastIndex)
    val isScrubbing = scrubbedHourIndex != null && scrubbedHourIndex > 0
    val sunriseIdx = remember(hourly, sunriseLabel) {
        TimeScrubberHelper.findEventHourIndex(hourly, sunriseLabel)
    }
    val sunsetIdx = remember(hourly, sunsetLabel) {
        TimeScrubberHelper.findEventHourIndex(hourly, sunsetLabel)
    }
    val hasRainPeriod = remember(hourly) { hourly.any { TimeScrubberHelper.isRainyHour(it) } }
    val rowState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        rowState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
    }

    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "⏱️ 24 小時時間滑桿",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = if (isScrubbing) {
                        val h = hourly[activeIndex]
                        "正在預覽 ${h.hourLabel}（${h.condition.label} ${h.temperatureC.roundToInt()}°）"
                    } else {
                        "拖動時間軸預覽各時段溫度與天色"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                )
            }
            if (isScrubbing) {
                Surface(
                    onClick = onResetScrub,
                    shape = RoundedCornerShape(50),
                    color = accentColor,
                ) {
                    Text(
                        text = "返回而家",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Interactive draggable 24h timeline canvas with rain periods & sunrise/sunset markers
        HourlyTimeScrubberCanvas(
            hourly = hourly,
            selectedIndex = activeIndex,
            sunriseIndex = sunriseIdx,
            sunsetIndex = sunsetIdx,
            accentColor = accentColor,
            onSelectIndex = onScrubToHour,
        )

        // Legend for Sunrise / Sunset / Rain markers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sunriseLabel != "--:--") {
                Text(
                    text = "🌅 日出 $sunriseLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFDE68A),
                )
            }
            if (sunsetLabel != "--:--") {
                Text(
                    text = "🌇 日落 $sunsetLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFDBA74),
                )
            }
            if (hasRainPeriod) {
                Text(
                    text = "💧 藍色區間有雨",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF7DD3FC),
                )
            }
        }

        // Tappable synced 24-hour strip
        LazyRow(
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(hourly, key = { _, item -> item.timeIso }) { index, item ->
                val selected = index == activeIndex
                val isRain = TimeScrubberHelper.isRainyHour(item)
                Surface(
                    onClick = { onScrubToHour(index) },
                    shape = RoundedCornerShape(18.dp),
                    color = when {
                        selected -> accentSoft
                        isRain -> Color(0xFF38BDF8).copy(alpha = 0.14f)
                        else -> Color.White.copy(alpha = 0.06f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            selected -> accentColor.copy(alpha = 0.90f)
                            isRain -> Color(0xFF7DD3FC).copy(alpha = 0.35f)
                            else -> Color.White.copy(alpha = 0.12f)
                        },
                    ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .width(56.dp)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    ) {
                        Text(
                            text = if (index == 0) "而家" else item.hourLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accentColor else Color.White.copy(alpha = 0.84f),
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
                            color = Color(0xFF93C5FD),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySkyRibbonSection(
    daily: List<DailyForecast>,
    currentTempC: Double,
    weekMin: Double,
    weekMax: Double,
    accentColor: Color,
) {
    val span = (weekMax - weekMin).coerceAtLeast(1.0)
    val currentFraction = ((currentTempC - weekMin) / span).toFloat().coerceIn(0f, 1f)

    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "📅 未來 7 天天空預報",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = "天空色帶 · 統一溫標",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        daily.forEachIndexed { index, item ->
            val ribbonColors = remember(item.condition.themeType) {
                SkyAtmosphereResolver.skyRibbonColors(item.condition.themeType)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Sky Ribbon Swatch representing that day's weather sky gradient
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(ribbonColors))
                        .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.condition.emoji,
                        fontSize = 16.sp,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.width(56.dp)) {
                    Text(
                        text = item.dayLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (index == 0) accentColor else Color.White,
                    )
                    if (item.precipitationProbabilityMax >= 15) {
                        Text(
                            text = "💧${item.precipitationProbabilityMax}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF93C5FD),
                        )
                    } else {
                        Text(
                            text = item.condition.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = "${item.minTempC.roundToInt()}°",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))

                TemperatureRangeBar(
                    startFraction = ((item.minTempC - weekMin) / span).toFloat().coerceIn(0f, 1f),
                    endFraction = ((item.maxTempC - weekMin) / span).toFloat().coerceIn(0f, 1f),
                    currentMarkerFraction = if (index == 0) currentFraction else null,
                    accentColor = accentColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp),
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
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            }
        }
    }
}

@Composable
private fun SunriseSunsetGlassSection(
    current: CurrentWeather,
    accentColor: Color,
) {
    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🌅 日出日落軌跡",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = "日照 ${current.daylightDurationLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        SunArcCanvas(progress = current.sunProgress, accentColor = accentColor)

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
                color = Color.White.copy(alpha = 0.90f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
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
private fun BarometerAndWindGlassSection(
    current: CurrentWeather,
    accentColor: Color,
) {
    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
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
                    color = Color.White,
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
                        color = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Text(
                    text = WeatherMetricsHelper.pressureStatusLabel(current.pressureMslHpa),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f),
                )
                Text(
                    text = "地表氣壓 ${current.surfacePressureHpa.roundToInt()} hPa",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                )
            }
            BarometerGaugeCanvas(pressureHpa = current.pressureMslHpa, accentColor = accentColor)
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 14.dp),
            color = Color.White.copy(alpha = 0.14f),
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
                    color = Color.White,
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
                        color = Color.White.copy(alpha = 0.80f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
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
                    color = Color.White.copy(alpha = 0.86f),
                )
                Text(
                    text = "風向角 ${current.windDirectionDeg}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                )
            }
            WindCompassCanvas(degrees = current.windDirectionDeg, accentColor = accentColor)
        }
    }
}

@Composable
private fun AirQualityGlassSection(
    airQuality: AirQuality,
    accentColor: Color,
) {
    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🌿 空氣質素（US AQI）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = accentColor.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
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
private fun AtmosphereDetailsGlassSection(
    current: CurrentWeather,
    accentColor: Color,
) {
    GlassPanel(cornerRadius = 26.dp, accentColor = accentColor) {
        Text(
            text = "📊 詳細大氣數據",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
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
                color = Color.White.copy(alpha = 0.82f),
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
            color = Color.White.copy(alpha = 0.14f),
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
            color = Color.White.copy(alpha = 0.74f),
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
    currentMarkerFraction: Float? = null,
    accentColor: Color = Color(0xFFFDBA74),
    modifier: Modifier = Modifier,
) {
    val safeStart = startFraction.coerceIn(0f, 0.88f)
    val safeWidth = (endFraction - safeStart).coerceIn(0.12f, 1f - safeStart)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.20f)),
        contentAlignment = Alignment.CenterStart,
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
                            listOf(Color(0xFF7DD3FC), accentColor, Color(0xFFFB923C)),
                        ),
                    ),
            )
            val remaining = (1f - safeStart - safeWidth).coerceAtLeast(0f)
            if (remaining > 0.001f) {
                Spacer(modifier = Modifier.weight(remaining))
            }
        }
        if (currentMarkerFraction != null) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val x = (size.width * currentMarkerFraction.coerceIn(0.04f, 0.96f))
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = size.height * 0.56f,
                    center = Offset(x, size.height / 2f),
                )
                drawCircle(
                    color = Color.White,
                    radius = size.height * 0.38f,
                    center = Offset(x, size.height / 2f),
                )
            }
        }
    }
}

@Composable
private fun WeatherErrorView(
    message: String,
    accentColor: Color,
    onAccent: Color,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(modifier = Modifier.fillMaxWidth(), accentColor = accentColor) {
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
                    color = Color.White.copy(alpha = 0.84f),
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = onAccent,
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
    updateState: AppUpdateUiState,
    onCheckUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val snapshot = remember { DynamicWeatherIconManager.getLastSnapshot(context) }
    var dynamicEnabled by remember {
        mutableStateOf(DynamicWeatherIconManager.isDynamicIconEnabled(context))
    }
    val displayVersion = remember(updateState.currentVersionName) {
        AppVersionComparator.formatDisplayVersion(updateState.currentVersionName)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "設定",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Option 1: One-tap Pin Live HK Weather Widget (never disappears on launcher!)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "🌟 Weather 即時天氣桌面小工具（推薦）",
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
                                    "請長按手機桌面空白處 → 新增小工具 → 揀「Weather」",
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
                shape = RoundedCornerShape(24.dp),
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

            // About Section at the bottom of Settings
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "關於",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Weather",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "目前版本：$displayVersion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onCheckUpdate,
                        enabled = !updateState.isCheckingManually,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (updateState.isCheckingManually) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在檢查更新...")
                        } else {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("檢查更新")
                        }
                    }

                    val statusMsg = updateState.manualStatusMessage
                    if (statusMsg != null) {
                        Text(
                            text = statusMsg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (updateState.isManualError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }
            }
        }
    }
}
