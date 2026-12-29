package com.glintschedule.app.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicIslandAdapterTest {

    @Test
    fun detectsMajorBrandsAndAndroid16() {
        assertEquals(IslandBrand.XIAOMI_HYPEROS, DynamicIslandAdapter.detectBrand("Xiaomi", 35))
        assertEquals(IslandBrand.XIAOMI_HYPEROS, DynamicIslandAdapter.detectBrand("Redmi", 34))
        assertEquals(IslandBrand.OPPO_COLOROS, DynamicIslandAdapter.detectBrand("OnePlus", 35))
        assertEquals(IslandBrand.VIVO_ORIGINOS, DynamicIslandAdapter.detectBrand("vivo", 35))
        assertEquals(IslandBrand.MEIZU_FLYME, DynamicIslandAdapter.detectBrand("Meizu", 34))
        assertEquals(IslandBrand.ANDROID_16, DynamicIslandAdapter.detectBrand("Google", 36))
        assertEquals(IslandBrand.STANDARD, DynamicIslandAdapter.detectBrand("Samsung", 34))
    }

    @Test
    fun shortChipTextAlwaysConcise() {
        val ongoing = DynamicIslandAdapter.formatShortChipText("高等数学与线性代数进阶", true)
        assertTrue(ongoing.length in 1..7)
        val upcoming = DynamicIslandAdapter.formatShortChipText("大学物理实验", false)
        assertTrue(upcoming.length in 1..7)
        assertTrue(upcoming.startsWith("下节"))
    }

    @Test
    fun hyperOsFocusParamIsValidJsonWithIslandAreas() {
        val raw = DynamicIslandAdapter.buildHyperOsFocusParamJson(
            title = "下节课 · 高等数学",
            subtitle = "14:00-15:40",
            shortChip = "下节高数",
            room = "教三-204",
            isOngoing = false
        )
        val root = Json.parseToJsonElement(raw).jsonObject
        val v2 = root["param_v2"]?.jsonObject
        assertNotNull(v2)
        assertNotNull(v2?.get("notifyId"))
        assertNotNull(v2?.get("timeout"))
        assertNotNull(v2?.get("filterWhenNoPermission"))
        assertEquals(DynamicIslandAdapter.PIC_KEY_ISLAND, v2?.get("tickerPic")?.toString()?.trim('"'))
        assertNotNull(v2?.get("baseInfo")?.jsonObject)
        val island = v2?.get("param_island")?.jsonObject
        assertNotNull(island)
        assertNotNull(island?.get("islandPriority"))
        assertNotNull(island?.get("bigIslandArea")?.jsonObject)
        assertNotNull(island?.get("smallIslandArea")?.jsonObject)
    }
}
