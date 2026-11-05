package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealFrequentFoodsTest {

    private fun jsonOf(vararg foods: MealFoodEntry): String = MealItemsCodec.encode(foods.toList(), "")

    @Test
    fun ordersByFrequency() {
        val jsons = listOf(
            jsonOf(MealFoodEntry("米饭", "主食")),
            jsonOf(MealFoodEntry("米饭", "主食")),
            jsonOf(MealFoodEntry("鸡蛋", "蛋白质"))
        )

        val top = MealFrequentFoods.top(jsons)

        assertEquals("米饭", top.first().name)
        assertEquals(2, top.size)
        assertTrue(top.map { it.name }.contains("鸡蛋"))
    }

    @Test
    fun countsAcrossFoodsAndRespectsLimitSkippingMalformed() {
        val jsons = listOf(
            jsonOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("鸡蛋", "蛋白质")),
            jsonOf(MealFoodEntry("青菜", "蔬菜"))
        )

        val top = MealFrequentFoods.top(jsons + "not-json", limit = 2)

        assertEquals(2, top.size)
    }

    @Test
    fun emptyHistoryYieldsEmpty() {
        assertTrue(MealFrequentFoods.top(emptyList()).isEmpty())
    }
}
