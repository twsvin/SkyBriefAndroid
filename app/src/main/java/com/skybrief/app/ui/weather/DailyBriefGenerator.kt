package com.skybrief.app.ui.weather

import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WeatherThemeType
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class BriefTone {
    RAIN,
    SUNNY,
    WINDY,
    COOL,
    MILD,
}

data class DailyBrief(
    val sentence: String,
    val badge: String,
    val tone: BriefTone,
)

/**
 * Pure local rule-based Cantonese weather briefing generator.
 * Uses strictly real Open-Meteo data from [WeatherReport] — zero AI calls, zero fabricated metrics.
 */
object DailyBriefGenerator {
    private val isoFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    private const val RAIN_PROB_THRESHOLD = 50
    private const val HIGH_UV_THRESHOLD = 6.0
    private const val STRONG_GUST_KMH = 35.0
    private const val STRONG_WIND_KMH = 25.0

    fun generate(report: WeatherReport): DailyBrief {
        val current = report.current
        val windowHours = report.hourly.take(18)

        val isCurrentlyRaining = current.condition.themeType == WeatherThemeType.RAIN ||
            current.condition.themeType == WeatherThemeType.STORM ||
            current.precipitationMm >= 0.2

        val rainIndices = windowHours.indices.filter { idx ->
            val h = windowHours[idx]
            h.precipitationProbability >= RAIN_PROB_THRESHOLD ||
                h.condition.themeType == WeatherThemeType.RAIN ||
                h.condition.themeType == WeatherThemeType.STORM
        }
        val hasRain = isCurrentlyRaining || rainIndices.isNotEmpty()

        val maxTemp = current.todayMaxC.roundToInt()
        val minTemp = current.todayMinC.roundToInt()
        val nowTemp = current.temperatureC.roundToInt()
        val tempSpread = maxTemp - minTemp

        val isWindy = current.windGustsKmh >= STRONG_GUST_KMH || current.windSpeedKmh >= STRONG_WIND_KMH
        val gustKmh = current.windGustsKmh.roundToInt()
        val windKmh = current.windSpeedKmh.roundToInt()

        // Hourly UV peak window from real Open-Meteo hourly uv_index
        val highUvHours = windowHours.filter { it.uvIndex >= HIGH_UV_THRESHOLD }
        val peakUv = maxOf(
            highUvHours.maxOfOrNull { it.uvIndex } ?: 0.0,
            current.uvIndexMaxToday,
        )
        val hasHighUv = peakUv >= HIGH_UV_THRESHOLD

        // Evening / upcoming temperature drop from real hourly temperatures
        val lowestUpcoming = windowHours.drop(1).minByOrNull { it.temperatureC }
        val tempDropFromNow = if (lowestUpcoming != null) {
            (current.temperatureC - lowestUpcoming.temperatureC).roundToInt()
        } else {
            0
        }

        val parts = mutableListOf<String>()

        if (hasRain) {
            val rainClause = buildRainClause(isCurrentlyRaining, windowHours, rainIndices)
            parts.add(rainClause)

            if (isWindy) {
                parts.add("陣風達 $gustKmh km/h 風勢較大")
            } else if (tempDropFromNow >= 4 && lowestUpcoming != null) {
                parts.add("稍後氣溫跌至 ${lowestUpcoming.temperatureC.roundToInt()}°")
            } else if (minTemp <= 16) {
                parts.add("氣溫偏涼低至 $minTemp°")
            }

            val advice = when {
                isWindy || minTemp <= 16 || tempDropFromNow >= 4 -> "出門帶遮著多件衫"
                else -> "出門記得帶遮"
            }
            parts.add(advice)

            return DailyBrief(
                sentence = parts.joinToString("，"),
                badge = if (current.condition.themeType == WeatherThemeType.STORM) "雷雨提醒" else "今日有雨",
                tone = BriefTone.RAIN,
            )
        }

        // Dry / Sunny / Cloudy / Snowy / Foggy path — NEVER mention rain or umbrella
        if (current.condition.themeType == WeatherThemeType.SNOW) {
            parts.add("今日有雪，氣溫 $minTemp°–$maxTemp°")
            if (isWindy) parts.add("陣風達 $gustKmh km/h")
            parts.add("出門注意保暖防滑")
            return DailyBrief(
                sentence = parts.joinToString("，"),
                badge = "降雪保暖",
                tone = BriefTone.COOL,
            )
        }

        val conditionLead = when (current.condition.themeType) {
            WeatherThemeType.CLEAR_DAY -> "今日大致天晴"
            WeatherThemeType.CLEAR_NIGHT -> "今晚天色清朗"
            WeatherThemeType.FOG -> "今日有霧能見度偏低"
            else -> "今日大致多雲"
        }
        parts.add("$conditionLead，氣溫 $minTemp°–$maxTemp°")

        if (hasHighUv) {
            val uvClause = buildUvClause(highUvHours, peakUv)
            parts.add(uvClause)
        } else if (isWindy) {
            parts.add("風勢較大（風速 $windKmh km/h，陣風 $gustKmh km/h）")
        } else if (tempDropFromNow >= 4 && lowestUpcoming != null) {
            parts.add("稍後氣溫跌至 ${lowestUpcoming.temperatureC.roundToInt()}°")
        } else if (tempSpread >= 7) {
            parts.add("日夜溫差達 ${tempSpread}°")
        }

        val advice = when {
            hasHighUv && maxTemp >= 30 -> "天氣炎熱記得防曬補水"
            hasHighUv -> "外出記得做好防曬"
            minTemp <= 15 || nowTemp <= 16 -> "天氣清涼記得著多件衫"
            isWindy -> "風大出門可帶件防風外套"
            tempDropFromNow >= 4 || tempSpread >= 7 -> "早晚偏涼記得帶件薄外套"
            else -> "天氣穩定舒適，適合外出活動"
        }
        parts.add(advice)

        val tone = when {
            isWindy -> BriefTone.WINDY
            hasHighUv || current.condition.themeType == WeatherThemeType.CLEAR_DAY -> BriefTone.SUNNY
            minTemp <= 16 -> BriefTone.COOL
            else -> BriefTone.MILD
        }
        val badge = when {
            hasHighUv -> "防曬提示"
            isWindy -> "大風提示"
            minTemp <= 16 -> "清涼提示"
            else -> "今日一句"
        }

        return DailyBrief(
            sentence = parts.joinToString("，"),
            badge = badge,
            tone = tone,
        )
    }

    private fun buildRainClause(
        isCurrentlyRaining: Boolean,
        windowHours: List<HourlyForecast>,
        rainIndices: List<Int>,
    ): String {
        if (isCurrentlyRaining) {
            // Find the first hour after index 0 where rain stops
            val dryAfterIdx = (1 until windowHours.size).firstOrNull { idx -> idx !in rainIndices }
            return if (dryAfterIdx != null) {
                val stopHour = formatCantoneseHour(windowHours[dryAfterIdx].timeIso)
                "現正有雨，預計${stopHour}前後漸止"
            } else {
                "現正有雨，未來數小時雨勢持續"
            }
        }

        val firstRainIdx = rainIndices.first()
        val startHour = formatCantoneseHour(windowHours[firstRainIdx].timeIso)
        // Find contiguous end of this rain spell
        var lastContiguous = firstRainIdx
        while (lastContiguous + 1 < windowHours.size && (lastContiguous + 1) in rainIndices) {
            lastContiguous++
        }
        val stopIdx = lastContiguous + 1
        return if (stopIdx < windowHours.size && lastContiguous > firstRainIdx) {
            val stopHour = formatCantoneseHour(windowHours[stopIdx].timeIso)
            "${startHour}開始落雨，大約${stopHour}轉停"
        } else {
            "${startHour}開始落雨"
        }
    }

    private fun buildUvClause(highUvHours: List<HourlyForecast>, peakUv: Double): String {
        val uvFormatted = String.format(Locale.US, "%.1f", peakUv)
        if (highUvHours.size >= 2) {
            val startLabel = formatClockHour(highUvHours.first().timeIso)
            val endLabel = formatClockHour(highUvHours.last().timeIso)
            if (startLabel.isNotBlank() && endLabel.isNotBlank() && startLabel != endLabel) {
                return "$startLabel–$endLabel UV 高達 $uvFormatted"
            }
        } else if (highUvHours.size == 1) {
            val singleLabel = formatClockHour(highUvHours.first().timeIso)
            if (singleLabel.isNotBlank()) {
                return "$singleLabel 前後 UV 達 $uvFormatted"
            }
        }
        return "今日最高 UV 達 $uvFormatted"
    }

    internal fun formatCantoneseHour(timeIso: String): String {
        val hour = parseHour(timeIso) ?: return timeIso.takeLast(5)
        return when (hour) {
            0 -> "凌晨 12 點"
            in 1..4 -> "凌晨 $hour 點"
            in 5..11 -> "朝早 $hour 點"
            12 -> "中午 12 點"
            in 13..17 -> "下晝 ${hour - 12} 點"
            else -> "夜晚 ${hour - 12} 點"
        }
    }

    internal fun formatClockHour(timeIso: String): String {
        val dt = runCatching { LocalDateTime.parse(timeIso, isoFormatter) }.getOrNull()
        return if (dt != null) {
            String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)
        } else if (timeIso.length >= 16) {
            timeIso.substring(11, 16)
        } else {
            ""
        }
    }

    private fun parseHour(timeIso: String): Int? {
        runCatching { LocalDateTime.parse(timeIso, isoFormatter) }.getOrNull()?.let { return it.hour }
        if (timeIso.length >= 13) {
            return timeIso.substring(11, 13).toIntOrNull()
        }
        return null
    }
}
