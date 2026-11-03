package com.nutrilens.app.vm

import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealFrequentFoodsTest {

    private fun jsonOf(foodId: String): String {
        val food = MealLog.resolveFood(foodId)!!
        return MealItemsCodec.encode(
            listOf(MealFoodEntry(food, PortionTier.MEDIUM, 0.9, "")),
            emptyList(),
            ""
        )
    }

    @Test
    fun ordersByFrequency() {
        val first = MealLog.foods[0].id
        val second = MealLog.foods[1].id
        val jsons = listOf(jsonOf(first), jsonOf(first), jsonOf(second))
        val top = MealFrequentFoods.top(jsons)
        assertEquals(first, top.first().id)
        assertTrue(top.map { it.id }.contains(second))
    }

    @Test
    fun respectsLimitAndSkipsMalformedJson() {
        val foods = MealLog.foods.take(3).map { jsonOf(it.id) }
        val top = MealFrequentFoods.top(foods + "not-json", limit = 2)
        assertEquals(2, top.size)
    }

    @Test
    fun emptyHistoryYieldsEmpty() {
        assertTrue(MealFrequentFoods.top(emptyList()).isEmpty())
    }
}
