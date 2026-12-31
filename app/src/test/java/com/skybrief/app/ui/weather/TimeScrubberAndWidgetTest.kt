package com.skybrief.app.ui.weather

import com.skybrief.app.data.model.CurrentWeather
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.data.model.WmoWeatherMapper
import com.skybrief.app.widget.HkWeatherWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeScrubberAndWidgetTest {

    private fun sampleReport(): WeatherReport {
        val current = CurrentWeather(
            temperatureC = 25.0,
            apparentTemperatureC = 26.0,
            relativeHumidity = 68,
            dewPointC = 18.0,
            pressureMslHpa = 1014.0,
            surfacePressureHpa = 1012.0,
            windSpeedKmh = 12.0,
            windGustsKmh = 20.0,
            windDirectionDeg = 90,
            windDirectionLabel = "東風",
            cloudCoverPercent = 15,
            visibilityKm = 18.0,
            precipitationMm = 0.0,
            todayPrecipitationSumMm = 3.2,
            isDay = true,
            condition = WmoWeatherMapper.map(0, isDay = true),
            uvIndexNow = 6.0,
            uvIndexMaxToday = 7.5,
            todayMinC = 21.0,
            todayMaxC = 27.0,
            sunriseTimeLabel = "06:45",
            sunsetTimeLabel = "18:10",
            daylightDurationLabel = "11 小時 25 分",
            sunProgress = 0.48f,
            solarStatusLabel = "距離日落 6 小時",
        )
        val hourly = listOf(
            HourlyForecast("2026-06-15T12:00", "現在", 25.0, 5, WmoWeatherMapper.map(0, true), uvIndex = 7.5, isDay = true),
            HourlyForecast("2026-06-15T15:00", "15:00", 23.0, 80, WmoWeatherMapper.map(63, true), uvIndex = 1.8, isDay = true),
            HourlyForecast("2026-06-15T18:00", "18:00", 22.0, 20, WmoWeatherMapper.map(2, true), uvIndex = 0.4, isDay = true),
            HourlyForecast("2026-06-15T21:00", "21:00", 21.0, 0, WmoWeatherMapper.map(0, false), uvIndex = 0.0, isDay = false),
            HourlyForecast("2026-06-16T06:00", "06:00", 20.5, 0, WmoWeatherMapper.map(1, true), uvIndex = 0.5, isDay = true),
        )
        return WeatherReport(
            city = PresetCities.HongKong,
            timezone = "Asia/Hong_Kong",
            updatedAtLabel = "2026-06-15 12:00",
            current = current,
            hourly = hourly,
            daily = emptyList(),
        )
    }

    @Test
    fun `scrubbing to 15 00 previews rain temperature and rain sky then reset returns to current sunny sky`() {
        val report = sampleReport()
        val liveState = WeatherUiState(report = report, isLoading = false, scrubbedHourIndex = null)
        assertNull(liveState.scrubbedHour)
        assertEquals(WeatherThemeType.CLEAR_DAY, liveState.activeAtmosphere.themeType)
        assertEquals(SkyTimePhase.DAY, liveState.activeAtmosphere.timePhase)

        // Scrub to 15:00 (index 1: 23°, 中雨, 80%)
        val scrubbed15 = liveState.copy(scrubbedHourIndex = 1)
        assertEquals("15:00", scrubbed15.scrubbedHour?.hourLabel)
        assertEquals(23.0, scrubbed15.scrubbedHour?.temperatureC ?: 0.0, 0.01)
        assertEquals("中雨", scrubbed15.scrubbedHour?.condition?.label)
        assertEquals(WeatherThemeType.RAIN, scrubbed15.activeAtmosphere.themeType)

        // Scrub to 21:00 (index 3: 21°, 晴朗無雲 -> NIGHT sky)
        val scrubbed21 = liveState.copy(scrubbedHourIndex = 3)
        assertEquals(SkyTimePhase.NIGHT, scrubbed21.activeAtmosphere.timePhase)
        assertEquals(WeatherThemeType.CLEAR_NIGHT, scrubbed21.activeAtmosphere.themeType)

        // Tap 「而家」 (reset to null) -> immediately back to live CLEAR_DAY
        val resetState = scrubbed15.copy(scrubbedHourIndex = null)
        assertNull(resetState.scrubbedHour)
        assertEquals(WeatherThemeType.CLEAR_DAY, resetState.activeAtmosphere.themeType)
    }

    @Test
    fun `scrubber helper locates sunrise, sunset, and rainy hours accurately`() {
        val hourly = sampleReport().hourly
        assertEquals(4, TimeScrubberHelper.findEventHourIndex(hourly, "06:45"))
        assertEquals(2, TimeScrubberHelper.findEventHourIndex(hourly, "18:10"))
        assertFalse(TimeScrubberHelper.isRainyHour(hourly[0]))
        assertTrue(TimeScrubberHelper.isRainyHour(hourly[1]))
        assertFalse(TimeScrubberHelper.isRainyHour(hourly[3]))
    }

    @Test
    fun `widget background drawable maps every weather theme cleanly`() {
        val drawables = WeatherThemeType.entries.map { HkWeatherWidgetProvider.backgroundDrawableFor(it) }
        assertEquals(WeatherThemeType.entries.size, drawables.toSet().size)
    }
}
