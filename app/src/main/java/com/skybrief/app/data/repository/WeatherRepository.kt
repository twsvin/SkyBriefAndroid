package com.skybrief.app.data.repository

import com.skybrief.app.data.model.AirQuality
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.network.WeatherParser
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class WeatherRepository(
    private val httpClient: OkHttpClient,
) {
    suspend fun fetchWeather(city: CityLocation): WeatherReport = withContext(Dispatchers.IO) {
        coroutineScope {
            val forecastDeferred = async { fetchForecastJson(city) }
            val airQualityDeferred = async { runCatching { fetchAirQuality(city) }.getOrNull() }

            val forecastBody = forecastDeferred.await()
            val airQuality = airQualityDeferred.await()
            WeatherParser.parseForecast(forecastBody, city, airQuality)
        }
    }

    private fun fetchForecastJson(city: CityLocation): String {
        val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", String.format(Locale.US, "%.4f", city.latitude))
            .addQueryParameter("longitude", String.format(Locale.US, "%.4f", city.longitude))
            .addQueryParameter(
                "current",
                listOf(
                    "temperature_2m",
                    "relative_humidity_2m",
                    "dew_point_2m",
                    "apparent_temperature",
                    "is_day",
                    "precipitation",
                    "weather_code",
                    "cloud_cover",
                    "pressure_msl",
                    "surface_pressure",
                    "wind_speed_10m",
                    "wind_direction_10m",
                    "wind_gusts_10m",
                ).joinToString(","),
            )
            .addQueryParameter(
                "hourly",
                "temperature_2m,precipitation_probability,weather_code,is_day,visibility,uv_index",
            )
            .addQueryParameter(
                "daily",
                listOf(
                    "weather_code",
                    "temperature_2m_max",
                    "temperature_2m_min",
                    "precipitation_probability_max",
                    "precipitation_sum",
                    "uv_index_max",
                    "sunrise",
                    "sunset",
                    "daylight_duration",
                ).joinToString(","),
            )
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("forecast_days", "7")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("天氣服務回應錯誤（HTTP ${response.code}）")
            }
            return response.body?.string() ?: throw IOException("無法讀取天氣資料內容")
        }
    }

    private fun fetchAirQuality(city: CityLocation): AirQuality? {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", String.format(Locale.US, "%.4f", city.latitude))
            .addQueryParameter("longitude", String.format(Locale.US, "%.4f", city.longitude))
            .addQueryParameter("current", "us_aqi,pm2_5,pm10")
            .addQueryParameter("timezone", "auto")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return WeatherParser.parseAirQuality(body)
        }
    }

    suspend fun searchCities(query: String): List<CityLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", trimmed)
            .addQueryParameter("count", "8")
            .addQueryParameter("language", "zh")
            .addQueryParameter("format", "json")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("城市搜尋失敗（HTTP ${response.code}）")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return@withContext emptyList()
            WeatherParser.parseGeocoding(body)
        }
    }
}
