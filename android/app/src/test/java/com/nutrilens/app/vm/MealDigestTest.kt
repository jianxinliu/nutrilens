package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealDigestTest {

    private val target = DailyNutritionTarget(kcal = 2000.0, proteinGrams = 60.0, fatGrams = 60.0, carbsGrams = 300.0)

    private fun meal(
        kcal: Double,
        protein: Double,
        fat: Double,
        carb: Double,
        sodium: Double,
        itemsJson: String = "{}"
    ) = MealEntity(
        eatenAt = 1_700_000_000_000,
        mealType = "午餐",
        itemsJson = itemsJson,
        kcalMid = kcal,
        proteinG = protein,
        fatG = fat,
        carbG = carb,
        sodiumMg = sodium,
        source = "ai",
        createdAt = 1_700_000_000_000
    )

    @Test
    fun emptyMealsProduceBlank() {
        assertEquals("", MealDigest.digest(emptyList(), target))
    }

    @Test
    fun sumsNutritionAndComputesPercent() {
        val text = MealDigest.digest(listOf(meal(1000.0, 30.0, 20.0, 100.0, 800.0)), target)
        assertTrue(text.contains("已记录 1 餐"))
        assertTrue(text.contains("1000 千卡"))
        assertTrue(text.contains("约 50%"))
        assertTrue(text.contains("蛋白质 30g"))
        assertTrue(text.contains("钠 800mg"))
    }

    @Test
    fun multipleMealsIncludePerMealBreakdown() {
        val breakfast = meal(290.0, 10.0, 5.0, 40.0, 300.0).copy(mealType = "早餐", eatenAt = 1_700_000_000_000)
        val lunch = meal(1428.0, 50.0, 80.0, 120.0, 3000.0).copy(mealType = "午餐", eatenAt = 1_700_003_600_000)
        val text = MealDigest.digest(listOf(breakfast, lunch), target)
        assertTrue(text.contains("分餐："))
        assertTrue(text.contains("早餐 290 千卡"))
        assertTrue(text.contains("午餐 1428 千卡"))
    }

    @Test
    fun includesDistinctFoodNamesFromItems() {
        val food = MealLog.foods.first()
        val itemsJson = MealItemsCodec.encode(
            listOf(MealFoodEntry(food = food, tier = PortionTier.MEDIUM, confidence = 0.9, evidence = "测试")),
            emptyList(),
            "{}"
        )
        val text = MealDigest.digest(listOf(meal(300.0, 10.0, 5.0, 30.0, 200.0, itemsJson)), target)
        assertTrue(text.contains("主要食物"))
        assertTrue(text.contains(food.name))
    }
}
