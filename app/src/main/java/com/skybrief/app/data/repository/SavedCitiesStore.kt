package com.skybrief.app.data.repository

import android.content.Context
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.model.TraditionalChineseConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class SavedCityDto(
    val name: String,
    val region: String = "",
    val country: String = "",
    val latitude: Double,
    val longitude: Double,
) {
    fun toDomain(): CityLocation = CityLocation(
        name = name,
        region = region,
        country = country,
        latitude = latitude,
        longitude = longitude,
        isCurrentGps = false,
    )

    companion object {
        fun fromDomain(city: CityLocation): SavedCityDto = SavedCityDto(
            name = city.name,
            region = city.region,
            country = city.country,
            latitude = city.latitude,
            longitude = city.longitude,
        )
    }
}

interface CitiesStorage {
    fun loadSavedCities(): List<CityLocation>
    fun saveCities(cities: List<CityLocation>)
    fun loadSelectedCity(): CityLocation?
    fun saveSelectedCity(city: CityLocation)
}

/**
 * Persists user's saved city list & selected city in SharedPreferences,
 * automatically migrating any legacy Simplified Chinese names to Traditional Chinese on load.
 * Every operation is safely wrapped in runCatching so corrupt or legacy data never crashes startup.
 */
class SavedCitiesStore(
    context: Context,
) : CitiesStorage {
    private val appContext = context.applicationContext

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    override fun loadSavedCities(): List<CityLocation> {
        return runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_CITIES_JSON, null)
            if (raw.isNullOrBlank()) {
                return@runCatching PresetCities.all
            }
            val parsed = json.decodeFromString<List<SavedCityDto>>(raw)
                .map { it.toDomain() }
            if (parsed.isEmpty()) {
                return@runCatching PresetCities.all
            }

            // Automatic one-time migration: convert any saved Simplified city names to Traditional
            var migrated = false
            val converted = parsed.map { city ->
                val trad = TraditionalChineseConverter.convertCity(city)
                if (trad != city) migrated = true
                trad
            }
            if (migrated) {
                saveCities(converted)
            }
            converted
        }.getOrDefault(PresetCities.all)
    }

    override fun saveCities(cities: List<CityLocation>) {
        runCatching {
            val nonGps = cities
                .filterNot { it.isCurrentGps }
                .map { TraditionalChineseConverter.convertCity(it) }
            val encoded = json.encodeToString(nonGps.map { SavedCityDto.fromDomain(it) })
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_CITIES_JSON, encoded).apply()
        }
    }

    override fun loadSelectedCity(): CityLocation? {
        return runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_SELECTED_CITY_JSON, null) ?: return@runCatching null
            val parsed = json.decodeFromString<SavedCityDto>(raw).toDomain()
            val converted = TraditionalChineseConverter.convertCity(parsed)
            if (converted != parsed) {
                saveSelectedCity(converted)
            }
            converted
        }.getOrNull()
    }

    override fun saveSelectedCity(city: CityLocation) {
        if (city.isCurrentGps) return
        runCatching {
            val converted = TraditionalChineseConverter.convertCity(city)
            val encoded = json.encodeToString(SavedCityDto.fromDomain(converted))
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_SELECTED_CITY_JSON, encoded).apply()
        }
    }

    companion object {
        const val PREFS_NAME = "skybrief_saved_cities"
        const val KEY_CITIES_JSON = "saved_cities_json"
        const val KEY_SELECTED_CITY_JSON = "selected_city_json"
    }
}
