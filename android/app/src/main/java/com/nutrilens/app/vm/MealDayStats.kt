package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietDayReport
import com.nutrilens.engine.DietFood
import com.nutrilens.engine.DietMeal
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.FoodTag
import com.nutrilens.engine.GlycemicRules
import com.nutrilens.engine.MealCompanionRecord
import com.nutrilens.engine.SpecialGroup

/**
 * 把一条餐食记录转成引擎的 [DietMeal]：只保留有名字的食物，并把做法标签映射成 [FoodTag]。
 * 三处（当天统计、周统计、咨询注入）都用这一份，避免各写一遍导致口径漂移。
 */
internal fun MealEntity.toDietMeal(): DietMeal = DietMeal(
    mealType = mealType,
    eatenAt = eatenAt,
    foods = MealItemsCodec.decode(itemsJson).foods
        .filter { it.name.isNotBlank() }
        .map { DietFood(it.name, it.category, it.tags.mapNotNull { t -> FoodTag.fromKey(t) }.toSet(), it.cooking) }
)

/** 从单条餐食记录提取营养总计。零热量但含钠的饮品也算已估算，不能被热量过滤掉。 */
internal fun MealEntity.resolvedNutrition(): FoodNutrition? {
    val k = kcalMid
    if (k != null && k.isFinite() && k >= 0.0) {
        return FoodNutrition(
            kcal = k,
            protein = (proteinG ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
            fat = (fatG ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
            carbs = (carbG ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
            fiber = (fiberG ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
            sodium = (sodiumMg ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        )
    }
    val itemNuts = MealItemsCodec.decode(itemsJson).foods.mapNotNull { it.nutrition }
    if (itemNuts.isEmpty()) return null
    return itemNuts.fold(FoodNutrition.ZERO) { a, b -> a + b }
}

/**
 * 单餐升糖负担：用这一餐的食物对 GI 表，再乘上估算碳水。
 * 只给低/中/高三档，碳水估不出来时返回 null 档，不猜。
 */
internal fun MealEntity.glycemicBurden(): GlycemicRules.MealBurden =
    GlycemicRules.mealBurden(toDietMeal().foods, resolvedNutrition()?.carbs)

/** 转为陪伴引擎记录（带场景、饱腹感、餐后体感与营养）。 */
internal fun MealEntity.toCompanionRecord(dateKey: String): MealCompanionRecord {
    val decoded = MealItemsCodec.decode(itemsJson)
    return MealCompanionRecord(
        dateKey = dateKey,
        mealType = mealType,
        eatenAt = eatenAt,
        foods = decoded.foods.filter { it.name.isNotBlank() }
            .map { DietFood(it.name, it.category, it.tags.mapNotNull { t -> FoodTag.fromKey(t) }.toSet(), it.cooking) },
        context = decoded.journal.context,
        satiety = decoded.journal.satiety,
        feelings = decoded.journal.feelings,
        nutrition = resolvedNutrition()
    )
}

/**
 * 当天饮食聚合：记录了几餐、出现了哪些食物、覆盖了哪些分类、营养汇总与膳食结构评估。
 * 纯函数，不依赖 Context，便于单测。
 */
internal object MealDayStats {

    data class Stats(
        val mealCount: Int,
        val foods: List<MealFoodEntry>,
        /** 出现过的分类（去重，按展示顺序）。 */
        val categories: List<String>,
        /** 规则引擎给出的膳食结构评估（10 个维度 + 命中特定人群时的关注点）。 */
        val report: DietDayReport = DietQuality.analyzeDay(emptyList()),
        /** 当日已估算出的营养总计（旧记录均无营养时为 null）。 */
        val nutrition: FoodNutrition? = null,
        /** 当日热量区间下限/上限。 */
        val kcalMin: Double? = null,
        val kcalMax: Double? = null,
        /** 当日参与营养估算的餐次数量（用于向用户透明标明覆盖度）。 */
        val estimatedMealCount: Int = 0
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
        val decoded = meals.map { it to MealItemsCodec.decode(it.itemsJson) }
        val all = decoded.flatMap { it.second.foods }
        val dietMeals = meals.sortedBy { it.eatenAt }.map { it.toDietMeal() }
        val mealNuts = meals.mapNotNull { it.resolvedNutrition() }
        val totalNut = if (mealNuts.isNotEmpty()) mealNuts.fold(FoodNutrition.ZERO) { a, b -> a + b } else null
        // 区间按「餐」对齐：有营养的餐才计入，避免新旧记录混在一起时合计落到区间外。
        val mealRanges = decoded.mapNotNull { (_, decodedMeal) ->
            val foods = decodedMeal.foods
            val mealKcal = foods.mapNotNull { it.nutrition?.kcal }.sum().takeIf { it.isFinite() }
                ?: return@mapNotNull null
            val min = foods.mapNotNull { it.kcalMin?.takeIf { v -> v.isFinite() && v >= 0.0 } }.sum()
                .takeIf { it > 0.0 } ?: mealKcal * 0.85
            val max = foods.mapNotNull { it.kcalMax?.takeIf { v -> v.isFinite() && v >= 0.0 } }.sum()
                .takeIf { it > 0.0 } ?: mealKcal * 1.15
            minOf(min, mealKcal) to maxOf(max, mealKcal)
        }
        return Stats(
            mealCount = meals.size,
            foods = all,
            categories = MealCategories.orderedPresent(all.map { it.category }.toSet()),
            report = DietQuality.analyzeDay(dietMeals, waterMl, groups, now),
            nutrition = totalNut,
            kcalMin = mealRanges.sumOf { it.first }.takeIf { mealRanges.isNotEmpty() } ?: totalNut?.kcal?.times(0.85),
            kcalMax = mealRanges.sumOf { it.second }.takeIf { mealRanges.isNotEmpty() } ?: totalNut?.kcal?.times(1.15),
            estimatedMealCount = mealNuts.size
        )
    }
}
