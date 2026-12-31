package com.skybrief.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class WeatherThemeType {
    CLEAR_DAY,
    CLEAR_NIGHT,
    CLOUDY,
    RAIN,
    SNOW,
    STORM,
    FOG,
}

data class CityLocation(
    val name: String,
    val region: String = "",
    val country: String = "",
    val latitude: Double,
    val longitude: Double,
    val isCurrentGps: Boolean = false,
) {
    val displaySubtitle: String
        get() = listOf(region, country)
            .filter { it.isNotBlank() && it != name }
            .joinToString(" · ")
}

object PresetCities {
    val HongKong = CityLocation(
        name = "香港",
        region = "香港特別行政區",
        country = "中國香港",
        latitude = 22.3193,
        longitude = 114.1694,
    )

    val all: List<CityLocation> = listOf(
        HongKong,
        CityLocation(name = "台北", region = "台北市", country = "台灣", latitude = 25.0330, longitude = 121.5654),
        CityLocation(name = "東京", region = "東京都", country = "日本", latitude = 35.6762, longitude = 139.6503),
        CityLocation(name = "新加坡", region = "新加坡", country = "新加坡", latitude = 1.3521, longitude = 103.8198),
        CityLocation(name = "倫敦", region = "英格蘭", country = "英國", latitude = 51.5072, longitude = -0.1276),
        CityLocation(name = "紐約", region = "紐約州", country = "美國", latitude = 40.7128, longitude = -74.0060),
    )
}

data class WeatherCondition(
    val code: Int,
    val label: String,
    val emoji: String,
    val themeType: WeatherThemeType,
)

object WmoWeatherMapper {
    fun map(code: Int, isDay: Boolean = true): WeatherCondition {
        return when (code) {
            0 -> WeatherCondition(
                code = code,
                label = if (isDay) "晴朗" else "晴朗無雲",
                emoji = if (isDay) "☀️" else "🌙",
                themeType = if (isDay) WeatherThemeType.CLEAR_DAY else WeatherThemeType.CLEAR_NIGHT,
            )
            1 -> WeatherCondition(
                code = code,
                label = "大致晴朗",
                emoji = if (isDay) "🌤️" else "🌙",
                themeType = if (isDay) WeatherThemeType.CLEAR_DAY else WeatherThemeType.CLEAR_NIGHT,
            )
            2 -> WeatherCondition(
                code = code,
                label = "局部多雲",
                emoji = if (isDay) "⛅" else "☁️",
                themeType = WeatherThemeType.CLOUDY,
            )
            3 -> WeatherCondition(
                code = code,
                label = "陰天",
                emoji = "☁️",
                themeType = WeatherThemeType.CLOUDY,
            )
            45, 48 -> WeatherCondition(
                code = code,
                label = if (code == 45) "有霧" else "凍霧",
                emoji = "🌫️",
                themeType = WeatherThemeType.FOG,
            )
            51, 53, 55 -> WeatherCondition(
                code = code,
                label = when (code) {
                    51 -> "微毛毛雨"
                    53 -> "毛毛雨"
                    else -> "濃毛毛雨"
                },
                emoji = "🌦️",
                themeType = WeatherThemeType.RAIN,
            )
            56, 57 -> WeatherCondition(
                code = code,
                label = "凍毛毛雨",
                emoji = "🌧️",
                themeType = WeatherThemeType.RAIN,
            )
            61, 63, 65 -> WeatherCondition(
                code = code,
                label = when (code) {
                    61 -> "小雨"
                    63 -> "中雨"
                    else -> "大雨"
                },
                emoji = "🌧️",
                themeType = WeatherThemeType.RAIN,
            )
            66, 67 -> WeatherCondition(
                code = code,
                label = "凍雨",
                emoji = "🌧️",
                themeType = WeatherThemeType.RAIN,
            )
            71, 73, 75, 77 -> WeatherCondition(
                code = code,
                label = when (code) {
                    71 -> "小雪"
                    73 -> "中雪"
                    75 -> "大雪"
                    else -> "雪粒"
                },
                emoji = "❄️",
                themeType = WeatherThemeType.SNOW,
            )
            80, 81, 82 -> WeatherCondition(
                code = code,
                label = when (code) {
                    80 -> "短暫陣雨"
                    81 -> "陣雨"
                    else -> "狂驟雨"
                },
                emoji = "🌦️",
                themeType = WeatherThemeType.RAIN,
            )
            85, 86 -> WeatherCondition(
                code = code,
                label = "陣雪",
                emoji = "🌨️",
                themeType = WeatherThemeType.SNOW,
            )
            95 -> WeatherCondition(
                code = code,
                label = "雷暴",
                emoji = "⛈️",
                themeType = WeatherThemeType.STORM,
            )
            96, 99 -> WeatherCondition(
                code = code,
                label = "雷暴伴冰雹",
                emoji = "⛈️",
                themeType = WeatherThemeType.STORM,
            )
            else -> WeatherCondition(
                code = code,
                label = "多雲",
                emoji = "☁️",
                themeType = WeatherThemeType.CLOUDY,
            )
        }
    }
}

object WeatherMetricsHelper {
    private val directions = listOf(
        "北風", "東北偏北風", "東北風", "東北偏東風",
        "東風", "東南偏東風", "東南風", "東南偏南風",
        "南風", "西南偏南風", "西南風", "西南偏西風",
        "西風", "西北偏西風", "西北風", "西北偏北風",
    )

    fun windDirectionLabel(degrees: Int): String {
        val normalized = ((degrees % 360) + 360) % 360
        val index = (((normalized + 11.25) / 22.5).toInt()) % 16
        return directions[index]
    }

    fun pressureStatusLabel(hpa: Double): String = when {
        hpa >= 1020.0 -> "高氣壓主導 · 天氣趨於穩定"
        hpa >= 1009.0 -> "標準氣壓 · 氣流平穩"
        hpa >= 1000.0 -> "氣壓偏低 · 雲雨機會增加"
        else -> "低氣壓活躍 · 留意強風驟雨"
    }

    fun uvLevelLabel(uv: Double): String = when {
        uv < 3.0 -> "低"
        uv < 6.0 -> "中等"
        uv < 8.0 -> "高"
        uv < 11.0 -> "甚高"
        else -> "極高"
    }

    fun aqiLevelLabel(usAqi: Int): String = when {
        usAqi <= 50 -> "優良"
        usAqi <= 100 -> "良好"
        usAqi <= 150 -> "輕度污染"
        usAqi <= 200 -> "中度污染"
        else -> "欠佳"
    }
}

data class AirQuality(
    val usAqi: Int,
    val levelLabel: String,
    val pm25: Double,
    val pm10: Double,
)

data class CurrentWeather(
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val relativeHumidity: Int,
    val dewPointC: Double,
    val pressureMslHpa: Double,
    val surfacePressureHpa: Double,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val windDirectionDeg: Int,
    val windDirectionLabel: String,
    val cloudCoverPercent: Int,
    val visibilityKm: Double,
    val precipitationMm: Double,
    val todayPrecipitationSumMm: Double,
    val isDay: Boolean,
    val condition: WeatherCondition,
    val uvIndexNow: Double,
    val uvIndexMaxToday: Double,
    val todayMinC: Double,
    val todayMaxC: Double,
    val sunriseTimeLabel: String,
    val sunsetTimeLabel: String,
    val daylightDurationLabel: String,
    val sunProgress: Float,
    val solarStatusLabel: String,
)

data class HourlyForecast(
    val timeIso: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val condition: WeatherCondition,
    val uvIndex: Double = 0.0,
    val isDay: Boolean = true,
)

data class DailyForecast(
    val dateIso: String,
    val dayLabel: String,
    val minTempC: Double,
    val maxTempC: Double,
    val precipitationProbabilityMax: Int,
    val condition: WeatherCondition,
)

data class WeatherReport(
    val city: CityLocation,
    val timezone: String,
    val updatedAtLabel: String,
    val current: CurrentWeather,
    val airQuality: AirQuality? = null,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
)

@Serializable
data class OpenMeteoForecastResponse(
    val timezone: String = "UTC",
    val current: OpenMeteoCurrentDto,
    val hourly: OpenMeteoHourlyDto,
    val daily: OpenMeteoDailyDto,
)

@Serializable
data class OpenMeteoCurrentDto(
    val time: String = "",
    @SerialName("temperature_2m") val temperature2m: Double = 0.0,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @SerialName("dew_point_2m") val dewPoint2m: Double = 0.0,
    @SerialName("apparent_temperature") val apparentTemperature: Double = 0.0,
    @SerialName("is_day") val isDay: Int = 1,
    val precipitation: Double = 0.0,
    @SerialName("weather_code") val weatherCode: Int = 0,
    @SerialName("cloud_cover") val cloudCover: Int = 0,
    @SerialName("pressure_msl") val pressureMsl: Double = 1013.2,
    @SerialName("surface_pressure") val surfacePressure: Double = 1013.2,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0,
    @SerialName("wind_direction_10m") val windDirection10m: Int = 0,
    @SerialName("wind_gusts_10m") val windGusts10m: Double = 0.0,
)

@Serializable
data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperature2m: List<Double> = emptyList(),
    @SerialName("precipitation_probability") val precipitationProbability: List<Int> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("is_day") val isDay: List<Int> = emptyList(),
    val visibility: List<Double> = emptyList(),
    @SerialName("uv_index") val uvIndex: List<Double> = emptyList(),
)

@Serializable
data class OpenMeteoDailyDto(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
    @SerialName("precipitation_probability_max") val precipitationProbabilityMax: List<Int> = emptyList(),
    @SerialName("precipitation_sum") val precipitationSum: List<Double> = emptyList(),
    @SerialName("uv_index_max") val uvIndexMax: List<Double> = emptyList(),
    val sunrise: List<String> = emptyList(),
    val sunset: List<String> = emptyList(),
    @SerialName("daylight_duration") val daylightDuration: List<Double> = emptyList(),
)

@Serializable
data class OpenMeteoAirQualityResponse(
    val current: OpenMeteoAirQualityCurrentDto? = null,
)

@Serializable
data class OpenMeteoAirQualityCurrentDto(
    @SerialName("us_aqi") val usAqi: Int = 0,
    @SerialName("pm2_5") val pm25: Double = 0.0,
    val pm10: Double = 0.0,
)

@Serializable
data class OpenMeteoGeocodingResponse(
    val results: List<OpenMeteoGeocodingItem> = emptyList(),
)

@Serializable
data class OpenMeteoGeocodingItem(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String = "",
    val admin1: String = "",
)
