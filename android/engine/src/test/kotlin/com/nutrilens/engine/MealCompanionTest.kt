package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MealCompanionTest {

    @Test
    fun parseNetContentHandlesSingleSmallAndMultipack() {
        assertEquals(50.0, MealCompanion.parseNetContentGrams("净含量：50g"))
        assertEquals(250.0, MealCompanion.parseNetContentGrams("250mL"))
        assertEquals(30.0, MealCompanion.parseNetContentGrams("30g×6袋"))
        assertEquals(30.0, MealCompanion.parseNetContentGrams("6×30g"))
        assertEquals(25.0, MealCompanion.parseNetContentGrams("10袋*25克"))
        assertEquals(3.0, MealCompanion.parseNetContentGrams("3g"))
        assertEquals(5000.0, MealCompanion.parseNetContentGrams("5kg"))
        assertEquals(1000.0, MealCompanion.parseNetContentGrams("1L"))
        assertNull(MealCompanion.parseNetContentGrams("无规格说明"))
    }

    @Test
    fun computeStreakCountsTodayAndGracefulYesterday() {
        val dates = listOf("2026-11-24", "2026-11-23", "2026-11-22", "2026-11-21", "2026-11-20")
        assertEquals(3, MealCompanion.computeStreak(setOf("2026-11-24", "2026-11-23", "2026-11-22"), dates))
        assertEquals(2, MealCompanion.computeStreak(setOf("2026-11-23", "2026-11-22"), dates))
        assertEquals(0, MealCompanion.computeStreak(setOf("2026-11-21"), dates))
    }

    @Test
    fun suggestNextMealTargetsMissingVegAndProteinAndRespectsLoggedDinner() {
        val meal = DietMeal("午餐", 1_700_000_000_000L, listOf(DietFood("白米饭", "主食")))
        val report = DietQuality.analyzeDay(listOf(meal), waterMl = 500)
        val target = DailyNutritionTarget(kcal = 1900.0, proteinGrams = 95.0, fatGrams = 60.0, carbsGrams = 240.0)
        val consumed = FoodNutrition(kcal = 220.0, protein = 5.0, fat = 1.0, carbs = 50.0, fiber = 1.0, sodium = 10.0)
        val noon = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 24, 13, 0, 0)
        }.timeInMillis
        val sug = MealCompanion.suggestNextMeal(report, consumed, target, noon, loggedMealTypes = setOf("午餐"))
        assertNotNull(sug)
        assertEquals("晚餐", sug!!.mealLabel)
        assertTrue(sug.example.contains("绿叶菜") || sug.example.contains("西兰花"))
        assertTrue(sug.reason.contains("蛋白"))

        // 19:00 已记录晚餐后，不再推荐晚餐，改为明日早餐
        val evening = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 24, 19, 0, 0)
        }.timeInMillis
        val afterDinner = MealCompanion.suggestNextMeal(report, consumed, target, evening, loggedMealTypes = setOf("午餐", "晚餐"))
        assertEquals("明日早餐", afterDinner!!.mealLabel)
    }

    @Test
    fun analyzePatternsFindsSleepyRefinedCarbsTakeawayAndExcludesUnfinishedToday() {
        val records = listOf(
            MealCompanionRecord(
                dateKey = "2026-11-21", mealType = "午餐", eatenAt = 1L,
                foods = listOf(DietFood("白米饭", "主食"), DietFood("炸鸡排", "蛋白质", setOf(FoodTag.FRIED))),
                context = "外卖", satiety = "偏饱", feelings = setOf("犯困"),
                nutrition = FoodNutrition(1850.0, 92.0, 60.0, 220.0, 18.0, 1400.0)
            ),
            MealCompanionRecord(
                dateKey = "2026-11-22", mealType = "午餐", eatenAt = 2L,
                foods = listOf(DietFood("红烧牛肉面", "主食", setOf(FoodTag.REFINED_GRAIN))),
                context = "外卖", satiety = "撑了", feelings = setOf("犯困"),
                nutrition = FoodNutrition(1900.0, 95.0, 58.0, 230.0, 20.0, 1600.0)
            ),
            MealCompanionRecord(
                dateKey = "2026-11-23", mealType = "晚餐", eatenAt = 3L,
                foods = listOf(DietFood("炒饭", "主食")),
                context = "外卖", satiety = "刚好", feelings = emptySet(),
                nutrition = FoodNutrition(1880.0, 90.0, 55.0, 240.0, 18.0, 1100.0)
            ),
            // 今天上午刚记了 1 个鸡蛋，尚未过完，不应拉低均值触发蛋白偏低
            MealCompanionRecord(
                dateKey = "2026-11-24", mealType = "早餐", eatenAt = 4L,
                foods = listOf(DietFood("鸡蛋", "蛋白质")),
                nutrition = FoodNutrition(80.0, 7.0, 5.0, 1.0, 0.0, 80.0)
            )
        )
        val target = DailyNutritionTarget(kcal = 1900.0, proteinGrams = 95.0, fatGrams = 60.0, carbsGrams = 240.0)
        val morning = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 24, 9, 0, 0)
        }.timeInMillis

        val patterns = MealCompanion.analyzePatterns(records, target, todayDateKey = "2026-11-24", nowMillis = morning)
        assertTrue(patterns.any { it.id == "sleepy_pattern" })
        assertTrue(patterns.any { it.id == "takeaway_pattern" })
        assertTrue(patterns.any { it.id == "satiety_pattern" })
        val macro = patterns.firstOrNull { it.id == "macro_trend" }
        assertNotNull(macro)
        assertEquals(PatternTone.GOOD, macro!!.tone)
        assertTrue(macro.detail.contains("近 3 个完整日"))
    }

    @Test
    fun gutPatternDeduplicatesFoodWithinSameMealAndSatietyHandlesTies() {
        val records = listOf(
            MealCompanionRecord(
                dateKey = "2026-11-21", mealType = "早餐", eatenAt = 1L,
                foods = listOf(DietFood("牛奶", "奶类"), DietFood("牛奶", "奶类")),
                satiety = "撑了", feelings = setOf("胀气")
            ),
            MealCompanionRecord(
                dateKey = "2026-11-22", mealType = "晚餐", eatenAt = 2L,
                foods = listOf(DietFood("豆浆", "蛋白质")),
                satiety = "偏饱", feelings = setOf("胀气")
            )
        )
        val patterns = MealCompanion.analyzePatterns(records)
        val gut = patterns.first { it.id == "gut_pattern" }
        // 牛奶虽在同一餐出现两次，但只算 1 餐，不应被当成跨餐重复食材
        assertFalse(gut.detail.contains("牛奶"))
        val satiety = patterns.first { it.id == "satiety_pattern" }
        // 早餐 1 次、晚餐 1 次平票，不应硬点名某单一餐次
        assertEquals("近期容易吃撑", satiety.title)
    }

    @Test
    fun positiveFeelingPatternTitleDoesNotReadAsHighCalorie() {
        val records = (1..2).map { day ->
            MealCompanionRecord(
                dateKey = "2026-11-2$day",
                mealType = "午餐",
                eatenAt = 1_700_000_000_000L + day,
                foods = listOf(DietFood("西兰花", "蔬菜"), DietFood("鸡蛋", "蛋白质")),
                feelings = setOf("精力好")
            )
        }
        val pattern = MealCompanion.analyzePatterns(records).single { it.id == "positive_feeling" }
        assertEquals("吃完状态好的搭配", pattern.title)
    }
}
