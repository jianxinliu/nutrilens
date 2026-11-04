package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MealLogTest {
    @Test
    fun `explicit grams override portion tier`() {
        val food = MealLog.foods.first()
        val withGrams = MealLog.nutritionFor(food, PortionTier.LARGE, 5.0)
        val expected = food.per100g * 0.05
        assertEquals(expected.kcal, withGrams.kcal, 0.001)
        val total = MealLog.total(listOf(MealItem(food.id, PortionTier.LARGE, 5.0)))
        assertEquals(expected.kcal, total.nutrition.kcal, 0.001)
    }

    @Test
    fun portionTiersScaleAllNutrientsByServingGrams() {
        val food = MealLog.resolveFood("rice_cooked")!!
        val small = MealLog.nutritionFor(food, PortionTier.SMALL)
        val medium = MealLog.nutritionFor(food, PortionTier.MEDIUM)
        val large = MealLog.nutritionFor(food, PortionTier.LARGE)
        assertEquals(0.6, PortionTier.SMALL.factor)
        assertEquals(1.0, PortionTier.MEDIUM.factor)
        assertEquals(1.5, PortionTier.LARGE.factor)
        assertEquals(food.per100g.kcal * food.baseGrams / 100.0 * 0.6, small.kcal, 1e-9)
        assertEquals(medium.kcal * 1.5, large.kcal, 1e-9)
        assertEquals(medium.sodium * 1.5, large.sodium, 1e-9)
    }

    @Test
    fun matchNamesAliasesAndIgnorePunctuationWhitespaceAndCase() {
        assertEquals("番茄", MealLog.matchFoods("西红柿").first().food.name)
        assertEquals("米饭", MealLog.matchFoods(" 米 饭！").first().food.name)
        assertEquals("燕麦片", MealLog.matchFoods("燕麦").first().food.name)
        assertTrue(MealLog.matchFoods("不存在的食物").isEmpty())
        assertTrue(MealLog.matchFoods("米饭", 0).isEmpty())
    }

    @Test
    fun resolutionAndTotalsReportUnknownIdsWithoutCountingThem() {
        assertNull(MealLog.resolveFood("missing"))
        val result = MealLog.total(
            listOf(MealItem("rice_cooked"), MealItem("banana", PortionTier.SMALL), MealItem("missing"))
        )
        assertEquals(2, result.itemCount)
        assertEquals(listOf("missing"), result.unknownFoodIds)
        val rice = MealLog.nutritionFor(MealLog.resolveFood("rice_cooked")!!, PortionTier.MEDIUM)
        val banana = MealLog.nutritionFor(MealLog.resolveFood("banana")!!, PortionTier.SMALL)
        assertEquals(rice.kcal + banana.kcal, result.nutrition.kcal, 1e-9)
        assertEquals(FoodNutrition.ZERO, MealLog.total(emptyList()).nutrition)
    }

    @Test
    fun nutritionRejectsNegativeAndNonFiniteValues() {
        assertThrows(IllegalArgumentException::class.java) { FoodNutrition(-1.0, 0.0, 0.0, 0.0, 0.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { FoodNutrition(1.0, 0.0, 0.0, 0.0, 0.0, Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { FoodNutrition.ZERO * Double.POSITIVE_INFINITY }
    }

    @Test
    fun curatedCatalogHasAbout150UniqueFoodsAndCompleteNutrition() {
        val foods = MealFoodsData.foods
        // 目录会持续扩充，这里只保证规模下限与唯一性，不锁死具体条数。
        assertTrue(foods.size >= 140, "catalog size=${foods.size}")
        assertEquals(foods.size, foods.map { it.id }.distinct().size)
        assertTrue(foods.all { it.baseGrams > 0 && it.per100g.kcal >= 0 })
    }
}

class MealProfileTest {
    @Test
    fun extractsProfileFactsFromChineseText() {
        assertEquals(
            MealProfile(35, ProfileSex.MALE, 175.0, 78.0, ActivityLevel.MODERATE, NutritionGoal.LOSE_WEIGHT),
            MealProfileExtractor.extract("男，35岁，身高175cm，体重78kg，每周运动，想减脂")
        )
    }

    @Test
    fun partialOrImplausibleProfileFactsAreNotInvented() {
        assertEquals(MealProfile(), MealProfileExtractor.extract("我最近想控制饮食，但没有提供个人数据"))
        assertEquals(MealProfile(), MealProfileExtractor.extract("年龄 150 岁，身高 90cm，体重 500kg"))
        assertNull(DailyNutritionTargets.calculate(MealProfile(ageYears = 35, sex = ProfileSex.FEMALE)))
        assertNull(DailyNutritionTargets.calculate(MealProfile(ageYears = 17, sex = ProfileSex.FEMALE, heightCm = 160.0, weightKg = 55.0)))
    }

    @Test
    fun targetUsesProfileAndGoalAndDefaultsActivityToSedentary() {
        val base = MealProfile(30, ProfileSex.FEMALE, 165.0, 60.0)
        val maintain = DailyNutritionTargets.calculate(base)!!
        val active = DailyNutritionTargets.calculate(base.copy(activityLevel = ActivityLevel.MODERATE))!!
        val lose = DailyNutritionTargets.calculate(base.copy(goal = NutritionGoal.LOSE_WEIGHT))!!
        val gain = DailyNutritionTargets.calculate(base.copy(goal = NutritionGoal.GAIN_WEIGHT))!!
        assertTrue(active.kcal > maintain.kcal)
        assertEquals(maintain.kcal * 0.85, lose.kcal, 1e-9)
        assertEquals(maintain.kcal * 1.10, gain.kcal, 1e-9)
        assertEquals(maintain.kcal, maintain.proteinGrams * 4 + maintain.fatGrams * 9 + maintain.carbsGrams * 4, 1e-8)
        assertEquals(25.0, maintain.fiberGrams)
        assertEquals(2000.0, maintain.sodiumMg)
    }

    @Test
    fun targetsNeverReturnBelowSafetyFloor_andTextConvenienceNeedsCompleteData() {
        val smallProfile = MealProfile(120, ProfileSex.FEMALE, 100.0, 25.0, ActivityLevel.SEDENTARY, NutritionGoal.LOSE_WEIGHT)
        assertTrue(DailyNutritionTargets.calculate(smallProfile)!!.kcal >= 1200.0)
        assertNull(DailyNutritionTargets.fromText("女，35岁，减脂"))
        assertNotNull(DailyNutritionTargets.fromText("女性，35岁，身高165cm，体重60kg，久坐，维持体重"))
    }

    @Test
    fun `total accepts foods outside the bundled catalog`() {
        val custom = MealFood("ai_x1", "测试补充食物", emptyList(), "其他", 200.0, FoodNutrition(150.0, 5.0, 3.0, 28.0, 1.0, 200.0))
        val total = MealLog.total(listOf(MealItem("ai_x1", PortionTier.MEDIUM)), MealLog.foods + custom)
        assertTrue(total.unknownFoodIds.isEmpty())
        assertEquals(300.0, total.nutrition.kcal, 0.001)
        assertEquals(1, total.itemCount)
    }
}
