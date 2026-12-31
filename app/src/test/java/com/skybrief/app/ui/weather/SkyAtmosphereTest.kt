package com.skybrief.app.ui.weather

import com.skybrief.app.data.model.WeatherThemeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyAtmosphereTest {

    @Test
    fun `resolves dawn, day, dusk, and night phases accurately from local time and sunrise sunset`() {
        assertEquals(
            SkyTimePhase.DAWN,
            SkyAtmosphereResolver.resolveTimePhase("2026-06-15T06:30", "06:45", "18:10", isDayFallback = true),
        )
        assertEquals(
            SkyTimePhase.DAY,
            SkyAtmosphereResolver.resolveTimePhase("2026-06-15T13:00", "06:45", "18:10", isDayFallback = true),
        )
        assertEquals(
            SkyTimePhase.DUSK,
            SkyAtmosphereResolver.resolveTimePhase("2026-06-15T18:00", "06:45", "18:10", isDayFallback = true),
        )
        assertEquals(
            SkyTimePhase.NIGHT,
            SkyAtmosphereResolver.resolveTimePhase("2026-06-15T22:00", "06:45", "18:10", isDayFallback = false),
        )
    }

    @Test
    fun `dynamic accent and sky colors switch distinctively for sunny, rain, and night`() {
        val sunny = SkyAtmosphereResolver.resolve(
            themeType = WeatherThemeType.CLEAR_DAY,
            localTimeRaw = "2026-06-15T13:00",
            sunriseLabel = "06:45",
            sunsetLabel = "18:10",
            isDayFallback = true,
        )
        val rain = SkyAtmosphereResolver.resolve(
            themeType = WeatherThemeType.RAIN,
            localTimeRaw = "2026-06-15T15:00",
            sunriseLabel = "06:45",
            sunsetLabel = "18:10",
            isDayFallback = true,
        )
        val night = SkyAtmosphereResolver.resolve(
            themeType = WeatherThemeType.CLEAR_NIGHT,
            localTimeRaw = "2026-06-15T22:00",
            sunriseLabel = "06:45",
            sunsetLabel = "18:10",
            isDayFallback = false,
        )

        assertEquals(SkyTimePhase.DAY, sunny.timePhase)
        assertEquals(SkyTimePhase.DAY, rain.timePhase)
        assertEquals(SkyTimePhase.NIGHT, night.timePhase)

        // Warm gold for sunny (red > blue), cool blue for rain (blue > red), violet-indigo for night
        assertTrue("Sunny accent should be warm gold", sunny.accent.red > sunny.accent.blue)
        assertTrue("Rain accent should be cool slate-blue", rain.accent.blue > rain.accent.red)
        assertTrue("Night accent should be deep indigo-violet", night.accent.blue > night.accent.green)

        assertNotEquals(sunny.accent, rain.accent)
        assertNotEquals(rain.accent, night.accent)
        assertNotEquals(sunny.skyTop, rain.skyTop)
        assertNotEquals(rain.skyTop, night.skyTop)
    }

    @Test
    fun `adaptive contrast scrim guarantees readable white text over bright and dark skies`() {
        val times = listOf(
            "2026-06-15T06:45" to true,  // DAWN
            "2026-06-15T13:00" to true,  // DAY
            "2026-06-15T18:00" to true,  // DUSK
            "2026-06-15T22:00" to false, // NIGHT
        )
        for (theme in WeatherThemeType.entries) {
            for ((time, isDay) in times) {
                val atmo = SkyAtmosphereResolver.resolve(
                    themeType = theme,
                    localTimeRaw = time,
                    sunriseLabel = "06:45",
                    sunsetLabel = "18:10",
                    isDayFallback = isDay,
                )
                // Hero text sits over skyTop/skyMid with scrimTopAlpha applied
                val ratioTop = SkyAtmosphereResolver.contrastRatioOverScrim(atmo.skyTop, atmo.scrimTopAlpha)
                val ratioBottom = SkyAtmosphereResolver.contrastRatioOverScrim(atmo.skyBottom, atmo.scrimBottomAlpha)
                assertTrue(
                    "Contrast ratio too low for $theme @ $time: top=$ratioTop",
                    ratioTop >= 4.5f,
                )
                assertTrue(
                    "Bottom contrast ratio too low for $theme @ $time: bottom=$ratioBottom",
                    ratioBottom >= 4.5f,
                )
            }
        }
    }
}
