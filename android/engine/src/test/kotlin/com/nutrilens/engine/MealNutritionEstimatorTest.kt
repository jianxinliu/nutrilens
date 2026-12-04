package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MealNutritionEstimatorTest {

    @Test
    fun packagedExactUsesExactPer100gAndTightRange() {
        val per100 = FoodNutrition(kcal = 400.0, protein = 10.0, fat = 20.0, carbs = 45.0, fiber = 3.0, sodium = 300.0)
        val est = MealNutritionEstimator.estimateItem(
            name = "全麦燕麦饼干",
            category = "零食甜点",
            grams = 50.0,
            exactPer100g = per100
        )

        assertEquals(NutritionSource.PACKAGED_EXACT, est.source)
        assertEquals(200.0, est.nutrition.kcal)
        assertEquals(5.0, est.nutrition.protein)
        assertEquals(10.0, est.nutrition.fat)
        assertEquals(190.0, est.kcalMin)
        assertEquals(210.0, est.kcalMax)
    }

    @Test
    fun localTableMatchesAndAppliesCookingAdjustmentForRawIngredientOnly() {
        val raw = MealNutritionEstimator.estimateItem(
            name = "西兰花",
            category = "蔬菜",
            grams = 150.0,
            cookingKey = "steamed"
        )
        val rawStirFry = MealNutritionEstimator.estimateItem(
            name = "西兰花",
            category = "蔬菜",
            grams = 150.0,
            cookingKey = "stir_fry"
        )
        assertEquals(NutritionSource.LOCAL_TABLE_CALIBRATED, rawStirFry.source)
        assertTrue(rawStirFry.nutrition.fat > raw.nutrition.fat + 3.0)
        assertTrue(rawStirFry.nutrition.kcal > raw.nutrition.kcal + 30.0)
        assertTrue(rawStirFry.nutrition.sodium > raw.nutrition.sodium + 200.0)

        // 本地库中已是成品菜（清炒西兰花、番茄炒蛋）不得二次叠加油盐
        val dishSteamed = MealNutritionEstimator.estimateItem(
            name = "清炒西兰花",
            category = "蔬菜",
            grams = 150.0,
            cookingKey = "steamed"
        )
        val dishStirFry = MealNutritionEstimator.estimateItem(
            name = "清炒西兰花",
            category = "蔬菜",
            grams = 150.0,
            cookingKey = "stir_fry"
        )
        assertEquals(dishSteamed.nutrition.kcal, dishStirFry.nutrition.kcal)
        assertEquals(dishSteamed.nutrition.fat, dishStirFry.nutrition.fat)
        assertEquals(dishSteamed.nutrition.sodium, dishStirFry.nutrition.sodium)
        assertFalse(dishStirFry.note.contains("油盐"))
    }

    @Test
    fun preventsFalsePositiveLocalMatchesForShortAndDerivedFoods() {
        // 凤梨酥不能误配为「梨」（57 kcal/100g）
        val pastry = MealNutritionEstimator.estimateItem(name = "凤梨酥", category = "零食甜点", grams = 50.0)
        assertFalse(pastry.note.contains("「梨」"), "unexpected match: ${pastry.note}")
        assertTrue(pastry.nutrition.kcal >= 120.0, "expected pastry kcal >= 120, got ${pastry.nutrition.kcal}")

        // 黄豆芽不能误配为干「黄豆」（390 kcal/100g）
        val sprout = MealNutritionEstimator.estimateItem(name = "黄豆芽", category = "蔬菜", grams = 150.0)
        assertFalse(sprout.note.contains("「黄豆」"), "unexpected match: ${sprout.note}")
        assertTrue(sprout.nutrition.kcal < 120.0, "expected sprout kcal < 120, got ${sprout.nutrition.kcal}")

        // 虾条不能误配为鲜「虾」
        val snack = MealNutritionEstimator.estimateItem(name = "虾条", category = "零食甜点", grams = 40.0)
        assertFalse(snack.note.contains("「虾」"), "unexpected match: ${snack.note}")

        // 玉米油不能误配为「玉米」
        val oil = MealNutritionEstimator.estimateItem(name = "玉米油", category = "其他", grams = 10.0)
        assertFalse(oil.note.contains("「玉米」"), "unexpected match: ${oil.note}")

        // 剥离烹饪前缀后仍能精准匹配原料：白灼虾 -> 虾
        val shrimp = MealNutritionEstimator.estimateItem(name = "白灼虾", category = "蛋白质", grams = 100.0)
        assertTrue(shrimp.note.contains("「虾」"), "expected 白灼虾 to match 虾, got ${shrimp.note}")
    }

    @Test
    fun notesAreShortPlainSentencesWithGrams() {
        val local = MealNutritionEstimator.estimateItem(name = "洋葱", category = "蔬菜", grams = 80.0, cookingKey = "stir_fry")
        assertEquals("参考「洋葱」估算，约 80g，已算上烹调油盐", local.note)
        val ai = MealNutritionEstimator.estimateItem(
            name = "秘制风味手打拼盘", category = "蛋白质", grams = 120.0,
            aiTotal = FoodNutrition(kcal = 200.0, protein = 10.0, fat = 8.0, carbs = 20.0, fiber = 2.0, sodium = 100.0)
        )
        assertEquals("AI 估算，约 120g", ai.note)
        val fallback = MealNutritionEstimator.estimateItem(name = "秘制风味手打拼盘", category = "蛋白质", grams = 120.0)
        assertEquals("按常见分量估算，约 120g", fallback.note)
        val drink = MealNutritionEstimator.estimateItem(name = "冰美式", category = "其他", grams = 350.0)
        assertEquals("无糖/低卡饮品，估算约 350ml", drink.note)
    }

    @Test
    fun zeroCalDrinksDoNotFallBackToHighKcalDefault() {
        val tea = MealNutritionEstimator.estimateItem(name = "东方树叶乌龙茶", category = "其他", grams = 500.0)
        assertTrue(tea.nutrition.kcal <= 10.0, "expected low kcal for unsweetened tea, got ${tea.nutrition.kcal}")

        val coffee = MealNutritionEstimator.estimateItem(name = "冰美式", category = "其他", grams = 350.0)
        assertTrue(coffee.nutrition.kcal <= 15.0, "expected low kcal for black coffee, got ${coffee.nutrition.kcal}")
    }

    @Test
    fun outlierAiEstimateIsPulledBackTowardLocalTable() {
        val wildAi = FoodNutrition(kcal = 1200.0, protein = 5.0, fat = 50.0, carbs = 180.0, fiber = 1.0, sodium = 50.0)
        val est = MealNutritionEstimator.estimateItem(
            name = "米饭",
            category = "主食",
            grams = 150.0,
            cookingKey = "steamed",
            aiTotal = wildAi
        )

        assertEquals(NutritionSource.LOCAL_TABLE_CALIBRATED, est.source)
        assertTrue(est.nutrition.kcal < 400.0, "expected calibrated kcal < 400, got ${est.nutrition.kcal}")
    }

    @Test
    fun macroConsistencyFixesConflictingAiKcal() {
        val broken = FoodNutrition(kcal = 700.0, protein = 20.0, fat = 10.0, carbs = 30.0, fiber = 4.0, sodium = 300.0)
        val est = MealNutritionEstimator.estimateItem(
            name = "秘制风味手打拼盘",
            category = "蛋白质",
            grams = 180.0,
            aiTotal = broken
        )

        assertEquals(NutritionSource.AI_ESTIMATED, est.source)
        assertEquals(290.0, est.nutrition.kcal)
    }

    @Test
    fun scaleNutritionMaintainsRatioAndGuardsNonFinite() {
        val base = FoodNutrition(kcal = 200.0, protein = 10.0, fat = 8.0, carbs = 22.0, fiber = 2.0, sodium = 300.0)
        val scaled = MealNutritionEstimator.scaleNutrition(base, oldGrams = 100.0, newGrams = 150.0)

        assertEquals(300.0, scaled.kcal)
        assertEquals(15.0, scaled.protein)
        assertEquals(12.0, scaled.fat)
        assertEquals(33.0, scaled.carbs)
        assertEquals(450.0, scaled.sodium)

        // 1g 相对常见一份不能被 1/20 的比例下限抬回去。
        val oneGram = MealNutritionEstimator.scaleNutrition(base, oldGrams = 200.0, newGrams = 1.0)
        assertEquals(1.0, oneGram.kcal)

        // NaN / Infinity 不会抛出 IllegalArgumentException
        assertEquals(base, MealNutritionEstimator.scaleNutrition(base, Double.NaN, 150.0))
        assertEquals(base, MealNutritionEstimator.scaleNutrition(base, 100.0, Double.POSITIVE_INFINITY))
        val nanGrams = MealNutritionEstimator.estimateItem(name = "米饭", category = "主食", grams = Double.NaN)
        assertTrue(nanGrams.nutrition.kcal.isFinite() && nanGrams.grams > 0.0)
    }
}
