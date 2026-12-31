package com.skybrief.app.ui.weather

import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.CurrentWeather
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WmoWeatherMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBriefGeneratorTest {

    private fun makeCurrent(
        tempC: Double = 24.0,
        code: Int = 0,
        isDay: Boolean = true,
        minC: Double = 20.0,
        maxC: Double = 28.0,
        windKmh: Double = 12.0,
        gustKmh: Double = 18.0,
        uvMax: Double = 7.5,
        precipMm: Double = 0.0,
    ) = CurrentWeather(
        temperatureC = tempC,
        apparentTemperatureC = tempC,
        relativeHumidity = 65,
        dewPointC = 17.0,
        pressureMslHpa = 1014.0,
        surfacePressureHpa = 1012.0,
        windSpeedKmh = windKmh,
        windGustsKmh = gustKmh,
        windDirectionDeg = 90,
        windDirectionLabel = "東風",
        cloudCoverPercent = 20,
        visibilityKm = 18.0,
        precipitationMm = precipMm,
        todayPrecipitationSumMm = precipMm,
        isDay = isDay,
        condition = WmoWeatherMapper.map(code, isDay),
        uvIndexNow = uvMax * 0.7,
        uvIndexMaxToday = uvMax,
        todayMinC = minC,
        todayMaxC = maxC,
        sunriseTimeLabel = "06:45",
        sunsetTimeLabel = "18:10",
        daylightDurationLabel = "11 小時 25 分",
        sunProgress = 0.5f,
        solarStatusLabel = "距離日落 5 小時",
    )

    private fun makeReport(
        current: CurrentWeather,
        hourly: List<HourlyForecast>,
        city: CityLocation = PresetCities.HongKong,
    ) = WeatherReport(
        city = city,
        timezone = "Asia/Hong_Kong",
        updatedAtLabel = "2026-06-15 12:00",
        current = current,
        hourly = hourly,
        daily = emptyList(),
    )

    @Test
    fun `rainy afternoon brief names exact rain start and stop times with umbrella advice`() {
        val hourly = listOf(
            HourlyForecast("2026-06-15T12:00", "現在", 26.0, 10, WmoWeatherMapper.map(2, true), uvIndex = 4.0),
            HourlyForecast("2026-06-15T13:00", "13:00", 26.5, 15, WmoWeatherMapper.map(3, true), uvIndex = 3.5),
            HourlyForecast("2026-06-15T14:00", "14:00", 26.0, 25, WmoWeatherMapper.map(3, true), uvIndex = 2.5),
            HourlyForecast("2026-06-15T15:00", "15:00", 24.5, 70, WmoWeatherMapper.map(61, true), uvIndex = 1.5),
            HourlyForecast("2026-06-15T16:00", "16:00", 23.5, 80, WmoWeatherMapper.map(63, true), uvIndex = 1.0),
            HourlyForecast("2026-06-15T17:00", "17:00", 23.0, 65, WmoWeatherMapper.map(80, true), uvIndex = 0.5),
            HourlyForecast("2026-06-15T18:00", "18:00", 22.0, 15, WmoWeatherMapper.map(2, true), uvIndex = 0.0),
        )
        val report = makeReport(
            current = makeCurrent(tempC = 26.0, code = 2, windKmh = 28.0, gustKmh = 42.0, uvMax = 4.0),
            hourly = hourly,
        )

        val brief = DailyBriefGenerator.generate(report)

        assertEquals(BriefTone.RAIN, brief.tone)
        assertTrue("Expected 下晝 3 點 in: ${brief.sentence}", brief.sentence.contains("下晝 3 點"))
        assertTrue("Expected 夜晚 6 點 stop in: ${brief.sentence}", brief.sentence.contains("夜晚 6 點"))
        assertTrue("Expected real gust 42 km/h in: ${brief.sentence}", brief.sentence.contains("42 km/h"))
        assertTrue("Expected umbrella advice in: ${brief.sentence}", brief.sentence.contains("帶遮"))
    }

    @Test
    fun `sunny high-UV day mentions temperature and UV window and NEVER mentions rain or umbrella`() {
        val hourly = listOf(
            HourlyForecast("2026-06-15T10:00", "現在", 26.0, 0, WmoWeatherMapper.map(0, true), uvIndex = 5.2),
            HourlyForecast("2026-06-15T11:00", "11:00", 27.5, 0, WmoWeatherMapper.map(0, true), uvIndex = 7.4),
            HourlyForecast("2026-06-15T12:00", "12:00", 29.0, 5, WmoWeatherMapper.map(0, true), uvIndex = 8.8),
            HourlyForecast("2026-06-15T13:00", "13:00", 29.2, 5, WmoWeatherMapper.map(1, true), uvIndex = 8.3),
            HourlyForecast("2026-06-15T14:00", "14:00", 28.5, 0, WmoWeatherMapper.map(1, true), uvIndex = 6.5),
            HourlyForecast("2026-06-15T15:00", "15:00", 27.5, 0, WmoWeatherMapper.map(0, true), uvIndex = 4.2),
        )
        val report = makeReport(
            current = makeCurrent(tempC = 26.0, code = 0, minC = 22.0, maxC = 29.0, uvMax = 8.8),
            hourly = hourly,
        )

        val brief = DailyBriefGenerator.generate(report)

        assertEquals(BriefTone.SUNNY, brief.tone)
        assertTrue("Expected temperature range 22°–29° in: ${brief.sentence}", brief.sentence.contains("22°–29°"))
        assertTrue("Expected UV window 11:00–14:00 in: ${brief.sentence}", brief.sentence.contains("11:00–14:00"))
        assertTrue("Expected UV 8.8 in: ${brief.sentence}", brief.sentence.contains("8.8"))
        assertTrue("Expected sun protection advice in: ${brief.sentence}", brief.sentence.contains("防曬"))
        val forbiddenRainWords = listOf("落雨", "有雨", "帶遮", "雨傘", "驟雨")
        forbiddenRainWords.forEach { word ->
            assertFalse("Sunny brief must not contain '$word': ${brief.sentence}", brief.sentence.contains(word))
        }
    }

    @Test
    fun `currently raining brief predicts stop time accurately`() {
        val hourly = listOf(
            HourlyForecast("2026-06-15T14:00", "現在", 22.0, 85, WmoWeatherMapper.map(63, true)),
            HourlyForecast("2026-06-15T15:00", "15:00", 22.0, 75, WmoWeatherMapper.map(61, true)),
            HourlyForecast("2026-06-15T16:00", "16:00", 22.5, 15, WmoWeatherMapper.map(2, true)),
        )
        val report = makeReport(
            current = makeCurrent(tempC = 22.0, code = 63, precipMm = 2.4, uvMax = 2.0),
            hourly = hourly,
        )

        val brief = DailyBriefGenerator.generate(report)
        assertEquals(BriefTone.RAIN, brief.tone)
        assertTrue("Expected 現正有雨 in: ${brief.sentence}", brief.sentence.contains("現正有雨"))
        assertTrue("Expected 下晝 4 點 stop in: ${brief.sentence}", brief.sentence.contains("下晝 4 點"))
    }
}
