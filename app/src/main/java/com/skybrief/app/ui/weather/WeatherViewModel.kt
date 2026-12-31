package com.skybrief.app.ui.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.model.TraditionalChineseConverter
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.data.repository.CitiesStorage
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.location.DeviceLocationProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WeatherUiState(
    val selectedCity: CityLocation = PresetCities.HongKong,
    val savedCities: List<CityLocation> = PresetCities.all,
    val report: WeatherReport? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val locationStatusMessage: String? = null,
    val errorMessage: String? = null,
    val isSearchDialogOpen: Boolean = false,
    val searchQuery: String = "",
    val isSearchingCities: Boolean = false,
    val searchResults: List<CityLocation> = emptyList(),
    val searchError: String? = null,
    val scrubbedHourIndex: Int? = null,
) {
    val scrubbedHour: HourlyForecast?
        get() {
            val idx = scrubbedHourIndex ?: return null
            val list = report?.hourly ?: return null
            return list.getOrNull(idx)
        }

    val activeAtmosphere: SkyAtmosphere
        get() {
            val r = report ?: return SkyAtmosphereResolver.resolve(WeatherThemeType.CLEAR_DAY)
            val preview = scrubbedHour
            return if (preview != null) {
                SkyAtmosphereResolver.resolve(
                    themeType = preview.condition.themeType,
                    localTimeRaw = preview.timeIso,
                    sunriseLabel = r.current.sunriseTimeLabel,
                    sunsetLabel = r.current.sunsetTimeLabel,
                    isDayFallback = preview.isDay,
                )
            } else {
                SkyAtmosphereResolver.resolve(
                    themeType = r.current.condition.themeType,
                    localTimeRaw = r.updatedAtLabel,
                    sunriseLabel = r.current.sunriseTimeLabel,
                    sunsetLabel = r.current.sunsetTimeLabel,
                    isDayFallback = r.current.isDay,
                )
            }
        }
}

class WeatherViewModel(
    private val repository: WeatherRepository,
    private val locationProvider: DeviceLocationProvider? = null,
    private val citiesStorage: CitiesStorage? = null,
    private val onLocalWeatherLoaded: ((WeatherReport) -> Unit)? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(buildInitialState(locationProvider, citiesStorage))
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var searchJob: Job? = null
    private var locateJob: Job? = null

    init {
        loadWeather(_uiState.value.selectedCity, isRefresh = false)
    }

    fun hasLocationPermission(): Boolean = locationProvider?.hasLocationPermission() == true

    fun locateAndLoadGpsWeather(userInitiated: Boolean = false) {
        val provider = locationProvider ?: return
        locateJob?.cancel()
        locateJob = viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, locationStatusMessage = null) }
            val gpsCity = runCatching { provider.getCurrentGpsCity() }.getOrNull()
            if (gpsCity != null) {
                val nonGpsCities = _uiState.value.savedCities.filterNot { it.isCurrentGps }
                val updatedCities = listOf(gpsCity) + nonGpsCities
                _uiState.update {
                    it.copy(
                        savedCities = updatedCities,
                        selectedCity = gpsCity,
                        isLocating = false,
                        locationStatusMessage = null,
                        errorMessage = null,
                    )
                }
                loadWeather(gpsCity, isRefresh = false)
            } else {
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        locationStatusMessage = if (userInitiated) {
                            "無法取得 GPS 定位，請確認已開啟手機位置服務"
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    fun clearLocationStatusMessage() {
        _uiState.update { it.copy(locationStatusMessage = null) }
    }

    fun scrubToHour(index: Int) {
        val hourly = _uiState.value.report?.hourly ?: return
        if (hourly.isEmpty()) return
        val clamped = index.coerceIn(0, hourly.lastIndex)
        _uiState.update {
            it.copy(scrubbedHourIndex = if (clamped == 0) null else clamped)
        }
    }

    fun resetScrubToNow() {
        _uiState.update { it.copy(scrubbedHourIndex = null) }
    }

    fun selectCity(city: CityLocation) {
        if (city == _uiState.value.selectedCity && _uiState.value.report != null) return
        _uiState.update { it.copy(selectedCity = city, errorMessage = null, scrubbedHourIndex = null) }
        citiesStorage?.saveSelectedCity(city)
        loadWeather(city, isRefresh = false)
    }

    /**
     * Deletes a non-GPS saved city and persists the updated list.
     * Returns false when attempting to delete the GPS city or the last remaining city.
     */
    fun deleteCity(city: CityLocation): Boolean {
        if (city.isCurrentGps) return false
        val currentCities = _uiState.value.savedCities
        val updatedCities = currentCities.filterNot { existing ->
            !existing.isCurrentGps &&
                existing.name == city.name &&
                kotlin.math.abs(existing.latitude - city.latitude) < 0.01 &&
                kotlin.math.abs(existing.longitude - city.longitude) < 0.01
        }
        if (updatedCities.size == currentCities.size || updatedCities.isEmpty()) {
            return false
        }

        citiesStorage?.saveCities(updatedCities)

        val wasSelected = !(_uiState.value.selectedCity.isCurrentGps) &&
            _uiState.value.selectedCity.name == city.name &&
            kotlin.math.abs(_uiState.value.selectedCity.latitude - city.latitude) < 0.01 &&
            kotlin.math.abs(_uiState.value.selectedCity.longitude - city.longitude) < 0.01

        val nextSelected = if (wasSelected) updatedCities.first() else _uiState.value.selectedCity
        _uiState.update {
            it.copy(
                savedCities = updatedCities,
                selectedCity = nextSelected,
                scrubbedHourIndex = if (wasSelected) null else it.scrubbedHourIndex,
            )
        }
        if (wasSelected) {
            citiesStorage?.saveSelectedCity(nextSelected)
            loadWeather(nextSelected, isRefresh = false)
        }
        return true
    }

    fun refresh() {
        val current = _uiState.value.selectedCity
        if (current.isCurrentGps && hasLocationPermission()) {
            locateAndLoadGpsWeather(userInitiated = false)
        } else {
            loadWeather(current, isRefresh = true)
        }
    }

    fun openSearchDialog() {
        _uiState.update {
            it.copy(
                isSearchDialogOpen = true,
                searchQuery = "",
                searchResults = emptyList(),
                searchError = null,
                isSearchingCities = false,
            )
        }
    }

    fun closeSearchDialog() {
        searchJob?.cancel()
        _uiState.update { it.copy(isSearchDialogOpen = false) }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearchingCities = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(350)
            _uiState.update { it.copy(isSearchingCities = true, searchError = null) }
            runCatching { repository.searchCities(trimmed) }
                .onSuccess { results ->
                    _uiState.update {
                        it.copy(
                            isSearchingCities = false,
                            searchResults = results,
                            searchError = if (results.isEmpty()) "找不到符合「$trimmed」的城市" else null,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSearchingCities = false,
                            searchError = error.localizedMessage ?: "搜尋失敗，請檢查網路連線",
                        )
                    }
                }
        }
    }

    fun pickSearchedCity(city: CityLocation) {
        val tradCity = TraditionalChineseConverter.convertCity(city)
        val currentCities = _uiState.value.savedCities
        val exists = currentCities.any {
            !it.isCurrentGps &&
                it.name == tradCity.name &&
                kotlin.math.abs(it.latitude - tradCity.latitude) < 0.05 &&
                kotlin.math.abs(it.longitude - tradCity.longitude) < 0.05
        }
        val updatedCities = if (exists) {
            currentCities
        } else {
            val gpsPrefix = currentCities.filter { it.isCurrentGps }
            val rest = currentCities.filterNot { it.isCurrentGps }
            gpsPrefix + listOf(tradCity) + rest
        }

        citiesStorage?.saveCities(updatedCities)
        citiesStorage?.saveSelectedCity(tradCity)

        _uiState.update {
            it.copy(
                savedCities = updatedCities,
                selectedCity = tradCity,
                isSearchDialogOpen = false,
                errorMessage = null,
            )
        }
        loadWeather(tradCity, isRefresh = false)
    }

    private fun loadWeather(city: CityLocation, isRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.report == null,
                    isRefreshing = isRefresh || it.report != null,
                    errorMessage = null,
                )
            }
            runCatching { repository.fetchWeather(city) }
                .onSuccess { report ->
                    if (city.isCurrentGps || isHongKong(city)) {
                        onLocalWeatherLoaded?.invoke(report)
                    }
                    _uiState.update {
                        it.copy(
                            report = report,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            scrubbedHourIndex = null,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = error.localizedMessage ?: "無法取得天氣資訊，請稍後再試",
                        )
                    }
                }
        }
    }

    private fun isHongKong(city: CityLocation): Boolean {
        return kotlin.math.abs(city.latitude - PresetCities.HongKong.latitude) < 0.28 &&
            kotlin.math.abs(city.longitude - PresetCities.HongKong.longitude) < 0.28
    }

    companion object {
        private fun buildInitialState(
            locationProvider: DeviceLocationProvider?,
            citiesStorage: CitiesStorage?,
        ): WeatherUiState {
            val savedGps = runCatching { locationProvider?.loadLastSavedGpsCity() }.getOrNull()
            val storedCities = runCatching { citiesStorage?.loadSavedCities() }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: PresetCities.all
            val allCities = if (savedGps != null) listOf(savedGps) + storedCities else storedCities
            val persistedSelected = runCatching { citiesStorage?.loadSelectedCity() }.getOrNull()
            val initialSelected = savedGps
                ?: persistedSelected?.takeIf { sel ->
                    allCities.any { !it.isCurrentGps && it.name == sel.name }
                }
                ?: allCities.first()

            return WeatherUiState(
                selectedCity = initialSelected,
                savedCities = allCities,
            )
        }

        fun factory(
            repository: WeatherRepository,
            locationProvider: DeviceLocationProvider? = null,
            citiesStorage: CitiesStorage? = null,
            onLocalWeatherLoaded: ((WeatherReport) -> Unit)? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WeatherViewModel(repository, locationProvider, citiesStorage, onLocalWeatherLoaded) as T
                }
            }
    }
}
