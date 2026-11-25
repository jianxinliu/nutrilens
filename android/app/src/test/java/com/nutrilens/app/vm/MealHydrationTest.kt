package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealFoodItem
import com.nutrilens.app.ai.MealFoodTags
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.NutritionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MealHydrationTest {

    @Test
    fun pureWaterGoesImmediateAndLeavesMealEmpty() {
        val split = MealHydration.splitRecognition(
            listOf(item("矿泉水", volumeMl = 500)),
            cupMl = 250
        )
        assertEquals(listOf(500), split.immediateWaterMl)
        assertFalse(split.usedCupFallback)
        assertTrue(split.foodEntries.isEmpty())
    }

    @Test
    fun honeyWaterStaysInMealAndDefersUntilSave() {
        val honey = item("蜂蜜水", tags = listOf(MealFoodTags.HYDRATING, MealFoodTags.SUGARY_DRINK), volumeMl = 250)
        val rice = item("米饭", category = "主食")
        val split = MealHydration.splitRecognition(listOf(honey, rice), cupMl = 200)

        assertTrue(split.immediateWaterMl.isEmpty())
        assertEquals(2, split.foodEntries.size)
        assertEquals("蜂蜜水", split.foodEntries[0].name)
        assertEquals(250, split.foodEntries[0].volumeMl)

        assertEquals(listOf(250), MealHydration.deferredWaterMl(split.foodEntries, cupMl = 200))
        // 用户在确认页删掉蜂蜜水后，不再记水
        assertTrue(MealHydration.deferredWaterMl(split.foodEntries.filter { it.name != "蜂蜜水" }, 200).isEmpty())
    }

    @Test
    fun mixedMealRecordsOnlyPureWaterImmediately() {
        val split = MealHydration.splitRecognition(
            listOf(
                item("白开水", volumeMl = null),
                item("淡茶", tags = listOf(MealFoodTags.HYDRATING), volumeMl = 180),
                item("鸡蛋", category = "蛋白质")
            ),
            cupMl = 250
        )
        assertEquals(listOf(250), split.immediateWaterMl)
        assertTrue(split.usedCupFallback)
        assertEquals(listOf("淡茶", "鸡蛋"), split.foodEntries.map { it.name })
        assertEquals(listOf(180), MealHydration.deferredWaterMl(split.foodEntries, 250))
    }

    @Test
    fun packagedLabelValuesStayExactInsteadOfBeingEstimated() {
        val split = MealHydration.splitRecognition(
            listOf(
                MealFoodItem(
                    name = "三明治",
                    category = "主食",
                    confidence = 0.9,
                    grams = 120.0,
                    nutritionBasis = "label",
                    aiNutrition = FoodNutrition(kcal = 286.0, protein = 11.0, fat = 12.0, carbs = 32.0, fiber = 0.0, sodium = 0.0)
                )
            ),
            cupMl = 250
        )
        val entry = split.foodEntries.single()

        assertEquals(NutritionSource.PACKAGED_EXACT, entry.nutritionSource)
        assertEquals(286.0, entry.nutrition!!.kcal, 0.01)
        assertEquals(11.0, entry.nutrition!!.protein, 0.01)
        assertEquals(12.0, entry.nutrition!!.fat, 0.01)
        assertEquals(32.0, entry.nutrition!!.carbs, 0.01)
    }

    private fun item(
        name: String,
        category: String = "其他",
        tags: List<String> = emptyList(),
        volumeMl: Int? = null
    ) = MealFoodItem(name = name, category = category, confidence = 0.9, tags = tags, volumeMl = volumeMl)
}
