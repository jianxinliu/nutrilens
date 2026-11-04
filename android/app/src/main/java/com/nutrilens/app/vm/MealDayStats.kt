package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity

/**
 * 当天饮食的聚合指标，用于「营养达成」进度条与每餐供能比展示。
 *
 * 纯函数，不依赖 Context，便于单测。蔬菜克数需要还原每餐食物项明细
 * （MealEntity 只存了合计营养），因此通过 [MealItemsCodec] 解析 itemsJson 后按分类累加。
 */
internal object MealDayStats {

    const val VEGETABLE_GUIDELINE_G = 300.0
    const val SODIUM_LIMIT_MG = 2000.0

    data class Stats(
        val proteinG: Double,
        val fatG: Double,
        val carbG: Double,
        val fiberG: Double,
        val sodiumMg: Double,
        val vegGrams: Double
    ) {
        private val proteinKcal: Double get() = proteinG * 4.0
        private val fatKcal: Double get() = fatG * 9.0
        private val carbKcal: Double get() = carbG * 4.0
        private val macroKcal: Double get() = proteinKcal + fatKcal + carbKcal

        private fun pct(value: Double): Double = if (macroKcal > 0) value / macroKcal * 100.0 else 0.0

        /** 三大宏量供能占比（蛋白质/脂肪/碳水），合计约 100%。 */
        fun proteinPct(): Double = pct(proteinKcal)
        fun fatPct(): Double = pct(fatKcal)
        fun carbPct(): Double = pct(carbKcal)
    }

    fun compute(meals: List<MealEntity>): Stats {
        var protein = 0.0
        var fat = 0.0
        var carb = 0.0
        var fiber = 0.0
        var sodium = 0.0
        var veg = 0.0
        for (meal in meals) {
            protein += meal.proteinG ?: 0.0
            fat += meal.fatG ?: 0.0
            carb += meal.carbG ?: 0.0
            fiber += meal.fiberG ?: 0.0
            sodium += meal.sodiumMg ?: 0.0
            veg += MealItemsCodec.decode(meal.itemsJson).foods
                .filter { it.food.category == "蔬菜" }
                .sumOf { (it.grams ?: (it.food.baseGrams * it.tier.factor)) }
        }
        return Stats(protein, fat, carb, fiber, sodium, veg)
    }
}
