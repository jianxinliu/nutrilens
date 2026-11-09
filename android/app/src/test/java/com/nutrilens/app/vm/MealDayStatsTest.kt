package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.SpecialGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MealDayStatsTest {

    private fun meal(id: Long, type: String, foods: List<MealFoodEntry>) = MealEntity(
        id = id,
        eatenAt = id,
        mealType = type,
        itemsJson = MealItemsCodec.encode(foods, ""),
        source = "ai",
        createdAt = id
    )

    @Test
    fun aggregatesMealCountFoodsAndCategoriesInAllOrder() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"))),
            meal(2, "晚餐", listOf(MealFoodEntry("鸡蛋", "蛋白质")))
        )

        val stats = MealDayStats.compute(meals)

        assertEquals(2, stats.mealCount)
        assertEquals(listOf("米饭", "青菜", "鸡蛋"), stats.foods.map { it.name })
        // 分类去重并按 MealCategories.ALL 顺序：主食 → 蛋白质 → 蔬菜
        assertEquals(listOf("主食", "蛋白质", "蔬菜"), stats.categories)
        assertTrue(stats.hasVegetable)
        assertTrue(stats.hasProtein)
    }

    @Test
    fun categoriesAreDeduplicated() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("面条", "主食")))
        )

        val stats = MealDayStats.compute(meals)

        assertEquals(listOf("主食"), stats.categories)
    }

    @Test
    fun noVegetableOrProteinFlagsAreFalse() {
        val stats = MealDayStats.compute(
            listOf(meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"))))
        )

        assertFalse(stats.hasVegetable)
        assertFalse(stats.hasProtein)
    }

    @Test
    fun emptyMealsYieldEmptyStats() {
        val stats = MealDayStats.compute(emptyList())

        assertEquals(0, stats.mealCount)
        assertTrue(stats.foods.isEmpty())
        assertTrue(stats.categories.isEmpty())
        assertFalse(stats.hasVegetable)
    }

    @Test
    fun reportHasNineCoreDimensionsAndFoodKinds() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"), MealFoodEntry("鸡蛋", "蛋白质")))
        )

        val report = MealDayStats.compute(meals).report

        assertEquals(9, report.dimensions.size)
        assertEquals(3, report.foodKinds)
        assertEquals(DietQuality.FOOD_KIND_TARGET, report.foodKindTarget)
        assertTrue(report.special.isEmpty())
    }

    @Test
    fun specialGroupsAppendExtraDimensions() {
        val meals = listOf(meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"))))

        val report = MealDayStats.compute(meals, groups = setOf(SpecialGroup.ELDERLY)).report

        assertTrue(report.special.isNotEmpty())
        assertTrue(report.special.all { it.id.startsWith("g_") || it.title.isNotBlank() })
    }

    @Test
    fun entityTagsFlowIntoStructureReport() {
        val singleFried = listOf(
            meal(
                1, "午餐", listOf(
                    MealFoodEntry("自制鸡腿", "蛋白质", setOf("fried")),
                    MealFoodEntry("米饭", "主食")
                )
            )
        )
        // 实体 tags 能流入结构评估；单次炸只 INFO
        val info = MealDayStats.compute(singleFried).report.dimensions
            .first { it.id == DietQuality.ID_OIL_SALT }
        assertTrue(info.status == com.nutrilens.engine.DietStatus.INFO)

        val friedAndPickled = listOf(
            meal(
                2, "午餐", listOf(
                    MealFoodEntry("自制鸡腿", "蛋白质", setOf("fried")),
                    MealFoodEntry("榨菜", "蔬菜", setOf("pickled_salted"))
                )
            )
        )
        val warn = MealDayStats.compute(friedAndPickled).report.dimensions
            .first { it.id == DietQuality.ID_OIL_SALT }
        assertTrue(warn.status == com.nutrilens.engine.DietStatus.WARN)
    }
}
