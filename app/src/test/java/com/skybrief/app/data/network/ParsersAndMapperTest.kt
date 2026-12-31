package com.skybrief.app.data.network

import com.skybrief.app.data.model.NewsCategory
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.model.WeatherMetricsHelper
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.data.model.WmoWeatherMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersAndMapperTest {

    @Test
    fun `wmo mapper distinguishes clear day and clear night`() {
        val day = WmoWeatherMapper.map(0, isDay = true)
        val night = WmoWeatherMapper.map(0, isDay = false)

        assertEquals("晴朗", day.label)
        assertEquals(WeatherThemeType.CLEAR_DAY, day.themeType)
        assertEquals("晴朗無雲", night.label)
        assertEquals(WeatherThemeType.CLEAR_NIGHT, night.themeType)
    }

    @Test
    fun `weather metrics helper maps wind degrees, pressure, uv, and aqi`() {
        assertEquals("北風", WeatherMetricsHelper.windDirectionLabel(0))
        assertEquals("東北風", WeatherMetricsHelper.windDirectionLabel(45))
        assertEquals("南風", WeatherMetricsHelper.windDirectionLabel(180))
        assertEquals("西風", WeatherMetricsHelper.windDirectionLabel(270))
        assertEquals("高", WeatherMetricsHelper.uvLevelLabel(6.5))
        assertEquals("優良", WeatherMetricsHelper.aqiLevelLabel(34))
        assertTrue(WeatherMetricsHelper.pressureStatusLabel(1022.0).contains("高氣壓"))
    }

    @Test
    fun `weather parser parses comprehensive forecast and air quality json`() {
        val sampleJson = """
            {
              "timezone": "Asia/Hong_Kong",
              "current": {
                "time": "2026-12-25T14:00",
                "temperature_2m": 22.4,
                "relative_humidity_2m": 68,
                "dew_point_2m": 16.2,
                "apparent_temperature": 23.1,
                "is_day": 1,
                "precipitation": 0.2,
                "weather_code": 2,
                "cloud_cover": 42,
                "pressure_msl": 1018.4,
                "surface_pressure": 1015.1,
                "wind_speed_10m": 14.5,
                "wind_direction_10m": 48,
                "wind_gusts_10m": 24.0
              },
              "hourly": {
                "time": ["2026-12-25T13:00", "2026-12-25T14:00", "2026-12-25T15:00"],
                "temperature_2m": [21.5, 22.4, 22.8],
                "precipitation_probability": [5, 10, 20],
                "weather_code": [1, 2, 3],
                "is_day": [1, 1, 1],
                "visibility": [16000.0, 18500.0, 17000.0],
                "uv_index": [5.5, 4.8, 3.2]
              },
              "daily": {
                "time": ["2026-12-25", "2026-12-26"],
                "weather_code": [2, 61],
                "temperature_2m_max": [24.0, 21.0],
                "temperature_2m_min": [18.0, 16.5],
                "precipitation_probability_max": [20, 75],
                "precipitation_sum": [1.4, 8.2],
                "uv_index_max": [6.2, 4.1],
                "sunrise": ["2026-12-25T07:01", "2026-12-26T07:02"],
                "sunset": ["2026-12-25T17:49", "2026-12-26T17:50"],
                "daylight_duration": [38880.0, 38880.0]
              }
            }
        """.trimIndent()

        val aqJson = """
            {
              "current": {
                "us_aqi": 34,
                "pm2_5": 8.4,
                "pm10": 16.2
              }
            }
        """.trimIndent()

        val aq = WeatherParser.parseAirQuality(aqJson)
        assertNotNull(aq)
        assertEquals(34, aq?.usAqi)
        assertEquals("優良", aq?.levelLabel)

        val report = WeatherParser.parseForecast(sampleJson, PresetCities.HongKong, aq)

        assertEquals("香港", report.city.name)
        assertEquals(22.4, report.current.temperatureC, 0.01)
        assertEquals(1018.4, report.current.pressureMslHpa, 0.01)
        assertEquals(1015.1, report.current.surfacePressureHpa, 0.01)
        assertEquals(16.2, report.current.dewPointC, 0.01)
        assertEquals(42, report.current.cloudCoverPercent)
        assertEquals(18.5, report.current.visibilityKm, 0.01)
        assertEquals("東北風", report.current.windDirectionLabel)
        assertEquals(24.0, report.current.windGustsKmh, 0.01)
        assertEquals("07:01", report.current.sunriseTimeLabel)
        assertEquals("17:49", report.current.sunsetTimeLabel)
        assertEquals("10 小時 48 分", report.current.daylightDurationLabel)
        assertTrue(report.current.sunProgress in 0.6f..0.7f)
        assertEquals(2, report.hourly.size)
        assertEquals("現在", report.hourly.first().hourLabel)
        assertEquals("15:00", report.hourly[1].hourLabel)
        assertEquals(2, report.daily.size)
        assertEquals("今天", report.daily[0].dayLabel)
        assertEquals("明天", report.daily[1].dayLabel)
        assertEquals("小雨", report.daily[1].condition.label)
    }

    @Test
    fun `rss parser extracts clean headline, source, and relative time`() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>Google News</title>
                <item>
                  <title><![CDATA[香港天文台預料週末氣溫轉涼 - 明報]]></title>
                  <link>https://example.com/news/1</link>
                  <guid>guid-1</guid>
                  <pubDate>Fri, 25 Dec 2026 09:30:00 GMT</pubDate>
                  <description><![CDATA[<p>天文台表示東北季候風將於週末抵達華南沿岸，早晚天氣清涼。</p>]]></description>
                  <source url="https://news.mingpao.com">明報</source>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val nowMillis = 1798192800_000L
        val articles = RssParser.parse(sampleXml, NewsCategory.TOP, nowMillis = nowMillis)

        assertEquals(1, articles.size)
        val article = articles.first()
        assertEquals("香港天文台預料週末氣溫轉涼", article.title)
        assertEquals("明報", article.source)
        assertEquals("https://example.com/news/1", article.link)
        assertEquals("30 分鐘前", article.relativeTimeLabel)
        assertTrue(article.summary.contains("東北季候風"))
    }
}
