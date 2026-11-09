package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealDigestTest {

    private fun at(hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun meal(id: Long, type: String, eatenAt: Long, foods: List<MealFoodEntry>) = MealEntity(
        id = id,
        eatenAt = eatenAt,
        mealType = type,
        itemsJson = MealItemsCodec.encode(foods, ""),
        source = "ai",
        createdAt = eatenAt
    )

    @Test
    fun emptyMealsAndNoWaterProduceBlank() {
        assertEquals("", MealDigest.digest(emptyList()))
    }

    @Test
    fun includesFoodNamesCategoriesAndMealType() {
        val text = MealDigest.digest(
            listOf(
                meal(
                    1, "午餐", 1_700_000_000_000,
                    listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("番茄炒蛋", "蛋白质"))
                )
            )
        )

        assertTrue(text.contains("今日已记录 1 餐"))
        assertTrue(text.contains("午餐"))
        assertTrue(text.contains("米饭"))
        assertTrue(text.contains("番茄炒蛋"))
        assertTrue(text.contains("涉及分类："))
        assertTrue(text.contains("主食"))
        assertTrue(text.contains("蛋白质"))
    }

    @Test
    fun partialDayDigestCarriesCurrentTimeAndSkipsFutureMealWarnings() {
        val now = at(12, 30)
        val text = MealDigest.digest(
            listOf(meal(1, "早餐", at(7, 30), listOf(MealFoodEntry("牛奶", "奶饮")))),
            now = now
        )

        assertTrue(text.contains("现在是午餐时段，今天还没过完"))
        // 午餐、晚餐还没到时间，不应因为「三餐不齐」进入需注意。
        assertFalse(text.contains("需注意：规律进餐"))
    }

    @Test
    fun multipleMealsAreListedInTimeOrder() {
        val breakfast = meal(1, "早餐", 1_700_000_000_000, listOf(MealFoodEntry("牛奶", "奶饮")))
        val lunch = meal(2, "午餐", 1_700_003_600_000, listOf(MealFoodEntry("米饭", "主食")))

        val text = MealDigest.digest(listOf(lunch, breakfast))

        assertTrue(text.contains("今日已记录 2 餐"))
        assertTrue(text.contains("早餐"))
        assertTrue(text.contains("午餐"))
        // 早餐时间更早，应排在午餐之前
        assertTrue(text.indexOf("早餐") < text.indexOf("午餐"))
    }
}
