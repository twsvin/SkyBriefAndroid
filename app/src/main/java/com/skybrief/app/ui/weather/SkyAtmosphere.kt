package com.skybrief.app.ui.weather

import androidx.compose.ui.graphics.Color
import com.skybrief.app.data.model.WeatherThemeType
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.pow

enum class SkyTimePhase {
    DAWN,
    DAY,
    DUSK,
    NIGHT,
}

data class SkyAtmosphere(
    val themeType: WeatherThemeType,
    val timePhase: SkyTimePhase,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val scrimTopAlpha: Float,
    val scrimMidAlpha: Float,
    val scrimBottomAlpha: Float,
    val isBrightSky: Boolean,
)

object SkyAtmosphereResolver {
    private val isoFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private val spaceFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val hmFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseMinutesOfDay(rawTime: String?): Int? {
        if (rawTime.isNullOrBlank()) return null
        val trimmed = rawTime.trim()
        runCatching { LocalDateTime.parse(trimmed, isoFormatter) }.getOrNull()?.let {
            return it.hour * 60 + it.minute
        }
        runCatching { LocalDateTime.parse(trimmed, spaceFormatter) }.getOrNull()?.let {
            return it.hour * 60 + it.minute
        }
        runCatching { LocalTime.parse(trimmed, hmFormatter) }.getOrNull()?.let {
            return it.hour * 60 + it.minute
        }
        if (trimmed.length >= 16 && (trimmed[10] == 'T' || trimmed[10] == ' ')) {
            val hhmm = trimmed.substring(11, 16)
            runCatching { LocalTime.parse(hhmm, hmFormatter) }.getOrNull()?.let {
                return it.hour * 60 + it.minute
            }
        }
        return null
    }

    fun resolveTimePhase(
        localTimeRaw: String?,
        sunriseLabel: String?,
        sunsetLabel: String?,
        isDayFallback: Boolean,
    ): SkyTimePhase {
        val nowMins = parseMinutesOfDay(localTimeRaw)
        val sunriseMins = parseMinutesOfDay(sunriseLabel)
        val sunsetMins = parseMinutesOfDay(sunsetLabel)

        if (nowMins != null && sunriseMins != null && sunsetMins != null) {
            return when {
                nowMins in (sunriseMins - 45)..(sunriseMins + 60) -> SkyTimePhase.DAWN
                nowMins in (sunsetMins - 60)..(sunsetMins + 45) -> SkyTimePhase.DUSK
                nowMins in (sunriseMins + 61) until (sunsetMins - 60) -> SkyTimePhase.DAY
                else -> SkyTimePhase.NIGHT
            }
        }

        if (nowMins != null) {
            val hour = nowMins / 60
            return when {
                hour in 5..6 -> SkyTimePhase.DAWN
                hour in 7..16 -> SkyTimePhase.DAY
                hour in 17..18 -> SkyTimePhase.DUSK
                else -> SkyTimePhase.NIGHT
            }
        }

        return if (isDayFallback) SkyTimePhase.DAY else SkyTimePhase.NIGHT
    }

    fun resolve(
        themeType: WeatherThemeType,
        localTimeRaw: String? = null,
        sunriseLabel: String? = null,
        sunsetLabel: String? = null,
        isDayFallback: Boolean = themeType != WeatherThemeType.CLEAR_NIGHT,
    ): SkyAtmosphere {
        val rawPhase = resolveTimePhase(
            localTimeRaw = localTimeRaw,
            sunriseLabel = sunriseLabel,
            sunsetLabel = sunsetLabel,
            isDayFallback = isDayFallback,
        )
        val timePhase = when {
            themeType == WeatherThemeType.CLEAR_NIGHT -> SkyTimePhase.NIGHT
            !isDayFallback && rawPhase == SkyTimePhase.DAY -> SkyTimePhase.NIGHT
            else -> rawPhase
        }

        val (top, mid, bottom) = skyGradientFor(themeType, timePhase)
        val (accent, accentSoft, onAccent) = accentColorsFor(themeType, timePhase)

        // Automatically compute perceived brightness to adapt protective contrast scrim
        val avgLum = (relativeLuminance(top) * 0.40f + relativeLuminance(mid) * 0.40f + relativeLuminance(bottom) * 0.20f)
        val isBright = avgLum >= 0.26f
        val scrimTop = when {
            avgLum >= 0.36f -> 0.34f
            avgLum >= 0.26f -> 0.24f
            else -> 0.14f
        }
        val scrimMid = when {
            avgLum >= 0.36f -> 0.18f
            avgLum >= 0.26f -> 0.10f
            else -> 0.04f
        }
        val scrimBottom = when {
            avgLum >= 0.36f -> 0.56f
            avgLum >= 0.26f -> 0.48f
            else -> 0.40f
        }

        return SkyAtmosphere(
            themeType = themeType,
            timePhase = timePhase,
            skyTop = top,
            skyMid = mid,
            skyBottom = bottom,
            accent = accent,
            accentSoft = accentSoft,
            onAccent = onAccent,
            scrimTopAlpha = scrimTop,
            scrimMidAlpha = scrimMid,
            scrimBottomAlpha = scrimBottom,
            isBrightSky = isBright,
        )
    }

    fun skyRibbonColors(themeType: WeatherThemeType): List<Color> = when (themeType) {
        WeatherThemeType.CLEAR_DAY -> listOf(Color(0xFF0E64C7), Color(0xFF3FA0F2), Color(0xFFF6C667))
        WeatherThemeType.CLEAR_NIGHT -> listOf(Color(0xFF0A1128), Color(0xFF1F2F63), Color(0xFF4C3F8C))
        WeatherThemeType.CLOUDY -> listOf(Color(0xFF33577F), Color(0xFF6085AC), Color(0xFF9BB4CC))
        WeatherThemeType.RAIN -> listOf(Color(0xFF162B44), Color(0xFF2B4D70), Color(0xFF4F7496))
        WeatherThemeType.STORM -> listOf(Color(0xFF151232), Color(0xFF2E2464), Color(0xFF564091))
        WeatherThemeType.FOG -> listOf(Color(0xFF48586B), Color(0xFF728397), Color(0xFFA2B1C0))
        WeatherThemeType.SNOW -> listOf(Color(0xFF2B5282), Color(0xFF5C8BBD), Color(0xFFA6CBE8))
    }

    private fun skyGradientFor(
        themeType: WeatherThemeType,
        timePhase: SkyTimePhase,
    ): Triple<Color, Color, Color> {
        if (timePhase == SkyTimePhase.NIGHT) {
            return when (themeType) {
                WeatherThemeType.STORM -> Triple(Color(0xFF0A091B), Color(0xFF1A143D), Color(0xFF2F215E))
                WeatherThemeType.RAIN -> Triple(Color(0xFF0B1526), Color(0xFF162840), Color(0xFF27405D))
                WeatherThemeType.CLOUDY -> Triple(Color(0xFF0D172E), Color(0xFF1B2C4E), Color(0xFF2F456E))
                WeatherThemeType.FOG -> Triple(Color(0xFF1A2433), Color(0xFF2B394D), Color(0xFF415268))
                WeatherThemeType.SNOW -> Triple(Color(0xFF0E1D3B), Color(0xFF1D3561), Color(0xFF355485))
                else -> Triple(Color(0xFF060B1E), Color(0xFF121F4A), Color(0xFF282D69))
            }
        }

        if (timePhase == SkyTimePhase.DAWN) {
            return when (themeType) {
                WeatherThemeType.RAIN, WeatherThemeType.STORM ->
                    Triple(Color(0xFF1D2944), Color(0xFF474E6E), Color(0xFF8C6B73))
                WeatherThemeType.CLOUDY, WeatherThemeType.FOG ->
                    Triple(Color(0xFF2B416B), Color(0xFF6B6E94), Color(0xFFC78F7E))
                else ->
                    Triple(Color(0xFF1B3A75), Color(0xFF6E6B9E), Color(0xFFE89B72))
            }
        }

        if (timePhase == SkyTimePhase.DUSK) {
            return when (themeType) {
                WeatherThemeType.RAIN, WeatherThemeType.STORM ->
                    Triple(Color(0xFF18223C), Color(0xFF3C3C63), Color(0xFF7D5367))
                WeatherThemeType.CLOUDY, WeatherThemeType.FOG ->
                    Triple(Color(0xFF23345C), Color(0xFF6A567A), Color(0xFFC87D64))
                else ->
                    Triple(Color(0xFF14295C), Color(0xFF6D487B), Color(0xFFE47E52))
            }
        }

        // Daytime palettes
        return when (themeType) {
            WeatherThemeType.CLEAR_DAY -> Triple(Color(0xFF0A4EB3), Color(0xFF1F7AD8), Color(0xFF5CB8F0))
            WeatherThemeType.CLEAR_NIGHT -> Triple(Color(0xFF060B1E), Color(0xFF121F4A), Color(0xFF282D69))
            WeatherThemeType.CLOUDY -> Triple(Color(0xFF274B78), Color(0xFF49709D), Color(0xFF7FA2C0))
            WeatherThemeType.RAIN -> Triple(Color(0xFF15263B), Color(0xFF25415E), Color(0xFF3F6180))
            WeatherThemeType.SNOW -> Triple(Color(0xFF294C7C), Color(0xFF4E7AA8), Color(0xFF88B0D6))
            WeatherThemeType.STORM -> Triple(Color(0xFF110F29), Color(0xFF231D4F), Color(0xFF3D2A6B))
            WeatherThemeType.FOG -> Triple(Color(0xFF415163), Color(0xFF64768A), Color(0xFF8E9FB1))
        }
    }

    private fun accentColorsFor(
        themeType: WeatherThemeType,
        timePhase: SkyTimePhase,
    ): Triple<Color, Color, Color> {
        // Night & Storm -> Deep Indigo / Violet luminous accent
        if (timePhase == SkyTimePhase.NIGHT || themeType == WeatherThemeType.CLEAR_NIGHT) {
            return Triple(
                Color(0xFFA78BFA), // Luminous violet-indigo
                Color(0xFF818CF8).copy(alpha = 0.28f),
                Color(0xFF130B2E),
            )
        }
        if (themeType == WeatherThemeType.STORM) {
            return Triple(
                Color(0xFFC4B5FD),
                Color(0xFF8B5CF6).copy(alpha = 0.30f),
                Color(0xFF1A1038),
            )
        }
        // Rain / Cloudy / Fog / Snow -> Cool Slate-Blue accent
        if (themeType == WeatherThemeType.RAIN || themeType == WeatherThemeType.FOG) {
            return Triple(
                Color(0xFF7CC4FA), // Cool rain slate-blue
                Color(0xFF38BDF8).copy(alpha = 0.26f),
                Color(0xFF082038),
            )
        }
        if (themeType == WeatherThemeType.SNOW) {
            return Triple(
                Color(0xFFA5F3FC),
                Color(0xFF67E8F9).copy(alpha = 0.26f),
                Color(0xFF082838),
            )
        }
        if (themeType == WeatherThemeType.CLOUDY && timePhase == SkyTimePhase.DAY) {
            return Triple(
                Color(0xFF93C5FD),
                Color(0xFF60A5FA).copy(alpha = 0.26f),
                Color(0xFF0B2242),
            )
        }
        // Clear Day / Dawn / Dusk -> Warm Gold / Amber accent
        return when (timePhase) {
            SkyTimePhase.DAWN -> Triple(
                Color(0xFFFDBA74), // Warm rose-gold
                Color(0xFFFB923C).copy(alpha = 0.28f),
                Color(0xFF351904),
            )
            SkyTimePhase.DUSK -> Triple(
                Color(0xFFFFA96B), // Warm dusk amber-gold
                Color(0xFFF97316).copy(alpha = 0.28f),
                Color(0xFF381605),
            )
            else -> Triple(
                Color(0xFFFFD166), // Warm sun gold
                Color(0xFFF59E0B).copy(alpha = 0.28f),
                Color(0xFF332100),
            )
        }
    }

    internal fun relativeLuminance(color: Color): Float {
        fun channel(c: Float): Float =
            if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }

    /**
     * WCAG contrast ratio between foreground (usually white) and effective background after scrim.
     */
    internal fun contrastRatioOverScrim(bgColor: Color, scrimAlpha: Float, fg: Color = Color.White): Float {
        val blended = Color(
            red = bgColor.red * (1f - scrimAlpha),
            green = bgColor.green * (1f - scrimAlpha),
            blue = bgColor.blue * (1f - scrimAlpha),
            alpha = 1f,
        )
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(blended)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
