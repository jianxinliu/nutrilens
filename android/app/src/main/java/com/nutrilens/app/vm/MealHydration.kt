package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealFoodItem
import com.nutrilens.engine.MealNutritionEstimator

/**
 * 识别结果里的饮水分流 + 四层营养校准：
 * - 纯水：识别后立刻写 [immediateWaterMl]，并从餐食项剔除；
 * - 蜂蜜水等清水类与其他食物：留在 [foodEntries]，并通过 [MealNutritionEstimator] 生成校准后的克数与营养区间。
 */
internal object MealHydration {

    data class RecognitionSplit(
        val immediateWaterMl: List<Int>,
        val usedCupFallback: Boolean,
        val foodEntries: List<MealFoodEntry>
    )

    fun splitRecognition(items: List<MealFoodItem>, cupMl: Int): RecognitionSplit {
        val immediate = ArrayList<Int>()
        var usedCupFallback = false
        val foods = ArrayList<MealFoodEntry>()
        for (item in items) {
            val volume = item.volumeMl?.takeIf { it in 50..5000 }
            if (WaterIntake.isWaterName(item.name)) {
                if (volume == null) usedCupFallback = true
                immediate += volume ?: cupMl
            } else {
                val label = item.aiNutrition?.takeIf { item.nutritionBasis == "label" }
                val estimate = if (label != null) {
                    com.nutrilens.engine.NutritionEstimate(
                        grams = item.grams ?: 0.0,
                        nutrition = label,
                        kcalMin = label.kcal,
                        kcalMax = label.kcal,
                        source = com.nutrilens.engine.NutritionSource.PACKAGED_EXACT,
                        note = "按照片中的营养成分表"
                    )
                } else {
                    MealNutritionEstimator.estimateItem(
                        name = item.name,
                        category = item.category,
                        grams = item.grams,
                        tags = item.tags.toSet(),
                        cookingKey = item.cooking,
                        aiTotal = item.aiNutrition
                    )
                }
                foods += MealFoodEntry(
                    name = item.name,
                    category = item.category,
                    tags = item.tags.toSet(),
                    volumeMl = volume,
                    grams = estimate.grams,
                    cooking = item.cooking,
                    nutrition = estimate.nutrition,
                    kcalMin = estimate.kcalMin,
                    kcalMax = estimate.kcalMax,
                    nutritionSource = estimate.source,
                    nutritionNote = estimate.note
                )
            }
        }
        return RecognitionSplit(
            immediateWaterMl = immediate,
            usedCupFallback = usedCupFallback,
            foodEntries = foods
        )
    }

    /** 保存时：仍留在餐食里的清水类饮品应写入的毫升数。 */
    fun deferredWaterMl(foods: List<MealFoodEntry>, cupMl: Int): List<Int> =
        foods
            .filter { WaterIntake.countsAsHydration(it.name, it.tags) }
            .map { it.volumeMl?.takeIf { v -> v in 50..5000 } ?: cupMl }
}
