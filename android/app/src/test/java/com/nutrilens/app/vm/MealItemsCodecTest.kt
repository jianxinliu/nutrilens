package com.nutrilens.app.vm

import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 覆盖「保存写 itemsJson → 再编辑回填」这条 ViewModel 关键路径。 */
class MealItemsCodecTest {

    private fun sampleFood() = MealLog.foods.first()

    @Test
    fun roundTripPreservesFoodsUnmatchedAndRaw() {
        val food = sampleFood()
        val foods = listOf(
            MealFoodEntry(food, PortionTier.LARGE, 0.82, "表面油光，疑似煎制"),
            MealFoodEntry(MealLog.foods[1], PortionTier.SMALL, 0.4, "")
        )
        val json = MealItemsCodec.encode(foods, listOf("未知菜A", "未知菜B"), "{\"raw\":1}")

        val decoded = MealItemsCodec.decode(json)

        assertEquals(2, decoded.foods.size)
        assertEquals(food.id, decoded.foods[0].food.id)
        assertEquals(PortionTier.LARGE, decoded.foods[0].tier)
        assertEquals(0.82, decoded.foods[0].confidence, 1e-9)
        assertEquals("表面油光，疑似煎制", decoded.foods[0].evidence)
        assertEquals(PortionTier.SMALL, decoded.foods[1].tier)
        assertEquals(listOf("未知菜A", "未知菜B"), decoded.unmatchedNames)
        assertEquals("{\"raw\":1}", decoded.rawJson)
    }

    @Test
    fun unknownFoodIdIsDropped() {
        val json = "{\"items\":[{\"foodId\":\"__no_such_food__\",\"tier\":\"MEDIUM\"}],\"unmatchedNames\":[],\"rawJson\":\"\"}"
        val decoded = MealItemsCodec.decode(json)
        assertTrue(decoded.foods.isEmpty())
    }

    @Test
    fun invalidTierFallsBackToMediumAndConfidenceDefaultsToOne() {
        val food = sampleFood()
        val json = "{\"items\":[{\"foodId\":\"${food.id}\",\"tier\":\"HUGE\"}],\"unmatchedNames\":[],\"rawJson\":\"\"}"
        val decoded = MealItemsCodec.decode(json)
        assertEquals(1, decoded.foods.size)
        assertEquals(PortionTier.MEDIUM, decoded.foods[0].tier)
        assertEquals(1.0, decoded.foods[0].confidence, 1e-9)
        assertEquals("", decoded.foods[0].evidence)
    }

    @Test
    fun malformedJsonReturnsEmpty() {
        val decoded = MealItemsCodec.decode("not json at all")
        assertTrue(decoded.foods.isEmpty())
        assertTrue(decoded.unmatchedNames.isEmpty())
        assertEquals("", decoded.rawJson)
    }

    @Test
    fun gramsOverrideSurvivesRoundTrip() {
        val food = com.nutrilens.engine.MealLog.foods.first()
        val entry = MealFoodEntry(food, PortionTier.MEDIUM, 0.9, "用户说了 5g", 5.0)
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(listOf(entry), emptyList(), "{}"))
        assertEquals(5.0, decoded.foods.single().grams)
    }
}
