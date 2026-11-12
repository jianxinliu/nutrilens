package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealFoodItem

/**
 * 识别结果里的饮水分流：
 * - 纯水：识别后立刻写 [immediateWaterMl]，并从餐食项剔除；
 * - 蜂蜜水等清水类：留在 [foodEntries]，等用户确认保存后再记饮水，避免放弃/删除仍入账。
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
                foods += MealFoodEntry(
                    name = item.name,
                    category = item.category,
                    tags = item.tags.toSet(),
                    volumeMl = volume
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
