package com.nutrilens.engine

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FoodStandardExtrasTest {

    private val extra = FoodStandard(
        code = "GB/T 19266",
        year = "2008",
        title = "地理标志产品 五常大米",
        category = "主食",
        kind = "推荐性国家标准",
        scope = "五常大米的地理标志产品要求。",
        keyPoints = listOf("限定产区为黑龙江省五常市", "直链淀粉 15%–20%"),
        pending = "由 AI 联网补充"
    )

    @AfterEach
    fun tearDown() = FoodStandardLibrary.setExtras(emptyList())

    @Test
    fun extrasParticipateInLookupAndSearch() {
        val before = FoodStandardLibrary.all.size
        FoodStandardLibrary.setExtras(listOf(extra))
        assertEquals(before + 1, FoodStandardLibrary.all.size)
        assertNotNull(FoodStandardLibrary.byCode("gbt 19266"))
        assertTrue(FoodStandardLibrary.search("五常").any { it.code == "GB/T 19266" })
        assertTrue(FoodStandardLibrary.isExtra("GB/T 19266"))
        assertFalse(FoodStandardLibrary.isExtra("GB 25190"))
    }

    @Test
    fun extrasCanBeReplacedAndCleared() {
        FoodStandardLibrary.setExtras(listOf(extra))
        FoodStandardLibrary.setExtras(emptyList())
        assertEquals(null, FoodStandardLibrary.byCode("GB/T 19266"))
        assertFalse(FoodStandardLibrary.isExtra("GB/T 19266"))
    }

    @Test
    fun validatesStandardCodes() {
        assertTrue(FoodStandardLibrary.isValidCode("GB 25190"))
        assertTrue(FoodStandardLibrary.isValidCode("GB/T 1354-2018"))
        assertTrue(FoodStandardLibrary.isValidCode("DBS52/056"))
        assertFalse(FoodStandardLibrary.isValidCode("随便写的"))
    }
}
