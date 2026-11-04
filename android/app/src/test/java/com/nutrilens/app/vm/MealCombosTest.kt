package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealCombosTest {

    private val rice = MealLog.foods.first { it.name == "米饭" }
    private val egg = MealLog.foods.first { it.name.contains("鸡蛋") }

    private fun meal(
        id: Long,
        type: String,
        minsAgo: Long,
        foods: List<com.nutrilens.engine.MealFood>
    ): MealEntity {
        val entries = foods.map { MealFoodEntry(it, PortionTier.MEDIUM, 0.9, "") }
        return MealEntity(
            id = id,
            eatenAt = 1_700_000_000_000 - minsAgo * 60_000,
            mealType = type,
            itemsJson = MealItemsCodec.encode(entries, emptyList(), ""),
            kcalMid = 300.0,
            source = "ai",
            createdAt = 1_700_000_000_000
        )
    }

    @Test
    fun repeatedSameFoodsInSameMealTypeBecomesCombo() {
        val meals = listOf(
            meal(1, "早餐", 10, listOf(rice, egg)),
            meal(2, "早餐", 1_000, listOf(egg, rice)),
            meal(3, "早餐", 2_000, listOf(rice))
        )
        val combos = MealCombos.find(meals)
        assertEquals(1, combos.size)
        assertEquals(2, combos[0].count)
        assertEquals("早餐", combos[0].mealType)
        assertEquals(setOf(rice.id, egg.id), combos[0].foods.map { it.food.id }.toSet())
    }

    @Test
    fun sameFoodsInDifferentMealTypeAreNotMerged() {
        val meals = listOf(
            meal(1, "早餐", 10, listOf(rice, egg)),
            meal(2, "午餐", 600, listOf(rice, egg))
        )
        assertTrue(MealCombos.find(meals).isEmpty())
    }

    @Test
    fun singleOccurrenceIsNotACombo() {
        val meals = listOf(meal(1, "早餐", 10, listOf(rice, egg)))
        assertTrue(MealCombos.find(meals).isEmpty())
    }

    @Test
    fun malformedItemsAreSkippedAndLimitIsRespected() {
        val broken = MealEntity(id = 9, eatenAt = 1L, mealType = "早餐", itemsJson = "{", source = "ai", createdAt = 1L)
        val meals = listOf(
            broken,
            meal(1, "早餐", 10, listOf(rice)),
            meal(2, "早餐", 20, listOf(rice)),
            meal(3, "午餐", 30, listOf(egg)),
            meal(4, "午餐", 40, listOf(egg)),
            meal(5, "晚餐", 50, listOf(rice, egg)),
            meal(6, "晚餐", 60, listOf(rice, egg))
        )
        val combos = MealCombos.find(meals, limit = 2)
        assertEquals(2, combos.size)
    }
}
