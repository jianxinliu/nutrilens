package com.nutrilens.app.ai

import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.FoodNutrition
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealReviewTest {

    private val target = DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0)

    private fun meal(portion: Double = 180.0) = MealReviewInput(
        mealType = "午餐",
        eatenAt = 1_762_000_000_000,
        foods = listOf(ReviewedFood("米饭", "中份", portion)),
        nutrition = FoodNutrition(250.0, 5.0, 1.0, 55.0, 1.2, 300.0),
        target = target,
        targetIsPersonalized = false
    )

    @Test
    fun systemPromptSetsBoundariesAndOutputStyle() {
        val prompt = MealReview.systemPrompt()
        assertTrue(prompt.contains("不做疾病诊断"))
        assertTrue(prompt.contains("不超过 120 字"))
        assertTrue(prompt.contains("不要重新估算热量"))
        assertTrue(prompt.contains("可执行"))
    }

    @Test
    fun mealTextContainsConfirmedInputsAndReferenceLabel() {
        val text = MealReview.mealUserText(meal())
        assertTrue(text.contains("米饭"))
        assertTrue(text.contains("约 180g"))
        assertTrue(text.contains("通用成人参考"))
        assertTrue(text.contains("250 千卡"))
    }

    @Test
    fun signatureChangesWhenServingOrNutritionChanges() {
        val base = MealReview.mealSignature(meal())
        assertNotEquals(base, MealReview.mealSignature(meal(portion = 181.0)))
        assertNotEquals(base, MealReview.mealSignature(meal().copy(nutrition = FoodNutrition(251.0, 5.0, 1.0, 55.0, 1.2, 300.0))))
    }

    @Test
    fun dayTextAndSignatureIncludeAllMeals() {
        val first = meal()
        val input = DayReviewInput("2026-11-03", listOf(first), target, false)
        assertTrue(MealReview.dayUserText(input).contains("午餐"))
        val changed = input.copy(meals = listOf(first, meal().copy(mealType = "晚餐")))
        assertNotEquals(MealReview.daySignature(input), MealReview.daySignature(changed))
    }

    @Test
    fun dayReviewIncludesWaterAndSignatureTracksIt() {
        val meal = MealReviewInput("早餐", 1_700_000_000_000, emptyList(), com.nutrilens.engine.FoodNutrition(300.0, 10.0, 5.0, 40.0, 2.0, 300.0), com.nutrilens.engine.DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0), false)
        val base = DayReviewInput("2026-11-03", listOf(meal), com.nutrilens.engine.DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0), false, waterMl = 0)
        val withWater = base.copy(waterMl = 550)
        assertTrue(MealReview.dayUserText(withWater).contains("饮水：约 550 ml"))
        assertNotEquals(MealReview.daySignature(base), MealReview.daySignature(withWater))
    }
}
