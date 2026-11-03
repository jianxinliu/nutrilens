package com.nutrilens.app.vm

import com.nutrilens.engine.DailyNutritionTarget
import org.junit.Assert.assertTrue
import org.junit.Test

class MealDigestWaterTest {

    @Test
    fun waterOnlyProducesDigest() {
        val text = MealDigest.digest(emptyList(), DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0), waterMl = 750)
        assertTrue(text.contains("今日暂未记录餐食"))
        assertTrue(text.contains("750 ml"))
    }

    @Test
    fun noMealsNoWaterIsEmpty() {
        val text = MealDigest.digest(emptyList(), DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0), waterMl = 0)
        assertTrue(text.isEmpty())
    }
}
