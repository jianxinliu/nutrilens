package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealDayStatsTest {

    private val veg = MealLog.foods.first { it.category == "蔬菜" }
    private val staple = MealLog.foods.first { it.category == "主食" }

    private fun meal(id: Long, protein: Double, fat: Double, carb: Double, fiber: Double, sodium: Double, items: String) =
        MealEntity(
            id = id, eatenAt = id, mealType = "午餐", itemsJson = items,
            proteinG = protein, fatG = fat, carbG = carb, fiberG = fiber, sodiumMg = sodium,
            source = "ai", createdAt = id
        )

    @Test
    fun sumsNutrientsAndOnlyVegetableGrams() {
        val vegEntry = MealFoodEntry(veg, PortionTier.MEDIUM, 1.0, "")
        val stapleEntry = MealFoodEntry(staple, PortionTier.MEDIUM, 1.0, "")
        val meals = listOf(
            meal(1, 10.0, 5.0, 30.0, 4.0, 300.0, MealItemsCodec.encode(listOf(vegEntry), emptyList(), "")),
            meal(2, 6.0, 8.0, 40.0, 2.0, 500.0, MealItemsCodec.encode(listOf(stapleEntry), emptyList(), ""))
        )

        val stats = MealDayStats.compute(meals)

        assertEquals(16.0, stats.proteinG, 1e-9)
        assertEquals(13.0, stats.fatG, 1e-9)
        assertEquals(70.0, stats.carbG, 1e-9)
        assertEquals(6.0, stats.fiberG, 1e-9)
        assertEquals(800.0, stats.sodiumMg, 1e-9)
        // 只有蔬菜那餐计入蔬菜克数
        assertEquals(veg.baseGrams * PortionTier.MEDIUM.factor, stats.vegGrams, 1e-9)
    }

    @Test
    fun macroPercentagesUseEnergyFactors() {
        // 蛋白 25g=100kcal, 脂肪 10g=90kcal, 碳水 25g=100kcal → 总 290kcal
        val stats = MealDayStats.compute(listOf(meal(1, 25.0, 10.0, 25.0, 0.0, 0.0, "{\"items\":[],\"unmatchedNames\":[],\"rawJson\":\"\"}")))
        assertEquals(100.0 / 290.0 * 100.0, stats.proteinPct(), 1e-6)
        assertEquals(90.0 / 290.0 * 100.0, stats.fatPct(), 1e-6)
        assertEquals(100.0 / 290.0 * 100.0, stats.carbPct(), 1e-6)
    }

    @Test
    fun emptyMealsYieldZeros() {
        val stats = MealDayStats.compute(emptyList())
        assertEquals(0.0, stats.proteinG, 1e-9)
        assertEquals(0.0, stats.vegGrams, 1e-9)
        assertTrue(stats.proteinPct() == 0.0)
    }
}
