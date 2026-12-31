package com.skybrief.app.data.network

import com.skybrief.app.data.model.AirQuality
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.CurrentWeather
import com.skybrief.app.data.model.DailyForecast
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.OpenMeteoAirQualityResponse
import com.skybrief.app.data.model.OpenMeteoForecastResponse
import com.skybrief.app.data.model.OpenMeteoGeocodingResponse
import com.skybrief.app.data.model.TraditionalChineseConverter
import com.skybrief.app.data.model.WeatherMetricsHelper
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WmoWeatherMapper
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json

object WeatherParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val isoDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private val hourFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseForecast(
        jsonBody: String,
        city: CityLocation,
        airQuality: AirQuality? = null,
    ): WeatherReport {
        val dto = json.decodeFromString<OpenMeteoForecastResponse>(jsonBody)

        val currentIsDay = dto.current.isDay == 1
        val currentCondition = WmoWeatherMapper.map(dto.current.weatherCode, isDay = currentIsDay)

        val todayMin = dto.daily.temperature2mMin.firstOrNull() ?: dto.current.temperature2m
        val todayMax = dto.daily.temperature2mMax.firstOrNull() ?: dto.current.temperature2m
        val todayUvMax = dto.daily.uvIndexMax.firstOrNull() ?: 0.0
        val todayPrecipSum = dto.daily.precipitationSum.firstOrNull() ?: dto.current.precipitation

        val currentTime = runCatching {
            LocalDateTime.parse(dto.current.time, isoDateTimeFormatter)
        }.getOrNull()

        // Find index in hourly matching current hour for visibility & current UV
        val currentHourIndex = if (currentTime != null) {
            val targetHour = currentTime.withMinute(0)
            dto.hourly.time.indexOfFirst { timeStr ->
                val parsed = runCatching { LocalDateTime.parse(timeStr, isoDateTimeFormatter) }.getOrNull()
                parsed != null && !parsed.isBefore(targetHour)
            }.coerceAtLeast(0)
        } else {
            0
        }

        val visibilityMeters = dto.hourly.visibility.getOrElse(currentHourIndex) { 10_000.0 }
        val visibilityKm = (visibilityMeters / 1000.0).coerceAtLeast(0.1)
        val uvIndexNow = dto.hourly.uvIndex.getOrElse(currentHourIndex) {
            if (currentIsDay) todayUvMax * 0.6 else 0.0
        }

        // Sunrise / Sunset / Solar progress
        val sunriseIso = dto.daily.sunrise.firstOrNull().orEmpty()
        val sunsetIso = dto.daily.sunset.firstOrNull().orEmpty()
        val sunriseDt = runCatching { LocalDateTime.parse(sunriseIso, isoDateTimeFormatter) }.getOrNull()
        val sunsetDt = runCatching { LocalDateTime.parse(sunsetIso, isoDateTimeFormatter) }.getOrNull()

        val sunriseLabel = sunriseDt?.format(hourFormatter) ?: "--:--"
        val sunsetLabel = sunsetDt?.format(hourFormatter) ?: "--:--"

        val daylightSeconds = dto.daily.daylightDuration.firstOrNull()?.toLong()
            ?: if (sunriseDt != null && sunsetDt != null) {
                Duration.between(sunriseDt, sunsetDt).seconds.coerceAtLeast(0L)
            } else {
                0L
            }
        val daylightLabel = formatDurationLabel(daylightSeconds)

        val (sunProgress, solarStatusLabel) = computeSolarProgress(
            now = currentTime,
            sunrise = sunriseDt,
            sunset = sunsetDt,
            sunriseLabel = sunriseLabel,
        )

        val current = CurrentWeather(
            temperatureC = dto.current.temperature2m,
            apparentTemperatureC = dto.current.apparentTemperature,
            relativeHumidity = dto.current.relativeHumidity2m,
            dewPointC = dto.current.dewPoint2m,
            pressureMslHpa = dto.current.pressureMsl,
            surfacePressureHpa = dto.current.surfacePressure,
            windSpeedKmh = dto.current.windSpeed10m,
            windGustsKmh = dto.current.windGusts10m.coerceAtLeast(dto.current.windSpeed10m),
            windDirectionDeg = dto.current.windDirection10m,
            windDirectionLabel = WeatherMetricsHelper.windDirectionLabel(dto.current.windDirection10m),
            cloudCoverPercent = dto.current.cloudCover,
            visibilityKm = visibilityKm,
            precipitationMm = dto.current.precipitation,
            todayPrecipitationSumMm = todayPrecipSum,
            isDay = currentIsDay,
            condition = currentCondition,
            uvIndexNow = uvIndexNow,
            uvIndexMaxToday = todayUvMax,
            todayMinC = todayMin,
            todayMaxC = todayMax,
            sunriseTimeLabel = sunriseLabel,
            sunsetTimeLabel = sunsetLabel,
            daylightDurationLabel = daylightLabel,
            sunProgress = sunProgress,
            solarStatusLabel = solarStatusLabel,
        )

        val hourlyList = buildList {
            val count = dto.hourly.time.size
            for (i in 0 until count) {
                val timeStr = dto.hourly.time[i]
                val parsed = runCatching {
                    LocalDateTime.parse(timeStr, isoDateTimeFormatter)
                }.getOrNull()

                if (currentTime != null && parsed != null && parsed.isBefore(currentTime.withMinute(0))) {
                    continue
                }

                val isDay = dto.hourly.isDay.getOrElse(i) { 1 } == 1
                val code = dto.hourly.weatherCode.getOrElse(i) { 0 }
                val temp = dto.hourly.temperature2m.getOrElse(i) { dto.current.temperature2m }
                val rainProb = dto.hourly.precipitationProbability.getOrElse(i) { 0 }
                val uv = dto.hourly.uvIndex.getOrElse(i) { 0.0 }

                val label = when {
                    isEmpty() && currentTime != null -> "現在"
                    parsed != null -> parsed.format(hourFormatter)
                    timeStr.length >= 16 -> timeStr.substring(11, 16)
                    else -> timeStr
                }

                add(
                    HourlyForecast(
                        timeIso = timeStr,
                        hourLabel = label,
                        temperatureC = temp,
                        precipitationProbability = rainProb,
                        condition = WmoWeatherMapper.map(code, isDay = isDay),
                        uvIndex = uv,
                        isDay = isDay,
                    )
                )
                if (size >= 24) break
            }
        }

        val dailyList = dto.daily.time.indices.map { i ->
            val dateStr = dto.daily.time[i]
            val code = dto.daily.weatherCode.getOrElse(i) { 0 }
            val minTemp = dto.daily.temperature2mMin.getOrElse(i) { 0.0 }
            val maxTemp = dto.daily.temperature2mMax.getOrElse(i) { 0.0 }
            val rainProb = dto.daily.precipitationProbabilityMax.getOrElse(i) { 0 }

            DailyForecast(
                dateIso = dateStr,
                dayLabel = formatDayLabel(dateStr, i),
                minTempC = minTemp,
                maxTempC = maxTemp,
                precipitationProbabilityMax = rainProb,
                condition = WmoWeatherMapper.map(code, isDay = true),
            )
        }

        val updatedLabel = if (dto.current.time.length >= 16) {
            dto.current.time.replace("T", " ")
        } else {
            dto.current.time
        }

        return WeatherReport(
            city = city,
            timezone = dto.timezone,
            updatedAtLabel = updatedLabel,
            current = current,
            airQuality = airQuality,
            hourly = hourlyList,
            daily = dailyList,
        )
    }

    fun parseAirQuality(jsonBody: String): AirQuality? {
        val dto = runCatching { json.decodeFromString<OpenMeteoAirQualityResponse>(jsonBody) }.getOrNull()
        val current = dto?.current ?: return null
        return AirQuality(
            usAqi = current.usAqi,
            levelLabel = WeatherMetricsHelper.aqiLevelLabel(current.usAqi),
            pm25 = current.pm25,
            pm10 = current.pm10,
        )
    }

    fun parseGeocoding(jsonBody: String): List<CityLocation> {
        val dto = json.decodeFromString<OpenMeteoGeocodingResponse>(jsonBody)
        return dto.results.map { item ->
            TraditionalChineseConverter.convertCity(
                CityLocation(
                    name = item.name,
                    region = item.admin1,
                    country = item.country,
                    latitude = item.latitude,
                    longitude = item.longitude,
                ),
            )
        }
    }

    private fun computeSolarProgress(
        now: LocalDateTime?,
        sunrise: LocalDateTime?,
        sunset: LocalDateTime?,
        sunriseLabel: String,
    ): Pair<Float, String> {
        if (now == null || sunrise == null || sunset == null) {
            return 0.5f to "日照進行中"
        }
        val totalMinutes = Duration.between(sunrise, sunset).toMinutes().coerceAtLeast(1L)
        return when {
            now.isBefore(sunrise) -> {
                val minsUntil = Duration.between(now, sunrise).toMinutes().coerceAtLeast(0L)
                0f to "距離日出 ${formatMinutesShort(minsUntil)}"
            }
            now.isAfter(sunset) -> {
                1f to "已日落 · 明日 $sunriseLabel 日出"
            }
            else -> {
                val elapsed = Duration.between(sunrise, now).toMinutes().coerceIn(0L, totalMinutes)
                val remaining = (totalMinutes - elapsed).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / totalMinutes.toFloat()).coerceIn(0f, 1f)
                progress to "距離日落 ${formatMinutesShort(remaining)}"
            }
        }
    }

    private fun formatDurationLabel(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "--"
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        return "${hours} 小時 ${minutes} 分"
    }

    private fun formatMinutesShort(totalMinutes: Long): String {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${hours} 小時 ${mins} 分"
            hours > 0 -> "${hours} 小時"
            else -> "${mins} 分鐘"
        }
    }

    private fun formatDayLabel(dateIso: String, index: Int): String {
        if (index == 0) return "今天"
        if (index == 1) return "明天"
        val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return dateIso
        return when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "週一"
            DayOfWeek.TUESDAY -> "週二"
            DayOfWeek.WEDNESDAY -> "週三"
            DayOfWeek.THURSDAY -> "週四"
            DayOfWeek.FRIDAY -> "週五"
            DayOfWeek.SATURDAY -> "週六"
            DayOfWeek.SUNDAY -> "週日"
        }
    }
}
