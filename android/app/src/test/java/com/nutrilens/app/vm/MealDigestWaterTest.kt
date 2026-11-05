package com.nutrilens.app.vm

import org.junit.Assert.assertTrue
import org.junit.Test

class MealDigestWaterTest {

    @Test
    fun waterOnlyProducesDigest() {
        val text = MealDigest.digest(emptyList(), waterMl = 750)

        assertTrue(text.contains("今日暂未记录餐食"))
        assertTrue(text.contains("750 ml"))
    }

    @Test
    fun noMealsNoWaterIsEmpty() {
        assertTrue(MealDigest.digest(emptyList(), waterMl = 0).isEmpty())
    }
}
