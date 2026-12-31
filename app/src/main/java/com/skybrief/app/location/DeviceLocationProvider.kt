package com.skybrief.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.skybrief.app.data.model.CityLocation
import com.skybrief.app.data.model.TraditionalChineseConverter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

class DeviceLocationProvider(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val appContext = context.applicationContext

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun loadLastSavedGpsCity(): CityLocation? {
        return runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.contains(KEY_LAT) || !prefs.contains(KEY_LON)) return@runCatching null
            val name = prefs.getString(KEY_NAME, null) ?: return@runCatching null
            val lat = Double.fromBits(prefs.getLong(KEY_LAT, 0L))
            val lon = Double.fromBits(prefs.getLong(KEY_LON, 0L))
            if (lat == 0.0 && lon == 0.0) return@runCatching null
            val raw = CityLocation(
                name = name,
                region = prefs.getString(KEY_REGION, "") ?: "",
                country = prefs.getString(KEY_COUNTRY, "GPS 定位") ?: "GPS 定位",
                latitude = lat,
                longitude = lon,
                isCurrentGps = true,
            )
            val converted = TraditionalChineseConverter.convertCity(raw)
            if (converted != raw) {
                saveLastGpsCity(converted)
            }
            converted
        }.getOrNull()
    }

    private fun saveLastGpsCity(city: CityLocation) {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_NAME, city.name)
            .putString(KEY_REGION, city.region)
            .putString(KEY_COUNTRY, city.country)
            .putLong(KEY_LAT, city.latitude.toBits())
            .putLong(KEY_LON, city.longitude.toBits())
            .apply()
    }

    suspend fun getCurrentGpsCity(): CityLocation? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission()) return@withContext null

        val location = fetchBestLocation() ?: return@withContext null
        val lat = location.latitude
        val lon = location.longitude

        val resolved = TraditionalChineseConverter.convertCity(resolveDistrictName(lat, lon))
        saveLastGpsCity(resolved)
        resolved
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchBestLocation(): Location? {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                lm.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        // First try to obtain a fresh live fix within 6 seconds
        for (provider in providers) {
            val fresh = requestFreshFix(lm, provider, timeoutMs = 4500L)
            if (fresh != null) return fresh
        }

        // Fallback: pick the freshest/most accurate last known location across all providers
        val candidates = lm.getProviders(true).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }
        return candidates.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshFix(
        lm: LocationManager,
        provider: String,
        timeoutMs: Long,
    ): Location? = withTimeoutOrNull(timeoutMs) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(
                        provider,
                        signal,
                        appContext.mainExecutor,
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            suspendCancellableCoroutine { cont ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        lm.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }
                }
                cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                runCatching {
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private suspend fun resolveDistrictName(lat: Double, lon: Double): CityLocation {
        // Layer 1: Android Geocoder (zh-HK) prioritizing subLocality (e.g. 將軍澳)
        val geocoded = reverseGeocodeWithAndroid(lat, lon)
        if (geocoded != null && !HongKongAreaLocator.isGenericPlaceName(geocoded.name)) {
            return geocoded
        }

        // Layer 2: BigDataCloud free reverse geocoding API (zh-Hant)
        val webGeocoded = reverseGeocodeWithBigDataCloud(lat, lon)
        if (webGeocoded != null && !HongKongAreaLocator.isGenericPlaceName(webGeocoded.name)) {
            return webGeocoded
        }

        // Layer 3: Precision Hong Kong neighbourhood lookup table (將軍澳, 沙田, 旺角, etc.)
        HongKongAreaLocator.findNearestHongKongArea(lat, lon)?.let { return it }

        // Final fallback outside HK
        return geocoded ?: CityLocation(
            name = "目前位置",
            region = String.format(Locale.US, "%.3f, %.3f", lat, lon),
            country = "GPS 定位",
            latitude = lat,
            longitude = lon,
            isCurrentGps = true,
        )
    }

    private suspend fun reverseGeocodeWithAndroid(lat: Double, lon: Double): CityLocation? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale("zh", "HK"))
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(3000L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(lat, lon, 3) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lon, 3).orEmpty() }.getOrDefault(emptyList())
        }

        val addr = addresses.firstOrNull() ?: return null
        val primary = listOf(
            addr.subLocality,
            addr.locality,
            addr.subAdminArea,
            addr.thoroughfare,
            addr.adminArea,
        ).firstOrNull { !HongKongAreaLocator.isGenericPlaceName(it) }?.trim()

        // If inside Hong Kong and Geocoder only gave a street name or generic name, prefer HK area name
        if (primary == null) {
            return HongKongAreaLocator.findNearestHongKongArea(lat, lon)
        }

        val region = listOf(addr.subAdminArea, addr.locality, addr.adminArea)
            .mapNotNull { it?.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
            .orEmpty()
        val country = addr.countryName?.trim().orEmpty().ifBlank { "香港" }

        return CityLocation(
            name = primary,
            region = region,
            country = "$country · GPS",
            latitude = lat,
            longitude = lon,
            isCurrentGps = true,
        )
    }

    private fun reverseGeocodeWithBigDataCloud(lat: Double, lon: Double): CityLocation? {
        return runCatching {
            val url = "https://api.bigdatacloud.net/data/reverse-geocode-client".toHttpUrl().newBuilder()
                .addQueryParameter("latitude", String.format(Locale.US, "%.5f", lat))
                .addQueryParameter("longitude", String.format(Locale.US, "%.5f", lon))
                .addQueryParameter("localityLanguage", "zh-Hant")
                .build()
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                HongKongAreaLocator.parseBigDataCloudResponse(body, lat, lon)
            }
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "skybrief_gps_location"
        private const val KEY_NAME = "gps_name"
        private const val KEY_REGION = "gps_region"
        private const val KEY_COUNTRY = "gps_country"
        private const val KEY_LAT = "gps_lat_bits"
        private const val KEY_LON = "gps_lon_bits"
    }
}
