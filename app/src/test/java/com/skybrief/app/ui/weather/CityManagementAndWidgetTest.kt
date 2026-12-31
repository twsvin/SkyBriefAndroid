package com.skybrief.app.ui.weather

import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.TraditionalChineseConverter
import com.skybrief.app.data.network.WeatherParser
import com.skybrief.app.data.repository.CitiesStorage
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.widget.HkWeatherWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CityManagementAndWidgetTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `traditional chinese converter converts foreign and mainland city names cleanly`() {
        assertEquals("赫爾辛基", TraditionalChineseConverter.toTraditional("赫尔辛基"))
        assertEquals("奧斯陸", TraditionalChineseConverter.toTraditional("奥斯陆"))
        assertEquals("芬蘭", TraditionalChineseConverter.toTraditional("芬兰"))
        assertEquals("新地區", TraditionalChineseConverter.toTraditional("新地区"))
        assertEquals("廣州", TraditionalChineseConverter.toTraditional("广州"))
        assertEquals("重慶", TraditionalChineseConverter.toTraditional("重庆"))
        assertEquals("澳門", TraditionalChineseConverter.toTraditional("澳门"))
        assertEquals("蘇黎世", TraditionalChineseConverter.toTraditional("苏黎世"))
        assertEquals("烏魯木齊", TraditionalChineseConverter.toTraditional("乌鲁木齐"))
        assertEquals("溫哥華", TraditionalChineseConverter.toTraditional("温哥华"))
    }

    @Test
    fun `geocoding parser outputs Traditional Chinese for Open-Meteo Simplified responses`() {
        val sampleJson = """
            {
              "results": [
                {"name": "赫尔辛基", "latitude": 60.16952, "longitude": 24.93545, "country": "芬兰", "admin1": "新地区"},
                {"name": "奥斯陆", "latitude": 59.91273, "longitude": 10.74609, "country": "挪威", "admin1": "Oslo County"}
              ]
            }
        """.trimIndent()

        val results = WeatherParser.parseGeocoding(sampleJson)
        assertEquals(2, results.size)
        assertEquals("赫爾辛基", results[0].name)
        assertEquals("芬蘭", results[0].country)
        assertEquals("新地區", results[0].region)
        assertEquals("奧斯陸", results[1].name)
        assertEquals("挪威", results[1].country)
    }

    @Test
    fun `saved cities auto-migrate to Traditional, delete persists, and GPS city cannot be deleted`() {
        val storage = object : CitiesStorage {
            private var stored: List<CityLocation> = listOf(
                CityLocation("赫尔辛基", "新地区", "芬兰", 60.1695, 24.9355),
                CityLocation("奥斯陆", "", "挪威", 59.9127, 10.7461),
                CityLocation("香港", "香港特別行政區", "中國香港", 22.3193, 114.1694),
            )
            private var selected: CityLocation? = null

            override fun loadSavedCities(): List<CityLocation> {
                stored = stored.map { TraditionalChineseConverter.convertCity(it) }
                return stored
            }

            override fun saveCities(cities: List<CityLocation>) {
                stored = cities.filterNot { it.isCurrentGps }
                    .map { TraditionalChineseConverter.convertCity(it) }
            }

            override fun loadSelectedCity(): CityLocation? = selected
            override fun saveSelectedCity(city: CityLocation) {
                if (!city.isCurrentGps) selected = TraditionalChineseConverter.convertCity(city)
            }
        }

        val repo = WeatherRepository(OkHttpClient())
        val vm = WeatherViewModel(repository = repo, citiesStorage = storage)

        // Legacy Simplified cities migrated to Traditional automatically on launch
        val names = vm.uiState.value.savedCities.map { it.name }
        assertTrue(names.contains("赫爾辛基"))
        assertTrue(names.contains("奧斯陸"))
        assertFalse(names.contains("赫尔辛基"))
        assertFalse(names.contains("奥斯陆"))

        // Delete a user city -> removed immediately & persisted
        val helsinki = vm.uiState.value.savedCities.first { it.name == "赫爾辛基" }
        assertTrue(vm.deleteCity(helsinki))
        assertFalse(vm.uiState.value.savedCities.any { it.name == "赫爾辛基" })

        // Reopen app (new ViewModel reading same storage) -> deleted city stays gone!
        val vmReopened = WeatherViewModel(repository = repo, citiesStorage = storage)
        assertFalse(vmReopened.uiState.value.savedCities.any { it.name == "赫爾辛基" })
        assertTrue(vmReopened.uiState.value.savedCities.any { it.name == "奧斯陸" })

        // GPS city strictly cannot be deleted
        val gpsCity = CityLocation("將軍澳", "西貢區", "香港 · GPS", 22.3077, 114.2597, isCurrentGps = true)
        assertFalse(vmReopened.deleteCity(gpsCity))
    }

    @Test
    fun `widget selects compact layout for 1-row heights and full layout for larger sizes`() {
        assertTrue(HkWeatherWidgetProvider.shouldUseCompactLayout(50))
        assertTrue(HkWeatherWidgetProvider.shouldUseCompactLayout(60))
        assertTrue(HkWeatherWidgetProvider.shouldUseCompactLayout(88))
        assertTrue(HkWeatherWidgetProvider.shouldUseCompactLayout(111))
        assertFalse(HkWeatherWidgetProvider.shouldUseCompactLayout(112))
        assertFalse(HkWeatherWidgetProvider.shouldUseCompactLayout(140))
        assertFalse(HkWeatherWidgetProvider.shouldUseCompactLayout(180))
    }
}
