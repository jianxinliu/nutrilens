package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietDayReport
import com.nutrilens.engine.DietFood
import com.nutrilens.engine.DietMeal
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.FoodTag
import com.nutrilens.engine.SpecialGroup

/**
 * 当天饮食聚合：记录了几餐、出现了哪些食物、覆盖了哪些分类，并给出膳食结构评估。
 * 纯函数，不依赖 Context，便于单测；不计算任何营养或热量。
 */
internal object MealDayStats {

    data class Stats(
        val mealCount: Int,
        val foods: List<MealFoodEntry>,
        /** 出现过的分类（去重，按展示顺序）。 */
        val categories: List<String>,
        /** 规则引擎给出的膳食结构评估（9 个维度 + 命中特定人群时的关注点）。 */
        val report: DietDayReport = DietQuality.analyzeDay(emptyList())
    ) {
        val hasVegetable: Boolean get() = MealCategories.VEGETABLE in categories
        val hasProtein: Boolean get() = MealCategories.PROTEIN in categories
    }

    /**
     * [now] 非空表示这是「今天、还没过完」：规律进餐只按已过用餐时间的正餐判断。
     * 历史日期或完整一天传 null。
     */
    fun compute(
        meals: List<MealEntity>,
        waterMl: Int = 0,
        groups: Set<SpecialGroup> = emptySet(),
        now: Long? = null
    ): Stats {
        val all = meals.flatMap { MealItemsCodec.decode(it.itemsJson).foods }
        val dietMeals = meals.sortedBy { it.eatenAt }.map { meal ->
            DietMeal(
                mealType = meal.mealType,
                eatenAt = meal.eatenAt,
                foods = MealItemsCodec.decode(meal.itemsJson).foods
                    .filter { it.name.isNotBlank() }
                    .map { DietFood(it.name, it.category, it.tags.mapNotNull { t -> FoodTag.fromKey(t) }.toSet()) }
            )
        }
        return Stats(
            mealCount = meals.size,
            foods = all,
            categories = MealCategories.orderedPresent(all.map { it.category }.toSet()),
            report = DietQuality.analyzeDay(dietMeals, waterMl, groups, now)
        )
    }
}
