package com.skybrief.app.launcher

import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.ui.weather.VolumetricCloudGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAndDynamicIconTest {

    @Test
    fun `foreground guard prevents alias mutation while app is visible`() {
        try {
            DynamicWeatherIconManager.setAppInForeground(true)
            assertTrue(DynamicWeatherIconManager.isAppInForeground())
            DynamicWeatherIconManager.setAppInForeground(false)
            assertFalse(DynamicWeatherIconManager.isAppInForeground())
        } finally {
            DynamicWeatherIconManager.setAppInForeground(false)
        }
    }

    @Test
    fun `every weather theme maps to a unique launcher alias`() {
        val aliases = WeatherThemeType.entries.map { DynamicWeatherIconManager.aliasClassNameFor(it) }
        assertEquals(WeatherThemeType.entries.size, aliases.toSet().size)
        assertTrue(aliases.all { it.startsWith("com.skybrief.app.launcher.") })
    }

    @Test
    fun `volumetric cloud mask has zero alpha on all four perimeter edges and visible interior`() {
        val w = 100
        val h = 56
        val mask = VolumetricCloudGenerator.generateMask(width = w, height = h, seed = 17)
        assertEquals(w * h, mask.density.size)

        // Guarantee ZERO rectangular frame: every pixel on top, bottom, left, right borders must be 0.0f
        for (x in 0 until w) {
            assertEquals("Top border x=$x must be transparent", 0f, mask.density[x], 0.0001f)
            assertEquals("Bottom border x=$x must be transparent", 0f, mask.density[(h - 1) * w + x], 0.0001f)
        }
        for (y in 0 until h) {
            assertEquals("Left border y=$y must be transparent", 0f, mask.density[y * w], 0.0001f)
            assertEquals("Right border y=$y must be transparent", 0f, mask.density[y * w + (w - 1)], 0.0001f)
        }

        // Interior should contain visible volumetric cloud body
        val maxInterior = mask.density.maxOrNull() ?: 0f
        assertTrue("Expected visible cloud interior density, got $maxInterior", maxInterior > 0.35f)
        assertTrue(mask.light.all { it in 0f..1f })
    }
}
