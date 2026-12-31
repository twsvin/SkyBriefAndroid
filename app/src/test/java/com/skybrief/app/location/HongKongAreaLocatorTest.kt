package com.skybrief.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HongKongAreaLocatorTest {

    @Test
    fun `resolves Tseung Kwan O coordinates accurately`() {
        val area = HongKongAreaLocator.findNearestHongKongArea(22.3075, 114.2601)
        assertNotNull(area)
        assertEquals("將軍澳", area?.name)
        assertEquals("西貢區", area?.region)
        assertTrue(area?.isCurrentGps == true)
    }

    @Test
    fun `resolves Sha Tin and Mong Kok coordinates accurately`() {
        assertEquals("沙田", HongKongAreaLocator.findNearestHongKongArea(22.3820, 114.1880)?.name)
        assertEquals("旺角", HongKongAreaLocator.findNearestHongKongArea(22.3190, 114.1690)?.name)
        assertNull(HongKongAreaLocator.findNearestHongKongArea(35.6762, 139.6503)) // Tokyo
    }

    @Test
    fun `parses BigDataCloud response and falls back to HK district when generic`() {
        val specificJson = """
            {"locality": "將軍澳", "city": "西貢區", "principalSubdivision": "香港", "countryName": "香港"}
        """.trimIndent()
        val parsedSpecific = HongKongAreaLocator.parseBigDataCloudResponse(specificJson, 22.3077, 114.2597)
        assertEquals("將軍澳", parsedSpecific?.name)

        val genericJson = """
            {"locality": "香港", "city": "香港", "principalSubdivision": "香港", "countryName": "香港"}
        """.trimIndent()
        val parsedFallback = HongKongAreaLocator.parseBigDataCloudResponse(genericJson, 22.3077, 114.2597)
        assertEquals("將軍澳", parsedFallback?.name)
    }
}
