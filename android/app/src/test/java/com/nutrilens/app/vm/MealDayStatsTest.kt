package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietStatus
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
    fun reportHasTenCoreDimensionsAndFoodKinds() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"), MealFoodEntry("鸡蛋", "蛋白质")))
        )

        val report = MealDayStats.compute(meals).report

        assertEquals(10, report.dimensions.size)
        assertEquals(3, report.foodKinds)
        assertEquals(DietQuality.FOOD_KIND_TARGET, report.foodKindTarget)
        assertTrue(report.special.isEmpty())
    }

    @Test
    fun glycemicBurdenUsesMealCarbs() {
        val meal = MealEntity(
            id = 1,
            eatenAt = 1,
            mealType = "午餐",
            itemsJson = MealItemsCodec.encode(listOf(MealFoodEntry("米饭", "主食")), ""),
            kcalMid = 500.0,
            carbG = 80.0,
            source = "ai",
            createdAt = 1
        )
        val burden = meal.glycemicBurden()
        assertEquals(com.nutrilens.engine.GlycemicGrade.HIGH, burden.grade)
        assertTrue(burden.detail.contains("升糖负担高"))
    }

    @Test
    fun glycemicBurdenIsNullWithoutCarbs() {
        val meal = MealEntity(
            id = 2,
            eatenAt = 2,
            mealType = "午餐",
            itemsJson = MealItemsCodec.encode(listOf(MealFoodEntry("米饭", "主食")), ""),
            source = "ai",
            createdAt = 2
        )
        assertEquals(null, meal.glycemicBurden().grade)
    }

    @Test
    fun cookingReachesOilSaltDimension() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("红烧肉", "蛋白质", cooking = "braised")))
        )

        val oil = MealDayStats.compute(meals).report.dimensions.first { it.id == DietQuality.ID_OIL_SALT }

        // 名称里没有「炸」或「腌」，靠做法 key 也能识别出重油
        assertEquals(DietStatus.INFO, oil.status)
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

    @Test
    fun zeroKcalDrinkKeepsSodiumAndRangeContainsTotal() {
        val coffee = com.nutrilens.engine.FoodNutrition(
            kcal = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0, fiber = 0.0, sodium = 8.0
        )
        val rice = com.nutrilens.engine.FoodNutrition(
            kcal = 200.0, protein = 4.0, fat = 0.5, carbs = 44.0, fiber = 0.6, sodium = 2.0
        )
        val meals = listOf(
            // 合计列有值时以列为准：覆盖「零热量但含钠」不能被热量过滤掉。
            meal(1, "加餐", emptyList()).copy(kcalMid = 0.0, sodiumMg = 8.0),
            meal(2, "午餐", listOf(MealFoodEntry("米饭", "主食", nutrition = rice, kcalMin = 180.0, kcalMax = 220.0)))
        )
        val stats = MealDayStats.compute(meals)
        // 咖啡 8 + 米饭 2，零热量饮品的钠不能被丢掉。
        assertEquals(10.0, stats.nutrition!!.sodium, 0.01)
        val total = stats.nutrition!!.kcal
        assertTrue(total >= stats.kcalMin!! && total <= stats.kcalMax!!)
    }
}
