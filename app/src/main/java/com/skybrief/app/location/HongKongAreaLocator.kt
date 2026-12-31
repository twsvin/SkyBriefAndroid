package com.skybrief.app.location

import com.skybrief.app.data.model.CityLocation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal data class HkAreaPoint(
    val name: String,
    val district: String,
    val lat: Double,
    val lon: Double,
)

object HongKongAreaLocator {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val hkAreas: List<HkAreaPoint> = listOf(
        // Tseung Kwan O & Sai Kung
        HkAreaPoint("將軍澳", "西貢區", 22.3077, 114.2597),
        HkAreaPoint("坑口", "將軍澳 · 西貢區", 22.3156, 114.2644),
        HkAreaPoint("寶琳", "將軍澳 · 西貢區", 22.3226, 114.2581),
        HkAreaPoint("調景嶺", "將軍澳 · 西貢區", 22.3045, 114.2526),
        HkAreaPoint("日出康城", "將軍澳 · 西貢區", 22.2955, 114.2708),
        HkAreaPoint("西貢", "西貢區", 22.3814, 114.2705),
        // Kowloon
        HkAreaPoint("觀塘", "觀塘區", 22.3121, 114.2259),
        HkAreaPoint("九龍灣", "觀塘區", 22.3235, 114.2141),
        HkAreaPoint("藍田", "觀塘區", 22.3068, 114.2332),
        HkAreaPoint("啟德", "九龍城區", 22.3309, 114.1995),
        HkAreaPoint("黃大仙", "黃大仙區", 22.3418, 114.1938),
        HkAreaPoint("九龍塘", "九龍城區", 22.3369, 114.1761),
        HkAreaPoint("紅磡", "九龍城區", 22.3036, 114.1816),
        HkAreaPoint("旺角", "油尖旺區", 22.3193, 114.1694),
        HkAreaPoint("尖沙咀", "油尖旺區", 22.2988, 114.1722),
        HkAreaPoint("深水埗", "深水埗區", 22.3307, 114.1622),
        HkAreaPoint("荔枝角", "深水埗區", 22.3371, 114.1484),
        // Hong Kong Island
        HkAreaPoint("中環", "中西區", 22.2819, 114.1583),
        HkAreaPoint("堅尼地城", "中西區", 22.2814, 114.1286),
        HkAreaPoint("灣仔", "灣仔區", 22.2775, 114.1731),
        HkAreaPoint("銅鑼灣", "灣仔區", 22.2802, 114.1850),
        HkAreaPoint("北角", "東區", 22.2911, 114.2004),
        HkAreaPoint("太古", "東區", 22.2854, 114.2170),
        HkAreaPoint("柴灣", "東區", 22.2644, 114.2368),
        HkAreaPoint("香港仔", "南區", 22.2479, 114.1553),
        HkAreaPoint("赤柱", "南區", 22.2185, 114.2117),
        // New Territories
        HkAreaPoint("沙田", "沙田區", 22.3822, 114.1879),
        HkAreaPoint("大圍", "沙田區", 22.3730, 114.1786),
        HkAreaPoint("馬鞍山", "沙田區", 22.4245, 114.2314),
        HkAreaPoint("大埔", "大埔區", 22.4508, 114.1642),
        HkAreaPoint("粉嶺", "北區", 22.4922, 114.1387),
        HkAreaPoint("上水", "北區", 22.5015, 114.1277),
        HkAreaPoint("元朗", "元朗區", 22.4445, 114.0222),
        HkAreaPoint("天水圍", "元朗區", 22.4596, 114.0018),
        HkAreaPoint("屯門", "屯門區", 22.3908, 113.9726),
        HkAreaPoint("荃灣", "荃灣區", 22.3707, 114.1114),
        HkAreaPoint("葵涌", "葵青區", 22.3627, 114.1282),
        HkAreaPoint("青衣", "葵青區", 22.3529, 114.1072),
        HkAreaPoint("東涌", "離島區", 22.2892, 113.9412),
        HkAreaPoint("香港國際機場", "離島區", 22.3080, 113.9185),
        HkAreaPoint("長洲", "離島區", 22.2089, 114.0289),
    )

    private val genericNames = setOf(
        "香港",
        "香港特別行政區",
        "Hong Kong",
        "Hong Kong SAR",
        "HKSAR",
        "中國香港",
        "新界",
        "九龍",
        "香港島",
    )

    fun isInsideHongKong(lat: Double, lon: Double): Boolean {
        return lat in 22.14..22.58 && lon in 113.80..114.46
    }

    fun isGenericPlaceName(name: String?): Boolean {
        val trimmed = name?.trim().orEmpty()
        return trimmed.isEmpty() || genericNames.any { it.equals(trimmed, ignoreCase = true) }
    }

    /**
     * Resolves the closest Hong Kong district/neighbourhood name when GPS coordinates fall within Hong Kong.
     */
    fun findNearestHongKongArea(lat: Double, lon: Double): CityLocation? {
        if (!isInsideHongKong(lat, lon)) return null
        val nearest = hkAreas.minByOrNull { haversineKm(lat, lon, it.lat, it.lon) } ?: return null
        return CityLocation(
            name = nearest.name,
            region = nearest.district,
            country = "香港 · GPS",
            latitude = lat,
            longitude = lon,
            isCurrentGps = true,
        )
    }

    fun parseBigDataCloudResponse(
        jsonBody: String,
        lat: Double,
        lon: Double,
    ): CityLocation? {
        val dto = runCatching { json.decodeFromString<BigDataCloudReverseDto>(jsonBody) }.getOrNull()
            ?: return null

        val candidate = listOf(
            dto.locality,
            dto.city,
            dto.principalSubdivision,
        ).firstOrNull { !isGenericPlaceName(it) }?.trim()

        if (candidate != null) {
            val subtitleRegion = listOf(dto.city, dto.principalSubdivision)
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() && !it.equals(candidate, ignoreCase = true) }
                .orEmpty()
            val countryLabel = dto.countryName.trim().ifBlank { "GPS 定位" }
            return CityLocation(
                name = candidate,
                region = subtitleRegion,
                country = "$countryLabel · GPS",
                latitude = lat,
                longitude = lon,
                isCurrentGps = true,
            )
        }
        return findNearestHongKongArea(lat, lon)
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    @Serializable
    private data class BigDataCloudReverseDto(
        val locality: String = "",
        val city: String = "",
        val principalSubdivision: String = "",
        val countryName: String = "",
    )
}
